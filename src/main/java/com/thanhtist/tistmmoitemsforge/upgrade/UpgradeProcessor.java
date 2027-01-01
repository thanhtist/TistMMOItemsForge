package com.thanhtist.tistmmoitemsforge.upgrade;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Atomically charges economy, rolls RNG once, applies MMOItems upgrade/downgrade,
 * and refunds safely on any unexpected error.
 */
public final class UpgradeProcessor {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public UpgradeProcessor(JavaPlugin plugin, ConfigManager config, MMOItemsHook mmoItems, EconomyManager economy) {
        this.plugin = plugin;
        this.config = config;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public UpgradeResult execute(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            ItemStack luckyItem,
            ItemStack protectionItem,
            UpgradeManager.UpgradePreview preview
    ) {
        double cost = preview.cost();
        var provider = config.getUpgradeEconomyProvider();
        if (cost > 0.0 && !economy.charge(player, provider, config.isUpgradeEconomyEnabled(), cost)) {
            return new UpgradeResult(
                    UpgradeResult.Outcome.ERROR_REFUNDED,
                    targetItem.clone(),
                    materialItem != null ? materialItem.clone() : null,
                    luckyItem != null ? luckyItem.clone() : null,
                    protectionItem != null ? protectionItem.clone() : null,
                    preview.currentLevel(),
                    preview.currentLevel(),
                    preview.totalChance(),
                    0.0,
                    "general.not-enough-money"
            );
        }

        try {
            // Roll RNG strictly ONCE before animation
            double roll = ThreadLocalRandom.current().nextDouble(100.0);
            boolean success = roll < preview.totalChance();

            ItemStack remainingMat = ItemStackUtil.decrement(materialItem, preview.requiredMaterialAmount());
            ItemStack remainingLucky = luckyItem != null ? luckyItem.clone() : null;
            ItemStack remainingProtect = protectionItem != null ? protectionItem.clone() : null;

            if (success) {
                ItemStack upgraded = mmoItems.applyUpgradeLevel(
                        targetItem, preview.nextLevel(),
                        preview.fallbackTemplateId(), preview.maxLevel(), preview.minLevelFloor()
                );
                if (upgraded == null || upgraded.getType().isAir()) {
                    return refundAndRestore(player, targetItem, materialItem, luckyItem, protectionItem, preview, cost);
                }

                if (preview.requiredLuckyAmount() > 0) {
                    remainingLucky = ItemStackUtil.decrement(remainingLucky, preview.requiredLuckyAmount());
                }
                if (preview.hasProtection() && config.isProtectionConsumeOnSuccess() && preview.requiredProtectionAmount() > 0) {
                    remainingProtect = ItemStackUtil.decrement(remainingProtect, preview.requiredProtectionAmount());
                }

                return new UpgradeResult(
                        UpgradeResult.Outcome.SUCCESS,
                        upgraded,
                        remainingMat,
                        remainingLucky,
                        remainingProtect,
                        preview.currentLevel(),
                        preview.nextLevel(),
                        preview.totalChance(),
                        cost,
                        null
                );
            }

            // Failure path
            if (config.isLuckyStoneConsumeOnFail() && preview.requiredLuckyAmount() > 0) {
                remainingLucky = ItemStackUtil.decrement(remainingLucky, preview.requiredLuckyAmount());
            }

            boolean downgradeRisk = preview.downgradeRisk();
            boolean shouldDowngrade = UpgradeCalculator.shouldDowngradeOnFailure(
                    config.isDowngradeEnabled(),
                    config.getDowngradeLevels(),
                    preview.currentLevel(),
                    preview.hasProtection(),
                    config.isProtectionPreventDowngrade()
            );

            // Consume protection scroll on failure according to config
            if (preview.hasProtection() && config.isProtectionConsumeOnFail() && preview.requiredProtectionAmount() > 0) {
                remainingProtect = ItemStackUtil.decrement(remainingProtect, preview.requiredProtectionAmount());
            }

            if (downgradeRisk && preview.hasProtection() && config.isProtectionPreventDowngrade()) {
                return new UpgradeResult(
                        UpgradeResult.Outcome.FAIL_PROTECTED,
                        targetItem.clone(),
                        remainingMat,
                        remainingLucky,
                        remainingProtect,
                        preview.currentLevel(),
                        preview.currentLevel(),
                        preview.totalChance(),
                        cost,
                        null
                );
            }

            if (shouldDowngrade) {
                int newLevel = UpgradeCalculator.computeDowngradedLevel(
                        preview.currentLevel(),
                        config.getDowngradeAmount(),
                        preview.minLevelFloor()
                );
                if (newLevel != preview.currentLevel()) {
                    ItemStack downgraded = mmoItems.applyUpgradeLevel(
                            targetItem, newLevel,
                            preview.fallbackTemplateId(), preview.maxLevel(), preview.minLevelFloor()
                    );
                    if (downgraded == null || downgraded.getType().isAir()) {
                        return refundAndRestore(player, targetItem, materialItem, luckyItem, protectionItem, preview, cost);
                    }
                    return new UpgradeResult(
                            UpgradeResult.Outcome.FAIL_DOWNGRADE,
                            downgraded,
                            remainingMat,
                            remainingLucky,
                            remainingProtect,
                            preview.currentLevel(),
                            newLevel,
                            preview.totalChance(),
                            cost,
                            null
                    );
                }
            }

            return new UpgradeResult(
                    UpgradeResult.Outcome.FAIL_KEEP,
                    targetItem.clone(),
                    remainingMat,
                    remainingLucky,
                    remainingProtect,
                    preview.currentLevel(),
                    preview.currentLevel(),
                    preview.totalChance(),
                    cost,
                    null
            );
        } catch (Exception ex) {
            plugin.getLogger().severe("Unexpected error during upgrade transaction for " + player.getName() + ": " + ex.getMessage());
            return refundAndRestore(player, targetItem, materialItem, luckyItem, protectionItem, preview, cost);
        }
    }

    private UpgradeResult refundAndRestore(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            ItemStack luckyItem,
            ItemStack protectionItem,
            UpgradeManager.UpgradePreview preview,
            double chargedCost
    ) {
        if (chargedCost > 0.0) {
            economy.refund(player, config.getUpgradeEconomyProvider(), chargedCost);
        }
        return new UpgradeResult(
                UpgradeResult.Outcome.ERROR_REFUNDED,
                targetItem.clone(),
                materialItem != null ? materialItem.clone() : null,
                luckyItem != null ? luckyItem.clone() : null,
                protectionItem != null ? protectionItem.clone() : null,
                preview.currentLevel(),
                preview.currentLevel(),
                preview.totalChance(),
                chargedCost,
                "general.transaction-refunded"
        );
    }
}
