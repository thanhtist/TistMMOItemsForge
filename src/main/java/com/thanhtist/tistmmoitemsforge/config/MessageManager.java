package com.thanhtist.tistmmoitemsforge.config;

import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads and sends formatted messages from messages.yml with PlaceholderAPI & prefix support.
 */
public final class MessageManager {

    private final JavaPlugin plugin;
    private YamlConfiguration yaml;
    private String prefix = "&6&l[TistForge] &r";

    public MessageManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.yaml = YamlConfiguration.loadConfiguration(file);
        this.prefix = yaml.getString("prefix", "&6&l[TistForge] &r");
    }

    public void send(CommandSender sender, String path) {
        send(sender, path, Map.of());
    }

    public void send(CommandSender sender, String path, Map<String, String> placeholders) {
        if (sender == null || yaml == null || path == null || path.isBlank()) {
            return;
        }
        Player player = sender instanceof Player p ? p : null;
        Map<String, String> merged = new HashMap<>();
        merged.put("%prefix%", prefix);
        merged.put("%version%", plugin.getPluginMeta().getVersion());
        if (placeholders != null) {
            merged.putAll(placeholders);
        }

        if (yaml.isList(path)) {
            List<String> lines = yaml.getStringList(path);
            for (String line : lines) {
                sender.sendMessage(TextUtil.parse(TextUtil.applyPlaceholders(line, player, merged)));
            }
            return;
        }

        String raw = yaml.getString(path);
        if (raw == null || raw.isEmpty()) {
            return;
        }
        sender.sendMessage(TextUtil.parse(TextUtil.applyPlaceholders(raw, player, merged)));
    }

    public String getRaw(String path, String fallback) {
        if (yaml == null) {
            return fallback;
        }
        return yaml.getString(path, fallback);
    }
}
