package io.github.itokagimaru.man10music.gui.menu.base;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.config.Icons;
import io.github.itokagimaru.man10music.data.ItemData;
import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import io.github.itokagimaru.man10music.manager.music.Music;
import io.github.itokagimaru.man10music.manager.music.Track;
import io.github.itokagimaru.man10music.task.PlayMusic;
import io.github.itokagimaru.man10music.util.MakeItem;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class BasePlayMusicHolder extends BaseGuiHolder {
    protected List<Music> musics;
    protected int currentIndex = 0;
    protected Entity performer;
    private boolean stopRequested = false;
    private BukkitTask sequenceTask;
    private PlayMusic currentPlay;
    protected boolean isPrivate;
    private Player sequencePlayer;  // PLAYを押したプレイヤー
    private int resumePosition = 0;  // 再開位置
    private final Set<String> loggedMusicIds = new HashSet<>();  // 今回のPLAYでログを出した「曲ID:公開ID」

    public BasePlayMusicHolder(List<Music> musics) {
        this.musics = musics;
        inv = Bukkit.createInventory(this, 9, Component.text("PlayMode"));
        baseSetup();
    }



    private void baseSetup() {
        Icons icons = iconsData();
        ItemStack playIcon = new ItemStack(icons.getTriangleRight().getMaterial());
        MakeItem.setItemMetaByColor(playIcon, "再生", null, icons.getTriangleRight().getCmd(), ItemData.BUTTON_ID, "PLAY");
        inv.setItem(4, playIcon);
    }


    protected void setPerformer(Entity performer) {
        this.performer = performer;
    }

    protected Entity getPerformingTarget(Player requester) {
        return performer != null ? performer : requester;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType() == Material.AIR) return;
        Entity target = getPerformingTarget(player);
        switch (ItemData.BUTTON_ID.get(item)) {
            case "PLAY" -> {
                if (musics == null || musics.isEmpty()) return;
                loggedMusicIds.clear();  // PLAYごとに曲の初回だけログを出す
                startSequence(player);
            }
            case "STOP" -> {
                stopRequested = true;
                stopSequenceMonitor();
                PlayMusic play = PlayMusicManager.getMusic(target);
                // 開き直したGUIから止めた場合、再生を始めた元のGUIの監視も止める（止めないと元のGUIが次の曲を始めてしまう）
                if (play != null && play.getSequenceOwner() != null && play.getSequenceOwner() != this) {
                    play.getSequenceOwner().requestStopFromExternal();
                }

                setPlayIcon();

                if (play != null) {
                    play.stopTask(target);
                }
            }
        }
    }

    protected void startSequence(Player player) {
        sequencePlayer = player;
        Entity target = getPerformingTarget(player);
        PlayMusicManager.discardPaused(target);
        stopOtherPlay(target);
        stopRequested = false;
        currentIndex = 0;
        setStopIcon();
        startTrack(player);
        startSequenceMonitor(player);
    }

    /** 同じ再生元で鳴っている前の再生を、始めたGUIの監視ごと止める（自動再生の設定は残す） */
    private void stopOtherPlay(Entity target) {
        PlayMusic other = PlayMusicManager.getMusic(target);
        if (other == null) return;
        PlayMusicManager.removeMusic(target);
        other.forceStop();  // 曲を止め、元のGUIの監視と表示も止める
    }

    protected void startTrack(Player player) {
        startTrack(player, 0);
    }

    private void startTrack(Player player, int startPosition) {
        Entity target = getPerformingTarget(player);
        // 全曲が削除済みなら完全停止（無限ループ防止）
        if (musics.stream().allMatch(m -> PlayMusicManager.isDeleted(m))) {
            PlayMusicManager.forceStop(target);
            requestStopFromExternal();
            return;
        }
        // 削除済みの曲を飛ばす
        while (currentIndex < musics.size() && PlayMusicManager.isDeleted(musics.get(currentIndex))) {
            currentIndex++;
            startPosition = 0;
        }
        if (currentIndex >= musics.size()) {
            onSequenceFinished(player);
            return;
        }
        Music music = musics.get(currentIndex);
        currentPlay = new PlayMusic();
        currentPlay.setSequenceOwner(this);
        if (!loggedMusicIds.add(music.getId() + ":" + music.getPublicId())) currentPlay.suppressLog();
        currentPlay.setPrivate(isPrivate, target.getWorld());
        currentPlay.setRequester(player);
        currentPlay.setPerformer(target);
        onCreatePlay(player, currentPlay);
        PlayMusicManager.setPlayingMusic(target, currentPlay);
        currentPlay.playMusic(music, startPosition, EnumSet.allOf(Track.class), musicData().getDefaultVolume(), musicData().getSoundRange());
    }

    /** 位置を覚えて監視を止める */
    public void pauseSequence() {
        resumePosition = currentPlay != null ? currentPlay.getPosition() : 0;
        stopRequested = true;
        stopSequenceMonitor();
    }

    /** 新しいEntityで続きから再開する */
    public void resumeSequence(Entity newPerformer) {
        if (sequencePlayer == null || musics == null || musics.isEmpty()) return;
        setPerformer(newPerformer);
        stopRequested = false;
        setStopIcon();
        startTrack(sequencePlayer, resumePosition);
        startSequenceMonitor(sequencePlayer);
    }

    protected void onCreatePlay(Player player, PlayMusic play) {
        // 追加設定が必要な場合は子クラスで実装
    }

    private void startSequenceMonitor(Player player) {
        stopSequenceMonitor();
        Entity target = getPerformingTarget(player);
        sequenceTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (stopRequested) {
                    cancel();
                    return;
                }
                PlayMusic playing = PlayMusicManager.getMusic(target);
                // 再生終了で管理対象が変わったら次曲へ進める
                if (playing == null || playing != currentPlay) {
                    currentIndex++;
                    if (currentIndex >= musics.size()) {
                        onSequenceFinished(player);
                        return;
                    }
                    startTrack(player);
                }
            }
        }.runTaskTimer(Man10Music.getInstance(), 1, 1);
    }

    protected void onSequenceFinished(Player player) {
        stopSequenceMonitor();
        setPlayIcon();
    }

    public void requestStopFromExternal() {
        // 外部停止時に監視とUIを止める
        stopRequested = true;
        stopSequenceMonitor();
        setPlayIcon();
    }

    protected void stopSequenceMonitor() {
        if (sequenceTask != null) {
            sequenceTask.cancel();
            sequenceTask = null;
        }
    }

    protected void setStopIcon() {
        ItemStack stopIcon = new ItemStack(Material.ELYTRA);
        MakeItem.setItemMeta(stopIcon, "再生停止", null, 0, ItemData.BUTTON_ID, "STOP");
        inv.setItem(4, stopIcon);
    }

    protected void setPlayIcon() {
        ItemStack playIcon = new ItemStack(iconsData().getTriangleRight().getMaterial());
        MakeItem.setItemMeta(playIcon, "再生", null, iconsData().getTriangleRight().getCmd(), ItemData.BUTTON_ID, "PLAY");
        inv.setItem(4, playIcon);
    }

    @Override
    public void onClose(Player player) {

    }
}
