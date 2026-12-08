package io.github.itokagimaru.man10music.manager.music;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.gui.menu.daw.SaveFailedHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** 保存に失敗した打ち込み内容を、保存できるか破棄されるまでメモリに保持する（メインスレッドのみで操作） */
public class PendingSaveManager {
    private static final Map<Integer, Music> pending = new HashMap<>();  // 曲ID → 未保存の曲

    /** 保持中の未保存データを返す（無ければ null） */
    public static Music get(int musicId) {
        return pending.get(musicId);
    }

    /** 保持中のすべての未保存データ（プラグイン停止時の警告用） */
    public static Map<Integer, Music> getAll() {
        return pending;
    }

    /** 保存し、失敗したら保持して確認GUIを開く（成功時は onSuccess を実行） */
    public static void saveOrAsk(Player player, Music music, Runnable onSuccess) {
        trySave(player, music, success -> {
            if (success) {
                onSuccess.run();
                return;
            }
            if (!player.isOnline()) return;  // 保持だけしておく（開き直せば復旧できる）
            SaveFailedHolder holder = new SaveFailedHolder(music);
            player.openInventory(holder.getInventory());
        });
    }

    /** 保存し、失敗したら保持してチャットで知らせる（打ち込み中のトラック切り替え用） */
    public static void saveOrKeep(Player player, Music music) {
        trySave(player, music, success -> {
            if (success || !player.isOnline()) return;
            player.sendMessage(Component.text("楽曲の保存に失敗しました。内容は保持しており、打ち込み画面を閉じるときにもう一度保存します")
                    .color(NamedTextColor.RED));
        });
    }

    /** 保持していた内容を破棄する */
    public static void discard(Player player, Music music) {
        if (!pending.remove(music.getId(), music)) return;
        Man10Music.getInstance().getLogger().info("[保存] 破棄 実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                + " 曲ID=" + music.getId() + " タイトル=" + music.getTitle());
    }

    /** DBへの保存本体。結果はメインスレッドで受け取る */
    private static void trySave(Player player, Music music, Consumer<Boolean> callback) {
        Man10Music plugin = Man10Music.getInstance();
        MusicManager.saveMusicToDb(plugin.getMySQLManager(), music)
                .exceptionally(e -> -1)  // 想定外の例外も失敗として扱う
                .thenAccept(savedId -> Bukkit.getScheduler().runTask(plugin, () -> {
                    boolean success = savedId != null && savedId > 0;
                    if (success) {
                        // 保持していた内容が保存できたら手放す
                        if (pending.remove(music.getId(), music) && player.isOnline()) {
                            player.sendMessage(Component.text("楽曲「" + music.getTitle() + "」を保存しました").color(NamedTextColor.GREEN));
                        }
                    } else {
                        pending.put(music.getId(), music);
                        plugin.getLogger().warning("[保存] 失敗 実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                                + " 曲ID=" + music.getId() + " タイトル=" + music.getTitle() + " （内容はメモリに保持）");
                    }
                    callback.accept(success);
                }));
    }
}
