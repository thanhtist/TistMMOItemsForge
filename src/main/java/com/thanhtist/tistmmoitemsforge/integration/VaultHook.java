package com.thanhtist.tistmmoitemsforge.integration;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Official Vault Economy integration with fail-closed validation and safe refund support.
 */
public final class VaultHook {

    private Economy economy;
    private boolean vaultInstalled;
    private String vaultVersion = "N/A";
    private String providerName = "None";

    public boolean hook() {
        this.economy = null;
        this.providerName = "None";

        Plugin vaultPlugin = Bukkit.getPluginManager().getPlugin("Vault");
        this.vaultInstalled = vaultPlugin != null && vaultPlugin.isEnabled();
        if (!this.vaultInstalled) {
            this.vaultVersion = "Not Installed";
            return false;
        }
        this.vaultVersion = vaultPlugin.getPluginMeta().getVersion();

        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null || rsp.getProvider() == null) {
            return false;
        }
        this.economy = rsp.getProvider();
        this.providerName = this.economy.getName() != null ? this.economy.getName() : "Unknown";
        return true;
    }

    /**
     * Attempts a lazy re-hook if Vault is installed but an Economy provider registered late.
     */
    public boolean isReady() {
        if (this.economy != null) {
            return true;
        }
        if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            return hook();
        }
        return false;
    }

    public boolean isVaultInstalled() {
        return vaultInstalled;
    }

    public String getVaultVersion() {
        return vaultVersion;
    }

    public String getProviderName() {
        return providerName;
    }

    public double getBalance(OfflinePlayer player) {
        if (!isReady() || player == null) {
            return 0.0;
        }
        return economy.getBalance(player);
    }

    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0.0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        return economy.has(player, amount);
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0.0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        EconomyResponse response = economy.withdrawPlayer(player, amount);
        return response != null && response.transactionSuccess();
    }

    public boolean deposit(OfflinePlayer player, double amount) {
        if (amount <= 0.0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        EconomyResponse response = economy.depositPlayer(player, amount);
        return response != null && response.transactionSuccess();
    }

    public String getCurrencyNamePlural() {
        if (!isReady()) {
            return "";
        }
        String name = economy.currencyNamePlural();
        return name != null ? name : "";
    }
}
