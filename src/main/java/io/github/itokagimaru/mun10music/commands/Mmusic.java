package io.github.itokagimaru.mun10music.commands;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.db.MySQLManager;
import io.github.itokagimaru.mun10music.manager.MusicYamlManager;
import io.github.itokagimaru.mun10music.manager.music.AuthorityTableManager;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.Track;
import io.github.itokagimaru.mun10music.manager.music.MusicManager;
import io.github.itokagimaru.mun10music.manager.music.PublishedMusic;
import io.github.itokagimaru.mun10music.manager.music.PublishedMusicManager;
import io.github.itokagimaru.mun10music.util.GetPresetItemStack;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.StringUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NullMarked;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

@NullMarked
public class Mmusic implements CommandExecutor, TabCompleter {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // コンソールは常に許可、プレイヤーは権限が必要
        if (sender instanceof Player p && !p.hasPermission("man10music.admin")) return true;
        if (args.length == 0) return false;

        // search / delete はコンソールからも実行可能
        if (args[0].equalsIgnoreCase("search") || args[0].equalsIgnoreCase("delete") || args[0].equalsIgnoreCase("deleteall")) {
            return MusicAdminCommand.handle(sender, args);
        }

        // 以降は従来どおりプレイヤー専用
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can execute this command");
            return false;
        }

        switch (args[0]){
            case "get" -> {
                if (args.length < 2) return false;  // アイテム名が無ければ使い方を表示
                switch (args[1]){
                    case "daw" -> player.give(GetPresetItemStack.daw());
                    case "playItem" -> player.give(GetPresetItemStack.walkMan());
                    case "cassette" -> {
                        if (args.length == 2) player.give(GetPresetItemStack.cassette());
                        else {
                            int publicId;
                            try {
                                publicId = Integer.parseInt(args[2]);
                            } catch (NumberFormatException e) {
                                player.sendMessage("公開IDは数字で指定してください");
                                return true;
                            }
                            ItemStack item = GetPresetItemStack.cassette();
                            ItemData.PUBLISHED_MUSIC_IDS.set(item, new int[] {publicId});
                            ItemData.ITEM_ID.set(item, "recordCassette");
                            player.give(item);
                        }
                    }
                }
            }
            case "help" -> {
                player.sendMessage(Component.text("/mmusic help -> このヘルプを表示").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic get [daw|playItem|cassette] -> アイテムの入手").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic get cassette [公開ID] -> 公開曲を記録したカセットの入手").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic yml [公開ID] -> 公開曲をYAMLに書き出し").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic yml load [ID] -> exports/music_[ID].yml を新しい曲として読み込み").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic listup [published|music] title [タイトル] -> タイトルが完全一致する曲を検索").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic listup published id [曲ID] -> 曲IDから公開データを検索").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic listup published publicid [公開ID] -> 公開IDから曲を検索").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic search [作者名|UUID] -> 作者の曲を検索").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic delete [music|published] [ID] confirm -> 指定したものだけ削除（music=元の曲と権限、published=その公開IDのみ）").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                player.sendMessage(Component.text("/mmusic deleteall [music|published] [ID] confirm -> 曲に関するものをすべて削除（元の曲・権限・全公開データ）").color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
            }
            case "yml" -> {
                if (args.length < 2) return false;                if ("load".equalsIgnoreCase(args[1])) {
                    if (args.length < 3) return false;
                    String rawId = args[2];
                    int id;
                    try {
                        id = Integer.parseInt(rawId);
                    } catch (NumberFormatException e) {
                        player.sendMessage("IDは数字でなければなりません");
                        return false;
                    }

                    Path baseDir = Man10Music.getInstance().getDataFolder().toPath().resolve("exports");
                    Path inFile = baseDir.resolve("music_" + id + ".yml");
                    try {
                        String yamlText = Files.readString(inFile, StandardCharsets.UTF_8);
                        Music loaded = MusicYamlManager.fromYaml(yamlText, player.getUniqueId());
                        if (loaded == null) {
                            player.sendMessage("YAMLの読み込みに失敗しました");
                            return false;
                        }
                        // YAMLの曲IDは使わず、新しい曲として登録する（IDはDBの自動採番に合わせる）
                        Music music = Music.fromDb(-1, loaded.getComposerUUID().toString(), loaded.getRelates(), loaded.getTitle(),
                                loaded.getMusic(Track.RED), loaded.getMusic(Track.AQUA), loaded.getMusic(Track.GREEN), loaded.getMusic(Track.YELLOW),
                                loaded.getBpm());
                        MySQLManager mysql = Man10Music.getInstance().getMySQLManager();
                        AuthorityTableManager authorityManager = new AuthorityTableManager(mysql);

                        MusicManager.saveMusicToDb(mysql, music)
                                .thenCompose(newId -> {
                                    if (newId == null || newId <= 0) return CompletableFuture.completedFuture(-1);
                                    // 作曲者と共同編集者に権限を付与する（無いと誰の一覧にも出ない）
                                    List<CompletableFuture<Boolean>> grants = new ArrayList<>();
                                    grants.add(authorityManager.grant(music.getComposerUUID(), newId));
                                    for (UUID uuid : music.getRelates()) {
                                        if (!uuid.equals(music.getComposerUUID())) grants.add(authorityManager.grant(uuid, newId));
                                    }
                                    return CompletableFuture.allOf(grants.toArray(new CompletableFuture[0])).thenApply(v -> newId);
                                })
                                .exceptionally(e -> -1)
                                .thenAccept(newId -> Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                                    if (newId == null || newId <= 0) {
                                        Man10Music.getInstance().getLogger().warning("[YAML読込] 失敗 実行者=" + player.getName() + " ファイル=" + inFile.getFileName());
                                        player.sendMessage("YAMLの保存に失敗しました");
                                        return;
                                    }
                                    Man10Music.getInstance().getLogger().info("[YAML読込] 実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                                            + " ファイル=" + inFile.getFileName() + " 新しい曲ID=" + newId + " 元の曲ID=" + loaded.getId()
                                            + " タイトル=" + music.getTitle());
                                    player.sendMessage(Component.text("YAMLを新しい曲として読み込みました: 曲ID=" + newId)
                                            .color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                                }));
                    } catch (IOException e) {
                        player.sendMessage("YAMLファイルが見つかりません: " + inFile);
                        return false;
                    }
                    return true;
                }

                String rawID = args[1];
                int id;
                try {
                    id = Integer.parseInt(rawID);
                } catch (NumberFormatException e) {
                    player.sendMessage("IDは数字でなければなりません");
                    return false;
                }
                PublishedMusicManager.loadPublishedByPublicId(Man10Music.getInstance().getMySQLManager(), id).thenAccept(music -> {
                    if (music == null) {
                        player.sendMessage("IDに対応する曲が見つかりませんでした");
                        return;
                    }

                    String yaml = MusicYamlManager.toYaml(music);
                    Path baseDir = Man10Music.getInstance().getDataFolder().toPath().resolve("exports");
                    Path outFile = baseDir.resolve("music_" + id + ".yml");
                    try {
                        Files.createDirectories(baseDir);
                        Files.writeString(outFile, yaml, StandardCharsets.UTF_8,
                                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                            player.sendMessage(Component.text("YAMLを保存しました: " + outFile).color(net.kyori.adventure.text.format.NamedTextColor.GREEN));
                        });
                    } catch (IOException e) {
                        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                            player.sendMessage(Component.text("YAML保存に失敗しました: " + e.getMessage()).color(net.kyori.adventure.text.format.NamedTextColor.RED));
                        });
                    }
                });
            }
            case "listup" -> {
                if (args.length < 4) return false;
                // 4番目以降の引数を空白でつなげて1つの値として扱う（空白を含むタイトルも検索できるように）
                String value = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                listupPublishedMusicCommand(player, args[1], args[2], value);
            }
        }

        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        // 権限が無いプレイヤーには何も出さない（null だとプレイヤー名が出てしまう）
        if (sender instanceof Player player && !player.hasPermission("man10music.admin")) return List.of();

        List<String> candidates = switch (args.length) {
            case 1 -> List.of("help", "get", "yml", "listup", "search", "delete", "deleteall");
            case 2 -> switch (args[0].toLowerCase()) {
                case "get" -> List.of("daw", "playItem", "cassette");
                case "yml" -> List.of("load");  // それ以外は公開IDを入力
                case "listup" -> List.of("published", "music");
                case "search" -> onlinePlayerNames();
                case "delete", "deleteall" -> List.of("music", "published");
                default -> List.of();
            };
            case 3 -> {
                if (args[0].equalsIgnoreCase("yml") && args[1].equalsIgnoreCase("load")) yield exportedYamlIds();
                // 曲IDでの検索は published のみ
                if (args[0].equalsIgnoreCase("listup")) yield args[1].equals("published") ? List.of("title", "id", "publicid") : List.of("title");
                yield List.of();
            }
            case 4 -> (args[0].equalsIgnoreCase("delete") || args[0].equalsIgnoreCase("deleteall")) ? List.of("confirm") : List.of();
            default -> List.of();
        };
        // 入力途中の文字で絞り込む（大文字小文字は区別しない）
        return StringUtil.copyPartialMatches(args[args.length - 1], candidates, new ArrayList<>());
    }

    /** オンラインのプレイヤー名（search の候補） */
    private List<String> onlinePlayerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    /** exports フォルダにある music_<ID>.yml の ID を候補にする（yml load 用） */
    private List<String> exportedYamlIds() {
        Path dir = Man10Music.getInstance().getDataFolder().toPath().resolve("exports");
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("music_\\d+\\.yml"))
                    .map(name -> name.substring("music_".length(), name.length() - ".yml".length()))
                    .sorted(Comparator.comparingInt(Integer::parseInt))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private boolean listupPublishedMusicCommand(Player player,String args , String args2, String args3) {
        switch (args2) {
            case "title" -> {
                if (args.equals("published")) {
                    PublishedMusicManager.loadPublishedByTitleExact(Man10Music.getInstance().getMySQLManager(), args3, 50).thenAccept(publishedMusics -> {
                        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                            if (publishedMusics == null || publishedMusics.isEmpty()) {
                                player.sendMessage("タイトルに完全一致する曲が見つかりませんでした");
                                return;
                            }
                            StringBuilder sb = new StringBuilder();
                            sb.append("タイトルに完全一致する曲:\n");
                            for (PublishedMusic publishedMusic : publishedMusics) {
                                Music music = publishedMusic.getMusic();
                                sb.append("ID: ").append(music.getId()).append(", 公開ID: ").append(publishedMusic.getPublishedMusicID()).append(", タイトル: ").append(music.getTitle()).append("\n");
                            }
                            player.sendMessage(sb.toString());
                        });
                    });
                    return true;
                } else if (args.equals("music")) {
                    MusicManager.loadMusicByTitleExact(Man10Music.getInstance().getMySQLManager(), args3, 50).thenAccept(musics -> {
                        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                            if (musics == null || musics.isEmpty()) {
                                player.sendMessage("タイトルに完全一致する曲が見つかりませんでした");
                                return;
                            }
                            StringBuilder sb = new StringBuilder();
                            sb.append("タイトルに完全一致する曲:\n");
                            for (Music music : musics) {
                                sb.append("ID: ").append(music.getId()).append(", タイトル: ").append(music.getTitle()).append("\n");
                            }player.sendMessage(sb.toString());
                        });
                    });
                    return true;
                }
            }
            case "id" -> {
                if (!args.equals("published")) {
                    // 曲IDでの検索は公開データのみ対応（listup music id は廃止）
                    player.sendMessage("曲IDでの検索は /mmusic listup published id [曲ID] のみ対応しています");
                    return true;
                }
                int id;
                try {
                    id = Integer.parseInt(args3);
                } catch (NumberFormatException e) {
                    player.sendMessage("曲IDは数字で指定してください");
                    return true;
                }
                PublishedMusicManager.loadPublishedByMusicId(Man10Music.getInstance().getMySQLManager(), id).thenAccept(publishedMusics -> {
                    Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                        if (publishedMusics == null || publishedMusics.isEmpty()) {
                            player.sendMessage("IDに対応する曲が見つかりませんでした");
                            return;
                        }
                        StringBuilder sb = new StringBuilder();
                        sb.append("IDに対応する曲:\n");  // 見出しは1回だけ
                        for (PublishedMusic publishedMusic : publishedMusics) {
                            Music music = publishedMusic.getMusic();
                            sb.append("ID: ").append(music.getId()).append(", 公開ID: ").append(publishedMusic.getPublishedMusicID()).append(", タイトル: ").append(music.getTitle()).append("\n");
                        }
                        player.sendMessage(sb.toString());
                    });
                });
                return true;
            }
            case "publicid" -> {
                if (!args.equals("published")) {
                    player.sendMessage("公開IDでの検索は /mmusic listup published publicid [公開ID] のみ対応しています");
                    return true;
                }
                int publicId;
                try {
                    publicId = Integer.parseInt(args3);
                } catch (NumberFormatException e) {
                    player.sendMessage("公開IDは数字で指定してください");
                    return true;
                }
                PublishedMusicManager.loadPublishedByPublicId(Man10Music.getInstance().getMySQLManager(), publicId).thenAccept(music -> {
                    Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                        if (music == null) {
                            player.sendMessage("公開IDに対応する曲が見つかりませんでした");
                            return;
                        }
                        String composerName = Bukkit.getOfflinePlayer(music.getComposerUUID()).getName();
                        player.sendMessage("公開IDに対応する曲:\n"
                                + "公開ID: " + publicId + ", 曲ID: " + music.getId() + ", タイトル: " + music.getTitle()
                                + ", 作者: " + (composerName != null ? composerName : "不明"));
                    });
                });
                return true;
            }
        }
        return false;
    }
}
