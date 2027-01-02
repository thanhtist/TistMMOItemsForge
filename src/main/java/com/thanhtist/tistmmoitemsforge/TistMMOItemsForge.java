package com.thanhtist.tistmmoitemsforge;

import com.thanhtist.tistmmoitemsforge.animation.AnimationManager;
import com.thanhtist.tistmmoitemsforge.command.CustomCommandManager;
import com.thanhtist.tistmmoitemsforge.command.ForgeCommand;
import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyProviderType;
import com.thanhtist.tistmmoitemsforge.gemstone.GemstoneManager;
import com.thanhtist.tistmmoitemsforge.gemstone.GemstoneProcessor;
import com.thanhtist.tistmmoitemsforge.gui.MenuManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.integration.PlaceholderHook;
import com.thanhtist.tistmmoitemsforge.integration.PlayerPointsHook;
import com.thanhtist.tistmmoitemsforge.integration.VaultHook;
import com.thanhtist.tistmmoitemsforge.listener.GuiListener;
import com.thanhtist.tistmmoitemsforge.socket.SocketManager;
import com.thanhtist.tistmmoitemsforge.socket.SocketProcessor;
import com.thanhtist.tistmmoitemsforge.unsocket.UnsocketManager;
import com.thanhtist.tistmmoitemsforge.unsocket.UnsocketProcessor;
import com.thanhtist.tistmmoitemsforge.upgrade.UpgradeManager;
import com.thanhtist.tistmmoitemsforge.upgrade.UpgradeProcessor;
import com.thanhtist.tistmmoitemsforge.util.EffectUtil;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entry point for TistMMOItemsForge.
 */
public final class TistMMOItemsForge extends JavaPlugin {

    private EffectUtil effectUtil;
    private MMOItemsHook mmoItemsHook;
    private VaultHook vaultHook;
    private PlayerPointsHook playerPointsHook;
    private ConfigManager configManager;
    private MessageManager messageManager;
    private EconomyManager economyManager;
    private AnimationManager animationManager;
    private UpgradeManager upgradeManager;
    private UpgradeProcessor upgradeProcessor;
    private SocketManager socketManager;
    private SocketProcessor socketProcessor;
    private GemstoneManager gemstoneManager;
    private GemstoneProcessor gemstoneProcessor;
    private UnsocketManager unsocketManager;
    private UnsocketProcessor unsocketProcessor;
    private MenuManager menuManager;
    private CustomCommandManager customCommandManager;

    private boolean initialized = false;

    @Override
    public void onEnable() {
        getLogger().info("============================================================");
        getLogger().info("Starting TistMMOItemsForge v" + getPluginMeta().getVersion());
        getLogger().info("Runtime Java: " + System.getProperty("java.version") + " | Server: " + getServer().getVersion());
        getLogger().info("Bukkit/Paper API: " + getServer().getBukkitVersion());

        // 1. Verify required dependencies (MMOItems & MythicLib)
        this.mmoItemsHook = new MMOItemsHook();
        if (!mmoItemsHook.hook()) {
            getLogger().severe("Missing required dependency! MMOItems (" + mmoItemsHook.getMMOItemsVersion()
                    + ") and MythicLib (" + mmoItemsHook.getMythicLibVersion() + ") must both be installed and enabled.");
            getLogger().severe("Disabling TistMMOItemsForge safely to prevent data corruption.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getLogger().info("Hooked MMOItems v" + mmoItemsHook.getMMOItemsVersion()
                + " & MythicLib v" + mmoItemsHook.getMythicLibVersion() + " successfully.");

        // 2. Initialize optional PlaceholderAPI hook
        PlaceholderHook.init();
        if (PlaceholderHook.isAvailable()) {
            getLogger().info("Hooked PlaceholderAPI v" + PlaceholderHook.getVersion() + " successfully.");
        } else {
            getLogger().info("PlaceholderAPI not detected (optional). Continuing without PAPI.");
        }

        // 3. Load configurations & effects
        this.effectUtil = new EffectUtil();
        this.configManager = new ConfigManager(this, effectUtil);
        this.messageManager = new MessageManager(this);
        this.configManager.reload(mmoItemsHook);
        this.messageManager.reload();

        // 4. Hook Economy providers (Vault & PlayerPoints)
        this.vaultHook = new VaultHook();
        boolean vaultReady = vaultHook.hook();
        this.playerPointsHook = new PlayerPointsHook();
        boolean ppReady = playerPointsHook.hook();
        this.economyManager = new EconomyManager(this, configManager, messageManager, vaultHook, playerPointsHook);

        if (vaultReady) {
            getLogger().info("Hooked Vault v" + vaultHook.getVaultVersion()
                    + " (Economy provider: " + vaultHook.getProviderName() + ").");
        } else if (configManager.usesProvider(EconomyProviderType.VAULT)) {
            getLogger().warning("Vault economy is configured for at least one GUI, but Vault/Economy provider was not found! Those transactions will be BLOCKED.");
        }

        if (ppReady) {
            getLogger().info("Hooked PlayerPoints v" + playerPointsHook.getVersion() + " successfully.");
        } else if (configManager.usesProvider(EconomyProviderType.PLAYERPOINTS)) {
            getLogger().warning("PlayerPoints economy is configured for at least one GUI, but PlayerPoints was not found! Those transactions will be BLOCKED.");
        }

        if (!configManager.isEconomyEnabled()) {
            getLogger().info("Economy is disabled in config.yml.");
        }

        // 5. Initialize managers & processors
        this.animationManager = new AnimationManager(this, configManager, effectUtil);
        this.upgradeManager = new UpgradeManager(configManager, messageManager, mmoItemsHook, economyManager);
        this.upgradeProcessor = new UpgradeProcessor(this, configManager, mmoItemsHook, economyManager);
        this.socketManager = new SocketManager(configManager, messageManager, mmoItemsHook, economyManager);
        this.socketProcessor = new SocketProcessor(this, configManager, mmoItemsHook, economyManager);
        this.gemstoneManager = new GemstoneManager(configManager, messageManager, mmoItemsHook, economyManager);
        this.gemstoneProcessor = new GemstoneProcessor(this, configManager, mmoItemsHook, economyManager);
        this.unsocketManager = new UnsocketManager(configManager, messageManager, mmoItemsHook, economyManager);
        this.unsocketProcessor = new UnsocketProcessor(this, configManager, mmoItemsHook, economyManager);
        this.menuManager = new MenuManager(this);

        // Register PlaceholderAPI expansion (%tistforge_...%) if PlaceholderAPI is installed
        PlaceholderHook.registerExpansion(this);

        // 6. Register command & listener
        ForgeCommand forgeCommand = new ForgeCommand(this);
        PluginCommand cmd = getCommand("tistforge");
        if (cmd != null) {
            cmd.setExecutor(forgeCommand);
            cmd.setTabCompleter(forgeCommand);
        } else {
            getLogger().severe("Command 'tistforge' missing from plugin.yml!");
        }
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        // 7. Register configurable custom GUI commands from config.yml
        this.customCommandManager = new CustomCommandManager(this);
        this.customCommandManager.syncFromConfig();

        this.initialized = true;
        getLogger().info("TistMMOItemsForge v" + getPluginMeta().getVersion() + " enabled successfully!");
        getLogger().info("============================================================");
    }

    @Override
    public void onDisable() {
        PlaceholderHook.unregisterExpansion();
        if (customCommandManager != null) {
            customCommandManager.unregisterAll(false);
        }
        if (initialized && menuManager != null) {
            menuManager.closeAllSafely();
        }
        if (animationManager != null) {
            animationManager.abortAllAndFinalize();
        }
        getLogger().info("TistMMOItemsForge disabled safely. All active sessions finalized.");
    }

    public boolean reloadAll() {
        try {
            if (menuManager != null) {
                menuManager.closeAllSafely();
            }
            configManager.reload(mmoItemsHook);
            messageManager.reload();
            if (customCommandManager != null) {
                customCommandManager.syncFromConfig();
            }
            PlaceholderHook.init();
            PlaceholderHook.registerExpansion(this);
            if (!vaultHook.isReady()) {
                vaultHook.hook();
            }
            if (!playerPointsHook.isReady()) {
                playerPointsHook.hook();
            }
            if (configManager.usesProvider(EconomyProviderType.VAULT) && !vaultHook.isReady()) {
                getLogger().warning("Vault economy is used by a GUI after reload, but Vault/Economy provider is unavailable!");
            }
            if (configManager.usesProvider(EconomyProviderType.PLAYERPOINTS) && !playerPointsHook.isReady()) {
                getLogger().warning("PlayerPoints economy is used by a GUI after reload, but PlayerPoints is unavailable!");
            }
            return true;
        } catch (Exception ex) {
            getLogger().severe("Failed to reload TistMMOItemsForge configuration: " + ex.getMessage());
            return false;
        }
    }

    public EffectUtil getEffectUtil() {
        return effectUtil;
    }

    public MMOItemsHook getMMOItemsHook() {
        return mmoItemsHook;
    }

    public VaultHook getVaultHook() {
        return vaultHook;
    }

    public PlayerPointsHook getPlayerPointsHook() {
        return playerPointsHook;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public AnimationManager getAnimationManager() {
        return animationManager;
    }

    public UpgradeManager getUpgradeManager() {
        return upgradeManager;
    }

    public UpgradeProcessor getUpgradeProcessor() {
        return upgradeProcessor;
    }

    public SocketManager getSocketManager() {
        return socketManager;
    }

    public SocketProcessor getSocketProcessor() {
        return socketProcessor;
    }

    public GemstoneManager getGemstoneManager() {
        return gemstoneManager;
    }

    public GemstoneProcessor getGemstoneProcessor() {
        return gemstoneProcessor;
    }

    public UnsocketManager getUnsocketManager() {
        return unsocketManager;
    }

    public UnsocketProcessor getUnsocketProcessor() {
        return unsocketProcessor;
    }

    public MenuManager getMenuManager() {
        return menuManager;
    }
}
