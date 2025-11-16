package org.klev1er.debugStick.listeners;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.klev1er.debugStick.DebugStick;
import org.klev1er.debugStick.utils.ConfigManager;

import java.util.*;

public class DebugStickListener implements Listener {

    DebugStick plugin;
    public DebugStickListener(DebugStick plugin){
        this.plugin = plugin;
    }

    public static ArrayList<String> BlackList = new ArrayList<>();
    public static ArrayList<String> PreventWaterInWorld = new ArrayList<>();

    public static Boolean BypassInCreative;
    public static Boolean sendMessage;
    public static Boolean isActionbar;

    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Map<Location, String>> selectedProperties = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        Block block = event.getClickedBlock();

        if (item == null || block == null) return;

        // Проверяем, что это дебаг-стик
        boolean isVanillaStick = item.getType() == Material.DEBUG_STICK;
        if (!isVanillaStick) return;

        // УПРОЩЕННАЯ ПРОВЕРКА: разрешаем в креативе всегда, в survival только с правами
        if (player.getGameMode() == GameMode.CREATIVE) {
            // В креативе - проверяем байпас
            if (player.hasPermission("debugstick.bypass")) {
                return; // Разрешаем стандартное поведение
            }
        } else if (player.getGameMode() == GameMode.SURVIVAL) {
            // В survival - проверяем права на использование
            if (!player.hasPermission("debugstick.use")) {
                event.setCancelled(true);
                player.sendActionBar(ChatColor.RED + "У вас нет прав для использования дебаг-стика в survival!");
                return;
            }
        } else {
            // В adventure/spectator - блокируем
            event.setCancelled(true);
            player.sendActionBar(ChatColor.RED + "Дебаг-стик работает только в creative и survival режимах!");
            return;
        }

        String world_name = block.getWorld().getName();
        Location blockLocation = block.getLocation();
        UUID playerId = player.getUniqueId();
        Map<Location, String> playerProperties = selectedProperties.computeIfAbsent(playerId, k -> new HashMap<>());

        // Проверка черного списка
        if (BlackList.contains(block.getType().name())) {
            if (BypassInCreative && player.getGameMode().equals(GameMode.CREATIVE)) {
                return;
            }
            event.setCancelled(true);
            sendCancelMessage(player, "messageBlock");
            return;
        }

        // Проверка водных блоков (только если выбрано свойство waterlogged)
        if (PreventWaterInWorld.contains(world_name) &&
                "waterlogged".equals(playerProperties.get(blockLocation)) &&
                !player.isSneaking()) {
            if (BypassInCreative && player.getGameMode().equals(GameMode.CREATIVE)) {
                handleDebugStickUse(player, block, player.isSneaking(), event.getAction().isLeftClick());
                setCooldown(player);
                return;
            }
            event.setCancelled(true);
            sendCancelMessage(player, "messageState");
            return;
        }

        // Если все проверки пройдены - обрабатываем использование
        handleDebugStickUse(player, block, player.isSneaking(), event.getAction().isLeftClick());
        setCooldown(player);
    }

    private void handleDebugStickUse(Player player, Block block, boolean isSneaking, boolean isLeftCLick) {
        try {
            if (isLeftCLick) {
                BlockData blockData = block.getBlockData();
                Location blockLocation = block.getLocation();

                // Получаем свойства блока через рефлексию (совместимый способ)
                List<String> properties = getBlockProperties(blockData);

                if (properties.isEmpty()) {
                    player.sendActionBar(ChatColor.RED + "Этот блок не имеет изменяемых свойств");
                    return;
                }

                UUID playerId = player.getUniqueId();
                Map<Location, String> playerProperties = selectedProperties.computeIfAbsent(playerId, k -> new HashMap<>());
                String currentProperty = playerProperties.get(blockLocation);

                if (currentProperty == null || !properties.contains(currentProperty)) {
                    currentProperty = properties.get(0);
                    playerProperties.put(blockLocation, currentProperty);
                }

                if (isSneaking) {
                    // Переключение между свойствами
                    int currentIndex = properties.indexOf(currentProperty);
                    int nextIndex = (currentIndex + 1) % properties.size();
                    currentProperty = properties.get(nextIndex);
                    playerProperties.put(blockLocation, currentProperty);

                    player.sendActionBar(ChatColor.YELLOW + "Выбрано свойство: " +
                            ChatColor.GREEN + currentProperty);
                } else {
                    // Изменение значения свойства
                    changePropertyValue(player, block, blockData, currentProperty);
                }
            }
        } catch (Exception e) {
            player.sendActionBar(ChatColor.RED + "Ошибка: " + e.getMessage());
            plugin.getLogger().warning("Error handling debug stick: " + e.getMessage());
        }
    }

    // Совместимый метод получения свойств блока
    private List<String> getBlockProperties(BlockData blockData) {
        List<String> properties = new ArrayList<>();
        try {
            // Используем рефлексию для совместимости с разными версиями Bukkit
            java.lang.reflect.Method getKeysMethod = blockData.getClass().getMethod("getKeys");
            Set<?> keys = (Set<?>) getKeysMethod.invoke(blockData);
            for (Object key : keys) {
                if (key instanceof String) {
                    properties.add((String) key);
                }
            }
        } catch (Exception e) {
            // Альтернативный способ для новых версий - парсим строку
            try {
                String dataString = blockData.getAsString();
                if (dataString.contains("[")) {
                    String propertiesPart = dataString.substring(dataString.indexOf('[') + 1, dataString.indexOf(']'));
                    String[] propertyPairs = propertiesPart.split(",");
                    for (String pair : propertyPairs) {
                        String[] keyValue = pair.split("=");
                        if (keyValue.length > 0) {
                            String propertyName = keyValue[0].trim();
                            if (!propertyName.isEmpty()) {
                                properties.add(propertyName);
                            }
                        }
                    }
                }
            } catch (Exception ex) {
                plugin.getLogger().warning("Failed to parse block properties: " + ex.getMessage());
            }
        }
        return properties;
    }

    private void changePropertyValue(Player player, Block block, BlockData blockData, String property) {
        try {
            // Создаем новый BlockData с измененным свойством
            String currentData = blockData.getAsString();
            String newData = cycleBlockDataProperty(currentData, property);

            BlockData newBlockData = Bukkit.createBlockData(newData);

            // Устанавливаем новый BlockData
            block.setBlockData(newBlockData);

            // Только звук - без частиц
            player.playSound(block.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1.0f, 1.5f);

            player.sendActionBar(ChatColor.YELLOW + "Свойство '" + property + "' изменено");

        } catch (Exception e) {
            player.sendActionBar(ChatColor.RED + "Не удалось изменить свойство: " + e.getMessage());
            plugin.getLogger().warning("Error changing block property: " + e.getMessage());
        }
    }

    // Циклическое изменение свойства блока
    private String cycleBlockDataProperty(String blockData, String property) {
        if (!blockData.contains("[")) {
            return blockData; // Блок без свойств
        }

        try {
            // Парсим текущие свойства
            String propertiesPart = blockData.substring(blockData.indexOf('[') + 1, blockData.indexOf(']'));
            Map<String, String> properties = new HashMap<>();

            for (String pair : propertiesPart.split(",")) {
                String[] keyValue = pair.split("=");
                if (keyValue.length == 2) {
                    properties.put(keyValue[0].trim(), keyValue[1].trim());
                }
            }

            // Изменяем нужное свойство
            if (properties.containsKey(property)) {
                String currentValue = properties.get(property);
                String newValue = getNextPropertyValue(property, currentValue);
                properties.put(property, newValue);
            }

            // Собираем обратно
            StringBuilder newProperties = new StringBuilder();
            for (Map.Entry<String, String> entry : properties.entrySet()) {
                if (newProperties.length() > 0) {
                    newProperties.append(",");
                }
                newProperties.append(entry.getKey()).append("=").append(entry.getValue());
            }

            return blockData.substring(0, blockData.indexOf('[') + 1) + newProperties + "]";

        } catch (Exception e) {
            plugin.getLogger().warning("Error cycling property: " + e.getMessage());
            return blockData;
        }
    }

    // Простой цикл значений для common properties
    private String getNextPropertyValue(String property, String currentValue) {
        switch (property.toLowerCase()) {
            case "facing":
                switch (currentValue.toLowerCase()) {
                    case "north": return "east";
                    case "east": return "south";
                    case "south": return "west";
                    case "west": return "north";
                    case "up": return "down";
                    case "down": return "up";
                    default: return "north";
                }
            case "half":
                return currentValue.equalsIgnoreCase("bottom") ? "top" : "bottom";
            case "shape":
                switch (currentValue.toLowerCase()) {
                    case "straight": return "inner_left";
                    case "inner_left": return "inner_right";
                    case "inner_right": return "outer_left";
                    case "outer_left": return "outer_right";
                    case "outer_right": return "straight";
                    default: return "straight";
                }
            case "type":
                switch (currentValue.toLowerCase()) {
                    case "top": return "bottom";
                    case "bottom": return "double";
                    case "double": return "top";
                    default: return "top";
                }
            case "axis":
                switch (currentValue.toLowerCase()) {
                    case "x": return "y";
                    case "y": return "z";
                    case "z": return "x";
                    default: return "x";
                }
            case "face":
                switch (currentValue.toLowerCase()) {
                    case "floor": return "wall";
                    case "wall": return "ceiling";
                    case "ceiling": return "floor";
                    default: return "floor";
                }
            case "hinge":
                return currentValue.equalsIgnoreCase("left") ? "right" : "left";
            case "orientation":
                switch (currentValue.toLowerCase()) {
                    case "down_east": return "down_north";
                    case "down_north": return "down_south";
                    case "down_south": return "down_west";
                    case "down_west": return "up_east";
                    case "up_east": return "up_north";
                    case "up_north": return "up_south";
                    case "up_south": return "up_west";
                    case "up_west": return "down_east";
                    default: return "down_east";
                }
            case "mode":
                switch (currentValue.toLowerCase()) {
                    case "compare": return "subtract";
                    case "subtract": return "compare";
                    default: return "compare";
                }
            case "instrument":
                switch (currentValue.toLowerCase()) {
                    case "harp": return "basedrum";
                    case "basedrum": return "snare";
                    case "snare": return "hat";
                    case "hat": return "bass";
                    case "bass": return "flute";
                    case "flute": return "bell";
                    case "bell": return "guitar";
                    case "guitar": return "chime";
                    case "chime": return "xylophone";
                    case "xylophone": return "iron_xylophone";
                    case "iron_xylophone": return "cow_bell";
                    case "cow_bell": return "didgeridoo";
                    case "didgeridoo": return "bit";
                    case "bit": return "banjo";
                    case "banjo": return "pling";
                    case "pling": return "harp";
                    default: return "harp";
                }
            case "open":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "powered":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "lit":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "waterlogged":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "enabled":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "extended":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "triggered":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "conditional":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "in_wall":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "eye":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "hanging":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "attached":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "disarmed":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "locked":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "has_record":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "has_bottle_0":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "has_bottle_1":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "has_bottle_2":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "berries":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "bloom":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "can_summon":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "shrieking":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_0_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_1_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_2_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_3_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_4_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "slot_5_occupied":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "persistent":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            case "leaves":
                return currentValue.equalsIgnoreCase("true") ? "false" : "true";
            default:
                // Для неизвестных свойств просто переключаем true/false или числа
                if (currentValue.equalsIgnoreCase("true")) return "false";
                if (currentValue.equalsIgnoreCase("false")) return "true";
                try {
                    int num = Integer.parseInt(currentValue);
                    return String.valueOf(num + 1);
                } catch (NumberFormatException e) {
                    return currentValue;
                }
        }
    }

    private boolean isOnCooldown(Player player) {
        long currentTime = System.currentTimeMillis();
        Long lastUse = cooldowns.get(player.getUniqueId());

        if (lastUse != null && currentTime - lastUse < 500) { // 500ms cooldown
            return true;
        }
        cooldowns.put(player.getUniqueId(), currentTime);
        return false;
    }

    private void setCooldown(Player player) {
        cooldowns.put(player.getUniqueId(), System.currentTimeMillis());
    }

    private void sendCancelMessage(Player player, String messageKey) {
        if (sendMessage) {
            BaseComponent message = new TextComponent(ChatColor.RED + ConfigManager.getStringByKey("Interaction_cancellation_messages." + messageKey, player));
            if (isActionbar) {
                player.sendActionBar(message);
            } else {
                player.sendMessage(message);
            }
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        String world_name = block.getWorld().getName();

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        ItemStack offHand = player.getInventory().getItemInOffHand();

        boolean hasDebugStick = (mainHand.getType() == Material.DEBUG_STICK) ||
                (offHand.getType() == Material.DEBUG_STICK);

        if (hasDebugStick) {
            if ((player.getGameMode().equals(GameMode.CREATIVE) && BypassInCreative) ||
                    player.hasPermission("debugstick.bypass")) return;

            if (BlackList.contains(block.getType().name())) {
                event.setCancelled(true);
                sendCancelMessage(player, "messageBlock");
            } else if (PreventWaterInWorld.contains(world_name) && isWaterlogged(block)) {
                event.setCancelled(true);
                sendCancelMessage(player, "messageState");
            }
        }
    }

    public boolean isWaterlogged(Block block) {
        return block.getBlockData() instanceof Waterlogged &&
                ((Waterlogged) block.getBlockData()).isWaterlogged();
    }
}