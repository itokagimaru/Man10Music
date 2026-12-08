package io.github.itokagimaru.man10music.manager;

import io.github.itokagimaru.man10music.manager.music.Music;
import io.github.itokagimaru.man10music.manager.music.MusicDataCodec;
import io.github.itokagimaru.man10music.manager.music.Track;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public class MusicYamlManager {
    public static String toYaml(Music music) {
        if (music == null) return "";

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", 2);
        yaml.set("id", music.getId());
        yaml.set("composer", music.getComposerUUID().toString());

        List<String> relates = new ArrayList<>();
        if (music.getRelates() != null) {
            for (UUID uuid : music.getRelates()) {
                relates.add(uuid.toString());
            }
        }
        yaml.set("relates", relates);
        yaml.set("title", music.getTitle() == null ? "" : music.getTitle());
        yaml.set("bpm", music.getBpm());

        setMusicEntry(yaml, "musicRed", music.getMusic(Track.RED));
        setMusicEntry(yaml, "musicAqua", music.getMusic(Track.AQUA));
        setMusicEntry(yaml, "musicGreen", music.getMusic(Track.GREEN));
        setMusicEntry(yaml, "musicYellow", music.getMusic(Track.YELLOW));

        return yaml.saveToString();
    }

    public static Music fromYaml(String yamlString, UUID fallbackComposer) {
        if (yamlString == null || yamlString.isBlank()) return null;

        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(yamlString);
        } catch (Exception e) {
            return null;
        }

        int id = yaml.getInt("id", -1);
        String composerRaw = yaml.getString("composer", "");
        UUID composerUuid = parseUuidOrFallback(composerRaw, fallbackComposer);
        if (composerUuid == null) return null;

        List<String> relatesRaw = yaml.getStringList("relates");
        List<UUID> relates = new ArrayList<>();
        if (relatesRaw != null) {
            for (String value : relatesRaw) {
                try {
                    relates.add(UUID.fromString(value));
                } catch (IllegalArgumentException ignored) {
                    // 不正UUIDは無視
                }
            }
        }

        String title = yaml.getString("title", "");
        int bpm = yaml.getInt("bpm", 60);

        int[] red = getMusicEntry(yaml, "musicRed");
        int[] aqua = getMusicEntry(yaml, "musicAqua");
        int[] green = getMusicEntry(yaml, "musicGreen");
        int[] yellow = getMusicEntry(yaml, "musicYellow");

        return Music.fromDb(
                id,
                composerUuid.toString(),
                relates,
                title,
                red,
                aqua,
                green,
                yellow,
                bpm
        );
    }

    private static UUID parseUuidOrFallback(String value, UUID fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int[] getMusicEntry(YamlConfiguration yaml, String key) {
        String encoded = yaml.getString(key, "");
        int length = yaml.getInt(key + "Length", 0);
        if (encoded == null || encoded.isBlank()) {
            return length > 0 ? new int[length] : new int[0];
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            int[] decoded = MusicDataCodec.toIntArray(bytes);
            if (length > 0 && decoded.length != length) {
                return Arrays.copyOf(decoded, length);
            }
            return decoded;
        } catch (IllegalArgumentException e) {
            return length > 0 ? new int[length] : new int[0];
        }
    }

    private static void setMusicEntry(YamlConfiguration yaml, String key, int[] musicArray) {
        if (musicArray == null) {
            // 楽曲配列がnullのときは空として保存
            yaml.set(key, "");
            yaml.set(key + "Length", 0);
            return;
        }
        byte[] musicBytes = MusicDataCodec.toByteArray(musicArray);
        String encoded = Base64.getEncoder().encodeToString(musicBytes);
        yaml.set(key, encoded);
        yaml.set(key + "Length", musicArray.length);
    }
}
