package io.github.itokagimaru.man10music.gui.menu.radio;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.config.Icons;
import io.github.itokagimaru.man10music.data.ItemData;
import io.github.itokagimaru.man10music.gui.menu.base.BasePlayMusicHolder;
import io.github.itokagimaru.man10music.manager.AutPlayManager;
import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import io.github.itokagimaru.man10music.manager.music.Music;
import io.github.itokagimaru.man10music.manager.music.PublishedMusicManager;
import io.github.itokagimaru.man10music.task.PlayMusic;
import io.github.itokagimaru.man10music.util.MakeItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public class RadioPlayHolder extends BasePlayMusicHolder {
    private ArmorStand stand;  // 再読み込み時に差し替える
    private int loadToken = 0;  // 曲リスト読み込みの世代番号（古い読み込み結果で上書きしないため）

    public RadioPlayHolder(Player requester, ArmorStand stand) {
        super(null);
        this.stand = stand;
        if (stand != null) {
            setPerformer(stand);
        }
        setup();
        isPrivate = false;
    }

    private void setup() {
        if (stand == null) return;
        PlayMusic play = PlayMusicManager.getMusic(stand);
        if (play != null) {
            if (play.getRequestHolder() instanceof BasePlayMusicHolder holder) {
                holder.requestStopFromExternal();
            }
            play.setRequestHolder(this);
            ItemStack cassetteIcon = play.getCassetteIcon();
            if (cassetteIcon == null) {
                removeIcon();
            } else {
                setRecordIcons(cassetteIcon);
                setMusics(cassetteIcon.clone());
            }
            setStopIcon();
        }
    }
    @Override
    public void onClick(InventoryClickEvent event){
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null) return;
        String buttonId = ItemData.BUTTON_ID.get(clicked);
        Player player = (Player) event.getWhoClicked();

        // 消えたスタンドの古いGUIからは操作させない
        if (stand == null || !stand.isValid()) {
            player.sendMessage("GUIをもう一度開きなおしてください");
            return;
        }

        if ("PLAY".equals(buttonId)) {
            ItemStack selected = inv.getItem(7);
            // 抜いた後の枠はバリアなので、カセットのボタンかどうかで判定する
            if (selected == null || !"RECORD BUTTON".equals(ItemData.BUTTON_ID.get(selected))) {
                player.sendMessage("カセットが選択されていません");
                return;
            }
            // 再生直前に最新の曲リストを再ロード
            setMusics(selected.clone());
            if (musics == null || musics.isEmpty()) {
                player.sendMessage("読み込み中です。少し待ってから再生してください");
                return;
            }
            AutPlayManager.set(stand, true);
            setPerformer(stand);
            super.onClick(event);
            return;
        }
        if ("STOP".equals(buttonId)) {
            AutPlayManager.set(stand, false);
            super.onClick(event);
            return;
        }
        super.onClick(event);
        if (Objects.equals(ItemData.ITEM_ID.get(clicked), "recordCassette") || Objects.equals(ItemData.ITEM_ID.get(clicked), "mergedCassette")) {
            setRecordIcons(clicked);
            setMusics(clicked.clone());
        } else if (Objects.equals(buttonId, "RECORD BUTTON")) {
            // カセットを抜いたら再生を止め、曲リストも空にする
            PlayMusicManager.forceStop(stand);
            loadToken++;
            musics = Collections.emptyList();
            removeIcon();
        }
    }

    public void removeIcon(){
        ItemStack bar = new ItemStack(icons().getBaseMaterial());
        MakeItem.setItemMeta(bar, "未選択", null, "barrier", null, null);
        inv.setItem(7, bar);
        inv.setItem(1, null);
    }

    public void setRecordIcons(ItemStack item){
        if (item == null) {
            removeIcon();
            return;
        }
        ItemStack recordButton = item.clone();
        ItemData.ITEM_ID.set(recordButton,"");
        ItemData.BUTTON_ID.set(recordButton, "RECORD BUTTON");
        inv.setItem(7, recordButton);
    }

    private void setMusics(ItemStack selected) {
        if (selected == null) {
            musics = Collections.emptyList();
            return;
        }

        int token = ++loadToken;
        getMusics(ItemData.PUBLISHED_MUSIC_IDS.get(selected)).thenAccept(loaded -> {
            // メインスレッドで状態更新（途中でカセットが抜かれた・差し替えられた場合は捨てる）
            Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                if (token == loadToken) musics = loaded;
            });
        });
    }

    private CompletableFuture<List<Music>> getMusics(int[] publishedIDList) {
        if (publishedIDList == null || publishedIDList.length == 0) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }

        List<CompletableFuture<Music>> futures = new ArrayList<>();
        for (int publicId : publishedIDList) {
            if (publicId <= 0) continue;
            futures.add(PublishedMusicManager.loadPublishedByPublicId(
                    Man10Music.getInstance().getMySQLManager(), publicId));
        }
        if (futures.isEmpty()) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }

        return CompletableFuture
                .allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> {
                    List<Music> loaded = new ArrayList<>();
                    for (CompletableFuture<Music> future : futures) {
                        Music music = future.join();
                        if (music != null) loaded.add(music);
                    }
                    return loaded;
                });
    }

    @Override
    protected void onCreatePlay(Player player, PlayMusic play) {
        ItemStack cassetteIcon = inv.getItem(7);
        if (cassetteIcon == null) return;
        play.setCassetteIcon(cassetteIcon.clone());
    }

    private Icons icons() {
        return iconsData();
    }

    @Override
    public void resumeSequence(Entity newPerformer) {
        if (!(newPerformer instanceof ArmorStand newStand)) return;
        stand = newStand;
        super.resumeSequence(newStand);
    }

    @Override
    protected void onSequenceFinished(Player player) {
        if (musics != null && !musics.isEmpty() && AutPlayManager.get(stand)) {
            currentIndex = 0;
            startSequence(player);
            return;
        }
        super.onSequenceFinished(player);
    }

}
