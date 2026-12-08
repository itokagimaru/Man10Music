package io.github.itokagimaru.mun10music.gui.menu.workspace;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.db.MySQLManager;
import io.github.itokagimaru.mun10music.gui.menu.base.BaseMusicListHolder;
import io.github.itokagimaru.mun10music.manager.CassetteManager;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.PublishedMusicManager;
import io.github.itokagimaru.mun10music.util.FakeEnchant;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

public class ConvertMusicListHolder extends BaseMusicListHolder {
    public static final List<Component> ICONS_LORE = List.of(
            Component.text(
                    "左クリック: 曲を変換する"
            ).color(NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
    );

    private static final int CANCELLED = -2;  // GUIが閉じられて取り消されたことを表す値

    // 曲IDごとの「最後に受け付けた変換処理」（メインスレッドのみで操作）
    private static final Map<Integer, CompletableFuture<Integer>> convertQueues = new HashMap<>();

    /** 変換リクエスト1件分 */
    private static class ConvertRequest {
        final AtomicBoolean claimed = new AtomicBoolean(false);  // 「開始」と「取り消し」のどちらが先に取ったか
        final ItemStack blankCassette;                           // 取り消し・失敗時に返す未使用カセット
        volatile boolean newlyPublished = false;                 // この変換で新しく公開したか（ログ用）
        ConvertRequest(ItemStack blankCassette) { this.blankCassette = blankCassette; }
    }
    private final List<ConvertRequest> waitingRequests = new ArrayList<>();  // このGUIから出した未完了のリクエスト（メインスレッドのみ）

    public ConvertMusicListHolder(Player player) {
        super(player, "変換する曲を選択", ICONS_LORE);
    }



    @Override
    protected void onMusicLeftClick(Player player, int musicID) {
        ItemStack cassette = searchCassette(player);
        if (cassette == null) {
            player.sendMessage(Component.text("カセットテープが見つかりませんでした").color(NamedTextColor.RED));
            return;
        }
        ItemStack blankCassette = cassette.clone();  // 失敗時に返す未使用カセット
        blankCassette.setAmount(1);
        ItemStack recordedCassette = cassette.clone();
        recordedCassette.setAmount(1);
        cassette.setAmount(cassette.getAmount() - 1);
        recordedCassette.editMeta(meta -> {
            meta.customName(Component.text("記録済みのカセットテープ").color(NamedTextColor.AQUA));
            meta.setMaxStackSize(1);
        });
        Music music = getMusic(musicID);  // メインスレッドで先に取得しておく
        MySQLManager mysql = Man10Music.getInstance().getMySQLManager();
        ConvertRequest request = new ConvertRequest(blankCassette);
        waitingRequests.add(request);

        // 同じ曲の変換が進行中なら、それが終わってから順番に処理する
        CompletableFuture<Integer> previous = convertQueues.getOrDefault(musicID, CompletableFuture.completedFuture(null));
        CompletableFuture<Integer> current = previous
                .handle((result, error) -> null)  // 前の処理の成否は問わない
                .thenCompose(v -> {
                    // 自分の番が来た時点で取り消し済みなら何もしない（先に開始を取れば、以後は閉じても取り消されない）
                    if (!request.claimed.compareAndSet(false, true)) return CompletableFuture.completedFuture(CANCELLED);
                    return PublishedMusicManager.isNewPublishedMusic(mysql, music)
                            // 公開済みならそのID、未公開なら INSERT の完了を待って新しいIDを使う
                            .thenCompose(publishedID -> publishedID > 0
                                    ? CompletableFuture.completedFuture(publishedID)
                                    : PublishedMusicManager.savePublishedMusic(mysql, music)
                                            .thenApply(newId -> {
                                                if (newId != null && newId > 0) request.newlyPublished = true;
                                                return newId;
                                            }));
                })
                .exceptionally(e -> -1);
        convertQueues.put(musicID, current);

        current.thenAccept(publicId -> Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
            // 自分が最後の処理なら待ち行列を片付ける
            if (convertQueues.get(musicID) == current) convertQueues.remove(musicID);
            waitingRequests.remove(request);
            if (publicId != null && publicId == CANCELLED) return;  // カセットは閉じたときに返却済み
            String composerName = Bukkit.getOfflinePlayer(music.getComposerUUID()).getName();
            String info = "実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                    + " 公開ID=" + publicId + " 曲ID=" + music.getId() + " タイトル=" + music.getTitle()
                    + " 作者=" + (composerName != null ? composerName : "不明") + "(" + music.getComposerUUID() + ")";
            if (publicId == null || publicId <= 0) {
                Man10Music.getInstance().getLogger().warning("[公開] 失敗 " + info);
            } else if (request.newlyPublished) {
                Man10Music.getInstance().getLogger().info("[公開] " + info);
            } else {
                Man10Music.getInstance().getLogger().info("[変換] " + info + " （既存の公開データを使用）");
            }
            if (!player.isOnline()) return;
            if (publicId == null || publicId <= 0) {
                // 公開に失敗したのでカセットを返す
                player.give(blankCassette);
                player.sendMessage(Component.text("変換に失敗しました").color(NamedTextColor.RED));
                return;
            }
            ItemData.PUBLISHED_MUSIC_IDS.set(recordedCassette, new int[]{publicId});
            ItemData.ITEM_ID.set(recordedCassette, "recordCassette");
            FakeEnchant.addFakeEnchant(recordedCassette);
            recordedCassette.lore(CassetteManager.makeCassetteLore(music));
            player.give(recordedCassette);
        }));
    }

    @Override
    protected void onMusicRightClick(Player player, int musicID) {}

    @Override
    public void onClose(Player player) {
        // 順番待ちのまま始まっていない変換を取り消し、カセットを返す
        int cancelled = 0;
        for (ConvertRequest request : waitingRequests) {
            if (request.claimed.compareAndSet(false, true)) {
                player.give(request.blankCassette);
                cancelled++;
            }
        }
        waitingRequests.clear();
        if (cancelled > 0) {
            player.sendMessage(Component.text("GUIを閉じたため、待機中の変換を" + cancelled + "件取り消しました").color(NamedTextColor.YELLOW));
        }

        if (!closeFlag) return;
        closeFlag = false;
        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
            WorkspacesMenuHolder workspacesMenuHolder = new WorkspacesMenuHolder();
            player.openInventory(workspacesMenuHolder.getInventory());
        });
    }

    private ItemStack searchCassette(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null) {
                if (("CASSETTE TAPE").equals(ItemData.ITEM_ID.get(item))) {
                    return item;
                }
            }
        }
        return null;
    }
}
