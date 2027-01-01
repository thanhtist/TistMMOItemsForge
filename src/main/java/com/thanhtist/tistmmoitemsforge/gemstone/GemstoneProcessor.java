package com.thanhtist.tistmmoitemsforge.gemstone;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Atomically applies a Gem Stone via official MMOItems GemStone API with 100% success and safe refund on rejection/error.
 */
public final class GemstoneProcessor {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public GemstoneProcessor(JavaPlugin plugin, ConfigManager config, MMOItemsHook mmoItems, EconomyManager economy) {
        this.plugin = plugin;
        this.config = config;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public GemstoneResult execute(Player player, ItemStack targetItem, ItemStack gemItem, GemstoneManager.GemstonePreview preview) {
        String gemName = TextUtil.getItemDisplayNameLegacy(gemItem);
        int socketIndex = preview.selectedSocket() != null ? preview.selectedSocket().index() : 1;
        String socketColor = preview.selectedSocket() != null ? preview.selectedSocket().socketColor() : "Uncolored";
        double cost = preview.cost();
        var provider = config.getGemstoneEconomyProvider();

        if (cost > 0.0 && !economy.charge(player, provider, config.isGemstoneEconomyEnabled(), cost)) {
            return new GemstoneResult(
                    GemstoneResult.Outcome.ERROR_REFUNDED,
                    targetItem.clone(),
                    gemItem.clone(),
                    gemName,
                    socketIndex,
                    socketColor,
                    0.0,
                    "general.not-enough-money"
            );
        }

        try {
            MMOItemsHook.GemApplyOutcome applyOutcome = mmoItems.applyGemStone(player, targetItem, gemItem);
            if (!applyOutcome.success() || applyOutcome.resultItem() == null) {
                if (cost > 0.0) {
                    economy.refund(player, provider, cost);
                }
                return new GemstoneResult(
                        applyOutcome.rejected() ? GemstoneResult.Outcome.REJECTED_REFUNDED : GemstoneResult.Outcome.ERROR_REFUNDED,
                        targetItem.clone(),
                        gemItem.clone(),
                        gemName,
                        socketIndex,
                        socketColor,
                        cost,
                        applyOutcome.rejected() ? "gemstone.apply-rejected" : "general.transaction-refunded"
                );
            }

            ItemStack remainingGem = ItemStackUtil.decrement(gemItem, 1);
            return new GemstoneResult(
                    GemstoneResult.Outcome.SUCCESS,
                    applyOutcome.resultItem(),
                    remainingGem,
                    gemName,
                    socketIndex,
                    socketColor,
                    cost,
                    null
            );
        } catch (Exception ex) {
            plugin.getLogger().severe("Unexpected error during gemstone transaction for " + player.getName() + ": " + ex.getMessage());
            if (cost > 0.0) {
                economy.refund(player, provider, cost);
            }
            return new GemstoneResult(
                    GemstoneResult.Outcome.ERROR_REFUNDED,
                    targetItem.clone(),
                    gemItem.clone(),
                    gemName,
                    socketIndex,
                    socketColor,
                    cost,
                    "general.transaction-refunded"
            );
        }
    }
}
