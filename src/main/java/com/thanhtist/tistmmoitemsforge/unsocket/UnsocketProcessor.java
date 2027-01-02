package com.thanhtist.tistmmoitemsforge.unsocket;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.SocketSlotInfo;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Atomically executes Gem Stone unsocketing via MMOItems' official API with safe economy refunds on error.
 */
public final class UnsocketProcessor {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public UnsocketProcessor(JavaPlugin plugin, ConfigManager config, MMOItemsHook mmoItems, EconomyManager economy) {
        this.plugin = plugin;
        this.config = config;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public UnsocketResult execute(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            UnsocketManager.UnsocketPreview preview
    ) {
        SocketSlotInfo targetGem = preview.targetGemSocket();
        String gemName = targetGem != null ? targetGem.gemName() : "Gem Stone";
        int socketIndex = targetGem != null ? targetGem.index() : 1;
        String socketColor = targetGem != null ? targetGem.socketColor() : "Uncolored";
        double cost = preview.cost();
        var provider = config.getUnsocketEconomyProvider();

        if (cost > 0.0 && !economy.charge(player, provider, config.isUnsocketEconomyEnabled(), cost)) {
            return new UnsocketResult(
                    UnsocketResult.Outcome.ERROR_REFUNDED,
                    targetItem.clone(),
                    null,
                    materialItem != null ? materialItem.clone() : null,
                    gemName,
                    socketIndex,
                    socketColor,
                    0.0,
                    "general.not-enough-money"
            );
        }

        try {
            boolean success = preview.chance() >= 100.0 || ThreadLocalRandom.current().nextDouble(100.0) < preview.chance();
            ItemStack remainingMat = materialItem != null ? materialItem.clone() : null;

            if (!success) {
                if (config.isUnsocketMaterialEnabled() && config.isUnsocketMaterialConsumeOnFail() && preview.requiredMaterialAmount() > 0) {
                    remainingMat = ItemStackUtil.decrement(remainingMat, preview.requiredMaterialAmount());
                }
                if (config.isUnsocketDestroyGemOnFail() && targetGem != null && targetGem.historicUuid() != null) {
                    MMOItemsHook.GemUnsocketOutcome destroyOutcome = mmoItems.unsocketGemStone(targetItem, targetGem.historicUuid(), false);
                    if (destroyOutcome.success() && destroyOutcome.updatedItem() != null) {
                        return new UnsocketResult(
                                UnsocketResult.Outcome.FAIL_DESTROY_GEM,
                                destroyOutcome.updatedItem(),
                                null,
                                remainingMat,
                                gemName,
                                socketIndex,
                                socketColor,
                                cost,
                                null
                        );
                    }
                }
                return new UnsocketResult(
                        UnsocketResult.Outcome.FAIL_KEEP,
                        targetItem.clone(),
                        null,
                        remainingMat,
                        gemName,
                        socketIndex,
                        socketColor,
                        cost,
                        null
                );
            }

            if (targetGem == null || targetGem.historicUuid() == null) {
                return refundAndRestore(player, targetItem, materialItem, gemName, socketIndex, socketColor, cost);
            }

            MMOItemsHook.GemUnsocketOutcome outcome = mmoItems.unsocketGemStone(
                    targetItem, targetGem.historicUuid(), config.isUnsocketReturnGem()
            );
            if (!outcome.success() || outcome.updatedItem() == null) {
                return refundAndRestore(player, targetItem, materialItem, gemName, socketIndex, socketColor, cost);
            }

            if (config.isUnsocketMaterialEnabled() && preview.requiredMaterialAmount() > 0) {
                remainingMat = ItemStackUtil.decrement(remainingMat, preview.requiredMaterialAmount());
            }

            return new UnsocketResult(
                    UnsocketResult.Outcome.SUCCESS,
                    outcome.updatedItem(),
                    outcome.extractedGem(),
                    remainingMat,
                    outcome.gemName(),
                    socketIndex,
                    outcome.socketColor(),
                    cost,
                    null
            );
        } catch (Exception ex) {
            plugin.getLogger().severe("Unexpected error during unsocket transaction for " + player.getName() + ": " + ex.getMessage());
            return refundAndRestore(player, targetItem, materialItem, gemName, socketIndex, socketColor, cost);
        }
    }

    private UnsocketResult refundAndRestore(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            String gemName,
            int socketIndex,
            String socketColor,
            double chargedCost
    ) {
        if (chargedCost > 0.0) {
            economy.refund(player, config.getUnsocketEconomyProvider(), chargedCost);
        }
        return new UnsocketResult(
                UnsocketResult.Outcome.ERROR_REFUNDED,
                targetItem.clone(),
                null,
                materialItem != null ? materialItem.clone() : null,
                gemName,
                socketIndex,
                socketColor,
                chargedCost,
                "general.transaction-refunded"
        );
    }
}
