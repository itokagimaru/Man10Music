package io.github.itokagimaru.man10music.gui.menu.daw;

import org.bukkit.entity.Player;

import java.util.*;

public class AnvilGUIOpening {
    public static final Map<UUID, NamingAnvilGUI> anvilOpening = new HashMap<>();
    public static boolean isOpening(Player player){
        NamingAnvilGUI anvilGUI = anvilOpening.get(player.getUniqueId());
        return anvilGUI != null;
    }
}
