package io.github.itokagimaru.mun10music.gui.menu.daw;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.gui.menu.base.BaseGuiHolder;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.PendingSaveManager;
import io.github.itokagimaru.mun10music.util.MakeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 打ち込みの保存に失敗したときに、再試行するか破棄するかを選ぶGUI */
public class SaveFailedHolder extends BaseGuiHolder {
    private final Music music;
    private boolean saving = false;  // 再試行中か（連打防止）

    public SaveFailedHolder(Music music) {
        this.music = music;
        inv = Bukkit.createInventory(this, 9,
                Component.text("保存に失敗しました/ ").append(Component.text(music.getTitle()).color(NamedTextColor.GREEN)));
        setup();
    }

    private void setup() {
        ItemStack retry = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(retry, "再試行", NamedTextColor.GREEN, 0, ItemData.BUTTON_ID, "RETRY");
        retry.lore(List.of(Component.text("もう一度保存します").color(NamedTextColor.GRAY)));
        ItemStack discard = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        MakeItem.setItemMetaByColor(discard, "保存せずに終了", NamedTextColor.RED, 0, ItemData.BUTTON_ID, "DISCARD");
        discard.lore(List.of(Component.text("打ち込み内容は失われます").color(NamedTextColor.GRAY)));
        inv.setItem(1, retry);
        inv.setItem(2, retry);
        inv.setItem(6, discard);
        inv.setItem(7, discard);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null) return;
        Player player = (Player) event.getWhoClicked();
        switch (ItemData.BUTTON_ID.get(clicked)) {
            case "RETRY" -> {
                if (saving) return;
                saving = true;
                closeFlag = false;  // 結果が出たら次の画面に切り替える
                // 失敗したら PendingSaveManager が新しい確認GUIを開く
                PendingSaveManager.saveOrAsk(player, music, () -> openMainMenu(player));
            }
            case "DISCARD" -> {
                PendingSaveManager.discard(player, music);
                player.sendMessage(Component.text("保存せずに終了しました").color(NamedTextColor.GRAY));
                closeFlag = false;
                openMainMenu(player);
            }
        }
    }

    @Override
    public void onClose(Player player) {
        if (!closeFlag) return;
        closeFlag = false;
        // ESCで閉じた場合は破棄せずに保持しておく
        player.sendMessage(Component.text("打ち込み内容は保持しています。同じ曲の打ち込み画面を開くと続きから再開でき、閉じるともう一度保存します")
                .color(NamedTextColor.YELLOW));
        Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> openMainMenu(player));
    }

    private void openMainMenu(Player player) {
        MainMenuHolder mainMenuHolder = new MainMenuHolder();
        player.openInventory(mainMenuHolder.getInventory());
    }
}
