package com.thanhtist.tistmmoitemsforge;

import com.thanhtist.tistmmoitemsforge.upgrade.UpgradeCalculator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpgradeCalculatorTest {

    @Test
    void totalChanceRespectsLuckyBonusAndMaxCap() {
        assertEquals(60.0, UpgradeCalculator.computeTotalChance(50.0, 10.0, 100.0), 0.001);
        assertEquals(95.0, UpgradeCalculator.computeTotalChance(90.0, 15.0, 95.0), 0.001);
        assertEquals(100.0, UpgradeCalculator.computeTotalChance(95.0, 20.0, 100.0), 0.001);
        assertEquals(80.0, UpgradeCalculator.computeTotalChance(80.0, -5.0, 100.0), 0.001);
    }

    @Test
    void downgradeOnlyAppliesToConfiguredLevelsUnlessProtected() {
        Set<Integer> levels = Set.of(1, 3, 5, 7);

        assertTrue(UpgradeCalculator.shouldDowngradeOnFailure(true, levels, 3, false, true));
        assertFalse(UpgradeCalculator.shouldDowngradeOnFailure(true, levels, 2, false, true));
        assertFalse(UpgradeCalculator.shouldDowngradeOnFailure(true, levels, 3, true, true));
        assertTrue(UpgradeCalculator.shouldDowngradeOnFailure(true, levels, 3, true, false));
        assertFalse(UpgradeCalculator.shouldDowngradeOnFailure(false, levels, 3, false, true));
    }

    @Test
    void downgradedLevelNeverDropsBelowFloor() {
        assertEquals(4, UpgradeCalculator.computeDowngradedLevel(5, 1, 0));
        assertEquals(0, UpgradeCalculator.computeDowngradedLevel(1, 3, 0));
        assertEquals(2, UpgradeCalculator.computeDowngradedLevel(3, 2, 2));
    }
}
