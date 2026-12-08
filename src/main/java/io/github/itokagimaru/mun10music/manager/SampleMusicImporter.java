package io.github.itokagimaru.mun10music.manager;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.MusicManager;
import io.github.itokagimaru.mun10music.manager.music.PublishedMusicManager;
import io.github.itokagimaru.mun10music.manager.music.Track;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class SampleMusicImporter {
    private static final String SAMPLE_RESOURCE = "SampleMusic.yml";
    private static final UUID fallbackComposer = UUID.fromString("0f70a552-c5b1-42f9-80e3-e435db803baf");

    public static void importSampleMusics(Man10Music plugin) {
        if (plugin == null || plugin.getMySQLManager() == null) return;

        InputStream input = plugin.getResource(SAMPLE_RESOURCE);
        if (input == null) {
            plugin.getLogger().info("サンプル曲データが見つかりませんでした: " + SAMPLE_RESOURCE);
            return;
        }

        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            yaml.load(reader);
        } catch (Exception e) {
            plugin.getLogger().warning("サンプル曲データの読み込みに失敗しました: " + e.getMessage());
            return;
        }

        for (String key : yaml.getKeys(false)) {
            ConfigurationSection section = yaml.getConfigurationSection(key);
            if (section == null) continue;

            int version = section.getInt("version", 2);
            if (version != 2) continue;

            int publicId = section.getInt("publicId", -1);

            YamlConfiguration temp = new YamlConfiguration();
            for (String childKey : section.getKeys(false)) {
                temp.set(childKey, section.get(childKey));
            }

            Music music = MusicYamlManager.fromYaml(temp.saveToString(), fallbackComposer);
            if (music == null) continue;

            if (publicId > 0) {
                PublishedMusicManager.loadPublishedByPublicId(plugin.getMySQLManager(), publicId)
                        .thenAccept(existing -> {
                            if (existing != null) {
                                plugin.getLogger().info("公開済みのためスキップ: " + music.getTitle() + " (public_id=" + publicId + ")");
                                return;
                            }
                            saveSampleMusic(plugin, music, publicId);
                        });
            } else {
                PublishedMusicManager.hasSamePublishedMusicByContent(plugin.getMySQLManager(), music)
                        .thenAccept(exists -> {
                            if (exists) {
                                plugin.getLogger().info("公開済みのためスキップ: " + music.getTitle());
                                return;
                            }
                            saveSampleMusic(plugin, music, -1);
                        });
            }
        }
    }

    private static void saveSampleMusic(Man10Music plugin, Music music, int publicId) {
        MusicManager.saveMusicToDb(plugin.getMySQLManager(), music)
                .thenAccept(savedId -> {
                    if (savedId == null || savedId <= 0) {
                        plugin.getLogger().warning("サンプル曲の保存に失敗しました: " + music.getTitle());
                        return;
                    }
                    Music savedMusic = Music.fromDb(
                            savedId,
                            music.getComposerUUID().toString(),
                            music.getRelates(),
                            music.getTitle(),
                            music.getMusic(Track.RED),
                            music.getMusic(Track.AQUA),
                            music.getMusic(Track.GREEN),
                            music.getMusic(Track.YELLOW),
                            music.getBpm()
                    );

                    if (publicId > 0) {
                        PublishedMusicManager.savePublishedMusicWithPublicId(plugin.getMySQLManager(), savedMusic, publicId)
                                .thenAccept(pubId -> {
                                    if (pubId == null || pubId <= 0) {
                                        plugin.getLogger().warning("公開登録に失敗しました: " + music.getTitle() + " (public_id=" + publicId + ")");
                                        return;
                                    }
                                    plugin.getLogger().info("公開登録しました: " + music.getTitle() + " (public_id=" + pubId + ")");
                                });
                        return;
                    }

                    PublishedMusicManager.savePublishedMusic(plugin.getMySQLManager(), savedMusic)
                            .thenAccept(pubId -> {
                                if (pubId == null || pubId <= 0) {
                                    plugin.getLogger().warning("公開登録に失敗しました: " + music.getTitle());
                                    return;
                                }
                                plugin.getLogger().info("公開登録しました: " + music.getTitle() + " (public_id=" + pubId + ")");
                            });
                });
    }
}


