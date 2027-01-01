package com.thanhtist.tistmmoitemsforge.upgrade;

import org.bukkit.inventory.ItemStack;

/**
 * Immutable outcome of an equipment upgrade transaction.
 */
public record UpgradeResult(
        Outcome outcome,
        ItemStack resultItem,
        ItemStack remainingMaterial,
        ItemStack remainingLucky,
        ItemStack remainingProtection,
        int oldLevel,
        int newLevel,
        double totalChance,
        double chargedCost,
        String errorMessageKey
) {
    public enum Outcome {
        SUCCESS,
        FAIL_KEEP,
        FAIL_PROTECTED,
        FAIL_DOWNGRADE,
        ERROR_REFUNDED
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }

    public boolean isError() {
        return outcome == Outcome.ERROR_REFUNDED;
    }
}
