package com.thanhtist.tistmmoitemsforge.config;

import java.util.Collections;
import java.util.List;

/**
 * Configuration model for a single GUI button, filler, or decorative icon.
 */
public record MenuButtonConfig(
        boolean enabled,
        List<Integer> slots,
        String material,
        int customModelData,
        int amount,
        boolean glow,
        boolean hideTooltip,
        String name,
        List<String> lore
) {
    public MenuButtonConfig {
        slots = slots == null ? Collections.emptyList() : List.copyOf(slots);
        material = material == null || material.isBlank() ? "STONE" : material.trim();
        customModelData = Math.max(0, customModelData);
        amount = Math.max(1, Math.min(64, amount));
        name = name == null ? "" : name;
        lore = lore == null ? Collections.emptyList() : List.copyOf(lore);
    }
}
