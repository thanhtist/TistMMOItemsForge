package com.thanhtist.tistmmoitemsforge.listener;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.gui.ForgeInventoryHolder;
import com.thanhtist.tistmmoitemsforge.gui.ForgeMenu;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Comprehensive anti-exploit listener protecting all TistMMOItemsForge GUIs against
 * shift-click leaks, number-key swaps, offhand swaps, double-click collection, drag splits,
 * mid-animation tampering, disconnects, and deaths.
 */
public final class GuiListener implements Listener {

    private final TistMMOItemsForge plugin;

    public GuiListener(TistMMOItemsForge plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ForgeInventoryHolder holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        ForgeMenu menu = holder.getMenu();
        if (menu == null || !holder.getOwnerId().equals(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        // Block ALL interaction unconditionally while locked (during transaction/animation)
        if (menu.isLocked()) {
            event.setCancelled(true);
            return;
        }

        ClickType click = event.getClick();
        InventoryAction action = event.getAction();

        // Block dangerous click types & actions across the entire view
        if (click == ClickType.DOUBLE_CLICK
                || click == ClickType.NUMBER_KEY
                || click == ClickType.SWAP_OFFHAND
                || click == ClickType.DROP
                || click == ClickType.CONTROL_DROP
                || click == ClickType.MIDDLE
                || action == InventoryAction.COLLECT_TO_CURSOR
                || action == InventoryAction.HOTBAR_SWAP
                || action == InventoryAction.HOTBAR_MOVE_AND_READD
                || action == InventoryAction.CLONE_STACK
                || action == InventoryAction.UNKNOWN) {
            event.setCancelled(true);
            return;
        }

        int rawSlot = event.getRawSlot();
        int topSize = top.getSize();

        // Clicked outside inventory
        if (rawSlot < 0) {
            return;
        }

        // Clicked in TOP (Forge GUI) inventory
        if (rawSlot < topSize) {
            if (menu.isInputSlot(rawSlot)) {
                if (event.isShiftClick()) {
                    event.setCancelled(true);
                    menu.quickReturnInputSlot(rawSlot);
                    return;
                }
                // Allow standard single-cursor placement/pickup and refresh GUI next tick
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!menu.isLocked() && !menu.isClosed() && player.isOnline()) {
                        menu.render();
                    }
                });
                return;
            }

            // Non-input slot in GUI -> always cancel raw click and dispatch button handler
            event.setCancelled(true);
            menu.handleButtonClick(rawSlot);
            return;
        }

        // Clicked in BOTTOM (Player) inventory
        if (event.isShiftClick() || action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
            ItemStack clickedItem = event.getCurrentItem();
            if (clickedItem != null && !clickedItem.getType().isAir()) {
                if (menu.handleShiftInsert(event.getSlot(), clickedItem)) {
                    menu.render();
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ForgeInventoryHolder holder)) {
            return;
        }
        ForgeMenu menu = holder.getMenu();
        if (menu == null || menu.isLocked()) {
            event.setCancelled(true);
            return;
        }
        int topSize = top.getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ForgeInventoryHolder holder)) {
            return;
        }
        if (event.getPlayer() instanceof Player player) {
            plugin.getMenuManager().handleInventoryClose(player, holder.getMenu());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getMenuManager().handleDisconnectOrDeath(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        plugin.getMenuManager().handleDisconnectOrDeath(event.getEntity());
    }
}
