package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates open ForgeMenu sessions, per-player transaction locks, confirm cooldowns,
 * and safe item return/finalization on close, disconnect, death, reload, or shutdown.
 */
public final class MenuManager {

    private final TistMMOItemsForge plugin;
    private final Map<UUID, ForgeMenu> openMenus = new ConcurrentHashMap<>();
    private final Set<UUID> transactionLocks = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastConfirmTimestamps = new ConcurrentHashMap<>();

    public MenuManager(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    public void openMenu(Player player, ForgeMenuType type) {
        if (player == null || !player.isOnline()) {
            return;
        }
        // Finalize or return items from any existing open Forge menu first
        ForgeMenu existing = openMenus.get(player.getUniqueId());
        if (existing != null) {
            handleSessionEnd(player, existing, true);
        }

        ForgeMenu menu = switch (type) {
            case UPGRADE -> new UpgradeMenu(plugin, player, plugin.getConfigManager().getUpgradeMenuConfig());
            case SOCKET -> new SocketMenu(plugin, player, plugin.getConfigManager().getSocketMenuConfig());
            case GEMSTONE -> new GemstoneMenu(plugin, player, plugin.getConfigManager().getGemstoneMenuConfig());
            case UNSOCKET -> new UnsocketMenu(plugin, player, plugin.getConfigManager().getUnsocketMenuConfig());
        };
        openMenus.put(player.getUniqueId(), menu);
        menu.open();
    }

    public boolean tryAcquireConfirmLock(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfigManager().getConfirmCooldownMs();
        Long last = lastConfirmTimestamps.get(uuid);
        if (last != null && (now - last) < cooldown) {
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, "general.cooldown");
            return false;
        }
        if (!transactionLocks.add(uuid)) {
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, "general.transaction-locked");
            return false;
        }
        lastConfirmTimestamps.put(uuid, now);
        return true;
    }

    public void releaseConfirmLock(UUID uuid) {
        transactionLocks.remove(uuid);
    }

    public void handleInventoryClose(Player player, ForgeMenu menu) {
        if (player == null || menu == null) {
            return;
        }
        handleSessionEnd(player, menu, true);
    }

    public void handleDisconnectOrDeath(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        ForgeMenu menu = openMenus.get(uuid);
        if (menu != null) {
            handleSessionEnd(player, menu, false);
        } else {
            plugin.getAnimationManager().abortAndFinalize(uuid);
            transactionLocks.remove(uuid);
        }
        lastConfirmTimestamps.remove(uuid);
    }

    private void handleSessionEnd(Player player, ForgeMenu menu, boolean notifyIfDropped) {
        UUID uuid = player.getUniqueId();
        openMenus.remove(uuid, menu);
        menu.markClosed();

        if (plugin.getAnimationManager().isAnimating(uuid)) {
            // Finalizes pre-computed transaction and delivers exact result + remaining materials
            plugin.getAnimationManager().abortAndFinalize(uuid);
        } else if (!menu.isLocked()) {
            menu.returnAllInputItems(notifyIfDropped);
        }
        transactionLocks.remove(uuid);
    }

    /**
     * Safely finalizes all active animations and returns items from all open Forge GUIs (used on reload & disable).
     */
    public void closeAllSafely() {
        plugin.getAnimationManager().abortAllAndFinalize();
        for (Map.Entry<UUID, ForgeMenu> entry : List.copyOf(openMenus.entrySet())) {
            ForgeMenu menu = entry.getValue();
            Player player = menu.getPlayer();
            openMenus.remove(entry.getKey());
            menu.markClosed();
            menu.returnAllInputItems(false);
            if (player != null && player.isOnline()
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof ForgeInventoryHolder) {
                player.closeInventory();
            }
        }
        transactionLocks.clear();
        lastConfirmTimestamps.clear();
    }
}
