package io.github.itokagimaru.man10music.commands;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.db.MySQLManager;
import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import io.github.itokagimaru.man10music.manager.music.MusicManager;
import io.github.itokagimaru.man10music.manager.music.PublishedMusicManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;

/** /mmusic search・delete の処理（ゲーム内・コンソール共通） */
public final class MusicAdminCommand {
    private MusicAdminCommand() {}

    public static boolean handle(CommandSender sender, String[] args) {
        switch (args[0].toLowerCase()) {
            case "search" -> {
                if (args.length < 2) {
                    sender.sendMessage("使い方: /mmusic search <作者名|UUID>");
                    return false;
                }
                search(sender, args[1]);
            }
            case "delete", "deleteall" -> {
                boolean linked = args[0].equalsIgnoreCase("deleteall");  // true=リンクしているものも全部
                String type = args.length >= 3 ? args[1].toLowerCase() : "";
                if (!type.equals("music") && !type.equals("published")) {
                    sender.sendMessage("使い方: /mmusic " + args[0].toLowerCase() + " <music|published> <ID> [confirm]");
                    return true;
                }
                int id;
                try {
                    id = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage("IDは数字でなければなりません");
                    return true;
                }
                boolean confirmed = args.length >= 4 && args[3].equalsIgnoreCase("confirm");
                if (linked) deleteAll(sender, type, id, confirmed);
                else deleteSingle(sender, type, id, confirmed);
            }
        }
        return true;
    }

    /** UUID文字列、または名前（サーバーがキャッシュ済みの名前のみ）からUUIDを解決する */
    private static UUID resolveAuthor(String input) {
        try {
            return UUID.fromString(input);
        } catch (IllegalArgumentException ignored) {
            // UUIDでなければ名前として扱う
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(input);  // Mojang照会でブロックしない
        return cached == null ? null : cached.getUniqueId();
    }

    private static void search(CommandSender sender, String input) {
        UUID author = resolveAuthor(input);
        if (author == null) {
            sender.sendMessage("作者を特定できませんでした。UUIDで指定してください: " + input);
            return;
        }
        MySQLManager mysql = Man10Music.getInstance().getMySQLManager();
        MusicManager.searchByComposer(mysql, author, 100)
                .thenCombine(PublishedMusicManager.searchByComposer(mysql, author, 100), (musics, published) -> {
                    StringBuilder sb = new StringBuilder();
                    sb.append("作者 ").append(input).append(" (").append(author).append(")\n");
                    sb.append("[非公開] ").append(musics.size()).append("件\n");
                    for (var m : musics) {
                        sb.append("  曲ID=").append(m.id()).append(" タイトル=").append(m.title()).append("\n");
                    }
                    sb.append("[公開] ").append(published.size()).append("件\n");
                    for (var p : published) {
                        sb.append("  公開ID=").append(p.publicId()).append(" 曲ID=").append(p.musicId())
                                .append(" タイトル=").append(p.title()).append("\n");
                    }
                    return sb.toString();
                })
                .thenAccept(text -> Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> sender.sendMessage(text)));
    }

    /** 指定したものだけを削除する（music=元の曲と権限、published=その公開IDの1件。confirmなしは対象表示のみ） */
    private static void deleteSingle(CommandSender sender, String type, int id, boolean confirmed) {
        Man10Music plugin = Man10Music.getInstance();
        MySQLManager mysql = plugin.getMySQLManager();
        boolean isPublished = type.equals("published");
        MusicManager.findDeleteTarget(mysql, isPublished, id)
                .thenCompose(target -> {
                    // 曲ID指定で元の曲が無ければ対象なし扱い
                    if (target == null || (!isPublished && !target.hasMusic())) return CompletableFuture.completedFuture((MusicManager.DeleteTarget) null);
                    if (!confirmed) return CompletableFuture.completedFuture(target);
                    CompletableFuture<Boolean> deletion = isPublished
                            ? PublishedMusicManager.deletePublishedByPublicId(mysql, id)
                            : MusicManager.deleteMusicFromDb(mysql, target.musicId());
                    return deletion.thenApply(success -> {
                        if (!success) throw new CompletionException(new IllegalStateException("削除件数が0件でした"));
                        return target;
                    });
                })
                .whenComplete((target, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (error != null) {
                        sender.sendMessage("処理に失敗しました（詳細はコンソールを確認）");
                        plugin.getLogger().log(Level.SEVERE, "[削除:単体] 失敗 指定=" + type + ":" + id, error);
                        return;
                    }
                    if (target == null) {
                        sender.sendMessage("対象が見つかりませんでした: " + type + " ID=" + id);
                        return;
                    }
                    String name = Bukkit.getOfflinePlayer(target.composer()).getName();
                    String about = "曲ID=" + target.musicId() + " タイトル=" + target.title()
                            + " 作者=" + (name != null ? name : "不明") + "(" + target.composer() + ")";
                    String what;
                    String remains;
                    if (isPublished) {
                        List<Integer> others = new ArrayList<>(target.publicIds());
                        others.remove(Integer.valueOf(id));
                        what = "公開ID=" + id + " （" + about + "）";
                        remains = "元の曲=" + (target.hasMusic() ? "あり" : "なし") + " 他の公開ID=" + others;
                    } else {
                        what = "元の曲と権限 （" + about + "）";
                        remains = "公開ID=" + target.publicIds() + " （配布済みのカセットは引き続き再生できます）";
                    }
                    if (!confirmed) {
                        sender.sendMessage("[削除対象:単体] " + what);
                        sender.sendMessage("残るもの: " + remains);
                        sender.sendMessage("実行: /mmusic delete " + type + " " + id + " confirm");
                        return;
                    }
                    // 再生中なら止める（公開IDはその1件だけ、曲IDはDAWでの再生だけ）
                    if (isPublished) PlayMusicManager.markPublicDeleted(id);
                    else PlayMusicManager.stopUnpublished(target.musicId());
                    plugin.getLogger().info("[削除:単体] 実行者=" + sender.getName() + " 指定=" + type + ":" + id + " " + what + " 残るもの: " + remains);
                    // コンソールは上のログで分かるため、プレイヤー等にだけ返す
                    if (!(sender instanceof ConsoleCommandSender)) sender.sendMessage("削除しました: " + what);
                }));
    }

    /** 曲IDまたは公開IDから、リンクしている関連データごと削除する（confirmなしは対象表示のみ） */
    private static void deleteAll(CommandSender sender, String type, int id, boolean confirmed) {
        Man10Music plugin = Man10Music.getInstance();
        MySQLManager mysql = plugin.getMySQLManager();
        MusicManager.findDeleteTarget(mysql, type.equals("published"), id)
                .thenCompose(target -> {
                    if (target == null || !confirmed) return CompletableFuture.completedFuture(target);
                    return MusicManager.deleteAllByMusicId(mysql, target.musicId()).thenApply(v -> target);
                })
                .whenComplete((target, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (error != null) {
                        sender.sendMessage("処理に失敗しました（詳細はコンソールを確認）");
                        plugin.getLogger().log(Level.SEVERE, "[削除:一括] 失敗 指定=" + type + ":" + id, error);
                        return;
                    }
                    if (target == null) {
                        sender.sendMessage("対象が見つかりませんでした: " + type + " ID=" + id);
                        return;
                    }
                    String name = Bukkit.getOfflinePlayer(target.composer()).getName();
                    String info = "曲ID=" + target.musicId()
                            + " タイトル=" + target.title()
                            + " 作者=" + (name != null ? name : "不明") + "(" + target.composer() + ")"
                            + " 元の曲=" + (target.hasMusic() ? "あり" : "なし")
                            + " 公開ID=" + target.publicIds();
                    if (!confirmed) {
                        sender.sendMessage("[削除対象:一括] " + info);
                        sender.sendMessage("上記をすべて削除します。元に戻せません。実行: /mmusic deleteall "
                                + type + " " + id + " confirm");
                        return;
                    }
                    PlayMusicManager.markDeleted(target.musicId());  // 再生中なら止める
                    plugin.getLogger().info("[削除:一括] 実行者=" + sender.getName() + " 指定=" + type + ":" + id + " " + info);
                    // コンソールは上のログで分かるため、プレイヤー等にだけ返す
                    if (!(sender instanceof ConsoleCommandSender)) sender.sendMessage("削除しました: " + info);
                }));
    }
}
