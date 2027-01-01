package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.socket.SocketManager;
import com.thanhtist.tistmmoitemsforge.socket.SocketResult;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Gem Socketing GUI driven entirely by menus/socket.yml and socket.yml,
 * with placeholder-in-slot icons for equipment and optional material.
 */
public final class SocketMenu extends ForgeMenu {

    private final int itemSlot;
    private final int materialSlot;
    private final int previewSlot;
    private final int infoSlot;
    private final int confirmSlot;
    private final Set<Integer> inputSlots;

    public SocketMenu(TistMMOItemsForge plugin, Player player, MenuConfig menuConfig) {
        super(plugin, player, menuConfig, ForgeMenuType.SOCKET);
        this.itemSlot = menuConfig.getSlot("item");
        this.materialSlot = menuConfig.getSlot("material");
        this.previewSlot = menuConfig.getSlot("preview");
        this.infoSlot = menuConfig.getSlot("info");
        this.confirmSlot = menuConfig.getSlot("confirm");

        Set<Integer> inputs = new LinkedHashSet<>();
        if (itemSlot >= 0 && itemSlot < inventory.getSize()) {
            inputs.add(itemSlot);
        }
        if (plugin.getConfigManager().isSocketMaterialEnabled() && materialSlot >= 0 && materialSlot < inventory.getSize()) {
            inputs.add(materialSlot);
        }
        this.inputSlots = Set.copyOf(inputs);
    }

    @Override
    public Set<Integer> getInputSlots() {
        return inputSlots;
    }

    @Override
    protected String getPlaceholderButtonKey(int slot) {
        if (slot == itemSlot) {
            return "slot-item";
        }
        if (slot == materialSlot) {
            return "slot-material";
        }
        return null;
    }

    @Override
    protected Map<String, String> enrichInputSlotPlaceholders(int slot, Map<String, String> base) {
        if (slot == materialSlot && base.containsKey("%socket_material_name%")) {
            Map<String, String> copy = new HashMap<>(base);
            copy.put("%req_name%", base.get("%socket_material_name%"));
            return copy;
        }
        return base;
    }

    @Override
    public void render() {
        if (locked) {
            return;
        }
        SocketManager.SocketPreview preview = plugin.getSocketManager().evaluate(
                player,
                getSlotItem(itemSlot),
                plugin.getConfigManager().isSocketMaterialEnabled() ? getSlotItem(materialSlot) : null,
                previewSlot >= 0
        );

        Map<String, String> ph = preview.placeholders();
        renderStaticChrome(ph);
        renderInputSlots(ph);
        placeButton("info", infoSlot, ph);
        placeButton(preview.valid() ? "confirm-ready" : "confirm-disabled", confirmSlot, ph);
        placeButton("cancel", menuConfig.getSlot("cancel"), ph);
        placeButton("close", menuConfig.getSlot("close"), ph);

        if (previewSlot >= 0 && previewSlot < inventory.getSize() && !isInputSlot(previewSlot)) {
            if (preview.previewItem() != null && !preview.previewItem().getType().isAir()) {
                inventory.setItem(previewSlot, preview.previewItem());
            } else {
                placeButton("preview-empty", previewSlot, ph);
            }
        }
    }

    @Override
    public boolean handleShiftInsert(int playerSlot, ItemStack stack) {
        if (locked || ItemStackUtil.isEmpty(stack) || !plugin.getMMOItemsHook().isMMOItem(stack)) {
            return false;
        }
        if (plugin.getConfigManager().isSocketMaterialEnabled()) {
            String typeId = plugin.getMMOItemsHook().getTypeId(stack);
            String itemId = plugin.getMMOItemsHook().getItemId(stack);
            if (plugin.getConfigManager().matchSocketMaterial(typeId, itemId) != null) {
                return tryInsertIntoSlot(playerSlot, materialSlot, stack);
            }
        }
        if (stack.getAmount() == 1) {
            return tryInsertIntoSlot(playerSlot, itemSlot, stack);
        }
        return false;
    }

    @Override
    public void handleButtonClick(int slot) {
        if (locked) {
            return;
        }
        if (slot == confirmSlot && confirmSlot >= 0) {
            handleConfirm();
            return;
        }
        handleCommonCancelOrClose(slot);
    }

    private void handleConfirm() {
        if (!plugin.getMenuManager().tryAcquireConfirmLock(player)) {
            return;
        }

        ItemStack targetItem = getSlotItem(itemSlot);
        ItemStack materialItem = plugin.getConfigManager().isSocketMaterialEnabled() ? getSlotItem(materialSlot) : null;

        SocketManager.SocketPreview preview = plugin.getSocketManager().evaluate(player, targetItem, materialItem, false);
        if (!preview.valid()) {
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, preview.errorMessageKey(), preview.placeholders());
            render();
            return;
        }

        this.locked = true;
        ItemStack targetSnap = targetItem.clone();
        ItemStack matSnap = materialItem != null ? materialItem.clone() : null;

        placedItems.clear();
        setVisualSlot(itemSlot, targetSnap);
        if (plugin.getConfigManager().isSocketMaterialEnabled()) {
            setVisualSlot(materialSlot, null);
        }

        SocketResult result = plugin.getSocketProcessor().execute(player, targetSnap, matSnap, preview);

        if (result.isError()) {
            this.locked = false;
            setSlotSafe(itemSlot, result.resultItem());
            if (plugin.getConfigManager().isSocketMaterialEnabled()) {
                setSlotSafe(materialSlot, result.remainingMaterial());
            }
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, result.errorMessageKey(), Map.of(
                    "%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getSocketEconomyProvider(), result.chargedCost())
            ));
            render();
            return;
        }

        Set<Integer> protectedAnimSlots = new LinkedHashSet<>(inputSlots);
        if (previewSlot >= 0) {
            protectedAnimSlots.add(previewSlot);
        }

        Runnable deliverToGui = () -> {
            this.locked = false;
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            if (!closed && player.isOnline()) {
                setSlotSafe(itemSlot, result.resultItem());
                if (plugin.getConfigManager().isSocketMaterialEnabled()) {
                    setSlotSafe(materialSlot, result.remainingMaterial());
                }
                sendOutcomeMessage(result);
                render();
            } else {
                deliverDirectlyToPlayer(result);
            }
        };

        Runnable immediateFinalize = () -> {
            this.locked = false;
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            deliverDirectlyToPlayer(result);
        };

        plugin.getAnimationManager().playOrbitalForgeAnimation(
                player,
                inventory,
                menuConfig,
                plugin.getConfigManager().getSocketAnimConfig(),
                protectedAnimSlots,
                result.isSuccess(),
                "socket-success",
                "socket-fail",
                "socket-success",
                "socket-fail",
                deliverToGui,
                immediateFinalize
        );
    }

    private void deliverDirectlyToPlayer(SocketResult result) {
        placedItems.clear();
        for (int slot : inputSlots) {
            setVisualSlot(slot, null);
        }
        boolean dropped = false;
        dropped |= ItemStackUtil.giveOrDrop(player, result.resultItem());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingMaterial());
        if (player.isOnline()) {
            sendOutcomeMessage(result);
            if (dropped) {
                plugin.getMessageManager().send(player, "general.inventory-full-dropped");
            }
        }
    }

    private void sendOutcomeMessage(SocketResult result) {
        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", TextUtil.getItemDisplayNameLegacy(result.resultItem()));
        ph.put("%old_sockets%", String.valueOf(result.oldSockets()));
        ph.put("%new_sockets%", String.valueOf(result.newSockets()));
        ph.put("%max_sockets%", String.valueOf(result.maxSockets()));
        ph.put("%socket_color%", result.socketColor());
        ph.put("%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getSocketEconomyProvider(), result.chargedCost()));

        if (result.isSuccess()) {
            plugin.getMessageManager().send(player, "socket.success", ph);
        } else {
            plugin.getMessageManager().send(player, "socket.fail", ph);
        }
    }
}
