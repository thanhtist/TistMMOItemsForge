package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.MenuButtonConfig;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Abstract base class for Upgrade, Socket, and Gemstone GUIs.
 * Uses a dedicated `placedItems` map so empty input slots display customizable placeholder
 * icons (name + lore) directly inside the slot, and players drop/swap items right onto that slot
 * with zero risk of stealing or duplicating placeholder icons.
 */
public abstract class ForgeMenu {

    protected final TistMMOItemsForge plugin;
    protected final Player player;
    protected final MenuConfig menuConfig;
    protected final ForgeMenuType menuType;
    protected final ForgeInventoryHolder holder;
    protected final Inventory inventory;

    /**
     * Authoritative storage of real player-placed ItemStacks per input slot.
     * Placeholder icons are rendered visually only and are NEVER stored in this map.
     */
    protected final Map<Integer, ItemStack> placedItems = new HashMap<>();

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

    /**
     * Returns the button key in menus/*.yml used as the visual placeholder when `slot` is empty.
     */
    protected abstract String getPlaceholderButtonKey(int slot);

    public abstract void render();

    public abstract void handleButtonClick(int slot);

    /**
     * Attempts to route a shift-clicked item from the player's inventory into an empty input slot.
     */
    public abstract boolean handleShiftInsert(int playerInventorySlot, ItemStack stack);

    /**
     * Optional hook called whenever a player modifies the contents of an input slot.
     */
    protected void onInputSlotChanged(int slot) {
    }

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
     * Handles placing, picking up, splitting, stacking, and swapping items directly on a
     * placeholder-backed input slot. Caller must have cancelled the raw InventoryClickEvent.
     */
    public void handleInputSlotClick(InventoryClickEvent event) {
        if (locked) {
            return;
        }
        int slot = event.getRawSlot();
        if (!isInputSlot(slot)) {
            return;
        }

        if (event.isShiftClick()) {
            quickReturnInputSlot(slot);
            return;
        }

        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT) {
            return;
        }

        ItemStack cursor = player.getItemOnCursor();
        boolean hasCursor = !ItemStackUtil.isEmpty(cursor);
        ItemStack current = placedItems.get(slot);
        boolean hasCurrent = !ItemStackUtil.isEmpty(current);

        if (!hasCursor && !hasCurrent) {
            // Clicked an empty placeholder slot with empty cursor -> do nothing
            return;
        }

        if (!hasCursor) {
            // Picking up item from slot onto cursor
            if (click == ClickType.LEFT) {
                placedItems.remove(slot);
                player.setItemOnCursor(current.clone());
            } else {
                // RIGHT click: pick up half (ceil)
                int takeAmt = (current.getAmount() + 1) / 2;
                int remainAmt = current.getAmount() - takeAmt;
                ItemStack taken = current.clone();
                taken.setAmount(takeAmt);
                if (remainAmt <= 0) {
                    placedItems.remove(slot);
                } else {
                    ItemStack rem = current.clone();
                    rem.setAmount(remainAmt);
                    placedItems.put(slot, rem);
                }
                player.setItemOnCursor(taken);
            }
            onInputSlotChanged(slot);
            render();
            return;
        }

        if (!hasCurrent) {
            // Placing item from cursor directly onto an empty placeholder slot
            if (click == ClickType.LEFT) {
                placedItems.put(slot, cursor.clone());
                player.setItemOnCursor(null);
            } else {
                // RIGHT click: place 1 item from cursor
                ItemStack one = cursor.clone();
                one.setAmount(1);
                placedItems.put(slot, one);
                player.setItemOnCursor(ItemStackUtil.decrement(cursor, 1));
            }
            onInputSlotChanged(slot);
            render();
            return;
        }

        // Both cursor and slot contain real player items -> merge if similar, else swap
        if (current.isSimilar(cursor) && current.getAmount() < current.getMaxStackSize()) {
            int maxAdd = current.getMaxStackSize() - current.getAmount();
            int toAdd = (click == ClickType.RIGHT) ? 1 : Math.min(maxAdd, cursor.getAmount());
            if (toAdd > 0) {
                ItemStack merged = current.clone();
                merged.setAmount(current.getAmount() + toAdd);
                placedItems.put(slot, merged);
                player.setItemOnCursor(ItemStackUtil.decrement(cursor, toAdd));
                onInputSlotChanged(slot);
                render();
            }
            return;
        }

        // Swap slot item and cursor item
        placedItems.put(slot, cursor.clone());
        player.setItemOnCursor(current.clone());
        onInputSlotChanged(slot);
        render();
    }

    /**
     * Safely returns a single input slot's real player item back to the player.
     */
    public void quickReturnInputSlot(int slot) {
        if (locked || !isInputSlot(slot)) {
            return;
        }
        ItemStack stack = placedItems.remove(slot);
        if (ItemStackUtil.isEmpty(stack)) {
            return;
        }
        boolean dropped = ItemStackUtil.giveOrDrop(player, stack);
        if (dropped) {
            plugin.getMessageManager().send(player, "general.inventory-full-dropped");
        }
        onInputSlotChanged(slot);
        render();
    }

    /**
     * Atomically clears all real player items from `placedItems` FIRST and returns them to the player.
     * Placeholder icons are never returned.
     */
    public void returnAllInputItems(boolean notifyIfDropped) {
        List<ItemStack> toReturn = new ArrayList<>();
        for (int slot : getInputSlots()) {
            ItemStack stack = placedItems.remove(slot);
            if (!ItemStackUtil.isEmpty(stack)) {
                toReturn.add(stack.clone());
            }
            if (slot >= 0 && slot < inventory.getSize()) {
                inventory.setItem(slot, null);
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

    /**
     * Allows subclasses to override slot-specific placeholders (such as %req_name%) when rendering
     * placeholder icons for each input slot.
     */
    protected Map<String, String> enrichInputSlotPlaceholders(int slot, Map<String, String> basePlaceholders) {
        return basePlaceholders;
    }

    /**
     * Renders every input slot: shows the player's real placed item if present, or its
     * configured placeholder icon (name + lore) if empty.
     */
    protected void renderInputSlots(Map<String, String> placeholders) {
        for (int slot : getInputSlots()) {
            if (slot < 0 || slot >= inventory.getSize()) {
                continue;
            }
            ItemStack placed = placedItems.get(slot);
            if (!ItemStackUtil.isEmpty(placed)) {
                inventory.setItem(slot, placed);
            } else {
                String placeholderKey = getPlaceholderButtonKey(slot);
                MenuButtonConfig placeholderBtn = placeholderKey != null ? menuConfig.getButton(placeholderKey) : null;
                if (placeholderBtn != null && placeholderBtn.enabled()) {
                    Map<String, String> slotPh = enrichInputSlotPlaceholders(slot, placeholders);
                    inventory.setItem(slot, ItemStackUtil.buildButton(placeholderBtn, player, slotPh));
                } else {
                    inventory.setItem(slot, null);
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
        ItemStack item = placedItems.get(slot);
        return ItemStackUtil.isEmpty(item) ? null : item;
    }

    protected void setSlotSafe(int slot, ItemStack stack) {
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }
        if (ItemStackUtil.isEmpty(stack)) {
            placedItems.remove(slot);
            inventory.setItem(slot, null);
        } else {
            ItemStack copy = stack.clone();
            placedItems.put(slot, copy);
            inventory.setItem(slot, copy);
        }
    }

    /**
     * Visual-only inventory write used while locked during animations (does not touch `placedItems`).
     */
    protected void setVisualSlot(int slot, ItemStack stack) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, ItemStackUtil.isEmpty(stack) ? null : stack);
        }
    }

    protected boolean tryInsertIntoSlot(int playerSlot, int targetGuiSlot, ItemStack stack) {
        if (targetGuiSlot < 0 || targetGuiSlot >= inventory.getSize() || !isInputSlot(targetGuiSlot)) {
            return false;
        }
        if (!ItemStackUtil.isEmpty(placedItems.get(targetGuiSlot))) {
            return false;
        }
        placedItems.put(targetGuiSlot, stack.clone());
        player.getInventory().setItem(playerSlot, null);
        onInputSlotChanged(targetGuiSlot);
        return true;
    }
}
