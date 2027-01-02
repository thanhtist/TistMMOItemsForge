package com.thanhtist.tistmmoitemsforge.unsocket;

import org.bukkit.inventory.ItemStack;

/**
 * Immutable outcome of a Gem Stone unsocketing transaction.
 */
public record UnsocketResult(
        Outcome outcome,
        ItemStack resultItem,
        ItemStack extractedGem,
        ItemStack remainingMaterial,
        String gemName,
        int socketIndex,
        String socketColor,
        double chargedCost,
        String errorMessageKey
) {
    public enum Outcome {
        SUCCESS,
        FAIL_KEEP,
        FAIL_DESTROY_GEM,
        ERROR_REFUNDED
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }

    public boolean isError() {
        return outcome == Outcome.ERROR_REFUNDED;
    }
}
