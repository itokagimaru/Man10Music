package io.github.itokagimaru.man10music.listeners;

import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

/** 再生元の読み込み・削除・ログアウトに合わせて再生を管理する */
public class PlaybackListener implements Listener {
    /** チャンク再読み込み時にラジオを再開する */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            PlayMusicManager.resume(entity);
        }
    }

    /** アンロードなら一時停止、それ以外は完全停止 */
    @EventHandler
    public void onEntityRemove(EntityRemoveEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player) return;  // プレイヤーは退出イベントで扱う
        if (event.getCause() == EntityRemoveEvent.Cause.UNLOAD) {
            PlayMusicManager.pause(entity);
        } else {
            PlayMusicManager.forceStop(entity);
        }
    }

    /** ログアウトで完全停止（再ログインしても再開しない） */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PlayMusicManager.forceStop(event.getPlayer());
    }
}
