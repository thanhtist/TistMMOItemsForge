package com.thanhtist.tistmmoitemsforge.config;

import com.thanhtist.tistmmoitemsforge.economy.EconomyProviderType;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import com.thanhtist.tistmmoitemsforge.util.EffectUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Central configuration loader and validator for all plugin YAML files.
 */
public final class ConfigManager {

    public enum TemplateMode {
        STRICT,
        FALLBACK
    }

    public enum UnsocketMode {
        DESCENDING,
        SELECT
    }

    public record UpgradeLevelSpec(double successChance, int materialAmountOverride) {
    }

    public record AnimationIconSpec(
            String material,
            int customModelData,
            String name,
            List<String> lore,
            boolean glow,
            boolean hideTooltip
    ) {
        public AnimationIconSpec {
            material = material == null || material.isBlank() ? "BLACK_STAINED_GLASS_PANE" : material.trim();
            customModelData = Math.max(0, customModelData);
            name = name == null ? " " : name;
            lore = lore == null ? Collections.emptyList() : List.copyOf(lore);
        }
    }

    public record AnimationFeatureConfig(
            boolean enabled,
            int durationTicks,
            int stepIntervalTicks,
            int resultDisplayTicks,
            AnimationIconSpec background,
            AnimationIconSpec charging,
            AnimationIconSpec chargingAccent,
            AnimationIconSpec success,
            AnimationIconSpec successAccent,
            AnimationIconSpec fail,
            AnimationIconSpec failAccent
    ) {
    }

    private final JavaPlugin plugin;
    private final EffectUtil effectUtil;

    // General & Economy
    private boolean debug;
    private long confirmCooldownMs;
    private boolean validateMmoItemsOnLoad;
    private final Map<ForgeMenuType, List<String>> customGuiCommands = new EnumMap<>(ForgeMenuType.class);
    private boolean economyEnabled;
    private EconomyProviderType defaultEconomyProvider = EconomyProviderType.VAULT;
    private String vaultFormat = "#,###";
    private String vaultSuffix = " Bạc";
    private String playerPointsFormat = "#,###";
    private String playerPointsSuffix = " Xu";

    // Animations
    private boolean animationMasterEnabled;
    private AnimationFeatureConfig upgradeAnimConfig;
    private AnimationFeatureConfig socketAnimConfig;
    private AnimationFeatureConfig gemstoneAnimConfig;
    private AnimationFeatureConfig unsocketAnimConfig;

    // Upgrade config
    private int upgradeMaxLevel;
    private int upgradeMinLevel;
    private TemplateMode upgradeTemplateMode = TemplateMode.STRICT;
    private final Set<String> upgradeFallbackBlockedTypes = new HashSet<>();
    private String upgradeFallbackDefaultTemplate = "";
    private final Map<String, String> upgradeFallbackTemplatesByType = new HashMap<>();
    private boolean upgradeEconomyEnabled;
    private EconomyProviderType upgradeEconomyProvider = EconomyProviderType.VAULT;
    private double upgradeDefaultCost;
    private final Map<Integer, Double> upgradeCosts = new HashMap<>();
    private double upgradeDefaultChance;
    private final Map<Integer, UpgradeLevelSpec> upgradeLevels = new HashMap<>();
    private final Map<String, MMOItemRef> upgradeMaterials = new LinkedHashMap<>();
    private final Map<String, Map<String, MMOItemRef>> upgradeMaterialsByType = new HashMap<>();
    private final Map<String, MMOItemRef> luckyStones = new LinkedHashMap<>();
    private final Map<String, MMOItemRef> protectionScrolls = new LinkedHashMap<>();
    private boolean luckyStoneEnabled;
    private double luckyStoneDefaultBonus;
    private double luckyStoneMaxChance;
    private boolean luckyStoneConsumeOnFail;
    private boolean protectionEnabled;
    private boolean protectionPreventDowngrade;
    private boolean protectionConsumeOnFail;
    private boolean protectionConsumeOnSuccess;
    private boolean downgradeEnabled;
    private final Set<Integer> downgradeLevels = new HashSet<>();
    private int downgradeAmount;

    // Socket config
    private int socketMaxSockets;
    private String socketDefaultColor;
    private final Set<String> socketAllowedTypes = new HashSet<>();
    private final Set<String> socketBlockedTypes = new HashSet<>();
    private double socketDefaultChance;
    private final Map<Integer, Double> socketChances = new HashMap<>();
    private boolean socketMaterialEnabled;
    private boolean socketMaterialConsumeOnFail;
    private final Map<String, MMOItemRef> socketMaterials = new LinkedHashMap<>();
    private boolean socketEconomyEnabled;
    private EconomyProviderType socketEconomyProvider = EconomyProviderType.VAULT;
    private double socketDefaultCost;
    private final Map<Integer, Double> socketCosts = new HashMap<>();

    // Gemstone config
    private boolean gemstoneAutoSelectSocket;
    private boolean gemstoneEconomyEnabled;
    private EconomyProviderType gemstoneEconomyProvider = EconomyProviderType.VAULT;
    private double gemstoneCost;

    // Unsocket config
    private UnsocketMode unsocketMode = UnsocketMode.SELECT;
    private boolean unsocketReturnGem = true;
    private boolean unsocketAutoSelectGem = true;
    private double unsocketSuccessChance = 100.0;
    private boolean unsocketDestroyGemOnFail = false;
    private boolean unsocketMaterialEnabled = false;
    private boolean unsocketMaterialConsumeOnFail = true;
    private final Map<String, MMOItemRef> unsocketMaterials = new LinkedHashMap<>();
    private boolean unsocketEconomyEnabled = true;
    private EconomyProviderType unsocketEconomyProvider = EconomyProviderType.VAULT;
    private double unsocketCost = 15000.0;

    // Menus
    private MenuConfig upgradeMenuConfig;
    private MenuConfig socketMenuConfig;
    private MenuConfig gemstoneMenuConfig;
    private MenuConfig unsocketMenuConfig;

    public ConfigManager(JavaPlugin plugin, EffectUtil effectUtil) {
        this.plugin = plugin;
        this.effectUtil = effectUtil;
    }

    public void reload(MMOItemsHook mmoItemsHook) {
        saveDefaultIfMissing("config.yml");
        saveDefaultIfMissing("messages.yml");
        saveDefaultIfMissing("upgrades.yml");
        saveDefaultIfMissing("socket.yml");
        saveDefaultIfMissing("gemstone.yml");
        saveDefaultIfMissing("unsocket.yml");
        saveDefaultIfMissing("menus/upgrade.yml");
        saveDefaultIfMissing("menus/socket.yml");
        saveDefaultIfMissing("menus/gemstone.yml");
        saveDefaultIfMissing("menus/unsocket.yml");

        YamlConfiguration mainYaml = loadYaml("config.yml");
        YamlConfiguration upgradesYaml = loadYaml("upgrades.yml");
        YamlConfiguration socketYaml = loadYaml("socket.yml");
        YamlConfiguration gemstoneYaml = loadYaml("gemstone.yml");
        YamlConfiguration unsocketYaml = loadYaml("unsocket.yml");
        YamlConfiguration upgradeMenuYaml = loadYaml("menus/upgrade.yml");
        YamlConfiguration socketMenuYaml = loadYaml("menus/socket.yml");
        YamlConfiguration gemstoneMenuYaml = loadYaml("menus/gemstone.yml");
        YamlConfiguration unsocketMenuYaml = loadYaml("menus/unsocket.yml");

        loadMainConfig(mainYaml);
        loadUpgradesConfig(upgradesYaml);
        loadSocketConfig(socketYaml);
        loadGemstoneConfig(gemstoneYaml);
        loadUnsocketConfig(unsocketYaml);

        Logger logger = plugin.getLogger();
        this.upgradeMenuConfig = MenuConfig.load("menus/upgrade.yml", upgradeMenuYaml, logger);
        this.socketMenuConfig = MenuConfig.load("menus/socket.yml", socketMenuYaml, logger);
        this.gemstoneMenuConfig = MenuConfig.load("menus/gemstone.yml", gemstoneMenuYaml, logger);
        this.unsocketMenuConfig = MenuConfig.load("menus/unsocket.yml", unsocketMenuYaml, logger);

        if (validateMmoItemsOnLoad && mmoItemsHook != null && mmoItemsHook.isReady()) {
            validateConfiguredMMOItems(mmoItemsHook);
        }
    }

    private void saveDefaultIfMissing(String resourcePath) {
        File target = new File(plugin.getDataFolder(), resourcePath);
        if (!target.exists()) {
            if (target.getParentFile() != null && !target.getParentFile().exists()) {
                target.getParentFile().mkdirs();
            }
            plugin.saveResource(resourcePath, false);
        }
    }

    private YamlConfiguration loadYaml(String relativePath) {
        File file = new File(plugin.getDataFolder(), relativePath);
        return YamlConfiguration.loadConfiguration(file);
    }

    private void loadMainConfig(YamlConfiguration yaml) {
        this.debug = yaml.getBoolean("general.debug", false);
        this.confirmCooldownMs = Math.max(100L, yaml.getLong("general.confirm-cooldown-ms", 800L));
        this.validateMmoItemsOnLoad = yaml.getBoolean("general.validate-mmoitems-on-load", true);

        this.customGuiCommands.clear();
        this.customGuiCommands.put(ForgeMenuType.UPGRADE, readCommandList(yaml, "commands.upgrade"));
        this.customGuiCommands.put(ForgeMenuType.SOCKET, readCommandList(yaml, "commands.socket"));
        this.customGuiCommands.put(ForgeMenuType.GEMSTONE, readCommandList(yaml, "commands.gemstone"));
        this.customGuiCommands.put(ForgeMenuType.UNSOCKET, readCommandList(yaml, "commands.unsocket"));

        this.economyEnabled = yaml.getBoolean("economy.enabled", true);
        this.defaultEconomyProvider = EconomyProviderType.parse(yaml.getString("economy.provider", "VAULT"), EconomyProviderType.VAULT);
        String legacyFormat = yaml.getString("economy.format", "#,###");
        String legacySuffix = yaml.getString("economy.currency-suffix", " Xu");
        this.vaultFormat = yaml.getString("economy.providers.vault.format", legacyFormat);
        this.vaultSuffix = yaml.getString("economy.providers.vault.suffix", legacySuffix);
        this.playerPointsFormat = yaml.getString("economy.providers.playerpoints.format", legacyFormat);
        this.playerPointsSuffix = yaml.getString("economy.providers.playerpoints.suffix", " Points");

        this.animationMasterEnabled = yaml.getBoolean("animation.enabled", true);
        this.upgradeAnimConfig = parseOrbitalAnimConfig(yaml.getConfigurationSection("animation.upgrade"),
                "ORANGE_STAINED_GLASS_PANE", "&e✦ Đang Rèn... ✦",
                "YELLOW_STAINED_GLASS_PANE", "&6&l⚡ Tụ Lực ⚡",
                "LIME_STAINED_GLASS_PANE", "&a&l✔ THÀNH CÔNG!",
                "EMERALD", "&a&l✦ THÀNH CÔNG! ✦",
                "RED_STAINED_GLASS_PANE", "&c&l✖ THẤT BẠI",
                "GRAY_STAINED_GLASS_PANE", "&8...");
        this.socketAnimConfig = parseOrbitalAnimConfig(yaml.getConfigurationSection("animation.socket"),
                "LIGHT_BLUE_STAINED_GLASS_PANE", "&b✦ Đang Đục Lỗ... ✦",
                "CYAN_STAINED_GLASS_PANE", "&3&l⚡ Tụ Lực ⚡",
                "LIME_STAINED_GLASS_PANE", "&a&l✔ THÀNH CÔNG!",
                "AMETHYST_SHARD", "&a&l✦ THÀNH CÔNG! ✦",
                "RED_STAINED_GLASS_PANE", "&c&l✖ THẤT BẠI",
                "GRAY_STAINED_GLASS_PANE", "&8...");
        this.gemstoneAnimConfig = parseGemAnimConfig(yaml.getConfigurationSection("animation.gemstone"));
        this.unsocketAnimConfig = parseUnsocketAnimConfig(yaml.getConfigurationSection("animation.unsocket"));

        effectUtil.load(yaml.getConfigurationSection("sounds"), yaml.getConfigurationSection("particles"));
    }

    private AnimationFeatureConfig parseOrbitalAnimConfig(
            ConfigurationSection sec,
            String defChargeMat, String defChargeName,
            String defChargeAccMat, String defChargeAccName,
            String defSuccMat, String defSuccName,
            String defSuccAccMat, String defSuccAccName,
            String defFailMat, String defFailName,
            String defFailAccMat, String defFailAccName
    ) {
        if (sec == null) {
            return new AnimationFeatureConfig(true, 36, 2, 22,
                    new AnimationIconSpec("BLACK_STAINED_GLASS_PANE", 0, " ", List.of(), false, false),
                    new AnimationIconSpec(defChargeMat, 0, defChargeName, List.of(), false, false),
                    new AnimationIconSpec(defChargeAccMat, 0, defChargeAccName, List.of(), true, false),
                    new AnimationIconSpec(defSuccMat, 0, defSuccName, List.of(), true, false),
                    new AnimationIconSpec(defSuccAccMat, 0, defSuccAccName, List.of(), true, false),
                    new AnimationIconSpec(defFailMat, 0, defFailName, List.of(), false, false),
                    new AnimationIconSpec(defFailAccMat, 0, defFailAccName, List.of(), false, false));
        }
        return new AnimationFeatureConfig(
                sec.getBoolean("enabled", true),
                Math.max(4, sec.getInt("duration-ticks", 36)),
                Math.max(1, sec.getInt("step-interval-ticks", 2)),
                Math.max(4, sec.getInt("result-display-ticks", 22)),
                parseAnimIcon(sec, "background", "BLACK_STAINED_GLASS_PANE", " ", false, false),
                parseAnimIcon(sec, "charging", defChargeMat, defChargeName, false, false),
                parseAnimIcon(sec, "charging-accent", defChargeAccMat, defChargeAccName, true, false),
                parseAnimIcon(sec, "success", defSuccMat, defSuccName, true, false),
                parseAnimIcon(sec, "success-accent", defSuccAccMat, defSuccAccName, true, false),
                parseAnimIcon(sec, "fail", defFailMat, defFailName, false, false),
                parseAnimIcon(sec, "fail-accent", defFailAccMat, defFailAccName, false, false)
        );
    }

    private AnimationFeatureConfig parseGemAnimConfig(ConfigurationSection sec) {
        if (sec == null) {
            return new AnimationFeatureConfig(true, 24, 2, 20,
                    new AnimationIconSpec("BLACK_STAINED_GLASS_PANE", 0, " ", List.of(), false, false),
                    new AnimationIconSpec("MAGENTA_STAINED_GLASS_PANE", 0, "&d&l⚡ Truyền Năng Lượng Ngọc ⚡", List.of(), true, false),
                    new AnimationIconSpec("PURPLE_STAINED_GLASS_PANE", 0, "&5✦", List.of(), false, false),
                    new AnimationIconSpec("LIME_STAINED_GLASS_PANE", 0, "&a&l✔ HOÀN TẤT!", List.of(), true, false),
                    new AnimationIconSpec("EMERALD", 0, "&a&l✦ ĐÃ KHẢM NGỌC! ✦", List.of(), true, false),
                    new AnimationIconSpec("RED_STAINED_GLASS_PANE", 0, "&c&l✖ THẤT BẠI", List.of(), false, false),
                    new AnimationIconSpec("GRAY_STAINED_GLASS_PANE", 0, "&8...", List.of(), false, false));
        }
        return new AnimationFeatureConfig(
                sec.getBoolean("enabled", true),
                Math.max(4, sec.getInt("duration-ticks", 24)),
                Math.max(1, sec.getInt("step-interval-ticks", 2)),
                Math.max(4, sec.getInt("result-display-ticks", 20)),
                parseAnimIcon(sec, "background", "BLACK_STAINED_GLASS_PANE", " ", false, false),
                parseAnimIcon(sec, "energy", "MAGENTA_STAINED_GLASS_PANE", "&d&l⚡ Truyền Năng Lượng Ngọc ⚡", true, false),
                parseAnimIcon(sec, "energy-trail", "PURPLE_STAINED_GLASS_PANE", "&5✦", false, false),
                parseAnimIcon(sec, "success", "LIME_STAINED_GLASS_PANE", "&a&l✔ HOÀN TẤT!", true, false),
                parseAnimIcon(sec, "success-socket", "EMERALD", "&a&l✦ ĐÃ KHẢM NGỌC! ✦", true, false),
                parseAnimIcon(sec, "fail", "RED_STAINED_GLASS_PANE", "&c&l✖ THẤT BẠI", false, false),
                parseAnimIcon(sec, "fail-accent", "GRAY_STAINED_GLASS_PANE", "&8...", false, false)
        );
    }

    private AnimationFeatureConfig parseUnsocketAnimConfig(ConfigurationSection sec) {
        if (sec == null) {
            return new AnimationFeatureConfig(true, 24, 2, 20,
                    new AnimationIconSpec("BLACK_STAINED_GLASS_PANE", 0, " ", List.of(), false, false),
                    new AnimationIconSpec("ORANGE_STAINED_GLASS_PANE", 0, "&6&l⚡ Đang Tách Ngọc... ⚡", List.of(), true, false),
                    new AnimationIconSpec("YELLOW_STAINED_GLASS_PANE", 0, "&e✦", List.of(), false, false),
                    new AnimationIconSpec("LIME_STAINED_GLASS_PANE", 0, "&a&l✔ ĐÃ GỠ NGỌC!", List.of(), true, false),
                    new AnimationIconSpec("LIGHT_GRAY_STAINED_GLASS_PANE", 0, "&a◇ Ô Ngọc Trống", List.of(), true, false),
                    new AnimationIconSpec("RED_STAINED_GLASS_PANE", 0, "&c&l✖ GỠ NGỌC THẤT BẠI", List.of(), false, false),
                    new AnimationIconSpec("GRAY_STAINED_GLASS_PANE", 0, "&8...", List.of(), false, false));
        }
        return new AnimationFeatureConfig(
                sec.getBoolean("enabled", true),
                Math.max(4, sec.getInt("duration-ticks", 24)),
                Math.max(1, sec.getInt("step-interval-ticks", 2)),
                Math.max(4, sec.getInt("result-display-ticks", 20)),
                parseAnimIcon(sec, "background", "BLACK_STAINED_GLASS_PANE", " ", false, false),
                parseAnimIcon(sec, "energy", "ORANGE_STAINED_GLASS_PANE", "&6&l⚡ Đang Tách Ngọc... ⚡", true, false),
                parseAnimIcon(sec, "energy-trail", "YELLOW_STAINED_GLASS_PANE", "&e✦", false, false),
                parseAnimIcon(sec, "success", "LIME_STAINED_GLASS_PANE", "&a&l✔ ĐÃ GỠ NGỌC!", true, false),
                parseAnimIcon(sec, "success-socket", "LIGHT_GRAY_STAINED_GLASS_PANE", "&a◇ Ô Ngọc Trống", true, false),
                parseAnimIcon(sec, "fail", "RED_STAINED_GLASS_PANE", "&c&l✖ GỠ NGỌC THẤT BẠI", false, false),
                parseAnimIcon(sec, "fail-accent", "GRAY_STAINED_GLASS_PANE", "&8...", false, false)
        );
    }

    /**
     * Supports both nested section format (`charging: { material, custom-model-data, name, lore, glow, hide-tooltip }`)
     * AND flat prefix keys (`charging-material`, `charging-custom-model-data`, `charging-name`, `charging-lore`, `charging-glow`, `charging-hide-tooltip`).
     */
    private AnimationIconSpec parseAnimIcon(
            ConfigurationSection parent,
            String key,
            String defMat,
            String defName,
            boolean defGlow,
            boolean defHideTooltip
    ) {
        ConfigurationSection sub = parent.getConfigurationSection(key);
        if (sub != null) {
            return new AnimationIconSpec(
                    sub.getString("material", defMat),
                    sub.getInt("custom-model-data", 0),
                    sub.getString("name", defName),
                    sub.getStringList("lore"),
                    sub.getBoolean("glow", defGlow),
                    sub.getBoolean("hide-tooltip", defHideTooltip)
            );
        }
        return new AnimationIconSpec(
                parent.getString(key + "-material", defMat),
                parent.getInt(key + "-custom-model-data", 0),
                parent.getString(key + "-name", defName),
                parent.getStringList(key + "-lore"),
                parent.getBoolean(key + "-glow", defGlow),
                parent.getBoolean(key + "-hide-tooltip", defHideTooltip)
        );
    }

    private void loadUpgradesConfig(YamlConfiguration yaml) {
        this.upgradeMaxLevel = Math.max(1, yaml.getInt("upgrade.max-level", 15));
        this.upgradeMinLevel = Math.max(0, yaml.getInt("upgrade.min-level", 0));

        String rawMode = yaml.getString("upgrade.template-mode", "STRICT");
        this.upgradeTemplateMode = "FALLBACK".equalsIgnoreCase(rawMode != null ? rawMode.trim() : "")
                ? TemplateMode.FALLBACK
                : TemplateMode.STRICT;

        this.upgradeFallbackBlockedTypes.clear();
        for (String t : yaml.getStringList("upgrade.fallback-templates.blocked-types")) {
            if (t != null && !t.isBlank()) {
                upgradeFallbackBlockedTypes.add(t.trim().toUpperCase(Locale.ROOT));
            }
        }
        this.upgradeFallbackDefaultTemplate = yaml.getString("upgrade.fallback-templates.default", "").trim();
        this.upgradeFallbackTemplatesByType.clear();
        ConfigurationSection byTypeSec = yaml.getConfigurationSection("upgrade.fallback-templates.by-type");
        if (byTypeSec != null) {
            for (String typeKey : byTypeSec.getKeys(false)) {
                String tpl = byTypeSec.getString(typeKey, "").trim();
                if (!tpl.isEmpty()) {
                    upgradeFallbackTemplatesByType.put(typeKey.trim().toUpperCase(Locale.ROOT), tpl);
                }
            }
        }

        this.upgradeEconomyEnabled = yaml.getBoolean("upgrade.economy.enabled", true);
        this.upgradeEconomyProvider = EconomyProviderType.parse(
                yaml.getString("upgrade.economy.provider", ""), defaultEconomyProvider);
        this.upgradeDefaultCost = Math.max(0.0, yaml.getDouble("upgrade.economy.default-cost", 10000.0));
        this.upgradeCosts.clear();
        ConfigurationSection costsSec = yaml.getConfigurationSection("upgrade.economy.costs");
        if (costsSec != null) {
            for (String key : costsSec.getKeys(false)) {
                try {
                    int lvl = Integer.parseInt(key);
                    upgradeCosts.put(lvl, Math.max(0.0, costsSec.getDouble(key, upgradeDefaultCost)));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid level key '" + key + "' in upgrades.yml -> upgrade.economy.costs");
                }
            }
        }

        this.upgradeDefaultChance = clampChance(yaml.getDouble("upgrade.default-success-chance", 50.0));
        this.upgradeLevels.clear();
        ConfigurationSection levelsSec = yaml.getConfigurationSection("upgrade.levels");
        if (levelsSec != null) {
            for (String key : levelsSec.getKeys(false)) {
                try {
                    int lvl = Integer.parseInt(key);
                    ConfigurationSection lvlSec = levelsSec.getConfigurationSection(key);
                    if (lvlSec != null) {
                        double chance = clampChance(lvlSec.getDouble("success-chance", upgradeDefaultChance));
                        int matAmt = lvlSec.getInt("material-amount", -1);
                        upgradeLevels.put(lvl, new UpgradeLevelSpec(chance, matAmt));
                        if (lvlSec.contains("cost") && !upgradeCosts.containsKey(lvl)) {
                            upgradeCosts.put(lvl, Math.max(0.0, lvlSec.getDouble("cost", upgradeDefaultCost)));
                        }
                    }
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid level key '" + key + "' in upgrades.yml -> upgrade.levels");
                }
            }
        }

        this.luckyStoneEnabled = yaml.getBoolean("lucky-stone.enabled", true);
        this.luckyStoneDefaultBonus = Math.max(0.0, yaml.getDouble("lucky-stone.bonus-chance", 10.0));
        this.luckyStoneMaxChance = clampChance(yaml.getDouble("lucky-stone.max-chance", 100.0));
        this.luckyStoneConsumeOnFail = yaml.getBoolean("lucky-stone.consume-on-fail", true);

        this.protectionEnabled = yaml.getBoolean("protection-scroll.enabled", true);
        this.protectionPreventDowngrade = yaml.getBoolean("protection-scroll.prevent-downgrade", true);
        this.protectionConsumeOnFail = yaml.getBoolean("protection-scroll.consume-on-fail", true);
        this.protectionConsumeOnSuccess = yaml.getBoolean("protection-scroll.consume-on-success", false);

        this.downgradeEnabled = yaml.getBoolean("downgrade.enabled", true);
        this.downgradeLevels.clear();
        this.downgradeLevels.addAll(yaml.getIntegerList("downgrade.levels"));
        this.downgradeAmount = Math.max(1, yaml.getInt("downgrade.amount", 1));

        this.upgradeMaterials.clear();
        parseItemMap(yaml.getConfigurationSection("materials.upgrade-materials"), upgradeMaterials, 0.0, "upgrades.yml -> materials.upgrade-materials");
        this.upgradeMaterialsByType.clear();
        ConfigurationSection byTypeMatSec = yaml.getConfigurationSection("materials.upgrade-materials-by-type");
        if (byTypeMatSec != null) {
            for (String rawTypeKey : byTypeMatSec.getKeys(false)) {
                ConfigurationSection typeItemsSec = byTypeMatSec.getConfigurationSection(rawTypeKey);
                if (typeItemsSec == null) {
                    continue;
                }
                Map<String, MMOItemRef> parsed = new LinkedHashMap<>();
                parseItemMap(typeItemsSec, parsed, 0.0, "upgrades.yml -> materials.upgrade-materials-by-type." + rawTypeKey);
                if (parsed.isEmpty()) {
                    continue;
                }
                for (String part : rawTypeKey.split(",")) {
                    String normalizedType = part.trim().toUpperCase(Locale.ROOT);
                    if (!normalizedType.isEmpty()) {
                        upgradeMaterialsByType
                                .computeIfAbsent(normalizedType, ignored -> new LinkedHashMap<>())
                                .putAll(parsed);
                    }
                }
            }
        }
        this.luckyStones.clear();
        parseItemMap(yaml.getConfigurationSection("materials.lucky-stones"), luckyStones, luckyStoneDefaultBonus, "upgrades.yml -> materials.lucky-stones");
        this.protectionScrolls.clear();
        parseItemMap(yaml.getConfigurationSection("materials.protection-scrolls"), protectionScrolls, 0.0, "upgrades.yml -> materials.protection-scrolls");
    }

    private void loadSocketConfig(YamlConfiguration yaml) {
        this.socketMaxSockets = Math.max(1, yaml.getInt("socket.max-sockets", 5));
        this.socketDefaultColor = yaml.getString("socket.default-color", "Uncolored");

        this.socketAllowedTypes.clear();
        for (String t : yaml.getStringList("socket.allowed-types")) {
            if (t != null && !t.isBlank()) {
                socketAllowedTypes.add(t.trim().toUpperCase(Locale.ROOT));
            }
        }
        this.socketBlockedTypes.clear();
        for (String t : yaml.getStringList("socket.blocked-types")) {
            if (t != null && !t.isBlank()) {
                socketBlockedTypes.add(t.trim().toUpperCase(Locale.ROOT));
            }
        }

        this.socketDefaultChance = clampChance(yaml.getDouble("socket.default-success-chance", 5.0));
        this.socketChances.clear();
        ConfigurationSection chanceSec = yaml.getConfigurationSection("socket.success-chance");
        if (chanceSec != null) {
            for (String key : chanceSec.getKeys(false)) {
                try {
                    int count = Integer.parseInt(key);
                    socketChances.put(count, clampChance(chanceSec.getDouble(key, socketDefaultChance)));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid socket count key '" + key + "' in socket.yml -> socket.success-chance");
                }
            }
        }

        this.socketMaterialEnabled = yaml.getBoolean("socket.material.enabled", false);
        this.socketMaterialConsumeOnFail = yaml.getBoolean("socket.material.consume-on-fail", true);
        this.socketMaterials.clear();
        parseItemMap(yaml.getConfigurationSection("socket.material.items"), socketMaterials, 0.0, "socket.yml -> socket.material.items");

        this.socketEconomyEnabled = yaml.getBoolean("socket.economy.enabled", true);
        this.socketEconomyProvider = EconomyProviderType.parse(
                yaml.getString("socket.economy.provider", ""), defaultEconomyProvider);
        this.socketDefaultCost = Math.max(0.0, yaml.getDouble("socket.economy.default-cost", 50000.0));
        this.socketCosts.clear();
        ConfigurationSection costsSec = yaml.getConfigurationSection("socket.economy.costs");
        if (costsSec != null) {
            for (String key : costsSec.getKeys(false)) {
                try {
                    int count = Integer.parseInt(key);
                    socketCosts.put(count, Math.max(0.0, costsSec.getDouble(key, socketDefaultCost)));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid socket count key '" + key + "' in socket.yml -> socket.economy.costs");
                }
            }
        }
    }

    private void loadGemstoneConfig(YamlConfiguration yaml) {
        this.gemstoneAutoSelectSocket = yaml.getBoolean("gemstone.auto-select-socket", true);
        this.gemstoneEconomyEnabled = yaml.getBoolean("gemstone.economy.enabled", true);
        this.gemstoneEconomyProvider = EconomyProviderType.parse(
                yaml.getString("gemstone.economy.provider", ""), defaultEconomyProvider);
        this.gemstoneCost = Math.max(0.0, yaml.getDouble("gemstone.economy.cost", 10000.0));
    }

    private void loadUnsocketConfig(YamlConfiguration yaml) {
        String rawMode = yaml.getString("unsocket.mode", "SELECT");
        this.unsocketMode = "DESCENDING".equalsIgnoreCase(rawMode != null ? rawMode.trim() : "")
                ? UnsocketMode.DESCENDING
                : UnsocketMode.SELECT;
        this.unsocketReturnGem = yaml.getBoolean("unsocket.return-gem", true);
        this.unsocketAutoSelectGem = yaml.getBoolean("unsocket.auto-select-gem", true);
        this.unsocketSuccessChance = clampChance(yaml.getDouble("unsocket.success-chance", 100.0));
        this.unsocketDestroyGemOnFail = yaml.getBoolean("unsocket.destroy-gem-on-fail", false);

        this.unsocketMaterialEnabled = yaml.getBoolean("unsocket.material.enabled", false);
        this.unsocketMaterialConsumeOnFail = yaml.getBoolean("unsocket.material.consume-on-fail", true);
        this.unsocketMaterials.clear();
        parseItemMap(yaml.getConfigurationSection("unsocket.material.items"), unsocketMaterials, 0.0, "unsocket.yml -> unsocket.material.items");

        this.unsocketEconomyEnabled = yaml.getBoolean("unsocket.economy.enabled", true);
        this.unsocketEconomyProvider = EconomyProviderType.parse(
                yaml.getString("unsocket.economy.provider", ""), defaultEconomyProvider);
        this.unsocketCost = Math.max(0.0, yaml.getDouble("unsocket.economy.cost", 15000.0));
    }

    private void parseItemMap(ConfigurationSection section, Map<String, MMOItemRef> target, double defaultBonus, String path) {
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection itemSec = section.getConfigurationSection(key);
            if (itemSec == null) {
                continue;
            }
            String type = itemSec.getString("type", "");
            String id = itemSec.getString("id", "");
            if (type.isBlank() || id.isBlank()) {
                plugin.getLogger().warning("Skipping invalid MMOItems entry '" + key + "' in " + path + " (missing type or id).");
                continue;
            }
            int amount = Math.max(1, itemSec.getInt("amount", 1));
            double bonus = Math.max(0.0, itemSec.getDouble("bonus-chance", defaultBonus));
            String displayName = itemSec.getString("display-name", "");
            MMOItemRef ref = new MMOItemRef(key, type, id, amount, bonus, displayName);
            target.put(ref.canonicalKey(), ref);
        }
    }

    private void validateConfiguredMMOItems(MMOItemsHook mmoItemsHook) {
        List<MMOItemRef> allRefs = new ArrayList<>();
        allRefs.addAll(upgradeMaterials.values());
        for (Map<String, MMOItemRef> typeMap : upgradeMaterialsByType.values()) {
            allRefs.addAll(typeMap.values());
        }
        allRefs.addAll(luckyStones.values());
        allRefs.addAll(protectionScrolls.values());
        if (socketMaterialEnabled) {
            allRefs.addAll(socketMaterials.values());
        }
        if (unsocketMaterialEnabled) {
            allRefs.addAll(unsocketMaterials.values());
        }
        for (MMOItemRef ref : allRefs) {
            if (!mmoItemsHook.itemExists(ref)) {
                plugin.getLogger().warning("[Config Validation] MMOItems item not found: " + ref.canonicalKey()
                        + " (config key: '" + ref.key() + "'). Create it in MMOItems (/mi browse) or update config.");
            }
        }

        if (upgradeTemplateMode == TemplateMode.FALLBACK) {
            Set<String> templatesToCheck = new HashSet<>(upgradeFallbackTemplatesByType.values());
            if (!upgradeFallbackDefaultTemplate.isEmpty()) {
                templatesToCheck.add(upgradeFallbackDefaultTemplate);
            }
            for (String tpl : templatesToCheck) {
                if (!mmoItemsHook.templateExists(tpl)) {
                    plugin.getLogger().warning("[Config Validation] MMOItems Upgrade Template not found: '" + tpl
                            + "'. Check /plugins/MMOItems/upgrade-templates.yml or upgrades.yml.");
                }
            }
        }
    }

    private static double clampChance(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static List<String> readCommandList(YamlConfiguration yaml, String path) {
        if (yaml.isList(path)) {
            List<String> out = new ArrayList<>();
            for (String s : yaml.getStringList(path)) {
                if (s != null && !s.isBlank()) {
                    out.add(s.trim());
                }
            }
            return Collections.unmodifiableList(out);
        }
        String single = yaml.getString(path, "");
        if (single != null && !single.isBlank()) {
            return List.of(single.trim());
        }
        return Collections.emptyList();
    }

    // --- Getters ---

    public Map<ForgeMenuType, List<String>> getCustomGuiCommands() {
        return Collections.unmodifiableMap(customGuiCommands);
    }

    public boolean isDebug() {
        return debug;
    }

    public long getConfirmCooldownMs() {
        return confirmCooldownMs;
    }

    public boolean isEconomyEnabled() {
        return economyEnabled;
    }

    public EconomyProviderType getDefaultEconomyProvider() {
        return defaultEconomyProvider;
    }

    public String getVaultFormat() {
        return vaultFormat;
    }

    public String getVaultSuffix() {
        return vaultSuffix;
    }

    public String getPlayerPointsFormat() {
        return playerPointsFormat;
    }

    public String getPlayerPointsSuffix() {
        return playerPointsSuffix;
    }

    public boolean usesProvider(EconomyProviderType provider) {
        if (!economyEnabled) {
            return false;
        }
        return (upgradeEconomyEnabled && upgradeEconomyProvider == provider)
                || (socketEconomyEnabled && socketEconomyProvider == provider)
                || (gemstoneEconomyEnabled && gemstoneEconomyProvider == provider)
                || (unsocketEconomyEnabled && unsocketEconomyProvider == provider);
    }

    public boolean isAnimationMasterEnabled() {
        return animationMasterEnabled;
    }

    public AnimationFeatureConfig getUpgradeAnimConfig() {
        return upgradeAnimConfig;
    }

    public AnimationFeatureConfig getSocketAnimConfig() {
        return socketAnimConfig;
    }

    public AnimationFeatureConfig getGemstoneAnimConfig() {
        return gemstoneAnimConfig;
    }

    public AnimationFeatureConfig getUnsocketAnimConfig() {
        return unsocketAnimConfig;
    }

    public int getUpgradeMaxLevel() {
        return upgradeMaxLevel;
    }

    public int getUpgradeMinLevel() {
        return upgradeMinLevel;
    }

    public TemplateMode getUpgradeTemplateMode() {
        return upgradeTemplateMode;
    }

    public String resolveFallbackUpgradeTemplate(String typeId) {
        if (upgradeTemplateMode != TemplateMode.FALLBACK || typeId == null || typeId.isBlank()) {
            return null;
        }
        return resolveMappedFallbackTemplate(typeId);
    }

    public String resolveAdminFallbackUpgradeTemplate(String typeId) {
        if (typeId == null || typeId.isBlank()) {
            return null;
        }
        return resolveMappedFallbackTemplate(typeId);
    }

    private String resolveMappedFallbackTemplate(String typeId) {
        String upper = typeId.trim().toUpperCase(Locale.ROOT);
        if (upgradeFallbackBlockedTypes.contains(upper)) {
            return null;
        }
        String mapped = upgradeFallbackTemplatesByType.get(upper);
        if (mapped != null && !mapped.isBlank()) {
            return mapped;
        }
        return upgradeFallbackDefaultTemplate.isBlank() ? null : upgradeFallbackDefaultTemplate;
    }

    public boolean isUpgradeEconomyEnabled() {
        return upgradeEconomyEnabled;
    }

    public EconomyProviderType getUpgradeEconomyProvider() {
        return upgradeEconomyProvider;
    }

    public double getUpgradeCost(int currentLevel) {
        return upgradeCosts.getOrDefault(currentLevel, upgradeDefaultCost);
    }

    public double getUpgradeBaseChance(int currentLevel) {
        UpgradeLevelSpec spec = upgradeLevels.get(currentLevel);
        return spec != null ? spec.successChance() : upgradeDefaultChance;
    }

    public int getUpgradeMaterialAmount(int currentLevel, MMOItemRef matchedMaterial) {
        UpgradeLevelSpec spec = upgradeLevels.get(currentLevel);
        if (spec != null && spec.materialAmountOverride() > 0) {
            return spec.materialAmountOverride();
        }
        return matchedMaterial != null ? matchedMaterial.amount() : 1;
    }

    public MMOItemRef matchUpgradeMaterial(String typeId, String itemId) {
        return matchUpgradeMaterial(null, typeId, itemId);
    }

    public MMOItemRef matchUpgradeMaterial(String targetEquipmentType, String matTypeId, String matItemId) {
        if (matTypeId == null || matItemId == null) {
            return null;
        }
        String canonical = matTypeId.toUpperCase(Locale.ROOT) + ":" + matItemId.toUpperCase(Locale.ROOT);
        if (targetEquipmentType != null && !targetEquipmentType.isBlank()) {
            Map<String, MMOItemRef> specific = upgradeMaterialsByType.get(targetEquipmentType.trim().toUpperCase(Locale.ROOT));
            if (specific != null && !specific.isEmpty()) {
                return specific.get(canonical);
            }
        }
        return upgradeMaterials.get(canonical);
    }

    public boolean isAnyUpgradeMaterial(String matTypeId, String matItemId) {
        if (matTypeId == null || matItemId == null) {
            return false;
        }
        String canonical = matTypeId.toUpperCase(Locale.ROOT) + ":" + matItemId.toUpperCase(Locale.ROOT);
        if (upgradeMaterials.containsKey(canonical)) {
            return true;
        }
        for (Map<String, MMOItemRef> specific : upgradeMaterialsByType.values()) {
            if (specific.containsKey(canonical)) {
                return true;
            }
        }
        return false;
    }

    public Collection<MMOItemRef> getUpgradeMaterialsForType(String targetEquipmentType) {
        if (targetEquipmentType != null && !targetEquipmentType.isBlank()) {
            Map<String, MMOItemRef> specific = upgradeMaterialsByType.get(targetEquipmentType.trim().toUpperCase(Locale.ROOT));
            if (specific != null && !specific.isEmpty()) {
                return Collections.unmodifiableCollection(specific.values());
            }
        }
        return Collections.unmodifiableCollection(upgradeMaterials.values());
    }

    public MMOItemRef matchLuckyStone(String typeId, String itemId) {
        if (!luckyStoneEnabled || typeId == null || itemId == null) {
            return null;
        }
        return luckyStones.get(typeId.toUpperCase(Locale.ROOT) + ":" + itemId.toUpperCase(Locale.ROOT));
    }

    public MMOItemRef matchProtectionScroll(String typeId, String itemId) {
        if (!protectionEnabled || typeId == null || itemId == null) {
            return null;
        }
        return protectionScrolls.get(typeId.toUpperCase(Locale.ROOT) + ":" + itemId.toUpperCase(Locale.ROOT));
    }

    public Collection<MMOItemRef> getUpgradeMaterials() {
        return Collections.unmodifiableCollection(upgradeMaterials.values());
    }

    public Collection<MMOItemRef> getLuckyStones() {
        return Collections.unmodifiableCollection(luckyStones.values());
    }

    public Collection<MMOItemRef> getProtectionScrolls() {
        return Collections.unmodifiableCollection(protectionScrolls.values());
    }

    public Collection<MMOItemRef> getSocketMaterials() {
        return Collections.unmodifiableCollection(socketMaterials.values());
    }

    public String resolveItemListNames(
            Collection<MMOItemRef> refs,
            MMOItemsHook mmoItems,
            String separator,
            String emptyFallback
    ) {
        if (refs == null || refs.isEmpty()) {
            return emptyFallback != null ? emptyFallback : "";
        }
        String sep = separator != null ? separator : "&7, ";
        List<String> resolvedExisting = new ArrayList<>();
        List<String> fallbackAll = new ArrayList<>();

        for (MMOItemRef ref : refs) {
            if (ref.displayName() != null && !ref.displayName().isBlank()) {
                resolvedExisting.add(ref.displayName());
                fallbackAll.add(ref.displayName());
                continue;
            }
            ItemStack mmoStack = (mmoItems != null && mmoItems.isReady())
                    ? MMOItemsHook.getItemStack(ref.type(), ref.id())
                    : null;
            if (mmoStack != null && !mmoStack.getType().isAir()) {
                String name = TextUtil.getItemDisplayNameLegacy(mmoStack);
                resolvedExisting.add(name);
                fallbackAll.add(name);
            } else {
                fallbackAll.add("&f" + ref.id());
            }
        }

        List<String> chosen = !resolvedExisting.isEmpty() ? resolvedExisting : fallbackAll;
        if (chosen.isEmpty()) {
            return emptyFallback != null ? emptyFallback : "";
        }
        return String.join(sep, chosen);
    }

    public boolean isLuckyStoneEnabled() {
        return luckyStoneEnabled;
    }

    public double getLuckyStoneMaxChance() {
        return luckyStoneMaxChance;
    }

    public boolean isLuckyStoneConsumeOnFail() {
        return luckyStoneConsumeOnFail;
    }

    public boolean isProtectionEnabled() {
        return protectionEnabled;
    }

    public boolean isProtectionPreventDowngrade() {
        return protectionPreventDowngrade;
    }

    public boolean isProtectionConsumeOnFail() {
        return protectionConsumeOnFail;
    }

    public boolean isProtectionConsumeOnSuccess() {
        return protectionConsumeOnSuccess;
    }

    public boolean isDowngradeEnabled() {
        return downgradeEnabled;
    }

    public boolean isDowngradeLevel(int currentLevel) {
        return downgradeEnabled && downgradeLevels.contains(currentLevel);
    }

    public Set<Integer> getDowngradeLevels() {
        return Collections.unmodifiableSet(downgradeLevels);
    }

    public int getDowngradeAmount() {
        return downgradeAmount;
    }

    public int getSocketMaxSockets() {
        return socketMaxSockets;
    }

    public String getSocketDefaultColor() {
        return socketDefaultColor;
    }

    public boolean isSocketTypeAllowed(String typeId) {
        if (typeId == null || typeId.isBlank()) {
            return false;
        }
        String upper = typeId.trim().toUpperCase(Locale.ROOT);
        if (!socketAllowedTypes.isEmpty()) {
            return socketAllowedTypes.contains(upper);
        }
        return !socketBlockedTypes.contains(upper);
    }

    public double getSocketSuccessChance(int currentSocketCount) {
        return socketChances.getOrDefault(currentSocketCount, socketDefaultChance);
    }

    public boolean isSocketMaterialEnabled() {
        return socketMaterialEnabled;
    }

    public boolean isSocketMaterialConsumeOnFail() {
        return socketMaterialConsumeOnFail;
    }

    public MMOItemRef matchSocketMaterial(String typeId, String itemId) {
        if (!socketMaterialEnabled || typeId == null || itemId == null) {
            return null;
        }
        return socketMaterials.get(typeId.toUpperCase(Locale.ROOT) + ":" + itemId.toUpperCase(Locale.ROOT));
    }

    public boolean isSocketEconomyEnabled() {
        return socketEconomyEnabled;
    }

    public EconomyProviderType getSocketEconomyProvider() {
        return socketEconomyProvider;
    }

    public double getSocketCost(int currentSocketCount) {
        return socketCosts.getOrDefault(currentSocketCount, socketDefaultCost);
    }

    public boolean isGemstoneAutoSelectSocket() {
        return gemstoneAutoSelectSocket;
    }

    public boolean isGemstoneEconomyEnabled() {
        return gemstoneEconomyEnabled;
    }

    public EconomyProviderType getGemstoneEconomyProvider() {
        return gemstoneEconomyProvider;
    }

    public double getGemstoneCost() {
        return gemstoneCost;
    }

    public UnsocketMode getUnsocketMode() {
        return unsocketMode;
    }

    public boolean isUnsocketReturnGem() {
        return unsocketReturnGem;
    }

    public boolean isUnsocketAutoSelectGem() {
        return unsocketAutoSelectGem;
    }

    public double getUnsocketSuccessChance() {
        return unsocketSuccessChance;
    }

    public boolean isUnsocketDestroyGemOnFail() {
        return unsocketDestroyGemOnFail;
    }

    public boolean isUnsocketMaterialEnabled() {
        return unsocketMaterialEnabled;
    }

    public boolean isUnsocketMaterialConsumeOnFail() {
        return unsocketMaterialConsumeOnFail;
    }

    public Collection<MMOItemRef> getUnsocketMaterials() {
        return Collections.unmodifiableCollection(unsocketMaterials.values());
    }

    public MMOItemRef matchUnsocketMaterial(String typeId, String itemId) {
        if (!unsocketMaterialEnabled || typeId == null || itemId == null) {
            return null;
        }
        return unsocketMaterials.get(typeId.toUpperCase(Locale.ROOT) + ":" + itemId.toUpperCase(Locale.ROOT));
    }

    public boolean isUnsocketEconomyEnabled() {
        return unsocketEconomyEnabled;
    }

    public EconomyProviderType getUnsocketEconomyProvider() {
        return unsocketEconomyProvider;
    }

    public double getUnsocketCost() {
        return unsocketCost;
    }

    public MenuConfig getUpgradeMenuConfig() {
        return upgradeMenuConfig;
    }

    public MenuConfig getSocketMenuConfig() {
        return socketMenuConfig;
    }

    public MenuConfig getGemstoneMenuConfig() {
        return gemstoneMenuConfig;
    }

    public MenuConfig getUnsocketMenuConfig() {
        return unsocketMenuConfig;
    }
}
