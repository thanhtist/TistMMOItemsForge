package com.thanhtist.tistmmoitemsforge.economy;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.integration.PlayerPointsHook;
import com.thanhtist.tistmmoitemsforge.integration.VaultHook;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Coordinates multi-provider Economy (Vault & PlayerPoints) with per-GUI provider selection,
 * fail-closed guards, formatting, and atomic refund support.
 */
public final class EconomyManager {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MessageManager messages;
    private final VaultHook vaultHook;
    private final PlayerPointsHook playerPointsHook;

    public EconomyManager(
            JavaPlugin plugin,
            ConfigManager config,
            MessageManager messages,
            VaultHook vaultHook,
            PlayerPointsHook playerPointsHook
    ) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.vaultHook = vaultHook;
        this.playerPointsHook = playerPointsHook;
    }

    public boolean isFeatureEconomyActive(boolean featureEnabled) {
        return config.isEconomyEnabled() && featureEnabled;
    }

    public boolean isProviderReady(EconomyProviderType provider) {
        EconomyProviderType resolved = resolveProvider(provider);
        return switch (resolved) {
            case PLAYERPOINTS -> playerPointsHook != null && playerPointsHook.isReady();
            case VAULT -> vaultHook != null && vaultHook.isReady();
        };
    }

    /**
     * Fail-closed availability check: if economy is enabled and cost > 0, the selected provider MUST be ready.
     */
    public boolean isAvailableForFeature(EconomyProviderType provider, boolean featureEnabled, double cost) {
        if (!isFeatureEconomyActive(featureEnabled) || cost <= 0.0) {
            return true;
        }
        return isProviderReady(provider);
    }

    public double getEffectiveCost(boolean featureEnabled, double configuredCost) {
        if (!isFeatureEconomyActive(featureEnabled)) {
            return 0.0;
        }
        return Math.max(0.0, configuredCost);
    }

    public double getBalance(OfflinePlayer player, EconomyProviderType provider) {
        if (player == null || !isProviderReady(provider)) {
            return 0.0;
        }
        return switch (resolveProvider(provider)) {
            case PLAYERPOINTS -> playerPointsHook.getBalance(player);
            case VAULT -> vaultHook.getBalance(player);
        };
    }

    public boolean hasEnough(OfflinePlayer player, EconomyProviderType provider, boolean featureEnabled, double configuredCost) {
        double cost = getEffectiveCost(featureEnabled, configuredCost);
        if (cost <= 0.0) {
            return true;
        }
        if (!isProviderReady(provider)) {
            return false;
        }
        return switch (resolveProvider(provider)) {
            case PLAYERPOINTS -> playerPointsHook.has(player, toPoints(cost));
            case VAULT -> vaultHook.has(player, cost);
        };
    }

    public boolean charge(OfflinePlayer player, EconomyProviderType provider, boolean featureEnabled, double configuredCost) {
        double cost = getEffectiveCost(featureEnabled, configuredCost);
        if (cost <= 0.0) {
            return true;
        }
        EconomyProviderType resolved = resolveProvider(provider);
        if (!isProviderReady(resolved)) {
            plugin.getLogger().warning("Blocked transaction for " + (player != null ? player.getName() : "unknown")
                    + ": Economy provider " + resolved.name() + " is unavailable!");
            return false;
        }
        return switch (resolved) {
            case PLAYERPOINTS -> playerPointsHook.withdraw(player, toPoints(cost));
            case VAULT -> vaultHook.withdraw(player, cost);
        };
    }

    public boolean refund(OfflinePlayer player, EconomyProviderType provider, double amount) {
        if (amount <= 0.0) {
            return true;
        }
        EconomyProviderType resolved = resolveProvider(provider);
        if (!isProviderReady(resolved)) {
            plugin.getLogger().severe("CRITICAL: Failed to refund " + amount + " (" + resolved.name() + ") to "
                    + (player != null ? player.getName() : "unknown") + " because provider is unavailable!");
            return false;
        }
        boolean success = switch (resolved) {
            case PLAYERPOINTS -> playerPointsHook.deposit(player, toPoints(amount));
            case VAULT -> vaultHook.deposit(player, amount);
        };
        if (!success) {
            plugin.getLogger().severe("CRITICAL: Refund of " + amount + " (" + resolved.name() + ") failed for "
                    + (player != null ? player.getName() : "unknown"));
        }
        return success;
    }

    public String format(EconomyProviderType provider, double amount) {
        if (amount <= 0.0) {
            return messages.getPlaceholder("cost.free", "&aMiễn phí");
        }
        EconomyProviderType resolved = resolveProvider(provider);
        double displayValue = (resolved == EconomyProviderType.PLAYERPOINTS) ? toPoints(amount) : amount;
        return TextUtil.formatMoney(displayValue, getFormatFor(resolved), getSuffixFor(resolved));
    }

    public String formatBalance(OfflinePlayer player, EconomyProviderType provider) {
        EconomyProviderType resolved = resolveProvider(provider);
        if (!isProviderReady(resolved)) {
            return messages.getPlaceholder("not-available", "N/A");
        }
        double bal = getBalance(player, resolved);
        return TextUtil.formatMoney(bal, getFormatFor(resolved), getSuffixFor(resolved));
    }

    private String getFormatFor(EconomyProviderType provider) {
        return switch (provider) {
            case PLAYERPOINTS -> config.getPlayerPointsFormat();
            case VAULT -> config.getVaultFormat();
        };
    }

    private String getSuffixFor(EconomyProviderType provider) {
        if (provider == EconomyProviderType.PLAYERPOINTS) {
            return config.getPlayerPointsSuffix();
        }
        String suffix = config.getVaultSuffix();
        if (suffix == null || suffix.isEmpty()) {
            String vaultCurrency = vaultHook.getCurrencyNamePlural();
            return vaultCurrency.isEmpty() ? "" : " " + vaultCurrency;
        }
        return suffix;
    }

    private EconomyProviderType resolveProvider(EconomyProviderType provider) {
        return provider != null ? provider : config.getDefaultEconomyProvider();
    }

    private static int toPoints(double amount) {
        return Math.max(0, (int) Math.round(amount));
    }

    public VaultHook getVaultHook() {
        return vaultHook;
    }

    public PlayerPointsHook getPlayerPointsHook() {
        return playerPointsHook;
    }
}
