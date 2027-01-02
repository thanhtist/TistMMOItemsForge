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
 * Loads and sends formatted messages and customizable placeholder texts from messages.yml.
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

    public void sendWithFallback(CommandSender sender, String path, String fallback, Map<String, String> placeholders) {
        if (sender == null) {
            return;
        }
        String raw = (yaml != null && path != null && !path.isBlank()) ? yaml.getString(path) : null;
        if (raw == null || raw.isEmpty()) {
            raw = fallback;
        }
        if (raw == null || raw.isEmpty()) {
            return;
        }
        Player player = sender instanceof Player p ? p : null;
        Map<String, String> merged = new HashMap<>();
        merged.put("%prefix%", prefix);
        merged.put("%version%", plugin.getPluginMeta().getVersion());
        if (placeholders != null) {
            merged.putAll(placeholders);
        }
        sender.sendMessage(TextUtil.parse(TextUtil.applyPlaceholders(raw, player, merged)));
    }

    public String getRaw(String path, String fallback) {
        if (yaml == null) {
            return fallback;
        }
        return yaml.getString(path, fallback);
    }

    /**
     * Reads a customizable placeholder text from `messages.yml -> placeholders.<subPath>`.
     * Safely handles YAML 1.1 boolean keys where unquoted `yes:` / `no:` are parsed by SnakeYAML as `true` / `false`.
     */
    public String getPlaceholder(String subPath, String fallback) {
        if (yaml == null || subPath == null || subPath.isBlank()) {
            return fallback;
        }
        String fullPath = "placeholders." + subPath;
        String direct = yaml.getString(fullPath);
        if (direct != null) {
            return direct;
        }
        if (subPath.endsWith(".yes")) {
            String boolKey = yaml.getString("placeholders." + subPath.substring(0, subPath.length() - 4) + ".true");
            if (boolKey != null) {
                return boolKey;
            }
        } else if (subPath.endsWith(".no")) {
            String boolKey = yaml.getString("placeholders." + subPath.substring(0, subPath.length() - 3) + ".false");
            if (boolKey != null) {
                return boolKey;
            }
        }
        return fallback;
    }

    /**
     * Reads a customizable placeholder text from `messages.yml -> placeholders.<subPath>`
     * and applies inline replacements (e.g. %cur%, %req%, %amount%, %cost%).
     */
    public String getPlaceholder(String subPath, String fallback, Map<String, String> replacements) {
        String value = getPlaceholder(subPath, fallback);
        if (value == null) {
            return fallback;
        }
        if (replacements != null && !replacements.isEmpty()) {
            for (Map.Entry<String, String> entry : replacements.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    value = value.replace(entry.getKey(), entry.getValue());
                }
            }
        }
        return value;
    }
}
