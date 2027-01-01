package com.thanhtist.tistmmoitemsforge.socket;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Atomically executes gem socket punching using native MMOItems GemSocketsData API.
 */
public final class SocketProcessor {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public SocketProcessor(JavaPlugin plugin, ConfigManager config, MMOItemsHook mmoItems, EconomyManager economy) {
        this.plugin = plugin;
        this.config = config;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public SocketResult execute(Player player, ItemStack targetItem, ItemStack materialItem, SocketManager.SocketPreview preview) {
        double cost = preview.cost();
        var provider = config.getSocketEconomyProvider();
        if (cost > 0.0 && !economy.charge(player, provider, config.isSocketEconomyEnabled(), cost)) {
            return new SocketResult(
                    SocketResult.Outcome.ERROR_REFUNDED,
                    targetItem.clone(),
                    materialItem != null ? materialItem.clone() : null,
                    preview.currentSockets(),
                    preview.currentSockets(),
                    preview.maxSockets(),
                    preview.socketColor(),
                    preview.chance(),
                    0.0,
                    "general.not-enough-money"
            );
        }

        try {
            // Roll RNG strictly ONCE before animation
            boolean success = ThreadLocalRandom.current().nextDouble(100.0) < preview.chance();
            ItemStack remainingMat = materialItem != null ? materialItem.clone() : null;

            if (!success) {
                if (config.isSocketMaterialEnabled() && config.isSocketMaterialConsumeOnFail() && preview.requiredMaterialAmount() > 0) {
                    remainingMat = ItemStackUtil.decrement(remainingMat, preview.requiredMaterialAmount());
                }
                return new SocketResult(
                        SocketResult.Outcome.FAIL,
                        targetItem.clone(),
                        remainingMat,
                        preview.currentSockets(),
                        preview.currentSockets(),
                        preview.maxSockets(),
                        preview.socketColor(),
                        preview.chance(),
                        cost,
                        null
                );
            }

            ItemStack updated = mmoItems.addEmptySocket(targetItem, preview.socketColor());
            if (updated == null || updated.getType().isAir()) {
                return refundAndRestore(player, targetItem, materialItem, preview, cost);
            }

            if (config.isSocketMaterialEnabled() && preview.requiredMaterialAmount() > 0) {
                remainingMat = ItemStackUtil.decrement(remainingMat, preview.requiredMaterialAmount());
            }

            return new SocketResult(
                    SocketResult.Outcome.SUCCESS,
                    updated,
                    remainingMat,
                    preview.currentSockets(),
                    preview.currentSockets() + 1,
                    preview.maxSockets(),
                    preview.socketColor(),
                    preview.chance(),
                    cost,
                    null
            );
        } catch (Exception ex) {
            plugin.getLogger().severe("Unexpected error during socket transaction for " + player.getName() + ": " + ex.getMessage());
            return refundAndRestore(player, targetItem, materialItem, preview, cost);
        }
    }

    private SocketResult refundAndRestore(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            SocketManager.SocketPreview preview,
            double chargedCost
    ) {
        if (chargedCost > 0.0) {
            economy.refund(player, config.getSocketEconomyProvider(), chargedCost);
        }
        return new SocketResult(
                SocketResult.Outcome.ERROR_REFUNDED,
                targetItem.clone(),
                materialItem != null ? materialItem.clone() : null,
                preview.currentSockets(),
                preview.currentSockets(),
                preview.maxSockets(),
                preview.socketColor(),
                preview.chance(),
                chargedCost,
                "general.transaction-refunded"
        );
    }
}
