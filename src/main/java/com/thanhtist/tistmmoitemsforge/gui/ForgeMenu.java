package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.MenuButtonConfig;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Abstract base class for Upgrade, Socket, and Gemstone GUIs.
 * Provides shared DeluxeMenus-style rendering, safe item return, and anti-exploit slot locking.
 */
public abstract class ForgeMenu {

    protected final TistMMOItemsForge plugin;
    protected final Player player;
    protected final MenuConfig menuConfig;
    protected final ForgeMenuType menuType;
    protected final ForgeInventoryHolder holder;
    protected final Inventory inventory;

    protected boolean locked = false;
    protected boolean closed = false;

    protected ForgeMenu(TistMMOItemsForge plugin, Player player, MenuConfig menuConfig, ForgeMenuType menuType) {
        this.plugin = plugin;
        this.player = player;
        this.menuConfig = menuConfig;
        this.menuType = menuType;
        this.holder = new ForgeInventoryHolder(player.getUniqueId(), this);
        this.inventory = Bukkit.createInventory(
                holder,
                menuConfig.getSize(),
                TextUtil.parse(TextUtil.applyPlaceholders(menuConfig.getTitle(), player, Map.of()))
        );
        this.holder.setInventory(this.inventory);
    }

    public abstract Set<Integer> getInputSlots();

    public abstract void render();

    public abstract void handleButtonClick(int slot);

    /**
     * Attempts to route a shift-clicked item from the player's inventory into an empty input slot.
     */
    public abstract boolean handleShiftInsert(int playerInventorySlot, ItemStack stack);

    public void open() {
        render();
        player.openInventory(inventory);
        plugin.getEffectUtil().playSound(player, "open-menu");
    }

    public boolean isInputSlot(int slot) {
        return getInputSlots().contains(slot);
    }

    public boolean isLocked() {
        return locked;
    }

    public boolean isClosed() {
        return closed;
    }

    public void markClosed() {
        this.closed = true;
    }

    public ForgeMenuType getMenuType() {
        return menuType;
    }

    public Player getPlayer() {
        return player;
    }

    public Inventory getInventory() {
        return inventory;
    }

    /**
     * Safely returns a single input slot's item back to the player (used for Shift-Click on input slot).
     */
    public void quickReturnInputSlot(int slot) {
        if (locked || !isInputSlot(slot)) {
            return;
        }
        ItemStack stack = inventory.getItem(slot);
        if (ItemStackUtil.isEmpty(stack)) {
            return;
        }
        // Clear FIRST before giving to prevent any duplication
        inventory.setItem(slot, null);
        boolean dropped = ItemStackUtil.giveOrDrop(player, stack);
        if (dropped) {
            plugin.getMessageManager().send(player, "general.inventory-full-dropped");
        }
        render();
    }

    /**
     * Atomically clears all input slots FIRST and then returns them to the player.
     */
    public void returnAllInputItems(boolean notifyIfDropped) {
        List<ItemStack> toReturn = new ArrayList<>();
        for (int slot : getInputSlots()) {
            if (slot >= 0 && slot < inventory.getSize()) {
                ItemStack stack = inventory.getItem(slot);
                if (!ItemStackUtil.isEmpty(stack)) {
                    toReturn.add(stack.clone());
                    inventory.setItem(slot, null);
                }
            }
        }
        boolean anyDropped = false;
        for (ItemStack item : toReturn) {
            if (ItemStackUtil.giveOrDrop(player, item)) {
                anyDropped = true;
            }
        }
        if (anyDropped && notifyIfDropped && player.isOnline()) {
            plugin.getMessageManager().send(player, "general.inventory-full-dropped");
        }
    }

    protected void renderStaticChrome(Map<String, String> placeholders) {
        Set<Integer> inputs = getInputSlots();

        // 1. Filler on non-input slots
        MenuButtonConfig filler = menuConfig.getFiller();
        if (filler != null && filler.enabled()) {
            ItemStack fillerItem = ItemStackUtil.buildButton(filler, player, placeholders);
            for (int i = 0; i < inventory.getSize(); i++) {
                if (!inputs.contains(i)) {
                    inventory.setItem(i, fillerItem);
                }
            }
        } else {
            for (int i = 0; i < inventory.getSize(); i++) {
                if (!inputs.contains(i)) {
                    inventory.setItem(i, null);
                }
            }
        }

        // 2. Decorative items
        for (MenuButtonConfig deco : menuConfig.getDecorations()) {
            if (!deco.enabled()) {
                continue;
            }
            ItemStack decoItem = ItemStackUtil.buildButton(deco, player, placeholders);
            for (int slot : deco.slots()) {
                if (slot >= 0 && slot < inventory.getSize() && !inputs.contains(slot)) {
                    inventory.setItem(slot, decoItem);
                }
            }
        }
    }

    protected void placeButton(String buttonKey, int defaultSlot, Map<String, String> placeholders) {
        MenuButtonConfig btn = menuConfig.getButton(buttonKey);
        if (btn == null || !btn.enabled()) {
            return;
        }
        ItemStack icon = ItemStackUtil.buildButton(btn, player, placeholders);
        if (!btn.slots().isEmpty()) {
            for (int s : btn.slots()) {
                if (s >= 0 && s < inventory.getSize() && !isInputSlot(s)) {
                    inventory.setItem(s, icon);
                }
            }
        } else if (defaultSlot >= 0 && defaultSlot < inventory.getSize() && !isInputSlot(defaultSlot)) {
            inventory.setItem(defaultSlot, icon);
        }
    }

    protected void handleCommonCancelOrClose(int slot) {
        int cancelSlot = menuConfig.getSlot("cancel");
        int closeSlot = menuConfig.getSlot("close");
        if (slot == cancelSlot && cancelSlot >= 0) {
            plugin.getEffectUtil().playSound(player, "click-button");
            returnAllInputItems(true);
            render();
        } else if (slot == closeSlot && closeSlot >= 0) {
            plugin.getEffectUtil().playSound(player, "click-button");
            player.closeInventory();
        }
    }

    protected ItemStack getSlotItem(int slot) {
        if (slot < 0 || slot >= inventory.getSize()) {
            return null;
        }
        ItemStack item = inventory.getItem(slot);
        return ItemStackUtil.isEmpty(item) ? null : item;
    }

    protected void setSlotSafe(int slot, ItemStack stack) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, ItemStackUtil.isEmpty(stack) ? null : stack);
        }
    }

    protected boolean tryInsertIntoSlot(int playerSlot, int targetGuiSlot, ItemStack stack) {
        if (targetGuiSlot < 0 || targetGuiSlot >= inventory.getSize() || !isInputSlot(targetGuiSlot)) {
            return false;
        }
        ItemStack existing = inventory.getItem(targetGuiSlot);
        if (!ItemStackUtil.isEmpty(existing)) {
            return false;
        }
        inventory.setItem(targetGuiSlot, stack.clone());
        player.getInventory().setItem(playerSlot, null);
        return true;
    }
}
