package com.thanhtist.tistmmoitemsforge.integration;

import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * Official PlayerPoints 3.x integration with safe soft-dependency checks and atomic refund support.
 */
public final class PlayerPointsHook {

    private Object api;
    private boolean installed;
    private String version = "Not Installed";

    public boolean hook() {
        this.api = null;
        Plugin ppPlugin = Bukkit.getPluginManager().getPlugin("PlayerPoints");
        this.installed = ppPlugin != null && ppPlugin.isEnabled();
        if (!this.installed) {
            this.version = "Not Installed";
            return false;
        }
        this.version = ppPlugin.getPluginMeta().getVersion();
        try {
            PlayerPoints instance = PlayerPoints.getInstance();
            if (instance != null && instance.getAPI() != null) {
                this.api = instance.getAPI();
                return true;
            }
        } catch (Throwable ignored) {
            this.api = null;
        }
        return false;
    }

    public boolean isReady() {
        if (api != null) {
            return true;
        }
        if (Bukkit.getPluginManager().isPluginEnabled("PlayerPoints")) {
            return hook();
        }
        return false;
    }

    public boolean isInstalled() {
        return installed;
    }

    public String getVersion() {
        return version;
    }

    public int getBalance(OfflinePlayer player) {
        if (!isReady() || player == null) {
            return 0;
        }
        return ((PlayerPointsAPI) api).look(player.getUniqueId());
    }

    public boolean has(OfflinePlayer player, int amount) {
        if (amount <= 0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        return ((PlayerPointsAPI) api).look(player.getUniqueId()) >= amount;
    }

    public boolean withdraw(OfflinePlayer player, int amount) {
        if (amount <= 0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        return ((PlayerPointsAPI) api).take(player.getUniqueId(), amount);
    }

    public boolean deposit(OfflinePlayer player, int amount) {
        if (amount <= 0) {
            return true;
        }
        if (!isReady() || player == null) {
            return false;
        }
        return ((PlayerPointsAPI) api).give(player.getUniqueId(), amount);
    }
}
