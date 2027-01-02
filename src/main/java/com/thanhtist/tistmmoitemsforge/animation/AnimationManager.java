package com.thanhtist.tistmmoitemsforge.animation;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.util.EffectUtil;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure Paper/Bukkit scheduler animation engine for Upgrade, Socket, and Gemstone GUIs.
 * Every glass pane / icon (material, custom-model-data, name, lore, glow, hide-tooltip)
 * is 100% configurable in config.yml — zero hardcoded glass materials or labels.
 */
public final class AnimationManager {

    private static final class ActiveAnimation {
        private BukkitTask task;
        private final AtomicBoolean finalized = new AtomicBoolean(false);
        private final Runnable finalizeCallback;

        private ActiveAnimation(Runnable finalizeCallback) {
            this.finalizeCallback = finalizeCallback;
        }

        private void cancelTask() {
            if (task != null && !task.isCancelled()) {
                task.cancel();
            }
        }

        private void finalizeOnce() {
            cancelTask();
            if (finalized.compareAndSet(false, true) && finalizeCallback != null) {
                finalizeCallback.run();
            }
        }
    }

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final EffectUtil effects;
    private final Map<UUID, ActiveAnimation> activeAnimations = new ConcurrentHashMap<>();

    public AnimationManager(JavaPlugin plugin, ConfigManager config, EffectUtil effects) {
        this.plugin = plugin;
        this.config = config;
        this.effects = effects;
    }

    public boolean isAnimating(UUID playerId) {
        return activeAnimations.containsKey(playerId);
    }

    public void abortAndFinalize(UUID playerId) {
        ActiveAnimation anim = activeAnimations.remove(playerId);
        if (anim != null) {
            anim.finalizeOnce();
        }
    }

    public void abortAllAndFinalize() {
        for (UUID uuid : List.copyOf(activeAnimations.keySet())) {
            abortAndFinalize(uuid);
        }
    }

    public void playOrbitalForgeAnimation(
            Player player,
            Inventory inventory,
            MenuConfig menuConfig,
            ConfigManager.AnimationFeatureConfig animCfg,
            Set<Integer> protectedSlots,
            boolean success,
            String successSoundKey,
            String failSoundKey,
            String successParticleKey,
            String failParticleKey,
            Runnable onFinishInteractive,
            Runnable onImmediateFinalize
    ) {
        UUID playerId = player.getUniqueId();
        abortAndFinalize(playerId);

        if (!config.isAnimationMasterEnabled() || !animCfg.enabled()) {
            effects.playSound(player, success ? successSoundKey : failSoundKey);
            effects.spawnBurstParticles(player, success ? successParticleKey : failParticleKey, 18);
            onFinishInteractive.run();
            return;
        }

        List<Integer> ring = menuConfig.getSlotList("animation_ring");
        List<Integer> inner = menuConfig.getSlotList("animation_inner");
        List<Integer> outer = menuConfig.getSlotList("animation_outer");

        int stepInterval = Math.max(1, animCfg.stepIntervalTicks());
        int totalChargeSteps = Math.max(4, animCfg.durationTicks() / stepInterval);
        int resultSteps = Math.max(4, animCfg.resultDisplayTicks() / stepInterval);

        ItemStack bgPane = buildIcon(animCfg.background(), 1);

        ActiveAnimation anim = new ActiveAnimation(onImmediateFinalize);
        activeAnimations.put(playerId, anim);

        final int[] step = {0};
        final boolean[] burstTriggered = {false};

        anim.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                abortAndFinalize(playerId);
                return;
            }

            int current = step[0]++;

            // PHASE 1: Charging orbital rotation with shrinking stack size (5 -> 1)
            if (current < totalChargeSteps) {
                double progress = (double) current / totalChargeSteps;
                int shrinkingAmount = Math.max(1, 5 - (int) Math.floor(progress * 4.5));

                if (!ring.isEmpty()) {
                    int headIndex = current % ring.size();
                    int oppIndex = (headIndex + ring.size() / 2) % ring.size();
                    int trailIndex = (headIndex - 1 + ring.size()) % ring.size();

                    ItemStack baseOrb = buildIcon(animCfg.charging(), shrinkingAmount);
                    ItemStack headOrb = buildIcon(animCfg.chargingAccent(), shrinkingAmount);

                    for (int i = 0; i < ring.size(); i++) {
                        int slot = ring.get(i);
                        if (isSafeSlot(slot, inventory, protectedSlots)) {
                            if (i == headIndex || i == oppIndex) {
                                inventory.setItem(slot, headOrb);
                            } else if (i == trailIndex) {
                                inventory.setItem(slot, baseOrb);
                            } else {
                                inventory.setItem(slot, bgPane);
                            }
                        }
                    }
                }

                if (!inner.isEmpty() && current % 2 == 0) {
                    int innerSlot = inner.get((current / 2) % inner.size());
                    if (isSafeSlot(innerSlot, inventory, protectedSlots)) {
                        inventory.setItem(innerSlot, buildIcon(animCfg.chargingAccent(), shrinkingAmount));
                    }
                }

                float risingPitch = (float) (0.75 + (progress * 1.15));
                effects.playSound(player, "animation-tick", risingPitch);
                if (current % 3 == 0) {
                    effects.spawnRingParticles(player, "charging", Math.max(0.4, 1.3 - progress * 0.7), 8);
                }
                return;
            }

            // PHASE 2 (Success) or PHASE 3 (Failure)
            int resultStep = current - totalChargeSteps;
            if (!burstTriggered[0]) {
                burstTriggered[0] = true;
                effects.playSound(player, success ? successSoundKey : failSoundKey);
                effects.spawnBurstParticles(player, success ? successParticleKey : failParticleKey, 24);
            }

            if (resultStep < resultSteps) {
                double resProgress = (double) resultStep / resultSteps;
                if (success) {
                    int growingAmount = Math.min(5, 1 + (int) Math.floor(resProgress * 4.5));
                    ItemStack succPane = buildIcon(animCfg.success(), growingAmount);
                    ItemStack succAccent = buildIcon(animCfg.successAccent(), growingAmount);

                    fillSlots(inventory, inner, protectedSlots, succAccent);
                    if (resProgress >= 0.25) {
                        fillSlots(inventory, ring, protectedSlots, succPane);
                    }
                    if (resProgress >= 0.55) {
                        fillSlots(inventory, outer, protectedSlots, succPane);
                    }
                    if (resultStep % 3 == 0) {
                        effects.spawnRingParticles(player, successParticleKey, 0.6 + resProgress * 1.2, 10);
                    }
                } else {
                    int shrinkingAmount = Math.max(1, 5 - (int) Math.floor(resProgress * 4.5));
                    ItemStack failPane = buildIcon(animCfg.fail(), shrinkingAmount);
                    ItemStack fadePane = buildIcon(animCfg.failAccent(), 1);

                    if (resProgress < 0.35) {
                        fillSlots(inventory, outer, protectedSlots, failPane);
                        fillSlots(inventory, ring, protectedSlots, failPane);
                        fillSlots(inventory, inner, protectedSlots, failPane);
                    } else if (resProgress < 0.70) {
                        fillSlots(inventory, outer, protectedSlots, fadePane);
                        fillSlots(inventory, ring, protectedSlots, failPane);
                        fillSlots(inventory, inner, protectedSlots, failPane);
                    } else {
                        fillSlots(inventory, outer, protectedSlots, fadePane);
                        fillSlots(inventory, ring, protectedSlots, fadePane);
                        fillSlots(inventory, inner, protectedSlots, failPane);
                    }
                }
                return;
            }

            activeAnimations.remove(playerId);
            anim.cancelTask();
            if (anim.finalized.compareAndSet(false, true)) {
                onFinishInteractive.run();
            }
        }, 1L, stepInterval);
    }

    public void playGemEnergyAnimation(
            Player player,
            Inventory inventory,
            MenuConfig menuConfig,
            ConfigManager.AnimationFeatureConfig animCfg,
            Set<Integer> protectedSlots,
            int targetSocketGuiSlot,
            Runnable onFinishInteractive,
            Runnable onImmediateFinalize
    ) {
        UUID playerId = player.getUniqueId();
        abortAndFinalize(playerId);

        if (!config.isAnimationMasterEnabled() || !animCfg.enabled()) {
            effects.playSound(player, "gem-success");
            effects.spawnBurstParticles(player, "gem-success", 20);
            onFinishInteractive.run();
            return;
        }

        List<Integer> path = menuConfig.getSlotList("animation_path");
        int stepInterval = Math.max(1, animCfg.stepIntervalTicks());
        int totalEnergySteps = Math.max(path.size() + 2, animCfg.durationTicks() / stepInterval);
        int resultSteps = Math.max(4, animCfg.resultDisplayTicks() / stepInterval);

        ActiveAnimation anim = new ActiveAnimation(onImmediateFinalize);
        activeAnimations.put(playerId, anim);

        final int[] step = {0};
        final boolean[] burstTriggered = {false};

        anim.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                abortAndFinalize(playerId);
                return;
            }

            int current = step[0]++;
            if (current < totalEnergySteps) {
                double progress = (double) current / totalEnergySteps;
                int activePathIdx = path.isEmpty() ? -1 : Math.min(path.size() - 1, (int) Math.floor(progress * path.size()));

                ItemStack pulse = buildIcon(animCfg.charging(), 1);
                ItemStack trail = buildIcon(animCfg.chargingAccent(), 1);

                for (int i = 0; i < path.size(); i++) {
                    int slot = path.get(i);
                    if (isSafeSlot(slot, inventory, protectedSlots)) {
                        if (i == activePathIdx) {
                            inventory.setItem(slot, pulse);
                        } else if (i < activePathIdx) {
                            inventory.setItem(slot, trail);
                        }
                    }
                }

                float pitch = (float) (0.9 + progress * 0.9);
                effects.playSound(player, "gem-tick", pitch);
                if (current % 2 == 0) {
                    effects.spawnRingParticles(player, "gem-energy", 0.9, 6);
                }
                return;
            }

            int resultStep = current - totalEnergySteps;
            if (!burstTriggered[0]) {
                burstTriggered[0] = true;
                effects.playSound(player, "gem-success");
                effects.spawnBurstParticles(player, "gem-success", 24);
                if (isSafeSlot(targetSocketGuiSlot, inventory, protectedSlots)) {
                    inventory.setItem(targetSocketGuiSlot, buildIcon(animCfg.successAccent(), 1));
                }
                ItemStack donePane = buildIcon(animCfg.success(), 1);
                fillSlots(inventory, path, protectedSlots, donePane);
            }

            if (resultStep < resultSteps) {
                return;
            }

            activeAnimations.remove(playerId);
            anim.cancelTask();
            if (anim.finalized.compareAndSet(false, true)) {
                onFinishInteractive.run();
            }
        }, 1L, stepInterval);
    }

    /**
     * Plays the Gem Extraction energy animation along `animation_path` for Unsocket GUI.
     */
    public void playGemExtractAnimation(
            Player player,
            Inventory inventory,
            MenuConfig menuConfig,
            ConfigManager.AnimationFeatureConfig animCfg,
            Set<Integer> protectedSlots,
            int targetSocketGuiSlot,
            boolean success,
            Runnable onFinishInteractive,
            Runnable onImmediateFinalize
    ) {
        UUID playerId = player.getUniqueId();
        abortAndFinalize(playerId);

        if (!config.isAnimationMasterEnabled() || !animCfg.enabled()) {
            effects.playSound(player, success ? "unsocket-success" : "unsocket-fail");
            effects.spawnBurstParticles(player, success ? "unsocket-success" : "unsocket-fail", 20);
            onFinishInteractive.run();
            return;
        }

        List<Integer> path = menuConfig.getSlotList("animation_path");
        int stepInterval = Math.max(1, animCfg.stepIntervalTicks());
        int totalEnergySteps = Math.max(path.size() + 2, animCfg.durationTicks() / stepInterval);
        int resultSteps = Math.max(4, animCfg.resultDisplayTicks() / stepInterval);

        ActiveAnimation anim = new ActiveAnimation(onImmediateFinalize);
        activeAnimations.put(playerId, anim);

        final int[] step = {0};
        final boolean[] burstTriggered = {false};

        anim.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                abortAndFinalize(playerId);
                return;
            }

            int current = step[0]++;
            if (current < totalEnergySteps) {
                double progress = (double) current / totalEnergySteps;
                int activePathIdx = path.isEmpty() ? -1 : Math.min(path.size() - 1, (int) Math.floor(progress * path.size()));

                ItemStack pulse = buildIcon(animCfg.charging(), 1);
                ItemStack trail = buildIcon(animCfg.chargingAccent(), 1);

                for (int i = 0; i < path.size(); i++) {
                    int slot = path.get(i);
                    if (isSafeSlot(slot, inventory, protectedSlots)) {
                        if (i == activePathIdx) {
                            inventory.setItem(slot, pulse);
                        } else if (i < activePathIdx) {
                            inventory.setItem(slot, trail);
                        }
                    }
                }

                float pitch = (float) (1.6 - progress * 0.7);
                effects.playSound(player, "unsocket-tick", pitch);
                if (current % 2 == 0) {
                    effects.spawnRingParticles(player, "unsocket-energy", 0.9, 6);
                }
                return;
            }

            int resultStep = current - totalEnergySteps;
            if (!burstTriggered[0]) {
                burstTriggered[0] = true;
                effects.playSound(player, success ? "unsocket-success" : "unsocket-fail");
                effects.spawnBurstParticles(player, success ? "unsocket-success" : "unsocket-fail", 22);
                if (isSafeSlot(targetSocketGuiSlot, inventory, protectedSlots)) {
                    inventory.setItem(targetSocketGuiSlot, buildIcon(success ? animCfg.successAccent() : animCfg.failAccent(), 1));
                }
                ItemStack endPane = buildIcon(success ? animCfg.success() : animCfg.fail(), 1);
                fillSlots(inventory, path, protectedSlots, endPane);
            }

            if (resultStep < resultSteps) {
                return;
            }

            activeAnimations.remove(playerId);
            anim.cancelTask();
            if (anim.finalized.compareAndSet(false, true)) {
                onFinishInteractive.run();
            }
        }, 1L, stepInterval);
    }

    private ItemStack buildIcon(ConfigManager.AnimationIconSpec spec, int amount) {
        return ItemStackUtil.buildAnimationIcon(
                spec.material(),
                spec.customModelData(),
                amount,
                spec.name(),
                spec.lore(),
                spec.glow(),
                spec.hideTooltip()
        );
    }

    private void fillSlots(Inventory inventory, List<Integer> slots, Set<Integer> protectedSlots, ItemStack icon) {
        if (slots == null || slots.isEmpty()) {
            return;
        }
        for (int slot : slots) {
            if (isSafeSlot(slot, inventory, protectedSlots)) {
                inventory.setItem(slot, icon);
            }
        }
    }

    private boolean isSafeSlot(int slot, Inventory inventory, Set<Integer> protectedSlots) {
        return slot >= 0 && slot < inventory.getSize() && (protectedSlots == null || !protectedSlots.contains(slot));
    }
}
