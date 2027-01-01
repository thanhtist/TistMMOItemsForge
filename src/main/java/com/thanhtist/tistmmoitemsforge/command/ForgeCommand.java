package com.thanhtist.tistmmoitemsforge.command;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handles /tistforge <upgrade|socket|gemstone|reload> with permission checks and tab completion.
 */
public final class ForgeCommand implements CommandExecutor, TabCompleter {

    public static final String PERM_USE = "tistmmoitemsforge.use";
    public static final String PERM_UPGRADE = "tistmmoitemsforge.upgrade";
    public static final String PERM_SOCKET = "tistmmoitemsforge.socket";
    public static final String PERM_GEMSTONE = "tistmmoitemsforge.gemstone";
    public static final String PERM_RELOAD = "tistmmoitemsforge.reload";
    public static final String PERM_ADMIN = "tistmmoitemsforge.admin";

    private final TistMMOItemsForge plugin;

    public ForgeCommand(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!hasAnyPermission(sender)) {
                plugin.getMessageManager().send(sender, "general.no-permission");
                return true;
            }
            plugin.getMessageManager().send(sender, "general.usage");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "upgrade" -> {
                if (!(sender instanceof Player player)) {
                    plugin.getMessageManager().send(sender, "general.player-only");
                    return true;
                }
                if (!hasFeaturePermission(player, PERM_UPGRADE)) {
                    plugin.getMessageManager().send(player, "general.no-permission");
                    return true;
                }
                plugin.getMenuManager().openMenu(player, ForgeMenuType.UPGRADE);
            }
            case "socket" -> {
                if (!(sender instanceof Player player)) {
                    plugin.getMessageManager().send(sender, "general.player-only");
                    return true;
                }
                if (!hasFeaturePermission(player, PERM_SOCKET)) {
                    plugin.getMessageManager().send(player, "general.no-permission");
                    return true;
                }
                plugin.getMenuManager().openMenu(player, ForgeMenuType.SOCKET);
            }
            case "gemstone" -> {
                if (!(sender instanceof Player player)) {
                    plugin.getMessageManager().send(sender, "general.player-only");
                    return true;
                }
                if (!hasFeaturePermission(player, PERM_GEMSTONE)) {
                    plugin.getMessageManager().send(player, "general.no-permission");
                    return true;
                }
                plugin.getMenuManager().openMenu(player, ForgeMenuType.GEMSTONE);
            }
            case "reload" -> {
                if (!sender.hasPermission(PERM_RELOAD) && !sender.hasPermission(PERM_ADMIN)) {
                    plugin.getMessageManager().send(sender, "general.no-permission");
                    return true;
                }
                boolean ok = plugin.reloadAll();
                plugin.getMessageManager().send(sender, ok ? "general.reload-success" : "general.reload-failed");
            }
            default -> {
                if (!hasAnyPermission(sender)) {
                    plugin.getMessageManager().send(sender, "general.no-permission");
                    return true;
                }
                plugin.getMessageManager().send(sender, "general.usage");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> completions = new ArrayList<>();
        if (hasFeaturePermission(sender, PERM_UPGRADE) && "upgrade".startsWith(prefix)) {
            completions.add("upgrade");
        }
        if (hasFeaturePermission(sender, PERM_SOCKET) && "socket".startsWith(prefix)) {
            completions.add("socket");
        }
        if (hasFeaturePermission(sender, PERM_GEMSTONE) && "gemstone".startsWith(prefix)) {
            completions.add("gemstone");
        }
        if ((sender.hasPermission(PERM_RELOAD) || sender.hasPermission(PERM_ADMIN)) && "reload".startsWith(prefix)) {
            completions.add("reload");
        }
        return completions;
    }

    private boolean hasFeaturePermission(CommandSender sender, String featurePerm) {
        if (sender.hasPermission(PERM_ADMIN)) {
            return true;
        }
        return sender.hasPermission(PERM_USE) && sender.hasPermission(featurePerm);
    }

    private boolean hasAnyPermission(CommandSender sender) {
        return sender.hasPermission(PERM_ADMIN)
                || sender.hasPermission(PERM_USE)
                || sender.hasPermission(PERM_RELOAD);
    }
}
