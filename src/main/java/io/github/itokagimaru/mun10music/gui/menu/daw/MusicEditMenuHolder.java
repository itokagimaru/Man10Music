package io.github.itokagimaru.mun10music.gui.menu.daw;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.gui.menu.base.BaseGuiHolder;
import io.github.itokagimaru.mun10music.manager.PlayMusicManager;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.MusicManager;
import io.github.itokagimaru.mun10music.manager.music.Track;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

public class MusicEditMenuHolder extends BaseGuiHolder {
    private final Music music;

    public MusicEditMenuHolder(Music music) {
        this.music = music;
        inv = Bukkit.createInventory(this, 9, Component.text("編集内容を選択/ ").append(Component.text(music.getTitle()).color(NamedTextColor.GREEN)));
        setup();
    }

    private void setup() {
        ItemStack input = new ItemStack(Material.WRITABLE_BOOK);
        input.editMeta(meta -> {
            meta.customName(Component.text("楽譜の内容を編集").color(NamedTextColor.YELLOW));
        });
        ItemData.BUTTON_ID.set(input, "EDIT");
        inv.setItem(1, input);
        ItemStack title = new ItemStack(Material.NAME_TAG);
        title.editMeta(meta -> {
            meta.customName(Component.text("タイトルを編集").color(NamedTextColor.YELLOW));
        });
        ItemData.BUTTON_ID.set(title, "TITLE");
        inv.setItem(3, title);
        ItemStack author = new ItemStack(Material.BELL);
        author.editMeta(meta -> {
            meta.customName(Component.text("権限を編集").color(NamedTextColor.YELLOW));
        });
        ItemData.BUTTON_ID.set(author, "AUTHOR");
        inv.setItem(5, author);
        ItemStack delete = new ItemStack(Material.LAVA_BUCKET);
        delete.editMeta(meta -> {
            meta.customName(Component.text("削除").color(NamedTextColor.RED));
        });
        ItemData.BUTTON_ID.set(delete, "DELETE");
        inv.setItem(8, delete);  // 他のボタンから2枠離して押し間違いを防ぐ（旧: 7）
    }



    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        Player player = (Player) event.getWhoClicked();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null) return;
        String buttonId = ItemData.BUTTON_ID.get(clicked);
        if (buttonId == null) return;
        switch (buttonId) {
            case "EDIT" -> {
                closeFlag = false;
                InputModeHolder inputModeHolder = new InputModeHolder(music, Track.RED);
                inputModeHolder.open(player);
            }
            case "TITLE" -> {
                closeFlag = false;
                NamingAnvilGUI namingAnvilGUI = new NamingAnvilGUI(music);
                namingAnvilGUI.open(player);
            }
            case "AUTHOR" -> {
                closeFlag = false;
                MusicAuthorHolder musicAuthorHolder = new MusicAuthorHolder(music);
                player.openInventory(musicAuthorHolder.getInventory());
            }
            case "DELETE" -> {
                Man10Music plugin = Man10Music.getInstance();
                MusicManager.deleteMusicFromDb(plugin.getMySQLManager(), music.getId()).thenAccept(success -> {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String composerName = Bukkit.getOfflinePlayer(music.getComposerUUID()).getName();
                        String info = "実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                                + " 曲ID=" + music.getId() + " タイトル=" + music.getTitle()
                                + " 作者=" + (composerName != null ? composerName : "不明") + "(" + music.getComposerUUID() + ")";
                        if (success) {
                            PlayMusicManager.stopUnpublished(music.getId());  // DAWで再生・試聴中なら止める
                            plugin.getLogger().info("[削除:GUI] " + info);
                            player.sendMessage(Component.text("楽曲を削除しました").color(NamedTextColor.GREEN));
                        } else {
                            plugin.getLogger().warning("[削除:GUI] 失敗 " + info);
                            player.sendMessage(Component.text("楽曲の削除に失敗しました").color(NamedTextColor.RED));
                        }
                        player.closeInventory();
                    });
                });
            }
        }
    }

    @Override
    public void onClose(Player player) {
        if (closeFlag) {
            closeFlag = false;
            Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                SelectEditMusicHolder selectEditMusicHolder = new SelectEditMusicHolder(player);
                player.openInventory(selectEditMusicHolder.getInventory());
            });
        }
    }
}
