package io.github.itokagimaru.mun10music.manager;

import io.github.itokagimaru.mun10music.gui.menu.base.BasePlayMusicHolder;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.task.PlayMusic;
import org.bukkit.entity.Entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class PlayMusicManager {
    public static final HashMap<UUID, PlayMusic> playing = new HashMap<>();

    // 以下はすべてメインスレッドから操作する
    private static final HashMap<UUID, BasePlayMusicHolder> paused = new HashMap<>();
    private static final Set<Integer> deletedMusicIds = new HashSet<>();
    private static final Set<Integer> deletedPublicIds = new HashSet<>();  // 単体削除された公開ID

    /** 自動再生を解除し、再生・監視・再開情報をすべて破棄する */
    public static void forceStop(Entity target) {
        AutPlayManager.remove(target);
        paused.remove(target.getUniqueId());
        PlayMusic play = playing.remove(target.getUniqueId());
        if (play != null) play.forceStop();
    }

    /** アンロード時の一時停止（自動再生フラグは残す） */
    public static void pause(Entity target) {
        PlayMusic play = playing.get(target.getUniqueId());
        if (play == null || play.getSequenceOwner() == null) return;
        playing.remove(target.getUniqueId());
        play.stopTask();
        play.getSequenceOwner().pauseSequence();
        paused.put(target.getUniqueId(), play.getSequenceOwner());
    }

    /** 再読み込みされたEntityで続きから再開する */
    public static void resume(Entity target) {
        BasePlayMusicHolder holder = paused.remove(target.getUniqueId());
        if (holder != null) holder.resumeSequence(target);
    }

    public static void discardPaused(Entity target) {
        paused.remove(target.getUniqueId());
    }

    /** 曲が削除済みか（曲ID ごと削除、または公開ID の単体削除） */
    public static boolean isDeleted(Music music) {
        if (deletedMusicIds.contains(music.getId())) return true;
        return music.getPublicId() > 0 && deletedPublicIds.contains(music.getPublicId());
    }

    /** 公開IDを単体で削除済みにして、その公開IDの再生だけ止める */
    public static void markPublicDeleted(int publicId) {
        deletedPublicIds.add(publicId);
        for (PlayMusic play : getMusicList()) {
            if (play.getPublicId() == publicId) play.skipDeleted();
        }
    }

    /** 削除済みとして登録し、再生中なら止める */
    public static void markDeleted(int musicId) {
        deletedMusicIds.add(musicId);
        for (PlayMusic play : getMusicList()) {
            if (play.getMusicId() == musicId) play.skipDeleted();
        }
    }

    /** 公開データではない（DAWでの）再生だけを止める（GUI削除用。公開データは残るのでカセットの再生は続ける） */
    public static void stopUnpublished(int musicId) {
        for (PlayMusic play : getMusicList()) {
            if (play.getMusicId() == musicId && play.getPublicId() <= 0) play.skipDeleted();
        }
    }

    /** プラグイン停止時に全再生を破棄する */
    public static void stopAll() {
        for (PlayMusic play : getMusicList()) play.forceStop();
        playing.clear();
        paused.clear();
        deletedMusicIds.clear();
        deletedPublicIds.clear();
        AutPlayManager.autPlay.clear();
    }

    public static void setPlayingMusic(Entity target, PlayMusic play) {
        playing.put(target.getUniqueId(), play);
    }

    public static PlayMusic getMusic(Entity target) {
        return playing.get(target.getUniqueId());
    }
    public static PlayMusic[] getMusicList() {
        return playing.values().toArray(new PlayMusic[0]);
    }
    public static void removeMusic(Entity target) {
        playing.remove(target.getUniqueId());
    }
    public static void removeMusic() {
        playing.clear();
    }
}
