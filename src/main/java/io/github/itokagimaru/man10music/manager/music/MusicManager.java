package io.github.itokagimaru.man10music.manager.music;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.data.ItemData;
import io.github.itokagimaru.man10music.db.MySQLManager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;


public class MusicManager {

    public static void saveMusicForPdc(ItemStack pdcHolder, int[] music){
        if (music.length != Man10Music.MUSIC_LENGTH) music = Arrays.copyOf(music, Man10Music.MUSIC_LENGTH);
        if (pdcHolder == null)return;
        ItemData.MUSIC_SAVED_RED.set(pdcHolder, music);
    }

    public static int[] loadMusicForPdc(ItemStack pdcHolder){//後々複数セーブするのでクッションとして作っておきます
        if (pdcHolder == null)return null;
        int[] music = ItemData.MUSIC_SAVED_RED.get(pdcHolder);
        if (music.length != Man10Music.MUSIC_LENGTH) music = Arrays.copyOf(music, Man10Music.MUSIC_LENGTH);
        return music;
    }

    public static CompletableFuture<Music> loadMusicFromDb(MySQLManager mysql, int musicId) {
        return CompletableFuture.supplyAsync(() -> {
            String sql =
                    "SELECT id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm FROM music_table WHERE id = ?";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, musicId);
                ResultSet rs = ps.executeQuery();

                if (!rs.next()) return null;

                int[] musicRed = MusicDataCodec.toIntArray(rs.getBytes("music_red"));
                int[] musicAqua = MusicDataCodec.toIntArray(rs.getBytes("music_aqua"));
                int[] musicGreen = MusicDataCodec.toIntArray(rs.getBytes("music_green"));
                int[] musicYellow = MusicDataCodec.toIntArray(rs.getBytes("music_yellow"));
                List<UUID> relates = MusicDataCodec.fromYamlRelates(rs.getString("relates"));

                return Music.fromDb(
                        rs.getInt("id"),
                        rs.getString("composer"),
                        relates,
                        rs.getString("name"),
                        musicRed,
                        musicAqua,
                        musicGreen,
                        musicYellow,
                        rs.getInt("bpm")
                );

            } catch (SQLException e) {
                e.printStackTrace();
                return null;
            }
        });
    }

    /** 共同編集者リスト(relates)だけを更新する（打ち込みの保存で上書きされないよう専用にする） */
    public static CompletableFuture<Boolean> updateRelates(MySQLManager mysql, int musicId, List<UUID> relates) {
        if (mysql == null || musicId <= 0) return CompletableFuture.completedFuture(false);
        String relatesYaml = MusicDataCodec.toYamlRelates(relates);
        return CompletableFuture.supplyAsync(() -> {
            String sql = "UPDATE music_table SET relates = ? WHERE id = ?";
            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, relatesYaml);
                ps.setInt(2, musicId);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                e.printStackTrace();
                return false;
            }
        });
    }

    public static CompletableFuture<Integer> saveMusicToDb(MySQLManager mysql, Music music) {
        return CompletableFuture.supplyAsync(() -> {
            if (mysql == null || music == null) {
                // 失敗理由をログに残す
                Man10Music.getInstance().getLogger().warning("saveMusicToDb失敗: mysql/musicがnullです");
                return -1;
            }

            int[] musicRed = normalizeMusicArray(music.getMusic(Track.RED));
            int[] musicAqua = normalizeMusicArray(music.getMusic(Track.AQUA));
            int[] musicGreen = normalizeMusicArray(music.getMusic(Track.GREEN));
            int[] musicYellow = normalizeMusicArray(music.getMusic(Track.YELLOW));

            byte[] musicRedBytes = MusicDataCodec.toByteArray(musicRed);
            byte[] musicAquaBytes = MusicDataCodec.toByteArray(musicAqua);
            byte[] musicGreenBytes = MusicDataCodec.toByteArray(musicGreen);
            byte[] musicYellowBytes = MusicDataCodec.toByteArray(musicYellow);
            String relatesYaml = MusicDataCodec.toYamlRelates(music.getRelates());

            try (Connection con = mysql.getConn()) {
                if (music.getId() > 0) {
                    String updateSql =
                            // relates は updateRelates 専用（打ち込みの保存で共同編集者リストを上書きしない）
                            "UPDATE music_table SET composer = ?, music_red = ?, music_aqua = ?, music_green = ?, music_yellow = ?, name = ?, bpm = ? WHERE id = ?";

                    try (PreparedStatement ps = con.prepareStatement(updateSql)) {
                        ps.setString(1, music.getComposerUUID().toString());
                        ps.setBytes(2, musicRedBytes);
                        ps.setBytes(3, musicAquaBytes);
                        ps.setBytes(4, musicGreenBytes);
                        ps.setBytes(5, musicYellowBytes);
                        ps.setString(6, music.getTitle());
                        ps.setInt(7, music.getBpm());
                        ps.setInt(8, music.getId());

                        int updated = ps.executeUpdate();
                        if (updated <= 0) {
                            // 対象の曲が見つからない（編集中に削除された等）
                            Man10Music.getInstance().getLogger().warning("saveMusicToDb失敗: 曲ID=" + music.getId() + " が見つかりません");
                            return -1;
                        }
                        return music.getId();
                    }
                }

                String insertSql =
                        "INSERT INTO music_table (composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

                try (PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, music.getComposerUUID().toString());
                    ps.setString(2, relatesYaml);
                    ps.setBytes(3, musicRedBytes);
                    ps.setBytes(4, musicAquaBytes);
                    ps.setBytes(5, musicGreenBytes);
                    ps.setBytes(6, musicYellowBytes);
                    ps.setString(7, music.getTitle());
                    ps.setInt(8, music.getBpm());

                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) return keys.getInt(1);
                    }
                    // 失敗理由をログに残す
                    Man10Music.getInstance().getLogger().warning("saveMusicToDb失敗: INSERTの自動採番IDが取得できませんでした");
                    return -1;
                }

            } catch (SQLException e) {
                // 失敗理由をログに残す
                Man10Music.getInstance().getLogger().warning("saveMusicToDb失敗: SQL例外が発生しました: " + e.getMessage());
                e.printStackTrace();
                return -1;
            }
        });
    }

    public static CompletableFuture<Music> createMusicForPlayer(MySQLManager mysql, Player player) {
        if (mysql == null || player == null) return CompletableFuture.completedFuture(null);

        List<UUID> relates = new ArrayList<>();
        String title = "未設定";
        int bpm = 60;
        Music newMusic = Music.create(player.getUniqueId(), relates, title, bpm, Man10Music.MUSIC_LENGTH);

        AuthorityTableManager authorityManager = new AuthorityTableManager(mysql);
        // saveMusicToDbで新規作成し、ID確定後に権限テーブルへ登録する
        return saveMusicToDb(mysql, newMusic).thenCompose(generatedId -> {
            if (generatedId == null || generatedId <= 0) {
                return CompletableFuture.completedFuture(null);
            }

            return authorityManager.grant(player, generatedId).thenApply(granted -> {
                if (!granted) return null;
                return Music.fromDb(
                        generatedId,
                        player.getUniqueId().toString(),
                        relates,
                        title,
                        newMusic.getMusic(Track.RED),
                        newMusic.getMusic(Track.AQUA),
                        newMusic.getMusic(Track.GREEN),
                        newMusic.getMusic(Track.YELLOW),
                        bpm
                );
            });
        });
    }

    public static CompletableFuture<Boolean> deleteMusicFromDb(MySQLManager mysql, int musicId) {
        if (mysql == null || musicId <= 0) return CompletableFuture.completedFuture(false);
        // 曲と権限を1つのトランザクションで消す（片方だけ消えて、誰の一覧にも出ない曲が残るのを防ぐ）
        return CompletableFuture.supplyAsync(() -> {
            try (Connection con = mysql.getConn()) {
                con.setAutoCommit(false);
                try (PreparedStatement deleteMusic = con.prepareStatement("DELETE FROM music_table WHERE id = ?");
                     PreparedStatement deleteAuthority = con.prepareStatement("DELETE FROM authority_table WHERE music_id = ?")) {
                    deleteMusic.setInt(1, musicId);
                    int deleted = deleteMusic.executeUpdate();
                    deleteAuthority.setInt(1, musicId);
                    deleteAuthority.executeUpdate();
                    con.commit();
                    return deleted > 0;  // 曲が無かった（すでに消えていた）場合は失敗扱い
                } catch (SQLException e) {
                    con.rollback();
                    throw e;
                }
            } catch (SQLException e) {
                e.printStackTrace();
                return false;
            }
        });
    }

    /** タイトル完全一致で非公開曲(music_table)を検索する */
    public static CompletableFuture<List<Music>> loadMusicByTitleExact(MySQLManager mysql, String title, int limit) {
        if (mysql == null || title == null || title.isBlank()) return CompletableFuture.completedFuture(List.of());
        int resolvedLimit = Math.max(1, Math.min(limit, 100));
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm " +
                    "FROM music_table WHERE name = ? ORDER BY id ASC LIMIT ?";
            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, title);
                ps.setInt(2, resolvedLimit);
                ResultSet rs = ps.executeQuery();
                List<Music> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(Music.fromDb(
                            rs.getInt("id"),
                            rs.getString("composer"),
                            MusicDataCodec.fromYamlRelates(rs.getString("relates")),
                            rs.getString("name"),
                            MusicDataCodec.toIntArray(rs.getBytes("music_red")),
                            MusicDataCodec.toIntArray(rs.getBytes("music_aqua")),
                            MusicDataCodec.toIntArray(rs.getBytes("music_green")),
                            MusicDataCodec.toIntArray(rs.getBytes("music_yellow")),
                            rs.getInt("bpm")));
                }
                return result;
            } catch (SQLException e) {
                e.printStackTrace();
                return List.of();
            }
        });
    }

    /** 検索結果表示用の軽量データ（音符データは読まない） */
    public record MusicSummary(int id, String title, int bpm) {}

    /** 作者UUIDで非公開曲(music_table)を検索する */
    public static CompletableFuture<List<MusicSummary>> searchByComposer(MySQLManager mysql, UUID composer, int limit) {
        if (mysql == null || composer == null) return CompletableFuture.completedFuture(List.of());
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT id, name, bpm FROM music_table WHERE composer = ? ORDER BY id ASC LIMIT ?";
            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, composer.toString());
                ps.setInt(2, Math.max(1, Math.min(limit, 200)));
                ResultSet rs = ps.executeQuery();
                List<MusicSummary> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(new MusicSummary(rs.getInt("id"), rs.getString("name"), rs.getInt("bpm")));
                }
                return result;
            } catch (SQLException e) {
                e.printStackTrace();
                return List.of();
            }
        });
    }

    /** 削除対象の情報 */
    public record DeleteTarget(int musicId, String title, UUID composer, boolean hasMusic, List<Integer> publicIds) {}

    /** 削除対象を調べる。見つからなければnull、DBエラーは例外として返す */
    public static CompletableFuture<DeleteTarget> findDeleteTarget(MySQLManager mysql, boolean isPublicId, int id) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection con = mysql.getConn()) {
                int musicId = id;
                String title = null;
                String composer = null;
                if (isPublicId) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT music_id, name, composer FROM published_music WHERE public_id = ?")) {
                        ps.setInt(1, id);
                        ResultSet rs = ps.executeQuery();
                        if (!rs.next()) return null;
                        musicId = rs.getInt("music_id");
                        title = rs.getString("name");
                        composer = rs.getString("composer");
                    }
                }
                boolean hasMusic = false;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT name, composer FROM music_table WHERE id = ?")) {
                    ps.setInt(1, musicId);
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) {
                        hasMusic = true;
                        title = rs.getString("name");
                        composer = rs.getString("composer");
                    }
                }
                // 元の曲がなくても公開曲だけ残っている場合がある
                List<Integer> publicIds = new ArrayList<>();
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT public_id, name, composer FROM published_music WHERE music_id = ? ORDER BY public_id")) {
                    ps.setInt(1, musicId);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        publicIds.add(rs.getInt("public_id"));
                        if (title == null) title = rs.getString("name");
                        if (composer == null) composer = rs.getString("composer");
                    }
                }
                if (!hasMusic && publicIds.isEmpty()) return null;
                return new DeleteTarget(musicId, title, UUID.fromString(composer), hasMusic, publicIds);
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        });
    }

    /** 公開曲・権限・元の曲をまとめて削除する。途中で失敗したら全て取り消す */
    public static CompletableFuture<Void> deleteAllByMusicId(MySQLManager mysql, int musicId) {
        return CompletableFuture.runAsync(() -> {
            String[] sqls = {
                    "DELETE FROM published_music WHERE music_id = ?",
                    "DELETE FROM authority_table WHERE music_id = ?",
                    "DELETE FROM music_table WHERE id = ?"
            };
            try (Connection con = mysql.getConn()) {
                con.setAutoCommit(false);
                try {
                    for (String sql : sqls) {
                        try (PreparedStatement ps = con.prepareStatement(sql)) {
                            ps.setInt(1, musicId);
                            ps.executeUpdate();
                        }
                    }
                    con.commit();
                } catch (SQLException e) {
                    con.rollback();
                    throw e;
                }
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        });
    }

    private static int[] normalizeMusicArray(int[] music) {
        if (music == null) return new int[Man10Music.MUSIC_LENGTH];
        if (music.length != Man10Music.MUSIC_LENGTH) return Arrays.copyOf(music, Man10Music.MUSIC_LENGTH);
        return music;
    }
    
    
}
