package com.thanhtist.tistmmoitemsforge.economy;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.integration.VaultHook;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Coordinates Vault economy checks, fail-closed transaction guards, formatting, and safe refunds.
 */
public final class EconomyManager {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MessageManager messages;
    private final VaultHook vaultHook;

    public EconomyManager(JavaPlugin plugin, ConfigManager config, MessageManager messages, VaultHook vaultHook) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.vaultHook = vaultHook;
    }

    public boolean isFeatureEconomyActive(boolean featureEnabled) {
        return config.isEconomyEnabled() && featureEnabled;
    }

    public boolean isAvailableForFeature(boolean featureEnabled, double cost) {
        if (!isFeatureEconomyActive(featureEnabled) || cost <= 0.0) {
            return true;
        }
        return vaultHook.isReady();
    }

    public double getEffectiveCost(boolean featureEnabled, double configuredCost) {
        if (!isFeatureEconomyActive(featureEnabled)) {
            return 0.0;
        }
        return Math.max(0.0, configuredCost);
    }

    public double getBalance(OfflinePlayer player) {
        if (!vaultHook.isReady() || player == null) {
            return 0.0;
        }
        return vaultHook.getBalance(player);
    }

    public boolean hasEnough(OfflinePlayer player, boolean featureEnabled, double configuredCost) {
        double cost = getEffectiveCost(featureEnabled, configuredCost);
        if (cost <= 0.0) {
            return true;
        }
        if (!vaultHook.isReady()) {
            return false;
        }
        return vaultHook.has(player, cost);
    }

    public boolean charge(OfflinePlayer player, boolean featureEnabled, double configuredCost) {
        double cost = getEffectiveCost(featureEnabled, configuredCost);
        if (cost <= 0.0) {
            return true;
        }
        if (!vaultHook.isReady()) {
            plugin.getLogger().warning("Blocked transaction for " + (player != null ? player.getName() : "unknown")
                    + ": Economy is enabled but Vault/Economy provider is unavailable!");
            return false;
        }
        return vaultHook.withdraw(player, cost);
    }

    public boolean refund(OfflinePlayer player, double amount) {
        if (amount <= 0.0) {
            return true;
        }
        if (!vaultHook.isReady()) {
            plugin.getLogger().severe("CRITICAL: Failed to refund " + amount + " to "
                    + (player != null ? player.getName() : "unknown") + " because Vault/Economy is unavailable!");
            return false;
        }
        boolean success = vaultHook.deposit(player, amount);
        if (!success) {
            plugin.getLogger().severe("CRITICAL: Vault deposit refund of " + amount + " failed for "
                    + (player != null ? player.getName() : "unknown"));
        }
        return success;
    }

    public String format(double amount) {
        if (amount <= 0.0) {
            return messages.getPlaceholder("cost.free", "&aMiễn phí");
        }
        String suffix = config.getEconomySuffix();
        if (suffix == null || suffix.isEmpty()) {
            String vaultCurrency = vaultHook.getCurrencyNamePlural();
            suffix = vaultCurrency.isEmpty() ? "" : " " + vaultCurrency;
        }
        return TextUtil.formatMoney(amount, config.getEconomyFormat(), suffix);
    }

    public String formatBalance(OfflinePlayer player) {
        if (!vaultHook.isReady()) {
            return messages.getPlaceholder("not-available", "N/A");
        }
        String suffix = config.getEconomySuffix();
        if (suffix == null || suffix.isEmpty()) {
            String vaultCurrency = vaultHook.getCurrencyNamePlural();
            suffix = vaultCurrency.isEmpty() ? "" : " " + vaultCurrency;
        }
        return TextUtil.formatMoney(vaultHook.getBalance(player), config.getEconomyFormat(), suffix);
    }

    public VaultHook getVaultHook() {
        return vaultHook;
    }
}
