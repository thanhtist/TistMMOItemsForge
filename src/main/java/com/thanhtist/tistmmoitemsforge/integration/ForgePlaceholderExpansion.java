package com.thanhtist.tistmmoitemsforge.integration;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.Locale;

/**
 * Official PlaceholderAPI expansion (%tistforge_<key>%) exposing configured MMOItems names
 * and Forge configuration metadata to external plugins (DeluxeMenus, Holograms, TAB, etc.).
 */
public final class ForgePlaceholderExpansion extends PlaceholderExpansion {

    private final TistMMOItemsForge plugin;

    public ForgePlaceholderExpansion(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "tistforge";
    }

    @Override
    public String getAuthor() {
        return "ThanhTist";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (params == null || params.isBlank()) {
            return "";
        }
        String sep = plugin.getMessageManager().getPlaceholder("list-separator", "&7, ");
        String empty = plugin.getMessageManager().getPlaceholder("empty-item", "&7Trống");

        String lower = params.toLowerCase(Locale.ROOT);
        if (lower.startsWith("upgrade_material_name_")) {
            String targetType = params.substring("upgrade_material_name_".length()).trim();
            return plugin.getConfigManager().resolveItemListNames(
                    plugin.getConfigManager().getUpgradeMaterialsForType(targetType), plugin.getMMOItemsHook(), sep, empty);
        }
        if (lower.startsWith("req_name_")) {
            String targetType = params.substring("req_name_".length()).trim();
            return plugin.getConfigManager().resolveItemListNames(
                    plugin.getConfigManager().getUpgradeMaterialsForType(targetType), plugin.getMMOItemsHook(), sep, empty);
        }

        return switch (lower) {
            case "req_name", "upgrade_material_name", "req_material_name" ->
                    plugin.getConfigManager().resolveItemListNames(
                            plugin.getConfigManager().getUpgradeMaterials(), plugin.getMMOItemsHook(), sep, empty);
            case "lucky_stone_name", "req_lucky_name" ->
                    plugin.getConfigManager().resolveItemListNames(
                            plugin.getConfigManager().getLuckyStones(), plugin.getMMOItemsHook(), sep, empty);
            case "protection_scroll_name", "req_protection_name" ->
                    plugin.getConfigManager().resolveItemListNames(
                            plugin.getConfigManager().getProtectionScrolls(), plugin.getMMOItemsHook(), sep, empty);
            case "socket_material_name" ->
                    plugin.getConfigManager().resolveItemListNames(
                            plugin.getConfigManager().getSocketMaterials(), plugin.getMMOItemsHook(), sep, empty);
            case "unsocket_material_name" ->
                    plugin.getConfigManager().resolveItemListNames(
                            plugin.getConfigManager().getUnsocketMaterials(), plugin.getMMOItemsHook(), sep, empty);
            case "upgrade_max_level" -> String.valueOf(plugin.getConfigManager().getUpgradeMaxLevel());
            case "socket_max_sockets" -> String.valueOf(plugin.getConfigManager().getSocketMaxSockets());
            case "gemstone_cost" -> plugin.getEconomyManager().format(
                    plugin.getConfigManager().getGemstoneEconomyProvider(),
                    plugin.getEconomyManager().getEffectiveCost(
                            plugin.getConfigManager().isGemstoneEconomyEnabled(),
                            plugin.getConfigManager().getGemstoneCost()
                    ));
            case "unsocket_cost" -> plugin.getEconomyManager().format(
                    plugin.getConfigManager().getUnsocketEconomyProvider(),
                    plugin.getEconomyManager().getEffectiveCost(
                            plugin.getConfigManager().isUnsocketEconomyEnabled(),
                            plugin.getConfigManager().getUnsocketCost()
                    ));
            default -> null;
        };
    }
}
