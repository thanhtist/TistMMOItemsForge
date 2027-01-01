package com.thanhtist.tistmmoitemsforge.util;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Paper/Leaf 26.3 Registry-safe Sound & Particle playback utility.
 */
public final class EffectUtil {

    public record SoundSpec(boolean enabled, String rawKey, Sound sound, float volume, float pitch) {
    }

    private final Map<String, SoundSpec> sounds = new HashMap<>();
    private final Map<String, Particle> particles = new HashMap<>();
    private boolean particlesEnabled = true;

    public void load(ConfigurationSection soundsSection, ConfigurationSection particlesSection) {
        sounds.clear();
        particles.clear();

        if (soundsSection != null) {
            for (String key : soundsSection.getKeys(false)) {
                ConfigurationSection sec = soundsSection.getConfigurationSection(key);
                if (sec == null) {
                    continue;
                }
                boolean enabled = sec.getBoolean("enabled", true);
                String raw = sec.getString("sound", "");
                float volume = (float) sec.getDouble("volume", 1.0);
                float pitch = (float) sec.getDouble("pitch", 1.0);
                String normalized = normalizeSoundKey(raw);
                Sound resolved = resolveSound(normalized);
                sounds.put(key.toLowerCase(Locale.ROOT), new SoundSpec(enabled, normalized, resolved, volume, pitch));
            }
        }

        if (particlesSection != null) {
            particlesEnabled = particlesSection.getBoolean("enabled", true);
            for (String key : particlesSection.getKeys(false)) {
                if ("enabled".equalsIgnoreCase(key)) {
                    continue;
                }
                String raw = particlesSection.getString(key, "");
                Particle resolved = resolveParticle(raw);
                if (resolved != null) {
                    particles.put(key.toLowerCase(Locale.ROOT), resolved);
                }
            }
        }
    }

    public void playSound(Player player, String key) {
        playSound(player, key, -1.0f);
    }

    public void playSound(Player player, String key, float pitchOverride) {
        if (player == null || !player.isOnline() || key == null) {
            return;
        }
        SoundSpec spec = sounds.get(key.toLowerCase(Locale.ROOT));
        if (spec == null || !spec.enabled()) {
            return;
        }
        float pitch = pitchOverride > 0.0f ? Math.max(0.5f, Math.min(2.0f, pitchOverride)) : spec.pitch();
        if (spec.sound() != null) {
            player.playSound(player.getLocation(), spec.sound(), spec.volume(), pitch);
        } else if (!spec.rawKey().isEmpty()) {
            player.playSound(player.getLocation(), spec.rawKey(), spec.volume(), pitch);
        }
    }

    public void spawnRingParticles(Player player, String key, double radius, int points) {
        if (!particlesEnabled || player == null || !player.isOnline() || key == null) {
            return;
        }
        Particle particle = particles.get(key.toLowerCase(Locale.ROOT));
        if (particle == null) {
            return;
        }
        Location center = player.getLocation().add(0.0, 1.15, 0.0);
        int count = Math.max(4, Math.min(32, points));
        for (int i = 0; i < count; i++) {
            double angle = (2.0 * Math.PI * i) / count;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            player.spawnParticle(particle, center.getX() + x, center.getY(), center.getZ() + z, 1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    public void spawnBurstParticles(Player player, String key, int count) {
        if (!particlesEnabled || player == null || !player.isOnline() || key == null) {
            return;
        }
        Particle particle = particles.get(key.toLowerCase(Locale.ROOT));
        if (particle == null) {
            return;
        }
        Location center = player.getLocation().add(0.0, 1.2, 0.0);
        player.spawnParticle(particle, center, Math.max(1, Math.min(50, count)), 0.45, 0.45, 0.45, 0.08);
    }

    private Sound resolveSound(String normalized) {
        if (normalized == null || normalized.isEmpty()) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(normalized);
        return key != null ? Registry.SOUNDS.get(key) : null;
    }

    private String normalizeSoundKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.contains(":")) {
            return trimmed.toLowerCase(Locale.ROOT);
        }
        if (trimmed.contains(".")) {
            return "minecraft:" + trimmed.toLowerCase(Locale.ROOT);
        }
        return "minecraft:" + trimmed.toLowerCase(Locale.ROOT).replace('_', '.');
    }

    private Particle resolveParticle(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return Particle.valueOf(trimmed.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            String keyStr = trimmed.contains(":") ? trimmed.toLowerCase(Locale.ROOT)
                    : "minecraft:" + trimmed.toLowerCase(Locale.ROOT);
            NamespacedKey nsKey = NamespacedKey.fromString(keyStr);
            return nsKey != null ? Registry.PARTICLE_TYPE.get(nsKey) : null;
        }
    }
}
