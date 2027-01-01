package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.MenuButtonConfig;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.gemstone.GemstoneManager;
import com.thanhtist.tistmmoitemsforge.gemstone.GemstoneResult;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.model.SocketSlotInfo;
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
 * Gem Insertion GUI driven by menus/gemstone.yml and gemstone.yml,
 * with placeholder-in-slot icons and interactive socket selection.
 */
public final class GemstoneMenu extends ForgeMenu {

    private final int itemSlot;
    private final int gemSlot;
    private final int infoSlot;
    private final int confirmSlot;
    private final List<Integer> socketGuiSlots;
    private final Set<Integer> inputSlots;

    private int selectedSocketIndex = -1;

    public GemstoneMenu(TistMMOItemsForge plugin, Player player, MenuConfig menuConfig) {
        super(plugin, player, menuConfig, ForgeMenuType.GEMSTONE);
        this.itemSlot = menuConfig.getSlot("item");
        this.gemSlot = menuConfig.getSlot("gemstone");
        this.infoSlot = menuConfig.getSlot("info");
        this.confirmSlot = menuConfig.getSlot("confirm");
        this.socketGuiSlots = menuConfig.getSlotList("sockets");

        Set<Integer> inputs = new LinkedHashSet<>();
        if (itemSlot >= 0 && itemSlot < inventory.getSize()) {
            inputs.add(itemSlot);
        }
        if (gemSlot >= 0 && gemSlot < inventory.getSize()) {
            inputs.add(gemSlot);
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
        if (slot == gemSlot) {
            return "slot-gemstone";
        }
        return null;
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
        GemstoneManager.GemstonePreview preview = plugin.getGemstoneManager().evaluate(
                player,
                getSlotItem(itemSlot),
                getSlotItem(gemSlot),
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

    private void renderSocketDisplaySlots(GemstoneManager.GemstonePreview preview, Map<String, String> basePh) {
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
                    btnKey = "socket-filled";
                } else if (i == selectedSocketIndex) {
                    btnKey = "socket-empty-selected";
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
        if (plugin.getMMOItemsHook().isGemStone(stack)) {
            return tryInsertIntoSlot(playerSlot, gemSlot, stack);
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
        if (clicked.filled()) {
            plugin.getEffectUtil().playSound(player, "error");
            return;
        }

        this.selectedSocketIndex = socketIdx;
        plugin.getEffectUtil().playSound(player, "select-socket");
        plugin.getMessageManager().send(player, "gemstone.socket-selected", Map.of(
                "%slot_index%", String.valueOf(clicked.index()),
                "%socket_color%", clicked.socketColor()
        ));
        render();
    }

    private void handleConfirm() {
        if (!plugin.getMenuManager().tryAcquireConfirmLock(player)) {
            return;
        }

        ItemStack targetItem = getSlotItem(itemSlot);
        ItemStack gemItem = getSlotItem(gemSlot);

        GemstoneManager.GemstonePreview preview = plugin.getGemstoneManager().evaluate(
                player, targetItem, gemItem, selectedSocketIndex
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
        ItemStack gemSnap = gemItem.clone();
        int targetGuiSocketSlot = (preview.resolvedSelectedIndex() >= 0 && preview.resolvedSelectedIndex() < socketGuiSlots.size())
                ? socketGuiSlots.get(preview.resolvedSelectedIndex())
                : -1;

        placedItems.clear();
        setVisualSlot(itemSlot, targetSnap);
        setVisualSlot(gemSlot, null);

        GemstoneResult result = plugin.getGemstoneProcessor().execute(player, targetSnap, gemSnap, preview);

        if (!result.isSuccess()) {
            this.locked = false;
            setSlotSafe(itemSlot, result.resultItem());
            setSlotSafe(gemSlot, result.remainingGem());
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, result.errorMessageKey(), Map.of(
                    "%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getGemstoneEconomyProvider(), result.chargedCost())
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
                setSlotSafe(gemSlot, result.remainingGem());
                sendSuccessMessage(result);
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

        plugin.getAnimationManager().playGemEnergyAnimation(
                player,
                inventory,
                menuConfig,
                plugin.getConfigManager().getGemstoneAnimConfig(),
                protectedAnimSlots,
                targetGuiSocketSlot,
                deliverToGui,
                immediateFinalize
        );
    }

    private void deliverDirectlyToPlayer(GemstoneResult result) {
        placedItems.clear();
        for (int slot : inputSlots) {
            setVisualSlot(slot, null);
        }
        boolean dropped = false;
        dropped |= ItemStackUtil.giveOrDrop(player, result.resultItem());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingGem());
        if (player.isOnline()) {
            sendSuccessMessage(result);
            if (dropped) {
                plugin.getMessageManager().send(player, "general.inventory-full-dropped");
            }
        }
    }

    private void sendSuccessMessage(GemstoneResult result) {
        plugin.getMessageManager().send(player, "gemstone.success", Map.of(
                "%item_name%", TextUtil.getItemDisplayNameLegacy(result.resultItem()),
                "%gem_name%", result.gemName(),
                "%slot_index%", String.valueOf(result.socketIndex()),
                "%socket_color%", result.socketColor(),
                "%cost%", plugin.getEconomyManager().format(plugin.getConfigManager().getGemstoneEconomyProvider(), result.chargedCost())
        ));
    }
}
