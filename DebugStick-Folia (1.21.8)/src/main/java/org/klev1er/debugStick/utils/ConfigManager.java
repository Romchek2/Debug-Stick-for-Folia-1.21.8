package org.klev1er.debugStick.utils;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.klev1er.debugStick.DebugStick;
import org.klev1er.debugStick.listeners.DebugStickListener;

import java.io.File;
import java.util.*;

public class ConfigManager {
    public static DebugStick plugin;
    private static FileConfiguration config;
    private static boolean PlaceholderAPI_isLoad;

    // Статические поля для быстрого доступа
    public static Boolean BypassInCreative;
    public static ArrayList<String> BlackList = new ArrayList<>();
    public static ArrayList<String> PreventWaterInWorld = new ArrayList<>();
    public static Boolean sendMessage;
    public static Boolean isActionbar;

    public static boolean loadConfig() {
        try {
            File configFile = new File(plugin.getDataFolder(), "config.yml");
            if (!configFile.exists()) {
                plugin.saveResource("config.yml", false);
            }

            // Проверяем PlaceholderAPI
            if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
                PlaceholderAPI_isLoad = true;
                plugin.getLogger().info("PlaceholderAPI detected - placeholder support enabled");
            } else {
                PlaceholderAPI_isLoad = false;
            }


            // Загружаем конфиг
            config = YamlConfiguration.loadConfiguration(configFile);

            // Очищаем старые данные
            BlackList.clear();
            PreventWaterInWorld.clear();

            // Загрузка основных настроек
            BypassInCreative = config.getBoolean("Bypass_In_Creative", false);
            sendMessage = config.getBoolean("Interaction_cancellation_messages.enable", true);
            isActionbar = config.getBoolean("Interaction_cancellation_messages.actionbar", true);

            // Обновляем слушатель
            DebugStickListener.BypassInCreative = BypassInCreative;
            DebugStickListener.sendMessage = sendMessage;
            DebugStickListener.isActionbar = isActionbar;

            // Загружаем крафт
            if (!updateCraftDebugStick()) {
                plugin.getLogger().severe("Failed to update debug stick craft recipe");
                return false;
            }

            // Загружаем списки
            updatePreventWaterWorldList();
            updateBlackList();

            // Логируем загрузку
            plugin.getLogger().info("Config reloaded successfully");
            plugin.getLogger().info("Bypass in creative: " + BypassInCreative);
            plugin.getLogger().info("Blacklisted blocks: " + BlackList.size());
            plugin.getLogger().info("Water prevention worlds: " + PreventWaterInWorld.size());

            return true;

        } catch (Exception e) {
            plugin.getLogger().severe("Error loading config: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public static String getStringByKey(String key, Player player) {
        String string = config.getString(key, "not found line by key: " + key);
        if (PlaceholderAPI_isLoad) {
            string = PlaceholderAPI.setPlaceholders(player, string);
        }
        string = ChatColor.translateAlternateColorCodes('&', string);
        return string;
    }

    private static boolean updateCraftDebugStick() {
        try {
            // Удаляем старый рецепт
            Bukkit.removeRecipe(new NamespacedKey(plugin, "debug_stick"));

            if (config.getBoolean("Debug_stick_craft.enabled", true)) {
                int craft_size = config.getInt("Debug_stick_craft.grid_size", 2);
                if (craft_size < 1 || craft_size > 3) {
                    plugin.getLogger().severe("Error in config, value \"Debug_stick_craft -> grid_size\" not in range 1-3");
                    return false;
                }

                String[] craftShape = new String[craft_size];
                for (int i = 0; i < craft_size; i++) {
                    String line = config.getString("Debug_stick_craft.shape.line" + (i + 1));
                    if (line == null) {
                        plugin.getLogger().severe("Error in config, line \"Debug_stick_craft -> shape -> line" + (i + 1) + "\" not found");
                        return false;
                    }
                    if (line.length() != craft_size) {
                        plugin.getLogger().severe("Error in config, line length \"Debug_stick_craft -> shape -> line" + (i + 1) + "\" not equal to " + craft_size + " characters");
                        return false;
                    }
                    craftShape[i] = line;
                }

                HashMap<Character, Material> ingredientList = new HashMap<>();
                ConfigurationSection ingredientListConfig = config.getConfigurationSection("Debug_stick_craft.ingredient");

                if (ingredientListConfig == null) {
                    plugin.getLogger().severe("Error in config, line \"Debug_stick_craft -> ingredient\" not found");
                    return false;
                }

                for (String key : ingredientListConfig.getKeys(false)) {
                    String value = ingredientListConfig.getString(key);
                    if (key.length() != 1) {
                        plugin.getLogger().severe("Error in config, ingredient key \"" + key + "\" must be 1 character long");
                        return false;
                    }

                    boolean symbolFound = false;
                    for (String shapeLine : craftShape) {
                        if (shapeLine.contains(key)) {
                            symbolFound = true;
                            break;
                        }
                    }
                    if (!symbolFound) {
                        plugin.getLogger().severe("Error in config, key \"" + key + "\" not found in shape");
                        return false;
                    }

                    if (value == null) {
                        plugin.getLogger().severe("Error in config, ingredient for key \"" + key + "\" is null");
                        return false;
                    }

                    Material material = Material.getMaterial(value.toUpperCase());
                    if (material == null) {
                        plugin.getLogger().severe("Error in config, invalid material \"" + value + "\"");
                        return false;
                    }
                    ingredientList.put(key.charAt(0), material);
                }

                CreateCraft.addRecipeDebugStick(plugin, craftShape, ingredientList, craft_size);
                plugin.getLogger().info("Debug stick craft recipe registered");
            } else {
                plugin.getLogger().info("Debug stick craft disabled");
            }

            return true;

        } catch (Exception e) {
            plugin.getLogger().severe("Error updating craft: " + e.getMessage());
            return false;
        }
    }

    public static void updatePreventWaterWorldList() {
        PreventWaterInWorld.clear();
        PreventWaterInWorld.addAll(config.getStringList("Prevent_water_in_world"));
        DebugStickListener.PreventWaterInWorld = PreventWaterInWorld;
    }

    public static void updateBlackList() {
        BlackList.clear();
        List<String> BlackListBlock = config.getStringList("Blacklist_block");
        List<String> BlackListTag = config.getStringList("Blacklist_tag_block");

        // Добавляем блоки из списка
        for (String blockName : BlackListBlock) {
            BlackList.add(blockName.toUpperCase());
        }

        // Добавляем блоки из тегов
        for (String tagName : BlackListTag) {
            Tag<Material> itemsForTag = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft(tagName.toLowerCase()), Material.class);
            if (itemsForTag != null) {
                for (Material material : itemsForTag.getValues()) {
                    BlackList.add(material.name());
                }
            } else {
                plugin.getLogger().warning("Tag \"" + tagName + "\" not found in registry");
            }
        }

        DebugStickListener.BlackList = BlackList;
        plugin.getLogger().info("Loaded " + BlackList.size() + " blocked blocks from config");
    }
}