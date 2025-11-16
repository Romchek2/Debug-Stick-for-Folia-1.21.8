package org.klev1er.debugStick;

import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;
import org.klev1er.debugStick.commands.ReloadCommand;
import org.klev1er.debugStick.listeners.DebugStickListener;
import org.klev1er.debugStick.utils.ConfigManager;

public final class DebugStick extends JavaPlugin {

    private static DebugStick instance;
    private boolean properlyEnabled = false;

    public static DebugStick getInstance() {
        return instance;
    }

    public boolean isProperlyEnabled() {
        return properlyEnabled;
    }

    @Override
    public void onEnable() {
        instance = this;

        // Защита от перезагрузки через Plugman
        if (getServer().getPluginManager().getPlugin("Plugman") != null) {
            getLogger().warning("═══════════════════════════════════════════════════");
            getLogger().warning("Plugman обнаружен! Перезагрузка через Plugman не поддерживается!");
            getLogger().warning("Используйте команду /debugstick reload для перезагрузки конфига");
            getLogger().warning("Или перезапустите сервер для полной перезагрузки плагина");
            getLogger().warning("═══════════════════════════════════════════════════");
        }

        ConfigManager.plugin = this;

        if(!ConfigManager.loadConfig()) {
            getLogger().severe("An error occurred while starting the plugin");
            getPluginLoader().disablePlugin(this);
            return;
        }

        DebugStickListener debugStickListener = new DebugStickListener(this);
        ReloadCommand reloadCommand = new ReloadCommand();

        getServer().getPluginManager().registerEvents(debugStickListener, this);
        RegisterCommand("debugstick", reloadCommand, reloadCommand, "debugstick.reload");

        properlyEnabled = true;
        getLogger().info("DebugStick successfully enabled! made by Klev1er for Folia 1.21.8");
        getLogger().info("Use /debugstick reload to reload config");
    }

    @Override
    public void onDisable() {
        // Защита от выключения через Plugman
        if (!properlyEnabled) {
            getLogger().warning("═══════════════════════════════════════════════════");
            getLogger().warning("Плагин был выключен через Plugman!");
            getLogger().warning("Это может привести к ошибкам и нестабильной работе!");
            getLogger().warning("Рекомендуется перезапустить сервер для корректной работы");
            getLogger().warning("═══════════════════════════════════════════════════");
        }

        // Очищаем рецепты при выключении
        try {
            getServer().removeRecipe(new NamespacedKey(this, "debug_stick"));
        } catch (Exception e) {
            // Игнорируем ошибки при удалении рецепта
        }

        properlyEnabled = false;
        getLogger().info("DebugStick disabled");
    }

    private void RegisterCommand(String name, CommandExecutor commandExecutor, TabCompleter tabCompleter, String permission) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("Command " + name + " not found in plugin.yml");
            return;
        }
        command.setExecutor(commandExecutor);
        command.setTabCompleter(tabCompleter);
        if (permission != null){
            command.setPermission(permission);
        }
    }
}