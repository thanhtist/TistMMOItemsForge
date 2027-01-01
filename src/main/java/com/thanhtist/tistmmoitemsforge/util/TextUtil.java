package com.thanhtist.tistmmoitemsforge.util;

import com.thanhtist.tistmmoitemsforge.integration.PlaceholderHook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles legacy (&a), hex (&#RRGGBB and <#RRGGBB>), placeholder substitution,
 * and optional PlaceholderAPI expansion.
 */
public final class TextUtil {

    private static final Pattern ANGLE_HEX_PATTERN = Pattern.compile("<#([A-Fa-f0-9]{6})>");
    private static final Pattern AMP_HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer AMPERSAND_SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final LegacyComponentSerializer SECTION_SERIALIZER = LegacyComponentSerializer.legacySection();
    private static final DecimalFormat CHANCE_FORMAT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private TextUtil() {
    }

    public static String applyPlaceholders(String input, Player player, Map<String, String> placeholders) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String result = input;
        if (placeholders != null && !placeholders.isEmpty()) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    result = result.replace(entry.getKey(), entry.getValue());
                }
            }
        }
        if (player != null) {
            result = PlaceholderHook.apply(player, result);
        }
        return result;
    }

    public static Component parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }
        String normalized = normalizeHex(raw);
        // Convert any section signs to ampersand so both & and § work seamlessly
        normalized = normalized.replace('§', '&');
        return AMPERSAND_SERIALIZER.deserialize(normalized);
    }

    public static Component parseItemText(String raw) {
        return parse(raw).decoration(TextDecoration.ITALIC, false);
    }

    public static Component parseItemText(String raw, Player player, Map<String, String> placeholders) {
        return parseItemText(applyPlaceholders(raw, player, placeholders));
    }

    public static List<Component> parseItemLore(List<String> lines, Player player, Map<String, String> placeholders) {
        List<Component> result = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        for (String line : lines) {
            result.add(parseItemText(line, player, placeholders));
        }
        return result;
    }

    public static String getItemDisplayNameLegacy(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return "&7Trống";
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
            return SECTION_SERIALIZER.serialize(meta.displayName()).replace('§', '&');
        }
        return "&f" + prettifyMaterial(stack.getType().name());
    }

    public static String stripColor(Component component) {
        if (component == null) {
            return "";
        }
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String formatChance(double value) {
        return CHANCE_FORMAT.format(Math.max(0.0, value));
    }

    public static String formatMoney(double amount, String pattern, String suffix) {
        DecimalFormat df = new DecimalFormat(pattern != null && !pattern.isBlank() ? pattern : "#,###",
                DecimalFormatSymbols.getInstance(Locale.US));
        String formatted = df.format(Math.max(0.0, amount));
        return suffix != null ? formatted + suffix : formatted;
    }

    private static String normalizeHex(String input) {
        String step1 = replaceHexPattern(input, ANGLE_HEX_PATTERN);
        return replaceHexPattern(step1, AMP_HEX_PATTERN);
    }

    private static String replaceHexPattern(String input, Pattern pattern) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            matcher.appendReplacement(sb, "&#" + hex);
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String prettifyMaterial(String enumName) {
        String[] parts = enumName.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }
}
