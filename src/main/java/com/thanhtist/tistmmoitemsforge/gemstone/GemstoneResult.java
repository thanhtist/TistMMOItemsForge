package com.thanhtist.tistmmoitemsforge.gemstone;

import org.bukkit.inventory.ItemStack;

/**
 * Immutable outcome of a Gem Stone insertion transaction.
 */
public record GemstoneResult(
        Outcome outcome,
        ItemStack resultItem,
        ItemStack remainingGem,
        String gemName,
        int socketIndex,
        String socketColor,
        double chargedCost,
        String errorMessageKey
) {
    public enum Outcome {
        SUCCESS,
        REJECTED_REFUNDED,
        ERROR_REFUNDED
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }
}
