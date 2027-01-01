package com.thanhtist.tistmmoitemsforge.integration;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Optional PlaceholderAPI integration. Safe to call even when PlaceholderAPI is not installed.
 */
public final class PlaceholderHook {

    private static volatile boolean available = false;

    private PlaceholderHook() {
    }

    public static void init() {
        available = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public static boolean isAvailable() {
        return available && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public static String getVersion() {
        var plugin = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        return plugin != null ? plugin.getPluginMeta().getVersion() : "N/A";
    }

    public static String apply(Player player, String text) {
        if (text == null || text.isEmpty() || player == null || !isAvailable()) {
            return text == null ? "" : text;
        }
        try {
            return PlaceholderAPI.setPlaceholders(player, text);
        } catch (Throwable ignored) {
            return text;
        }
    }
}
