package com.thanhtist.tistmmoitemsforge.socket;

import org.bukkit.inventory.ItemStack;

/**
 * Immutable outcome of a gem socket punching transaction.
 */
public record SocketResult(
        Outcome outcome,
        ItemStack resultItem,
        ItemStack remainingMaterial,
        int oldSockets,
        int newSockets,
        int maxSockets,
        String socketColor,
        double chance,
        double chargedCost,
        String errorMessageKey
) {
    public enum Outcome {
        SUCCESS,
        FAIL,
        ERROR_REFUNDED
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }

    public boolean isError() {
        return outcome == Outcome.ERROR_REFUNDED;
    }
}
