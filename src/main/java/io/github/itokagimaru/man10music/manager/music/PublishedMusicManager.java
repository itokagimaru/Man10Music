package io.github.itokagimaru.man10music.manager.music;

import io.github.itokagimaru.man10music.db.MySQLManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class PublishedMusicManager {

    public static CompletableFuture<Integer> savePublishedMusic(MySQLManager mysql, Music music) {
        if (mysql == null || music == null) {
            return CompletableFuture.completedFuture(-1);
        }

        return CompletableFuture.supplyAsync(() -> {
            byte[] musicRedBytes = MusicDataCodec.toByteArray(music.getMusic(Track.RED));
            byte[] musicAquaBytes = MusicDataCodec.toByteArray(music.getMusic(Track.AQUA));
            byte[] musicGreenBytes = MusicDataCodec.toByteArray(music.getMusic(Track.GREEN));
            byte[] musicYellowBytes = MusicDataCodec.toByteArray(music.getMusic(Track.YELLOW));
            String relatesYaml = MusicDataCodec.toYamlRelates(music.getRelates());

            String insertSql =
                    "INSERT INTO published_music (music_id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {

                ps.setInt(1, music.getId());
                ps.setString(2, music.getComposerUUID().toString());
                ps.setString(3, relatesYaml);
                ps.setBytes(4, musicRedBytes);
                ps.setBytes(5, musicAquaBytes);
                ps.setBytes(6, musicGreenBytes);
                ps.setBytes(7, musicYellowBytes);
                ps.setString(8, music.getTitle());
                ps.setInt(9, music.getBpm());

                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) return keys.getInt(1);
                }
                return -1;

            } catch (SQLException e) {
                e.printStackTrace();
                return -1;
            }
        });
    }

    public static CompletableFuture<Integer> savePublishedMusicWithPublicId(MySQLManager mysql, Music music, int publicId) {
        if (mysql == null || music == null || publicId <= 0) {
            return CompletableFuture.completedFuture(-1);
        }

        return CompletableFuture.supplyAsync(() -> {
            byte[] musicRedBytes = MusicDataCodec.toByteArray(music.getMusic(Track.RED));
            byte[] musicAquaBytes = MusicDataCodec.toByteArray(music.getMusic(Track.AQUA));
            byte[] musicGreenBytes = MusicDataCodec.toByteArray(music.getMusic(Track.GREEN));
            byte[] musicYellowBytes = MusicDataCodec.toByteArray(music.getMusic(Track.YELLOW));
            String relatesYaml = MusicDataCodec.toYamlRelates(music.getRelates());

            String insertSql =
                    "INSERT INTO published_music (public_id, music_id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(insertSql)) {

                ps.setInt(1, publicId);
                ps.setInt(2, music.getId());
                ps.setString(3, music.getComposerUUID().toString());
                ps.setString(4, relatesYaml);
                ps.setBytes(5, musicRedBytes);
                ps.setBytes(6, musicAquaBytes);
                ps.setBytes(7, musicGreenBytes);
                ps.setBytes(8, musicYellowBytes);
                ps.setString(9, music.getTitle());
                ps.setInt(10, music.getBpm());

                int updated = ps.executeUpdate();
                return updated > 0 ? publicId : -1;

            } catch (SQLException e) {
                e.printStackTrace();
                return -1;
            }
        });
    }

    /** 公開IDを指定して公開データを1件だけ削除する */
    public static CompletableFuture<Boolean> deletePublishedByPublicId(MySQLManager mysql, int publicId) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement("DELETE FROM published_music WHERE public_id = ?")) {
                ps.setInt(1, publicId);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        });
    }

    public static CompletableFuture<Integer> isNewPublishedMusic(MySQLManager mysql, Music music) {
        if (mysql == null || music == null) {
            return CompletableFuture.completedFuture(-1);
        }

        return loadPublishedByMusicId(mysql, music.getId()).thenApply(publishedList -> {
            for (PublishedMusic published : publishedList) {
                if (isSameMusic(published.getMusic(), music)) return published.getPublishedMusicID();
            }
            return -1;
        });
    }

    public static CompletableFuture<Music> loadPublishedByPublicId(MySQLManager mysql, int publicId) {
        if (mysql == null || publicId <= 0) return CompletableFuture.completedFuture(null);

        return CompletableFuture.supplyAsync(() -> {
            String sql =
                    "SELECT music_id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm FROM published_music WHERE public_id = ?";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, publicId);
                ResultSet rs = ps.executeQuery();

                if (!rs.next()) return null;

                int[] musicRed = MusicDataCodec.toIntArray(rs.getBytes("music_red"));
                int[] musicAqua = MusicDataCodec.toIntArray(rs.getBytes("music_aqua"));
                int[] musicGreen = MusicDataCodec.toIntArray(rs.getBytes("music_green"));
                int[] musicYellow = MusicDataCodec.toIntArray(rs.getBytes("music_yellow"));
                List<UUID> relates = MusicDataCodec.fromYamlRelates(rs.getString("relates"));

                Music music = Music.fromDb(
                        rs.getInt("music_id"),
                        rs.getString("composer"),
                        relates,
                        rs.getString("name"),
                        musicRed,
                        musicAqua,
                        musicGreen,
                        musicYellow,
                        rs.getInt("bpm")
                );
                music.setPublicId(publicId);  // 再生ログ用に公開IDを保持する
                return music;

            } catch (SQLException e) {
                e.printStackTrace();
                return null;
            }
        });
    }

    public static CompletableFuture<List<PublishedMusic>> loadPublishedByMusicId(MySQLManager mysql, int musicId) {
        if (mysql == null || musicId <= 0) return CompletableFuture.completedFuture(Collections.emptyList());

        return CompletableFuture.supplyAsync(() -> {
            String sql =
                    "SELECT public_id, music_id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm FROM published_music WHERE music_id = ? ORDER BY public_id ASC";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, musicId);
                ResultSet rs = ps.executeQuery();

                List<PublishedMusic> result = new ArrayList<>();
                while (rs.next()) {
                    int[] musicRed = MusicDataCodec.toIntArray(rs.getBytes("music_red"));
                    int[] musicAqua = MusicDataCodec.toIntArray(rs.getBytes("music_aqua"));
                    int[] musicGreen = MusicDataCodec.toIntArray(rs.getBytes("music_green"));
                    int[] musicYellow = MusicDataCodec.toIntArray(rs.getBytes("music_yellow"));
                    List<UUID> relates = MusicDataCodec.fromYamlRelates(rs.getString("relates"));

                    Music musicData = Music.fromDb(
                            rs.getInt("music_id"),
                            rs.getString("composer"),
                            relates,
                            rs.getString("name"),
                            musicRed,
                            musicAqua,
                            musicGreen,
                            musicYellow,
                            rs.getInt("bpm")
                    );

                    result.add(new PublishedMusic(rs.getInt("public_id"), musicData));
                }
                return result;
            } catch (SQLException e) {
                e.printStackTrace();
                return Collections.emptyList();
            }
        });
    }

    public static CompletableFuture<Boolean> hasSamePublishedMusicByContent(MySQLManager mysql, Music music) {
        if (mysql == null || music == null) return CompletableFuture.completedFuture(false);

        return CompletableFuture.supplyAsync(() -> {
            String sql =
                    "SELECT music_red, music_aqua, music_green, music_yellow, name, bpm " +
                    "FROM published_music WHERE name = ? AND bpm = ?";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setString(1, music.getTitle());
                ps.setInt(2, music.getBpm());
                ResultSet rs = ps.executeQuery();

                while (rs.next()) {
                    int[] red = MusicDataCodec.toIntArray(rs.getBytes("music_red"));
                    int[] aqua = MusicDataCodec.toIntArray(rs.getBytes("music_aqua"));
                    int[] green = MusicDataCodec.toIntArray(rs.getBytes("music_green"));
                    int[] yellow = MusicDataCodec.toIntArray(rs.getBytes("music_yellow"));

                    if (Arrays.equals(red, music.getMusic(Track.RED))
                            && Arrays.equals(aqua, music.getMusic(Track.AQUA))
                            && Arrays.equals(green, music.getMusic(Track.GREEN))
                            && Arrays.equals(yellow, music.getMusic(Track.YELLOW))) {
                        return true;
                    }
                }
                return false;

            } catch (SQLException e) {
                e.printStackTrace();
                return false;
            }
        });
    }

    /** 検索結果表示用の軽量データ */
    public record PublishedSummary(int publicId, int musicId, String title) {}

    /** 作者UUIDで公開曲(published_music)を検索する */
    public static CompletableFuture<List<PublishedSummary>> searchByComposer(MySQLManager mysql, UUID composer, int limit) {
        if (mysql == null || composer == null) return CompletableFuture.completedFuture(Collections.emptyList());
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT public_id, music_id, name FROM published_music WHERE composer = ? ORDER BY public_id ASC LIMIT ?";
            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, composer.toString());
                ps.setInt(2, Math.max(1, Math.min(limit, 200)));
                ResultSet rs = ps.executeQuery();
                List<PublishedSummary> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(new PublishedSummary(rs.getInt("public_id"), rs.getInt("music_id"), rs.getString("name")));
                }
                return result;
            } catch (SQLException e) {
                e.printStackTrace();
                return Collections.emptyList();
            }
        });
    }

    private static boolean isSameMusic(Music left, Music right) {
        if (left == null || right == null) return false;
        if (left.getId() != right.getId()) return false;
        if (!left.getTitle().equals(right.getTitle())) return false;
        if (left.getBpm() != right.getBpm()) return false;
        // 共同編集者が変わったら別の公開データとして扱う（順番は問わない）
        Set<UUID> leftRelates = new HashSet<>(left.getRelates() == null ? List.of() : left.getRelates());
        Set<UUID> rightRelates = new HashSet<>(right.getRelates() == null ? List.of() : right.getRelates());
        if (!leftRelates.equals(rightRelates)) return false;
        if (!Arrays.equals(left.getMusic(Track.RED), right.getMusic(Track.RED))) return false;
        if (!Arrays.equals(left.getMusic(Track.AQUA), right.getMusic(Track.AQUA))) return false;
        if (!Arrays.equals(left.getMusic(Track.GREEN), right.getMusic(Track.GREEN))) return false;
        return Arrays.equals(left.getMusic(Track.YELLOW), right.getMusic(Track.YELLOW));
    }

    public static CompletableFuture<List<PublishedMusic>> loadPublishedByTitleExact(MySQLManager mysql, String title, int limit) {
        if (mysql == null) return CompletableFuture.completedFuture(Collections.emptyList());
        if (title == null || title.isBlank()) return CompletableFuture.completedFuture(Collections.emptyList());

        int resolvedLimit = Math.max(1, Math.min(limit, 100));

        return CompletableFuture.supplyAsync(() -> {
            String sql =
                    "SELECT public_id, music_id, composer, relates, music_red, music_aqua, music_green, music_yellow, name, bpm " +
                    "FROM published_music WHERE name = ? ORDER BY public_id ASC LIMIT ?";

            try (Connection con = mysql.getConn();
                 PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setString(1, title);
                ps.setInt(2, resolvedLimit);
                ResultSet rs = ps.executeQuery();

                List<PublishedMusic> result = new ArrayList<>();
                while (rs.next()) {
                    int[] musicRed = MusicDataCodec.toIntArray(rs.getBytes("music_red"));
                    int[] musicAqua = MusicDataCodec.toIntArray(rs.getBytes("music_aqua"));
                    int[] musicGreen = MusicDataCodec.toIntArray(rs.getBytes("music_green"));
                    int[] musicYellow = MusicDataCodec.toIntArray(rs.getBytes("music_yellow"));
                    List<UUID> relates = MusicDataCodec.fromYamlRelates(rs.getString("relates"));

                    Music musicData = Music.fromDb(
                            rs.getInt("music_id"),
                            rs.getString("composer"),
                            relates,
                            rs.getString("name"),
                            musicRed,
                            musicAqua,
                            musicGreen,
                            musicYellow,
                            rs.getInt("bpm")
                    );

                    result.add(new PublishedMusic(rs.getInt("public_id"), musicData));
                }
                return result;
            } catch (SQLException e) {
                e.printStackTrace();
                return Collections.emptyList();
            }
        });
    }
}
