package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MenuButtonConfig;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.model.SocketSlotInfo;
import com.thanhtist.tistmmoitemsforge.unsocket.UnsocketManager;
import com.thanhtist.tistmmoitemsforge.unsocket.UnsocketResult;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gem Unsocketing GUI driven by menus/unsocket.yml and unsocket.yml.
 * Supports two configurable modes:
 *   - DESCENDING: automatically removes the last (highest-index) socketed gem first
 *   - SELECT: players click any filled gem socket to choose which gem to extract
 */
public final class UnsocketMenu extends ForgeMenu {

    private final int itemSlot;
    private final int materialSlot;
    private final int infoSlot;
    private final int confirmSlot;
    private final List<Integer> socketGuiSlots;
    private final Set<Integer> inputSlots;

    private int selectedSocketIndex = -1;

    public UnsocketMenu(TistMMOItemsForge plugin, Player player, MenuConfig menuConfig) {
        super(plugin, player, menuConfig, ForgeMenuType.UNSOCKET);
        this.itemSlot = menuConfig.getSlot("item");
        this.materialSlot = menuConfig.getSlot("material");
        this.infoSlot = menuConfig.getSlot("info");
        this.confirmSlot = menuConfig.getSlot("confirm");
        this.socketGuiSlots = menuConfig.getSlotList("sockets");

        Set<Integer> inputs = new LinkedHashSet<>();
        if (itemSlot >= 0 && itemSlot < inventory.getSize()) {
            inputs.add(itemSlot);
        }
        if (plugin.getConfigManager().isUnsocketMaterialEnabled()
                && materialSlot >= 0 && materialSlot < inventory.getSize()) {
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
        if (slot == materialSlot && base.containsKey("%unsocket_material_name%")) {
            Map<String, String> copy = new HashMap<>(base);
            copy.put("%req_name%", base.get("%unsocket_material_name%"));
            return copy;
        }
        return base;
    }

    @Override
    protected void onInputSlotChanged(int slot) {
        if (slot == itemSlot) {
            this.selectedSocketIndex = -1;
        }
    }

    @Override
    public void render() {
        if (locked) {
            return;
        }
        UnsocketManager.UnsocketPreview preview = plugin.getUnsocketManager().evaluate(
                player,
                getSlotItem(itemSlot),
                plugin.getConfigManager().isUnsocketMaterialEnabled() ? getSlotItem(materialSlot) : null,
                selectedSocketIndex
        );
        this.selectedSocketIndex = preview.resolvedSelectedIndex();

        Map<String, String> ph = preview.placeholders();
        renderStaticChrome(ph);
        renderInputSlots(ph);
        renderSocketDisplaySlots(preview, ph);

        placeButton("info", infoSlot, ph);
        placeButton(preview.valid() ? "confirm-ready" : "confirm-disabled", confirmSlot, ph);
        placeButton("cancel", menuConfig.getSlot("cancel"), ph);
        placeButton("close", menuConfig.getSlot("close"), ph);
    }

    private void renderSocketDisplaySlots(UnsocketManager.UnsocketPreview preview, Map<String, String> basePh) {
        List<SocketSlotInfo> sockets = preview.sockets();
        for (int i = 0; i < socketGuiSlots.size(); i++) {
            int guiSlot = socketGuiSlots.get(i);
            if (guiSlot < 0 || guiSlot >= inventory.getSize() || isInputSlot(guiSlot)) {
                continue;
            }
            Map<String, String> slotPh = new HashMap<>(basePh);
            slotPh.put("%slot_index%", String.valueOf(i + 1));

            if (i < sockets.size()) {
                SocketSlotInfo info = sockets.get(i);
                slotPh.put("%socket_color%", info.socketColor());
                slotPh.put("%gem_name%", info.gemName());
                slotPh.put("%gem_id%", info.gemId());

                String btnKey;
                if (info.filled()) {
                    btnKey = (i == selectedSocketIndex) ? "socket-filled-selected" : "socket-filled";
                } else {
                    btnKey = "socket-empty";
                }
                MenuButtonConfig btn = menuConfig.getButton(btnKey);
                if (btn != null && btn.enabled()) {
                    inventory.setItem(guiSlot, ItemStackUtil.buildButton(btn, player, slotPh));
                }
            } else {
                slotPh.put("%socket_color%", "N/A");
                slotPh.put("%gem_name%", "");
                slotPh.put("%gem_id%", "");
                MenuButtonConfig lockedBtn = menuConfig.getButton("socket-locked");
                if (lockedBtn != null && lockedBtn.enabled()) {
                    inventory.setItem(guiSlot, ItemStackUtil.buildButton(lockedBtn, player, slotPh));
                }
            }
        }
    }

    @Override
    public boolean handleShiftInsert(int playerSlot, ItemStack stack) {
        if (locked || ItemStackUtil.isEmpty(stack) || !plugin.getMMOItemsHook().isMMOItem(stack)) {
            return false;
        }
        if (plugin.getConfigManager().isUnsocketMaterialEnabled()) {
            String typeId = plugin.getMMOItemsHook().getTypeId(stack);
            String itemId = plugin.getMMOItemsHook().getItemId(stack);
            if (plugin.getConfigManager().matchUnsocketMaterial(typeId, itemId) != null) {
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

        int socketClickIdx = socketGuiSlots.indexOf(slot);
        if (socketClickIdx >= 0) {
            handleSocketSlotSelection(socketClickIdx);
            return;
        }

        if (slot == confirmSlot && confirmSlot >= 0) {
            handleConfirm();
            return;
        }
        handleCommonCancelOrClose(slot);
    }

    private void handleSocketSlotSelection(int socketIdx) {
        if (plugin.getConfigManager().getUnsocketMode() == ConfigManager.UnsocketMode.DESCENDING) {
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, "unsocket.descending-mode-locked");
            return;
        }

        ItemStack target = getSlotItem(itemSlot);
        if (ItemStackUtil.isEmpty(target) || !plugin.getMMOItemsHook().isMMOItem(target)) {
            plugin.getEffectUtil().playSound(player, "error");
            return;
        }
        List<SocketSlotInfo> sockets = plugin.getMMOItemsHook().inspectSockets(target);
        if (socketIdx < 0 || socketIdx >= sockets.size()) {
            plugin.getEffectUtil().playSound(player, "error");
            return;
        }
        SocketSlotInfo clicked = sockets.get(socketIdx);
        if (!clicked.filled()) {
            plugin.getEffectUtil().playSound(player, "error");
            return;
        }

        this.selectedSocketIndex = socketIdx;
        plugin.getEffectUtil().playSound(player, "select-socket");
        plugin.getMessageManager().send(player, "unsocket.gem-selected", Map.of(
                "%slot_index%", String.valueOf(clicked.index()),
                "%gem_name%", clicked.gemName(),
                "%socket_color%", clicked.socketColor()
        ));
        render();
    }

    private void handleConfirm() {
        if (!plugin.getMenuManager().tryAcquireConfirmLock(player)) {
            return;
        }

        ItemStack targetItem = getSlotItem(itemSlot);
        ItemStack materialItem = plugin.getConfigManager().isUnsocketMaterialEnabled() ? getSlotItem(materialSlot) : null;

        UnsocketManager.UnsocketPreview preview = plugin.getUnsocketManager().evaluate(
                player, targetItem, materialItem, selectedSocketIndex
        );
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
        int targetGuiSocketSlot = (preview.resolvedSelectedIndex() >= 0 && preview.resolvedSelectedIndex() < socketGuiSlots.size())
                ? socketGuiSlots.get(preview.resolvedSelectedIndex())
                : -1;

        placedItems.clear();
        setVisualSlot(itemSlot, targetSnap);
        if (plugin.getConfigManager().isUnsocketMaterialEnabled()) {
            setVisualSlot(materialSlot, null);
        }

        UnsocketResult result = plugin.getUnsocketProcessor().execute(player, targetSnap, matSnap, preview);

        if (result.isError()) {
            this.locked = false;
            setSlotSafe(itemSlot, result.resultItem());
            if (plugin.getConfigManager().isUnsocketMaterialEnabled()) {
                setSlotSafe(materialSlot, result.remainingMaterial());
            }
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, result.errorMessageKey(), Map.of(
                    "%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getUnsocketEconomyProvider(), result.chargedCost())
            ));
            render();
            return;
        }

        Set<Integer> protectedAnimSlots = new LinkedHashSet<>(inputSlots);

        Runnable deliverToGui = () -> {
            this.locked = false;
            this.selectedSocketIndex = -1;
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            if (!closed && player.isOnline()) {
                setSlotSafe(itemSlot, result.resultItem());
                if (plugin.getConfigManager().isUnsocketMaterialEnabled()) {
                    setSlotSafe(materialSlot, result.remainingMaterial());
                }
                boolean dropped = false;
                if (result.extractedGem() != null && !result.extractedGem().getType().isAir()) {
                    dropped = ItemStackUtil.giveOrDrop(player, result.extractedGem());
                }
                sendOutcomeMessage(result);
                if (dropped) {
                    plugin.getMessageManager().send(player, "general.inventory-full-dropped");
                }
                render();
            } else {
                deliverDirectlyToPlayer(result);
            }
        };

        Runnable immediateFinalize = () -> {
            this.locked = false;
            this.selectedSocketIndex = -1;
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            deliverDirectlyToPlayer(result);
        };

        plugin.getAnimationManager().playGemExtractAnimation(
                player,
                inventory,
                menuConfig,
                plugin.getConfigManager().getUnsocketAnimConfig(),
                protectedAnimSlots,
                targetGuiSocketSlot,
                result.isSuccess(),
                deliverToGui,
                immediateFinalize
        );
    }

    private void deliverDirectlyToPlayer(UnsocketResult result) {
        placedItems.clear();
        for (int slot : inputSlots) {
            setVisualSlot(slot, null);
        }
        boolean dropped = false;
        dropped |= ItemStackUtil.giveOrDrop(player, result.resultItem());
        dropped |= ItemStackUtil.giveOrDrop(player, result.extractedGem());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingMaterial());
        if (player.isOnline()) {
            sendOutcomeMessage(result);
            if (dropped) {
                plugin.getMessageManager().send(player, "general.inventory-full-dropped");
            }
        }
    }

    private void sendOutcomeMessage(UnsocketResult result) {
        Map<String, String> ph = Map.of(
                "%item_name%", TextUtil.getItemDisplayNameLegacy(result.resultItem()),
                "%gem_name%", result.gemName(),
                "%slot_index%", String.valueOf(result.socketIndex()),
                "%socket_color%", result.socketColor(),
                "%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getUnsocketEconomyProvider(), result.chargedCost())
        );

        switch (result.outcome()) {
            case SUCCESS -> plugin.getMessageManager().send(player,
                    result.extractedGem() != null ? "unsocket.success-returned" : "unsocket.success-destroyed", ph);
            case FAIL_KEEP -> plugin.getMessageManager().send(player, "unsocket.fail-keep", ph);
            case FAIL_DESTROY_GEM -> plugin.getMessageManager().send(player, "unsocket.fail-destroy-gem", ph);
            case ERROR_REFUNDED -> plugin.getMessageManager().send(player, result.errorMessageKey(), ph);
        }
    }
}
