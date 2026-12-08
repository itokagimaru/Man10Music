package io.github.itokagimaru.mun10music.manager;

import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.PublishedMusic;
import io.github.itokagimaru.mun10music.util.GetPresetItemStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CassetteManager {
    private static final int MAX_SHOWN_RELATES = 2;  // loreに名前を出す共同編集者の最大数

    /** UUIDからプレイヤー名を取得する（取れなければ Unknown） */
    private static String getPlayerName(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : "Unknown";
    }

    /** 「recorded by 作曲者 & 共同編集者…」の1行を作る（作曲者は黄色太字、共同編集者は黄色細字） */
    private static Component makeRecordedByLine(Music music) {
        Component line = Component.text("recorded by ").color(NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)
                .append(Component.text(getPlayerName(music.getComposerUUID())).color(NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true));

        List<String> names = new ArrayList<>();
        if (music.getRelates() != null) {
            for (UUID uuid : music.getRelates()) {
                if (uuid.equals(music.getComposerUUID())) continue;  // 作曲者本人は除く
                names.add(getPlayerName(uuid));
            }
        }
        if (names.isEmpty()) return line;

        String shown = String.join(", ", names.subList(0, Math.min(MAX_SHOWN_RELATES, names.size())));
        if (names.size() > MAX_SHOWN_RELATES) shown += " +" + (names.size() - MAX_SHOWN_RELATES);
        return line
                .append(Component.text(" & ").color(NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(shown).color(NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false));
    }

    public static List<Component> makeCassetteLore(Music music) {
        return List.of(
                Component.text("\"").color(NamedTextColor.GRAY)
                        .append(Component.text(music.getTitle()).color(NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true)
                                .append(Component.text("\"was recorded in this").color(NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                        ),
                Component.text("BPM:").color(NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)
                        .append(Component.text(music.getBpm()).color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)),
                makeRecordedByLine(music)
        );
    }

    public static List<Component> makeMergedCassetteLore(List<PublishedMusic> musics) {
        List<Component> lore = new ArrayList<>();
        int i = 1;
        for (PublishedMusic publishedMusic : musics) {
            Music music = publishedMusic.getMusic();
            lore.add(
                    Component.text(i + ". \"").color(NamedTextColor.GRAY)
                            .append(Component.text(music.getTitle()).color(NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true)
                                    .append(Component.text("\"").color(NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                            ));
            lore.add(makeRecordedByLine(music));
            lore.add(
                    Component.empty()
            );
            i++;
        }
        return lore;
    }

    public static ItemStack makeMergedCassetteItem(List<PublishedMusic> musics) {
        ItemStack cassette = GetPresetItemStack.cassette();
        cassette.editMeta(meta -> {
            meta.customName(Component.text("記録済みのカセットテープ").color(NamedTextColor.AQUA));
            meta.setMaxStackSize(1);
            meta.lore(makeMergedCassetteLore(musics));
        });
        int[] musicIDs = new int[musics.size()];
        int i = 0;
        for (PublishedMusic music : musics) {
            musicIDs[i] = music.getPublishedMusicID();
            i++;
        }
        ItemData.PUBLISHED_MUSIC_IDS.set(cassette, musicIDs);
        ItemData.ITEM_ID.set(cassette, "mergedCassette");

        return cassette;
    }
}
