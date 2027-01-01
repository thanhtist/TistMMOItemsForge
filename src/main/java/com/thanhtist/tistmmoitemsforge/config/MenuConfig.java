package com.thanhtist.tistmmoitemsforge.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Parses and validates a DeluxeMenus-style menu YAML file (menus/upgrade.yml, socket.yml, gemstone.yml).
 */
public final class MenuConfig {

    private final String fileName;
    private final String title;
    private final int size;
    private final Map<String, Integer> singleSlots;
    private final Map<String, List<Integer>> multiSlots;
    private final MenuButtonConfig filler;
    private final Map<String, MenuButtonConfig> buttons;
    private final List<MenuButtonConfig> decorations;

    private MenuConfig(
            String fileName,
            String title,
            int size,
            Map<String, Integer> singleSlots,
            Map<String, List<Integer>> multiSlots,
            MenuButtonConfig filler,
            Map<String, MenuButtonConfig> buttons,
            List<MenuButtonConfig> decorations
    ) {
        this.fileName = fileName;
        this.title = title;
        this.size = size;
        this.singleSlots = Collections.unmodifiableMap(singleSlots);
        this.multiSlots = Collections.unmodifiableMap(multiSlots);
        this.filler = filler;
        this.buttons = Collections.unmodifiableMap(buttons);
        this.decorations = Collections.unmodifiableList(decorations);
    }

    public static MenuConfig load(String fileName, YamlConfiguration yaml, Logger logger) {
        ConfigurationSection menuSec = yaml.getConfigurationSection("menu");
        if (menuSec == null) {
            logger.warning("Missing 'menu' root section in " + fileName + ", using fallback defaults.");
            return new MenuConfig(fileName, "&8Forge Menu", 54, Map.of(), Map.of(), null, Map.of(), List.of());
        }

        String title = menuSec.getString("title", "&8TistMMOItemsForge");
        int rawSize = menuSec.getInt("size", 54);
        int size = normalizeSize(rawSize, fileName, logger);

        Map<String, Integer> singleSlots = new HashMap<>();
        Map<String, List<Integer>> multiSlots = new HashMap<>();
        ConfigurationSection slotsSec = menuSec.getConfigurationSection("slots");
        if (slotsSec != null) {
            for (String key : slotsSec.getKeys(false)) {
                String lower = key.toLowerCase(Locale.ROOT);
                if (slotsSec.isList(key)) {
                    List<Integer> rawList = slotsSec.getIntegerList(key);
                    List<Integer> valid = new ArrayList<>();
                    for (int slot : rawList) {
                        if (slot >= 0 && slot < size) {
                            valid.add(slot);
                        } else {
                            logger.warning("Out-of-bounds slot " + slot + " in " + fileName + " -> menu.slots." + key + " (size=" + size + ")");
                        }
                    }
                    multiSlots.put(lower, Collections.unmodifiableList(valid));
                } else {
                    int slot = slotsSec.getInt(key, -1);
                    if (slot >= size) {
                        logger.warning("Out-of-bounds slot " + slot + " in " + fileName + " -> menu.slots." + key + " (size=" + size + ")");
                        slot = -1;
                    }
                    singleSlots.put(lower, slot);
                }
            }
        }

        MenuButtonConfig filler = null;
        ConfigurationSection fillerSec = menuSec.getConfigurationSection("filler");
        if (fillerSec != null) {
            filler = parseButton(fillerSec, size, fileName, "filler", logger);
        }

        Map<String, MenuButtonConfig> buttons = new HashMap<>();
        ConfigurationSection buttonsSec = menuSec.getConfigurationSection("buttons");
        if (buttonsSec != null) {
            for (String key : buttonsSec.getKeys(false)) {
                ConfigurationSection btnSec = buttonsSec.getConfigurationSection(key);
                if (btnSec != null) {
                    buttons.put(key.toLowerCase(Locale.ROOT), parseButton(btnSec, size, fileName, "buttons." + key, logger));
                }
            }
        }

        List<MenuButtonConfig> decorations = new ArrayList<>();
        ConfigurationSection decoSec = menuSec.getConfigurationSection("decorations");
        if (decoSec != null) {
            for (String key : decoSec.getKeys(false)) {
                ConfigurationSection itemSec = decoSec.getConfigurationSection(key);
                if (itemSec != null) {
                    decorations.add(parseButton(itemSec, size, fileName, "decorations." + key, logger));
                }
            }
        }

        return new MenuConfig(fileName, title, size, singleSlots, multiSlots, filler, buttons, decorations);
    }

    private static int normalizeSize(int rawSize, String fileName, Logger logger) {
        if (rawSize >= 9 && rawSize <= 54 && rawSize % 9 == 0) {
            return rawSize;
        }
        logger.warning("Invalid menu.size=" + rawSize + " in " + fileName + " (must be multiple of 9 between 9 and 54). Defaulting to 54.");
        return 54;
    }

    private static MenuButtonConfig parseButton(ConfigurationSection sec, int menuSize, String fileName, String path, Logger logger) {
        boolean enabled = sec.getBoolean("enabled", true);
        List<Integer> slots = new ArrayList<>();
        if (sec.isList("slots")) {
            for (int slot : sec.getIntegerList("slots")) {
                if (slot >= 0 && slot < menuSize) {
                    slots.add(slot);
                } else {
                    logger.warning("Out-of-bounds slot " + slot + " in " + fileName + " -> menu." + path);
                }
            }
        } else if (sec.contains("slot")) {
            int slot = sec.getInt("slot", -1);
            if (slot >= 0 && slot < menuSize) {
                slots.add(slot);
            }
        }
        String material = sec.getString("material", "STONE");
        int cmd = sec.getInt("custom-model-data", 0);
        int amount = sec.getInt("amount", 1);
        boolean glow = sec.getBoolean("glow", false);
        boolean hideTooltip = sec.getBoolean("hide-tooltip", false);
        String name = sec.getString("name", "");
        List<String> lore = sec.getStringList("lore");
        return new MenuButtonConfig(enabled, slots, material, cmd, amount, glow, hideTooltip, name, lore);
    }

    public String getFileName() {
        return fileName;
    }

    public String getTitle() {
        return title;
    }

    public int getSize() {
        return size;
    }

    public int getSlot(String key) {
        return singleSlots.getOrDefault(key.toLowerCase(Locale.ROOT), -1);
    }

    public List<Integer> getSlotList(String key) {
        return multiSlots.getOrDefault(key.toLowerCase(Locale.ROOT), Collections.emptyList());
    }

    public MenuButtonConfig getFiller() {
        return filler;
    }

    public MenuButtonConfig getButton(String key) {
        return buttons.get(key.toLowerCase(Locale.ROOT));
    }

    public List<MenuButtonConfig> getDecorations() {
        return decorations;
    }
}
