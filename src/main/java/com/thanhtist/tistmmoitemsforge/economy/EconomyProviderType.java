package com.thanhtist.tistmmoitemsforge.economy;

import java.util.Locale;

/**
 * Supported economy providers selectable globally or independently per GUI (Upgrade, Socket, Gemstone).
 */
public enum EconomyProviderType {
    VAULT,
    PLAYERPOINTS;

    public static EconomyProviderType parse(String raw, EconomyProviderType fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback != null ? fallback : VAULT;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace("-", "").replace("_", "");
        return switch (normalized) {
            case "PLAYERPOINTS", "POINTS", "PP" -> PLAYERPOINTS;
            case "VAULT", "MONEY", "ESSENTIALS" -> VAULT;
            default -> fallback != null ? fallback : VAULT;
        };
    }
}
