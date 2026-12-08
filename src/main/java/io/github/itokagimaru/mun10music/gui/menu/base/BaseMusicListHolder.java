package io.github.itokagimaru.mun10music.gui.menu.base;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.manager.music.AuthorityTableManager;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.util.MakeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public abstract class BaseMusicListHolder extends BaseGuiHolder {
    private final List<Component> iconsLore;
    private List<Music> musics;
    private static final int CONTROL_ROW_START = 45;  // ページ送りの段（一番下の段）の先頭スロット
    private int page = 0;                              // 表示中のページ（0始まり）

    public BaseMusicListHolder(Player openPlayer, String title, List<Component> iconsLore) {
        this.iconsLore = iconsLore;
        if (title == null) title = "";
        inv = Bukkit.createInventory(this, 54, Component.text(title));
        musicListSetup(openPlayer);
    }

    /** 1ページに並べる曲の数（子クラスでボタンを置く場合は減らす） */
    protected int getMusicSlotCount() {
        return CONTROL_ROW_START;
    }

    protected void musicListSetup(Player player) {
        Man10Music plugin = Man10Music.getInstance();
        if (plugin == null) return;
        inv.clear();
        drawPageButtons();  // 読み込み前でも下段を表示しておく

        AuthorityTableManager authorityManager = new AuthorityTableManager(plugin.getMySQLManager());
        authorityManager.loadAuthorizedMusic(player)
                .thenAccept(musics -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (musics == null || musics.isEmpty()) return;
                    if (inv == null || !player.isOnline()) return;
                    if (player.getOpenInventory() == null || player.getOpenInventory().getTopInventory() != inv) return;
                    this.musics = musics;
                    // 曲数が減ってページが無くなった場合は最後のページに寄せる
                    int lastPage = (musics.size() - 1) / getMusicSlotCount();
                    if (page > lastPage) page = lastPage;
                    drawPage();
                }));
    }

    /** 現在のページの曲アイコンと下段のボタンを描き直す */
    protected void drawPage() {
        int slotCount = getMusicSlotCount();
        for (int slot = 0; slot < slotCount; slot++) inv.setItem(slot, null);
        if (musics != null) {
            int start = page * slotCount;
            for (int i = 0; i < slotCount && start + i < musics.size(); i++) {
                setMusicIcon(i, musics.get(start + i));
            }
        }
        drawPageButtons();
    }

    /** 一番下の段に 前のページ×4 / 空白 / 次のページ×4 を並べる */
    private void drawPageButtons() {
        boolean hasPrev = page > 0;
        boolean hasNext = musics != null && (page + 1) * getMusicSlotCount() < musics.size();
        for (int i = 0; i < 4; i++) {
            inv.setItem(CONTROL_ROW_START + i, hasPrev ? makePageButton("前のページ", "PREV PAGE") : makeBlankPane());
            inv.setItem(CONTROL_ROW_START + 5 + i, hasNext ? makePageButton("次のページ", "NEXT PAGE") : makeBlankPane());
        }
        inv.setItem(CONTROL_ROW_START + 4, makeBlankPane());
    }

    /** ページ送りボタン（緑の板ガラス・水色の名前） */
    private ItemStack makePageButton(String name, String buttonId) {
        ItemStack pane = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(pane, name, NamedTextColor.AQUA, 0, ItemData.BUTTON_ID, buttonId);
        return pane;
    }

    /** 押しても何も起きない白い板ガラス（名前は空白） */
    private ItemStack makeBlankPane() {
        ItemStack pane = new ItemStack(Material.WHITE_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(pane, " ", null, 0, null, null);
        return pane;
    }


    @Override
    public void onClick(InventoryClickEvent event) {
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType() == Material.AIR) return;
        Player player = (Player) event.getWhoClicked();
        String buttonID = ItemData.BUTTON_ID.get(item);
        switch (buttonID) {
            case "MUSIC"  -> {
                int musicID = getMusicID(item);
                if (event.isLeftClick()) onMusicLeftClick(player, musicID);
                else if (event.isRightClick()) onMusicRightClick(player, musicID);
            }
            case "PREV PAGE" -> {
                if (page <= 0) return;
                page--;
                drawPage();
            }
            case "NEXT PAGE" -> {
                if (musics == null || (page + 1) * getMusicSlotCount() >= musics.size()) return;
                page++;
                drawPage();
            }
        }
    }

    protected abstract void onMusicLeftClick(Player player, int musicID);
    protected abstract void onMusicRightClick(Player player, int musicID);

    protected void setMusicIcon(int i, Music music) {
        ItemStack musicIcon = new ItemStack(itemsData().getSheetMusicWritten().getMaterial());
        MakeItem.setItemMeta(musicIcon, music.getTitle(), null, itemsData().getSheetMusicWritten().getCmd(), ItemData.BUTTON_ID, "MUSIC");
        setMusicID(music.getId(), musicIcon);
        musicIcon.editMeta(meta -> {
            meta.lore(iconsLore);
        });
        inv.setItem(i, musicIcon);
    }

    protected int getMusicID(ItemStack item) {
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(new NamespacedKey("man10music", "music_id"), PersistentDataType.INTEGER, -1);
    }
    protected void setMusicID(int i, ItemStack item) {
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(new NamespacedKey("man10music", "music_id"), PersistentDataType.INTEGER, i);
        });
    }

    protected Music getMusic(int musicID) {
        for (Music music : musics) {
            if (music.getId() == musicID) return music;
        }
        return null;
    }
}
