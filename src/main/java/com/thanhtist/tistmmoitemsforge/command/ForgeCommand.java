package com.thanhtist.tistmmoitemsforge.command;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem;
import net.Indyuce.mmoitems.stat.data.UpgradeData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Handles /tistforge (/tforge) commands:
 * - upgrade / socket / gemstone: open directly with NO permission required
 * - reload / admin: strictly require tistmmoitemsforge.admin
 */
public final class ForgeCommand implements CommandExecutor, TabCompleter {

    public static final String PERM_ADMIN = "tistmmoitemsforge.admin";

    private final TistMMOItemsForge plugin;

    public ForgeCommand(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "upgrade" -> openGuiNoPerm(sender, ForgeMenuType.UPGRADE);
            case "socket" -> openGuiNoPerm(sender, ForgeMenuType.SOCKET);
            case "gemstone" -> openGuiNoPerm(sender, ForgeMenuType.GEMSTONE);
            case "unsocket" -> openGuiNoPerm(sender, ForgeMenuType.UNSOCKET);
            case "reload" -> {
                if (!sender.hasPermission(PERM_ADMIN)) {
                    plugin.getMessageManager().send(sender, "general.no-permission");
                    return true;
                }
                boolean ok = plugin.reloadAll();
                plugin.getMessageManager().send(sender, ok ? "general.reload-success" : "general.reload-failed");
            }
            case "admin" -> {
                if (!sender.hasPermission(PERM_ADMIN)) {
                    plugin.getMessageManager().send(sender, "general.no-permission");
                    return true;
                }
                handleAdminCommand(sender, args);
            }
            default -> sendUsage(sender);
        }
        return true;
    }

    private void openGuiNoPerm(CommandSender sender, ForgeMenuType menuType) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "general.player-only");
            return;
        }
        plugin.getMenuManager().openMenu(player, menuType);
    }

    private void sendUsage(CommandSender sender) {
        plugin.getMessageManager().send(sender, "general.usage");
        if (sender.hasPermission(PERM_ADMIN)) {
            plugin.getMessageManager().send(sender, "general.usage-admin");
        }
    }

    /**
     * Syntax:
     *   /tforge admin level <add|remove|set> <amount> [player]
     *   /tforge admin socket <add|remove|set> <amount> [player] [color]
     */
    private void handleAdminCommand(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.getMessageManager().send(sender, "admin.usage");
            return;
        }

        String targetType = args[1].toLowerCase(Locale.ROOT);
        String action = args[2].toLowerCase(Locale.ROOT);
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
            if (amount < 0) {
                plugin.getMessageManager().send(sender, "admin.invalid-number");
                return;
            }
        } catch (NumberFormatException ex) {
            plugin.getMessageManager().send(sender, "admin.invalid-number");
            return;
        }

        if (!action.equals("add") && !action.equals("remove") && !action.equals("set")) {
            plugin.getMessageManager().send(sender, "admin.usage");
            return;
        }

        // Resolve target player (optional 5th argument; defaults to sender if player)
        Player targetPlayer;
        if (args.length >= 5) {
            targetPlayer = Bukkit.getPlayerExact(args[4]);
            if (targetPlayer == null || !targetPlayer.isOnline()) {
                plugin.getMessageManager().send(sender, "admin.player-not-found", Map.of("%player%", args[4]));
                return;
            }
        } else if (sender instanceof Player self) {
            targetPlayer = self;
        } else {
            plugin.getMessageManager().send(sender, "admin.console-requires-player");
            return;
        }

        ItemStack held = targetPlayer.getInventory().getItemInMainHand();
        MMOItemsHook mmoItems = plugin.getMMOItemsHook();
        if (ItemStackUtil.isEmpty(held) || !mmoItems.isMMOItem(held)) {
            plugin.getMessageManager().send(sender, "admin.must-hold-mmoitem", Map.of("%player%", targetPlayer.getName()));
            return;
        }

        switch (targetType) {
            case "level", "upgrade", "lvl" -> handleAdminLevel(sender, targetPlayer, held, action, amount);
            case "socket", "gem", "sockets" -> {
                String color = args.length >= 6 ? args[5] : plugin.getConfigManager().getSocketDefaultColor();
                handleAdminSocket(sender, targetPlayer, held, action, amount, color);
            }
            default -> plugin.getMessageManager().send(sender, "admin.usage");
        }
    }

    private void handleAdminLevel(CommandSender sender, Player target, ItemStack held, String action, int amount) {
        MMOItemsHook mmoItems = plugin.getMMOItemsHook();
        LiveMMOItem live = mmoItems.toLiveMMOItem(held);
        UpgradeData upgradeData = mmoItems.getUpgradeData(live);

        int oldLevel = 0;
        int minFloor = plugin.getConfigManager().getUpgradeMinLevel();
        int configMax = plugin.getConfigManager().getUpgradeMaxLevel();
        int effectiveMax = configMax;
        String fallbackTemplate = null;

        if (upgradeData != null && upgradeData.getTemplate() != null) {
            oldLevel = Math.max(0, upgradeData.getLevel());
            minFloor = Math.max(minFloor, upgradeData.getMin());
            int mmoMax = upgradeData.getMax();
            effectiveMax = (mmoMax > 0) ? Math.min(configMax, mmoMax) : configMax;
        } else {
            String typeId = mmoItems.getTypeId(held);
            fallbackTemplate = plugin.getConfigManager().resolveAdminFallbackUpgradeTemplate(typeId);
            if (fallbackTemplate == null || !mmoItems.templateExists(fallbackTemplate)) {
                plugin.getMessageManager().send(sender, "admin.no-upgrade-template");
                return;
            }
        }

        long requestedLevel = switch (action) {
            case "add" -> (long) oldLevel + amount;
            case "remove" -> Math.max(minFloor, (long) oldLevel - amount);
            case "set" -> Math.max(minFloor, (long) amount);
            default -> oldLevel;
        };

        if ((action.equals("add") || action.equals("set")) && requestedLevel > effectiveMax) {
            plugin.getMessageManager().sendWithFallback(
                    sender,
                    "admin.level-exceeds-max",
                    "%prefix%&cKhông thể vượt quá cấp độ tối đa &e+%max_level%&c trong cấu hình! (Yêu cầu: &f+%requested%&c)",
                    Map.of(
                            "%player%", target.getName(),
                            "%requested%", String.valueOf(requestedLevel),
                            "%current_level%", String.valueOf(oldLevel),
                            "%max_level%", String.valueOf(effectiveMax)
                    )
            );
            return;
        }

        int newLevel = (int) requestedLevel;
        ItemStack updated = mmoItems.applyUpgradeLevel(held, newLevel, fallbackTemplate, effectiveMax, minFloor);
        if (updated == null || updated.getType().isAir()) {
            plugin.getMessageManager().send(sender, "admin.operation-failed");
            return;
        }

        target.getInventory().setItemInMainHand(updated);
        Map<String, String> ph = Map.of(
                "%player%", target.getName(),
                "%item_name%", TextUtil.getItemDisplayNameLegacy(updated),
                "%old_level%", String.valueOf(oldLevel),
                "%new_level%", String.valueOf(newLevel)
        );
        plugin.getMessageManager().send(sender, "admin.level-updated", ph);
        if (!sender.equals(target)) {
            plugin.getMessageManager().send(target, "admin.level-updated-target", ph);
        }
    }

    private void handleAdminSocket(CommandSender sender, Player target, ItemStack held, String action, int amount, String color) {
        MMOItemsHook mmoItems = plugin.getMMOItemsHook();
        int oldEmpty = mmoItems.getEmptySocketCount(held);
        int filled = mmoItems.getFilledSocketCount(held);
        int maxSockets = plugin.getConfigManager().getSocketMaxSockets();

        if (action.equals("remove") && oldEmpty <= 0) {
            plugin.getMessageManager().send(sender, "admin.socket-nothing-to-remove", Map.of("%player%", target.getName()));
            return;
        }

        if (action.equals("add") || action.equals("set")) {
            long requestedTotal = action.equals("add")
                    ? (long) filled + oldEmpty + amount
                    : (long) filled + amount;
            if (requestedTotal > maxSockets) {
                plugin.getMessageManager().sendWithFallback(
                        sender,
                        "admin.socket-exceeds-max",
                        "%prefix%&cKhông thể vượt quá giới hạn tối đa &e%max_sockets% &cô ngọc trong cấu hình! (Tổng yêu cầu: &f%requested%&c, Đã khảm: &b%filled_sockets%&c)",
                        Map.of(
                                "%player%", target.getName(),
                                "%requested%", String.valueOf(requestedTotal),
                                "%max_sockets%", String.valueOf(maxSockets),
                                "%filled_sockets%", String.valueOf(filled),
                                "%empty_sockets%", String.valueOf(oldEmpty)
                        )
                );
                return;
            }
        }

        ItemStack updated = switch (action) {
            case "add" -> mmoItems.addEmptySockets(held, amount, color);
            case "remove" -> mmoItems.removeEmptySockets(held, amount);
            case "set" -> mmoItems.setEmptySockets(held, amount, color);
            default -> null;
        };

        if (updated == null || updated.getType().isAir()) {
            plugin.getMessageManager().send(sender, "admin.operation-failed");
            return;
        }

        target.getInventory().setItemInMainHand(updated);
        int newEmpty = mmoItems.getEmptySocketCount(updated);
        Map<String, String> ph = Map.of(
                "%player%", target.getName(),
                "%item_name%", TextUtil.getItemDisplayNameLegacy(updated),
                "%old_sockets%", String.valueOf(oldEmpty),
                "%new_sockets%", String.valueOf(newEmpty),
                "%total_sockets%", String.valueOf(newEmpty + filled)
        );
        plugin.getMessageManager().send(sender, "admin.socket-updated", ph);
        if (!sender.equals(target)) {
            plugin.getMessageManager().send(target, "admin.socket-updated-target", ph);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("upgrade", "socket", "gemstone", "unsocket"));
            if (sender.hasPermission(PERM_ADMIN)) {
                options.add("admin");
                options.add("reload");
            }
            return filterPrefix(options, args[0]);
        }

        if (!args[0].equalsIgnoreCase("admin") || !sender.hasPermission(PERM_ADMIN)) {
            return List.of();
        }

        if (args.length == 2) {
            return filterPrefix(List.of("level", "socket"), args[1]);
        }
        if (args.length == 3) {
            return filterPrefix(List.of("add", "remove", "set"), args[2]);
        }
        if (args.length == 4) {
            return filterPrefix(List.of("1", "2", "3", "5"), args[3]);
        }
        if (args.length == 5) {
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                names.add(online.getName());
            }
            return filterPrefix(names, args[4]);
        }
        if (args.length == 6 && (args[1].equalsIgnoreCase("socket") || args[1].equalsIgnoreCase("sockets"))) {
            return filterPrefix(List.of("Uncolored", "Red", "Blue", "Green", "Yellow"), args[5]);
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String rawPrefix) {
        String prefix = rawPrefix == null ? "" : rawPrefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                out.add(opt);
            }
        }
        return out;
    }
}
