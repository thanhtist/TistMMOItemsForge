package com.thanhtist.tistmmoitemsforge.gui;

import com.thanhtist.tistmmoitemsforge.TistMMOItemsForge;
import com.thanhtist.tistmmoitemsforge.config.MenuConfig;
import com.thanhtist.tistmmoitemsforge.model.ForgeMenuType;
import com.thanhtist.tistmmoitemsforge.upgrade.UpgradeManager;
import com.thanhtist.tistmmoitemsforge.upgrade.UpgradeResult;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Equipment Upgrade GUI driven entirely by menus/upgrade.yml and upgrades.yml.
 */
public final class UpgradeMenu extends ForgeMenu {

    private final int itemSlot;
    private final int materialSlot;
    private final int luckySlot;
    private final int protectionSlot;
    private final int previewSlot;
    private final int infoSlot;
    private final int confirmSlot;
    private final Set<Integer> inputSlots;

    public UpgradeMenu(TistMMOItemsForge plugin, Player player, MenuConfig menuConfig) {
        super(plugin, player, menuConfig, ForgeMenuType.UPGRADE);
        this.itemSlot = menuConfig.getSlot("item");
        this.materialSlot = menuConfig.getSlot("material");
        this.luckySlot = menuConfig.getSlot("lucky_stone");
        this.protectionSlot = menuConfig.getSlot("protection_scroll");
        this.previewSlot = menuConfig.getSlot("preview");
        this.infoSlot = menuConfig.getSlot("info");
        this.confirmSlot = menuConfig.getSlot("confirm");

        Set<Integer> inputs = new LinkedHashSet<>();
        addIfValid(inputs, itemSlot);
        addIfValid(inputs, materialSlot);
        if (plugin.getConfigManager().isLuckyStoneEnabled()) {
            addIfValid(inputs, luckySlot);
        }
        if (plugin.getConfigManager().isProtectionEnabled()) {
            addIfValid(inputs, protectionSlot);
        }
        this.inputSlots = Set.copyOf(inputs);
    }

    private void addIfValid(Set<Integer> set, int slot) {
        if (slot >= 0 && slot < inventory.getSize()) {
            set.add(slot);
        }
    }

    @Override
    public Set<Integer> getInputSlots() {
        return inputSlots;
    }

    @Override
    public void render() {
        if (locked) {
            return;
        }
        UpgradeManager.UpgradePreview preview = plugin.getUpgradeManager().evaluate(
                player,
                getSlotItem(itemSlot),
                getSlotItem(materialSlot),
                getSlotItem(luckySlot),
                getSlotItem(protectionSlot),
                previewSlot >= 0
        );

        Map<String, String> ph = preview.placeholders();
        renderStaticChrome(ph);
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
        String typeId = plugin.getMMOItemsHook().getTypeId(stack);
        String itemId = plugin.getMMOItemsHook().getItemId(stack);

        if (plugin.getConfigManager().matchUpgradeMaterial(typeId, itemId) != null) {
            return tryInsertIntoSlot(playerSlot, materialSlot, stack);
        }
        if (plugin.getConfigManager().matchLuckyStone(typeId, itemId) != null) {
            return tryInsertIntoSlot(playerSlot, luckySlot, stack);
        }
        if (plugin.getConfigManager().matchProtectionScroll(typeId, itemId) != null) {
            return tryInsertIntoSlot(playerSlot, protectionSlot, stack);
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

        // Re-read actual inventory contents right at confirm time (never trust stale preview)
        ItemStack targetItem = getSlotItem(itemSlot);
        ItemStack materialItem = getSlotItem(materialSlot);
        ItemStack luckyItem = getSlotItem(luckySlot);
        ItemStack protectionItem = getSlotItem(protectionSlot);

        UpgradeManager.UpgradePreview preview = plugin.getUpgradeManager().evaluate(
                player, targetItem, materialItem, luckyItem, protectionItem, false
        );

        if (!preview.valid()) {
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, preview.errorMessageKey(), preview.placeholders());
            render();
            return;
        }

        // Lock GUI and snapshot inputs BEFORE clearing to prevent any concurrent modification
        this.locked = true;
        ItemStack targetSnap = targetItem.clone();
        ItemStack matSnap = materialItem != null ? materialItem.clone() : null;
        ItemStack luckySnap = luckyItem != null ? luckyItem.clone() : null;
        ItemStack protectSnap = protectionItem != null ? protectionItem.clone() : null;

        // Clear input slots during processing so nothing can be stolen/duped
        setSlotSafe(itemSlot, targetSnap); // Display target visually while locked (clicking is blocked)
        setSlotSafe(materialSlot, null);
        setSlotSafe(luckySlot, null);
        setSlotSafe(protectionSlot, null);

        // Execute transaction atomically (charge economy once, roll RNG once, mutate item via MMOItems)
        UpgradeResult result = plugin.getUpgradeProcessor().execute(
                player, targetSnap, matSnap, luckySnap, protectSnap, preview
        );

        if (result.isError()) {
            this.locked = false;
            setSlotSafe(itemSlot, result.resultItem());
            setSlotSafe(materialSlot, result.remainingMaterial());
            setSlotSafe(luckySlot, result.remainingLucky());
            setSlotSafe(protectionSlot, result.remainingProtection());
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            plugin.getEffectUtil().playSound(player, "error");
            plugin.getMessageManager().send(player, result.errorMessageKey(), Map.of(
                    "%cost%", plugin.getEconomyManager().format(result.chargedCost())
            ));
            render();
            return;
        }

        String failSound = result.outcome() == UpgradeResult.Outcome.FAIL_PROTECTED
                ? "upgrade-protected"
                : "upgrade-fail";

        Set<Integer> protectedAnimSlots = new LinkedHashSet<>(inputSlots);
        if (previewSlot >= 0) {
            protectedAnimSlots.add(previewSlot);
        }

        Runnable deliverToGui = () -> {
            this.locked = false;
            plugin.getMenuManager().releaseConfirmLock(player.getUniqueId());
            if (!closed && player.isOnline()) {
                setSlotSafe(itemSlot, result.resultItem());
                setSlotSafe(materialSlot, result.remainingMaterial());
                setSlotSafe(luckySlot, result.remainingLucky());
                setSlotSafe(protectionSlot, result.remainingProtection());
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
                plugin.getConfigManager().getUpgradeAnimConfig(),
                protectedAnimSlots,
                result.isSuccess(),
                "upgrade-success",
                failSound,
                "upgrade-success",
                "upgrade-fail",
                deliverToGui,
                immediateFinalize
        );
    }

    private void deliverDirectlyToPlayer(UpgradeResult result) {
        // Clear any display copy in GUI slots first
        for (int slot : inputSlots) {
            setSlotSafe(slot, null);
        }
        boolean dropped = false;
        dropped |= ItemStackUtil.giveOrDrop(player, result.resultItem());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingMaterial());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingLucky());
        dropped |= ItemStackUtil.giveOrDrop(player, result.remainingProtection());
        if (player.isOnline()) {
            sendOutcomeMessage(result);
            if (dropped) {
                plugin.getMessageManager().send(player, "general.inventory-full-dropped");
            }
        }
    }

    private void sendOutcomeMessage(UpgradeResult result) {
        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", TextUtil.getItemDisplayNameLegacy(result.resultItem()));
        ph.put("%old_level%", String.valueOf(result.oldLevel()));
        ph.put("%new_level%", String.valueOf(result.newLevel()));
        ph.put("%chance%", TextUtil.formatChance(result.totalChance()));
        ph.put("%cost%", plugin.getEconomyManager().format(result.chargedCost()));

        switch (result.outcome()) {
            case SUCCESS -> plugin.getMessageManager().send(player, "upgrade.success", ph);
            case FAIL_PROTECTED -> plugin.getMessageManager().send(player, "upgrade.fail-protected", ph);
            case FAIL_DOWNGRADE -> plugin.getMessageManager().send(player, "upgrade.fail-downgrade", ph);
            case FAIL_KEEP -> plugin.getMessageManager().send(player, "upgrade.fail-keep", ph);
            case ERROR_REFUNDED -> plugin.getMessageManager().send(player, result.errorMessageKey(), ph);
        }
    }
}
