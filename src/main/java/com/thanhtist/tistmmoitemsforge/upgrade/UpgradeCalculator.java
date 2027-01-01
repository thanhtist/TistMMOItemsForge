package com.thanhtist.tistmmoitemsforge.upgrade;

import java.util.Set;

/**
 * Pure deterministic calculation helpers for upgrade probability and downgrade rules (unit-testable).
 */
public final class UpgradeCalculator {

    private UpgradeCalculator() {
    }

    public static double computeTotalChance(double baseChance, double luckyBonus, double maxChanceCap) {
        double safeBase = Math.max(0.0, Math.min(100.0, baseChance));
        double safeBonus = Math.max(0.0, luckyBonus);
        double cap = Math.max(safeBase, Math.min(100.0, maxChanceCap));
        return Math.min(cap, safeBase + safeBonus);
    }

    public static boolean isDowngradeRisk(boolean downgradeEnabled, Set<Integer> downgradeLevels, int currentLevel) {
        return downgradeEnabled && downgradeLevels != null && downgradeLevels.contains(currentLevel);
    }

    public static boolean shouldDowngradeOnFailure(
            boolean downgradeEnabled,
            Set<Integer> downgradeLevels,
            int currentLevel,
            boolean hasProtectionScroll,
            boolean protectionPreventsDowngrade
    ) {
        if (!isDowngradeRisk(downgradeEnabled, downgradeLevels, currentLevel)) {
            return false;
        }
        return !(hasProtectionScroll && protectionPreventsDowngrade);
    }

    public static int computeDowngradedLevel(int currentLevel, int downgradeAmount, int minLevelFloor) {
        int safeFloor = Math.max(0, minLevelFloor);
        int safeAmount = Math.max(0, downgradeAmount);
        return Math.max(safeFloor, currentLevel - safeAmount);
    }
}
