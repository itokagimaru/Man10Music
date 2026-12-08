package io.github.itokagimaru.man10music.gui.listener;

import io.github.itokagimaru.man10music.gui.menu.base.BaseGuiHolder;
import io.github.itokagimaru.man10music.gui.menu.daw.AnvilGUIOpening;
import io.github.itokagimaru.man10music.gui.menu.daw.NamingAnvilGUI;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;

public class ClickInventoryListener implements Listener {
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if(event.getView() instanceof AnvilView){
            Player player = (Player) event.getWhoClicked();
            if (!(AnvilGUIOpening.isOpening(player))){
                return;
            }
            NamingAnvilGUI namingAnvilGUI = AnvilGUIOpening.anvilOpening.get(player.getUniqueId());
            namingAnvilGUI.onClick(event);
            return;
        }
        if ((event.getView().getTopInventory().getHolder() instanceof BaseGuiHolder baseGuiHolder)) {
            event.setCancelled(true);
            baseGuiHolder.onClick(event);
        }
    }
}
