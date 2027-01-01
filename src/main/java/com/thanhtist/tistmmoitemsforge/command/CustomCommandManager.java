package com.thanhtist.tistmmoitemsforge.command;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.defaults.BukkitCommand;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dynamically registers and unregisters custom GUI commands configured in config.yml
 * directly in Paper/Leaf's Bukkit CommandMap (no permission required for players).
 */
public final class CustomCommandManager {

    private static final Set<String> RESERVED_NAMES = Set.of("tistforge", "tforge", "mmoitemsforge");

    private final TistMMOItemsForge plugin;
    private final Set<String> registeredLabels = new HashSet<>();

    public CustomCommandManager(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    public void syncFromConfig() {
        unregisterAll(false);

        CommandMap commandMap = Bukkit.getCommandMap();
        String fallbackPrefix = plugin.getName().toLowerCase(Locale.ROOT);
        Map<ForgeMenuType, List<String>> configured = plugin.getConfigManager().getCustomGuiCommands();

        int count = 0;
        for (Map.Entry<ForgeMenuType, List<String>> entry : configured.entrySet()) {
            ForgeMenuType menuType = entry.getKey();
            for (String rawName : entry.getValue()) {
                String label = normalizeCommandName(rawName);
                if (label.isEmpty() || RESERVED_NAMES.contains(label)) {
                    continue;
                }
                if (registeredLabels.contains(label)) {
                    plugin.getLogger().warning("Duplicate custom command '/" + label + "' in config.yml; skipping duplicate.");
                    continue;
                }

                BukkitCommand dynamicCmd = new DynamicGuiCommand(plugin, label, menuType);
                commandMap.register(fallbackPrefix, dynamicCmd);
                registeredLabels.add(label);
                registeredLabels.add(fallbackPrefix + ":" + label);
                count++;
            }
        }

        if (count > 0) {
            plugin.getLogger().info("Registered " + count + " custom GUI command(s) from config.yml.");
        }
        refreshOnlinePlayersCommandTree();
    }

    public void unregisterAll(boolean refreshPlayers) {
        if (registeredLabels.isEmpty()) {
            return;
        }
        CommandMap commandMap = Bukkit.getCommandMap();
        Map<String, Command> known = commandMap.getKnownCommands();
        for (String label : Set.copyOf(registeredLabels)) {
            Command existing = known.get(label);
            if (existing instanceof DynamicGuiCommand) {
                existing.unregister(commandMap);
                known.remove(label);
            }
        }
        registeredLabels.clear();
        if (refreshPlayers) {
            refreshOnlinePlayersCommandTree();
        }
    }

    private void refreshOnlinePlayersCommandTree() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateCommands();
        }
    }

    private static String normalizeCommandName(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.contains(" ")) {
            trimmed = trimmed.split("\\s+", 2)[0];
        }
        return trimmed;
    }

    private static final class DynamicGuiCommand extends BukkitCommand {

        private final TistMMOItemsForge plugin;
        private final ForgeMenuType menuType;

        private DynamicGuiCommand(TistMMOItemsForge plugin, String name, ForgeMenuType menuType) {
            super(name);
            this.plugin = plugin;
            this.menuType = menuType;
            setDescription("Open TistMMOItemsForge " + menuType.id() + " GUI.");
            setUsage("/" + name);
            // Explicitly no permission required so all players can use custom GUI commands
            setPermission(null);
        }

        @Override
        public boolean execute(CommandSender sender, String commandLabel, String[] args) {
            if (!(sender instanceof Player player)) {
                plugin.getMessageManager().send(sender, "general.player-only");
                return true;
            }
            plugin.getMenuManager().openMenu(player, menuType);
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
            return List.of();
        }
    }
}
