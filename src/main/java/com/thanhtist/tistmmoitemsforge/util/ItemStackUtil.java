package com.thanhtist.tistmmoitemsforge.util;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.thanhtist.tistmmoitemsforge.config.MenuButtonConfig;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Utility methods for building GUI items and safely returning/decrementing player ItemStacks.
 */
public final class ItemStackUtil {

    private ItemStackUtil() {
    }

    public static ItemStack buildButton(MenuButtonConfig config, Player player, Map<String, String> placeholders) {
        ItemStack stack = resolveBaseItem(config.material(), config.customModelData());
        int amount = Math.max(1, Math.min(64, config.amount()));
        stack.setAmount(amount);

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }

        if (config.name() != null && !config.name().isEmpty()) {
            meta.displayName(TextUtil.parseItemText(config.name(), player, placeholders));
        }

        if (config.lore() != null && !config.lore().isEmpty()) {
            meta.lore(TextUtil.parseItemLore(config.lore(), player, placeholders));
        }

        if (config.customModelData() > 0) {
            meta.setCustomModelData(config.customModelData());
        }

        if (config.glow()) {
            meta.setEnchantmentGlintOverride(true);
        }

        if (config.hideTooltip()) {
            meta.setHideTooltip(true);
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack buildAnimationIcon(
            String materialName,
            int customModelData,
            int amount,
            String displayName,
            java.util.List<String> lore,
            boolean glow,
            boolean hideTooltip
    ) {
        ItemStack stack = resolveBaseItem(materialName, customModelData);
        stack.setAmount(Math.max(1, Math.min(64, amount)));

        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.parseItemText(displayName != null ? displayName : " "));
            if (lore != null && !lore.isEmpty()) {
                meta.lore(TextUtil.parseItemLore(lore, null, Map.of()));
            }
            if (customModelData > 0) {
                meta.setCustomModelData(customModelData);
            }
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            if (hideTooltip) {
                meta.setHideTooltip(true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static ItemStack resolveBaseItem(String rawMaterial, int customModelData) {
        if (rawMaterial == null || rawMaterial.isBlank()) {
            return new ItemStack(Material.STONE);
        }
        String trimmed = rawMaterial.trim();

        // Support BASEHEAD-<base64>
        if (trimmed.regionMatches(true, 0, "BASEHEAD-", 0, 9)) {
            return createBaseHead(trimmed.substring(9).trim());
        }

        // Support MMOITEMS:TYPE:ID
        if (trimmed.regionMatches(true, 0, "MMOITEMS:", 0, 9)) {
            String[] parts = trimmed.split(":", 3);
            if (parts.length == 3) {
                ItemStack mmoStack = MMOItemsHook.getItemStack(parts[1], parts[2]);
                if (mmoStack != null && !mmoStack.getType().isAir()) {
                    return mmoStack.clone();
                }
            }
            return new ItemStack(Material.BARRIER);
        }

        Material mat = Material.matchMaterial(trimmed);
        if (mat == null || !mat.isItem()) {
            return new ItemStack(Material.PAPER);
        }
        ItemStack stack = new ItemStack(mat);
        if (customModelData > 0) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.setCustomModelData(customModelData);
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }

    private static ItemStack createBaseHead(String base64) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (base64.isEmpty()) {
            return head;
        }
        if (head.getItemMeta() instanceof SkullMeta skullMeta) {
            PlayerProfile profile = Bukkit.createProfile(
                    UUID.nameUUIDFromBytes(base64.getBytes(StandardCharsets.UTF_8)),
                    "tist_forge"
            );
            profile.setProperty(new ProfileProperty("textures", base64));
            skullMeta.setPlayerProfile(profile);
            head.setItemMeta(skullMeta);
        }
        return head;
    }

    /**
     * Returns a cloned stack with `amount` deducted, or null if depleted.
     */
    public static ItemStack decrement(ItemStack stack, int amount) {
        if (stack == null || stack.getType().isAir() || amount <= 0) {
            return stack == null || stack.getType().isAir() ? null : stack.clone();
        }
        int remaining = stack.getAmount() - amount;
        if (remaining <= 0) {
            return null;
        }
        ItemStack copy = stack.clone();
        copy.setAmount(remaining);
        return copy;
    }

    /**
     * Safely returns an ItemStack to a player's inventory, dropping leftovers at their feet if full.
     *
     * @return true if any item had to be dropped on the ground because inventory was full
     */
    public static boolean giveOrDrop(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.getType().isAir()) {
            return false;
        }
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack.clone());
        if (leftovers.isEmpty()) {
            return false;
        }
        for (ItemStack leftover : leftovers.values()) {
            if (leftover != null && !leftover.getType().isAir()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
        return true;
    }

    public static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType().isAir() || stack.getAmount() <= 0;
    }
}
