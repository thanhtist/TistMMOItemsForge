package com.thanhtist.tistmmoitemsforge.model;

import java.util.Locale;
import java.util.Objects;

/**
 * Strongly-typed reference to an MMOItems item by Type and ID (never display name or lore).
 */
public record MMOItemRef(
        String key,
        String type,
        String id,
        int amount,
        double bonusChance,
        String displayName
) {
    public MMOItemRef(String key, String type, String id, int amount, double bonusChance) {
        this(key, type, id, amount, bonusChance, "");
    }

    public MMOItemRef {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
        type = type.trim().toUpperCase(Locale.ROOT);
        id = id.trim().toUpperCase(Locale.ROOT);
        amount = Math.max(1, amount);
        bonusChance = Math.max(0.0, bonusChance);
        displayName = displayName == null ? "" : displayName.trim();
    }

    public String canonicalKey() {
        return type + ":" + id;
    }

    public boolean matches(String itemType, String itemId) {
        if (itemType == null || itemId == null) {
            return false;
        }
        return type.equalsIgnoreCase(itemType.trim()) && id.equalsIgnoreCase(itemId.trim());
    }
}
