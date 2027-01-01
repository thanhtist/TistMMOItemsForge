package com.thanhtist.tistmmoitemsforge.integration;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Optional PlaceholderAPI integration + %tistforge_...% expansion lifecycle.
 * Safe to call even when PlaceholderAPI is not installed.
 */
public final class PlaceholderHook {

    private static volatile boolean available = false;
    private static Object registeredExpansion = null;

    private PlaceholderHook() {
    }

    public static void init() {
        available = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public static void registerExpansion(TistMMOItemsForge plugin) {
        if (!isAvailable() || registeredExpansion != null) {
            return;
        }
        try {
            ForgePlaceholderExpansion expansion = new ForgePlaceholderExpansion(plugin);
            if (expansion.register()) {
                registeredExpansion = expansion;
                plugin.getLogger().info("Registered PlaceholderAPI expansion: %tistforge_...%");
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not register PlaceholderAPI expansion: " + ex.getMessage());
        }
    }

    public static void unregisterExpansion() {
        if (registeredExpansion == null) {
            return;
        }
        try {
            if (registeredExpansion instanceof ForgePlaceholderExpansion expansion) {
                expansion.unregister();
            }
        } catch (Throwable ignored) {
        } finally {
            registeredExpansion = null;
        }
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
