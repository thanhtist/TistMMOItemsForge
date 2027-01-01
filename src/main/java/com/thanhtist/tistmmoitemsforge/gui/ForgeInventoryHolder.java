package com.thanhtist.tistmmoitemsforge.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/**
 * Custom InventoryHolder binding a GUI inventory instance strictly to its owning player and ForgeMenu.
 */
public final class ForgeInventoryHolder implements InventoryHolder {

    private final UUID ownerId;
    private final ForgeMenu menu;
    private Inventory inventory;

    public ForgeInventoryHolder(UUID ownerId, ForgeMenu menu) {
        this.ownerId = ownerId;
        this.menu = menu;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public ForgeMenu getMenu() {
        return menu;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
