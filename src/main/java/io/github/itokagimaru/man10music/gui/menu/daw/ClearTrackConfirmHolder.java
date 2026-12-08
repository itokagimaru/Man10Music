package io.github.itokagimaru.man10music.gui.menu.daw;

import io.github.itokagimaru.man10music.Man10Music;
import io.github.itokagimaru.man10music.data.ItemData;
import io.github.itokagimaru.man10music.gui.menu.base.BaseGuiHolder;
import io.github.itokagimaru.man10music.util.MakeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 打ち込み画面の「全削除」の確認GUI（保存失敗の画面と同じ並び） */
public class ClearTrackConfirmHolder extends BaseGuiHolder {
    private final InputModeHolder inputModeHolder;

    public ClearTrackConfirmHolder(InputModeHolder inputModeHolder, String trackLabel) {
        this.inputModeHolder = inputModeHolder;
        inv = Bukkit.createInventory(this, 9,
                Component.text("全削除の確認/ ").append(Component.text(trackLabel + "トラック").color(NamedTextColor.RED)));
        ItemStack cancel = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(cancel, "やめる", NamedTextColor.GREEN, 0, ItemData.BUTTON_ID, "CANCEL");
        cancel.lore(List.of(Component.text("打ち込み画面に戻ります").color(NamedTextColor.GRAY)));
        ItemStack clear = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(clear, "全削除する", NamedTextColor.RED, 0, ItemData.BUTTON_ID, "CLEAR");
        clear.lore(List.of(Component.text(trackLabel + "トラックの音符をすべて消します").color(NamedTextColor.GRAY)));
        inv.setItem(1, cancel);
        inv.setItem(2, cancel);
        inv.setItem(6, clear);
        inv.setItem(7, clear);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null) return;
        Player player = (Player) event.getWhoClicked();
        switch (ItemData.BUTTON_ID.get(clicked)) {
            case "CLEAR" -> {
                closeFlag = false;
                inputModeHolder.clearCurrentTrack();
                inputModeHolder.reopen(player);
            }
            case "CANCEL" -> {
                closeFlag = false;
                inputModeHolder.reopen(player);
            }
        }
    }

    @Override
    public void onClose(Player player) {
        if (!closeFlag) return;
        closeFlag = false;
        // ESCなら打ち込み画面に戻る。ログアウトで閉じた場合は打ち込み内容を保存だけする
        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
            if (player.isOnline()) inputModeHolder.reopen(player);
            else inputModeHolder.saveWithoutOpening(player);
        });
    }
}
