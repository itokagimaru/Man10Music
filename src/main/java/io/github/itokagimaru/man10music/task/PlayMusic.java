package io.github.itokagimaru.man10music.task;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.config.Icons;
import io.github.itokagimaru.man10music.data.ItemData;
import io.github.itokagimaru.man10music.gui.menu.base.BaseGuiHolder;
import io.github.itokagimaru.man10music.gui.menu.base.BasePlayMusicHolder;
import io.github.itokagimaru.man10music.gui.menu.daw.DawsPlayModeHolder;
import io.github.itokagimaru.man10music.gui.menu.daw.InputModeHolder;
import io.github.itokagimaru.man10music.gui.menu.walkman.ItemsPlayModeHolder;
import io.github.itokagimaru.man10music.manager.AutPlayManager;
import io.github.itokagimaru.man10music.manager.ParticleManager;
import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import io.github.itokagimaru.man10music.manager.music.Music;
import io.github.itokagimaru.man10music.manager.music.MusicManager;
import io.github.itokagimaru.man10music.manager.music.PublishedMusicManager;
import io.github.itokagimaru.man10music.manager.music.Track;
import io.github.itokagimaru.man10music.util.MakeItem;
import io.github.itokagimaru.man10music.util.PlaySound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.EnumSet;


public class PlayMusic {
    BukkitTask task;
    ItemStack cassetteIcon;
    boolean isPrivate = true;
    Player requester;
    BasePlayMusicHolder requestHolder;
    float volume;
    Double soundRange;
    Entity performer;
    boolean suppressLog = false;  // 再生ログを出さないか（ループ・再開時）
    BasePlayMusicHolder sequenceOwner;  // 監視タスクを持つGUI
    int position = 0;  // 現在の再生位置（続きから再開する用）
    int musicId = -1;  // 再生中の曲ID
    int publicId = -1;  // 再生中の公開ID（公開データでなければ -1）

    public void setPrivate(boolean bool, World world){
        if (Man10Music.getInstance().getPluginConfigData().getMusic().getCantPlayPublicWorlds().contains(world.getName())){
            isPrivate = true;
            return;
        }
        isPrivate = bool;
    }

    public void setRequester(Player player){
        requester = player;
        if (player.getInventory().getHolder() instanceof ItemsPlayModeHolder holder){
            requestHolder = holder;
        }else if (player.getOpenInventory().getTopInventory().getHolder() instanceof DawsPlayModeHolder holder){
            requestHolder = holder;
        }
    }

    public void setPerformer(Entity entity){
        performer = entity;
    }

    public void setSequenceOwner(BasePlayMusicHolder holder) {
        sequenceOwner = holder;
    }

    public BasePlayMusicHolder getSequenceOwner() {
        return sequenceOwner;
    }

    public int getPosition() {
        return position;
    }

    public int getMusicId() {
        return musicId;
    }

    public int getPublicId() {
        return publicId;
    }

    public void suppressLog() {
        suppressLog = true;
    }

    /** 曲と監視をまとめて止める（次の曲やループには進まない） */
    public void forceStop() {
        stopTask();
        if (sequenceOwner != null) sequenceOwner.requestStopFromExternal();
        // 開き直されたGUIの表示も戻す
        if (requestHolder != null && requestHolder != sequenceOwner) {
            requestHolder.requestStopFromExternal();
        }
    }

    /** 削除された曲だけを止める（監視があれば次の曲へ進む） */
    public void skipDeleted() {
        if (sequenceOwner == null) {
            stopTask(performer);  // 打ち込み画面の試聴
            return;
        }
        stopTask();
        PlayMusicManager.removeMusic(performer);
    }

    public BasePlayMusicHolder getRequestHolder() {
        return requestHolder;
    }

    public void setRequestHolder(BasePlayMusicHolder holder) {
        // ホルダーを明示的に紐付ける
        requestHolder = holder;
    }

    public void playMusic(int[] musicRed, int[] musicAqua, int[] musicGreen, int[] musicYellow, int bpm, float volume, Double soundRange) {
        playMusic(musicRed, musicAqua, musicGreen, musicYellow, bpm, volume, soundRange, 0, EnumSet.allOf(Track.class));
    }

    public void playMusic(int[] musicRed,
                          int[] musicAqua,
                          int[] musicGreen,
                          int[] musicYellow,
                          int bpm,
                          float volume,
                          Double soundRange,
                          int startIndex,
                          EnumSet<Track> trackSet) {
        this.volume = volume;
        this.soundRange = soundRange;
        if (trackSet == null || trackSet.isEmpty()) {
            return;
        }
        if (performer == null) {
            return;
        }

        long interval = (1200 / Math.max(bpm, 1));
        int[] red = trackSet.contains(Track.RED) ? musicRed : null;
        int[] aqua = trackSet.contains(Track.AQUA) ? musicAqua : null;
        int[] green = trackSet.contains(Track.GREEN) ? musicGreen : null;
        int[] yellow = trackSet.contains(Track.YELLOW) ? musicYellow : null;
        int maxLength = getMaxLength(red, aqua, green, yellow);
        int safeStart = Math.max(0, startIndex);
        if (safeStart >= maxLength) {
            return;
        }

        task = new BukkitRunnable() {
            int count = safeStart;

            @Override
            public void run() {
                if (count >= maxLength) {
                    stopTask(performer);
                    return;
                }
                position = count;

                playTrack(performer, red, count);
                playTrack(performer, aqua, count);
                playTrack(performer, green, count);
                playTrack(performer, yellow, count);
                if (performer instanceof Player performPlayer) {
                    InventoryHolder holder = performPlayer.getOpenInventory().getTopInventory().getHolder();
                    if(holder instanceof BaseGuiHolder baseGuiHolder){
                        baseGuiHolder.onPlayNote(count, performPlayer);
                    }
                }

                count++;
            }
        }.runTaskTimer(Man10Music.getInstance(), 0, interval);
    }

    public void playMusic(Music music, float volume, Double soundRange) {
        if (performer == null) return;
        if (music == null) return;
        playMusic(music, 0, EnumSet.allOf(Track.class), volume, soundRange);
    }

    public void playMusic(Music music, int startIndex, EnumSet<Track> trackSet, float volume, Double soundRange) {
        if (performer == null) return;
        if (music == null) return;
        if (PlayMusicManager.isDeleted(music)) return;
        musicId = music.getId();
        publicId = music.getPublicId();
        logPlay(music);
        playMusic(
                music.getMusic(Track.RED),
                music.getMusic(Track.AQUA),
                music.getMusic(Track.GREEN),
                music.getMusic(Track.YELLOW),
                music.getBpm(),
                volume,
                soundRange,
                startIndex,
                trackSet
        );
    }

    public void playMusic(int musicID, float volume, Double soundRange) {
        if (performer == null) return;
        MusicManager.loadMusicFromDb(Man10Music.getInstance().getMySQLManager(), musicID).thenAccept(music -> {
            if (music == null) return;
            playMusic(music, volume, soundRange);
        });
    }

    public void playPublishedMusic(int musicID, float volume, Double soundRange) {
        if (performer == null) return;
        PublishedMusicManager.loadPublishedByPublicId(Man10Music.getInstance().getMySQLManager(), musicID).thenAccept(music -> {
            if (music == null) return;
            playMusic(music, volume, soundRange);
        });
    }

    /** 再生開始ログをターミナルに出力する（削除対象を探す手掛かり用） */
    private void logPlay(Music music) {
        // ループ・再開時は開始ログを出さない
        if (suppressLog) return;
        OfflinePlayer composer = Bukkit.getOfflinePlayer(music.getComposerUUID());
        String composerName = composer.getName() != null ? composer.getName() : "不明";
        String requesterName = requester != null ? requester.getName() : "なし";
        // 再生方法の判別（公開IDあり=ラジオかウォークマン、監視GUIなし=試聴）
        String source;
        String idText;
        if (music.getPublicId() > 0) {
            source = performer instanceof Player ? "ウォークマン" : "ラジオ";
            idText = "公開ID=" + music.getPublicId() + " 曲ID=" + music.getId();
        } else {
            source = sequenceOwner == null ? "DAW試聴" : "DAW再生";
            idText = "曲ID=" + music.getId();
        }
        // Entityの位置取得はメインスレッドで行う
        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
            Location loc = performer.getLocation();
            Man10Music.getInstance().getLogger().info(
                    "[再生:" + source + "] " + idText
                            + " タイトル=" + music.getTitle()
                            + " 作者=" + composerName + "(" + music.getComposerUUID() + ")"
                            + " 再生元=" + performer.getType() + ":" + performer.getName()
                            + " 依頼者=" + requesterName
                            + " 場所=" + loc.getWorld().getName()
                            + " " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
        });
    }

    public ItemStack getCassetteIcon() {
        return cassetteIcon;
    }

    public void setCassetteIcon(ItemStack cassetteIcon) {
        this.cassetteIcon = cassetteIcon;
    }

    public void stopTask(Entity target) {
        if (task != null) {
            task.cancel();
        }
        PlayMusicManager.removeMusic(target);
        if (AutPlayManager.get(target)) {
            PlayMusic play = new PlayMusic();
            play.sequenceOwner = sequenceOwner;
            play.setPrivate(isPrivate, target.getWorld());
            play.setRequester(requester);
            PlayMusicManager.setPlayingMusic(target, play);
        } else if (requester.getOpenInventory().getTopInventory().getHolder() == requestHolder) {
            Icons icons = Man10Music.getInstance().getPluginConfigData().getIcons();
            ItemStack play = new ItemStack(icons.getTriangleRight().getMaterial());
            MakeItem.setItemMeta(play, "再生", null, icons.getTriangleRight().getCmd(), ItemData.BUTTON_ID, "PLAY");
            requestHolder.getInventory().setItem(4, play);
        } else if (requester.getOpenInventory().getTopInventory().getHolder() instanceof InputModeHolder holder) {
            holder.onStopMusic(requester, 0, 0);
        }
        if (target instanceof Player player) {
            player.sendMessage("再生を停止しました");
        }
    }

    public void stopTask(){
        if (task != null) task.cancel();
    }

    private void playTrack(Entity target, int[] music, int index) {
        if (music == null || index >= music.length) return;

        int note = music[index];
        if (note == -1) {
            return;
        }
        if (note != 0) {
            PlaySound.playNote(target, note, volume, soundRange, isPrivate);
            if (target instanceof Player player) {
                ParticleManager.playNote(player, isPrivate);
            }
        }
    }

    private int getMaxLength(int[] musicRed, int[] musicAqua, int[] musicGreen, int[] musicYellow) {
        int redLength = musicRed == null ? 0 : getLen(musicRed);
        int aquaLength = musicAqua == null ? 0 : getLen(musicAqua);
        int greenLength = musicGreen == null ? 0 : getLen(musicGreen);
        int yellowLength = musicYellow == null ? 0 : getLen(musicYellow);
        return Math.max(Math.max(redLength, aquaLength), Math.max(greenLength, yellowLength));
    }

    int getLen(int[] music){
        int len = 0;
        for (int note: music){
            if (note == -1) return len;
            len++;
        }
        return len;
    }
}
