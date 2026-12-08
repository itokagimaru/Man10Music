package io.github.itokagimaru.man10music;

import io.github.itokagimaru.man10music.commands.*;
import io.github.itokagimaru.man10music.config.PluginConfigData;
import io.github.itokagimaru.man10music.db.MySQLManager;
import io.github.itokagimaru.man10music.gui.listener.ClickInventoryListener;
import io.github.itokagimaru.man10music.gui.listener.CloseInventoryListeners;
import io.github.itokagimaru.man10music.listeners.ItemUseListener;
import io.github.itokagimaru.man10music.listeners.PlaybackListener;
import io.github.itokagimaru.man10music.manager.PlayMusicManager;
import io.github.itokagimaru.man10music.manager.SampleMusicImporter;
import io.github.itokagimaru.man10music.manager.music.Music;
import io.github.itokagimaru.man10music.manager.music.PendingSaveManager;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;


public class Man10Music extends JavaPlugin implements Listener {
    public static Man10Music instance;

    public static final HashMap<UUID, ItemStack[]> inv = new HashMap<>();
    public static int MUSIC_LENGTH = 16384;//=2^14,>=2^3
    public static int MAX_PAGE = MUSIC_LENGTH / 8;
    private MySQLManager mysql;
    private PluginConfigData pluginConfigData;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        pluginConfigData = new PluginConfigData(getConfig());
        int configuredMusicLength = pluginConfigData.getMusic().getMaxLength();
        if (configuredMusicLength > 0) {
            MUSIC_LENGTH = configuredMusicLength;
            MAX_PAGE = MUSIC_LENGTH / 8;
        }

        // listener
        registerListeners(
                this,
                new ClickInventoryListener(),
                new ItemUseListener(),
                new CloseInventoryListeners(),
                new PlaybackListener()
        );
        getSLF4JLogger().info("イベントリスナーを登録しました。");

        // command
        registerCommandWithTabCompleter("mmusic", new Mmusic(), new Mmusic());
        registerCommandWithTabCompleter("mmusicfurnitures", new MmusicFurnitures(), new MmusicFurnitures());
        getSLF4JLogger().info("コマンドを登録しました。");

        //dataBase
        mysql = new MySQLManager();
        mysql.init(
                getConfig().getString("mysql.host"),
                getConfig().getInt("mysql.port"),
                getConfig().getString("mysql.database"),
                getConfig().getString("mysql.user"),
                getConfig().getString("mysql.password")
        );

        // サンプル曲を公開局へ登録
        SampleMusicImporter.importSampleMusics(this);

    }

    private void registerCommandWithTabCompleter(String name, CommandExecutor executor, TabCompleter tabCompleter) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getSLF4JLogger().warn("コマンド {} が見つかりませんでした", name);
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(tabCompleter);
    }

    private void registerListeners(Listener... listeners) {
        PluginManager pluginManager = getServer().getPluginManager();
        for (Listener listener : listeners) {
            pluginManager.registerEvents(listener, this);
        }
    }

    @Override
    public void onDisable(){
        PlayMusicManager.stopAll();
        // 保存できていない打ち込み内容があれば警告を残す（メモリ上なので停止すると失われる）
        for (Music music : PendingSaveManager.getAll().values()) {
            getLogger().warning("[保存] 未保存のまま停止 曲ID=" + music.getId() + " タイトル=" + music.getTitle());
        }
        // DBコネクションプールを閉じる（リロード時の接続残りを防ぐ）
        if (mysql != null) mysql.close();
    }

    public static Man10Music getInstance() {
        return instance;
    }

    public MySQLManager getMySQLManager() {
        return mysql;
    }

    public PluginConfigData getPluginConfigData() {
        return pluginConfigData;
    }

}
