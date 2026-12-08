package io.github.itokagimaru.mun10music.gui.menu.daw;

import io.github.itokagimaru.mun10music.Man10Music;
import io.github.itokagimaru.mun10music.data.ItemData;
import io.github.itokagimaru.mun10music.gui.menu.base.BaseMusicListHolder;
import io.github.itokagimaru.mun10music.manager.music.Music;
import io.github.itokagimaru.mun10music.manager.music.MusicManager;
import io.github.itokagimaru.mun10music.manager.music.Track;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SelectEditMusicHolder extends BaseMusicListHolder {
    private static final List<Component> ICONS_LORE = List.of(
            Component.text(
                    "左クリック: メニューを開く"
            ).decoration(TextDecoration.BOLD, true).color(NamedTextColor.YELLOW),
            Component.text(
                    "右クリック: 曲を編集"
            ).decoration(TextDecoration.BOLD, true).color(NamedTextColor.AQUA)
    );

    public SelectEditMusicHolder(Player openPlayer) {
        super(openPlayer, "編集する曲を選択", ICONS_LORE);
        setup();
    }

    private static final int ADD_SLOT = 44;  // 下から二段目の一番右
    private static final long CREATE_COOLDOWN_MS = 3000;  // 新規作成の間隔（連打で曲が大量にできるのを防ぐ）
    private static final Map<UUID, Long> nextCreatableAt = new HashMap<>();  // プレイヤーごとの次に作成できる時刻（メインスレッドのみ）

    // 新規作成ボタンの枠を空けるため、曲は 0〜43 に並べる
    @Override
    protected int getMusicSlotCount() {
        return ADD_SLOT;
    }

    private void setup() {
        ItemStack adder = new ItemStack(Material.PAPER);
        adder.editMeta(meta -> {
            meta.customName(Component.text("新規作成"));
            meta.setItemModel(NamespacedKey.minecraft("nether_star"));
        });
        ItemData.BUTTON_ID.set(adder, "ADD");
        inv.setItem(ADD_SLOT, adder);  // 旧: inv.getSize() - 1（右下）
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        ItemStack item = event.getCurrentItem();
        if (item == null) return;
        Player player = (Player) event.getWhoClicked();
        switch (ItemData.BUTTON_ID.get(item)) {
            case "ADD" -> {
                long now = System.currentTimeMillis();
                if (now < nextCreatableAt.getOrDefault(player.getUniqueId(), 0L)) {
                    player.sendMessage(Component.text("少し待ってから作成してください").color(NamedTextColor.RED));
                    return;
                }
                nextCreatableAt.put(player.getUniqueId(), now + CREATE_COOLDOWN_MS);
                Man10Music plugin = Man10Music.getInstance();
                if (plugin == null) return;
                MusicManager.createMusicForPlayer(plugin.getMySQLManager(), player)
                        .exceptionally(e -> null)  // 想定外の例外も失敗として扱う
                        .thenAccept(created -> Bukkit.getScheduler().runTask(plugin, () -> {
                            if (created == null) {
                                plugin.getLogger().warning("[作成] 失敗 実行者=" + player.getName() + "(" + player.getUniqueId() + ")");
                                player.sendMessage(Component.text("曲の作成に失敗しました").color(NamedTextColor.RED));
                                return;
                            }
                            plugin.getLogger().info("[作成] 実行者=" + player.getName() + "(" + player.getUniqueId() + ")"
                                    + " 曲ID=" + created.getId() + " タイトル=" + created.getTitle());
                            musicListSetup(player);
                            setup();
                        }));
            }
        }
        super.onClick(event);
    }

    @Override
    protected void onMusicLeftClick(Player player, int musicID) {
        Music music = getMusic(musicID);
        closeFlag = false;
        MusicEditMenuHolder musicEditMenuHolder = new MusicEditMenuHolder(music);
        player.openInventory(musicEditMenuHolder.getInventory());
    }

    @Override
    protected void onMusicRightClick(Player player, int musicID) {
        Music music = getMusic(musicID);
        closeFlag = false;
        InputModeHolder inputModeHolder = new InputModeHolder(music, Track.RED);
        inputModeHolder.open(player);
    }

    @Override
    public void onClose(Player player) {
        if (closeFlag) {
            closeFlag = false;
            Bukkit.getScheduler().runTask(Man10Music.getInstance(), () -> {
                MainMenuHolder mainMenuHolder = new MainMenuHolder();
                player.openInventory(mainMenuHolder.getInventory());
            });
        }
    }
}
