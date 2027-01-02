package com.thanhtist.tistmmoitemsforge.unsocket;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import com.thanhtist.tistmmoitemsforge.model.SocketSlotInfo;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates equipment sockets, target filled gem selection (DESCENDING or SELECT mode),
 * optional materials, and economy for Gem Unsocketing.
 */
public final class UnsocketManager {

    public record UnsocketPreview(
            boolean valid,
            String errorMessageKey,
            Map<String, String> placeholders,
            List<SocketSlotInfo> sockets,
            int resolvedSelectedIndex,
            SocketSlotInfo targetGemSocket,
            double chance,
            double cost,
            int requiredMaterialAmount
    ) {
    }

    private final ConfigManager config;
    private final MessageManager messages;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public UnsocketManager(ConfigManager config, MessageManager messages, MMOItemsHook mmoItems, EconomyManager economy) {
        this.config = config;
        this.messages = messages;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public UnsocketPreview evaluate(Player player, ItemStack targetItem, ItemStack materialItem, int requestedSocketIndex) {
        double cost = economy.getEffectiveCost(config.isUnsocketEconomyEnabled(), config.getUnsocketCost());
        var provider = config.getUnsocketEconomyProvider();
        double chance = config.getUnsocketSuccessChance();
        String listSep = messages.getPlaceholder("list-separator", "&7, ");
        String emptyText = messages.getPlaceholder("empty-item", "&7Trống");
        String naText = messages.getPlaceholder("not-available", "N/A");
        String unsocketMatNames = config.resolveItemListNames(config.getUnsocketMaterials(), mmoItems, listSep, emptyText);
        String modeLabel = config.getUnsocketMode() == ConfigManager.UnsocketMode.DESCENDING
                ? messages.getPlaceholder("unsocket-mode.descending", "&eTự động giảm dần")
                : messages.getPlaceholder("unsocket-mode.select", "&bChọn ô tùy ý");

        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", ItemStackUtil.isEmpty(targetItem) ? emptyText : TextUtil.getItemDisplayNameLegacy(targetItem));
        ph.put("%mode%", modeLabel);
        ph.put("%req_name%", unsocketMatNames);
        ph.put("%unsocket_material_name%", unsocketMatNames);
        ph.put("%socket_count%", "0");
        ph.put("%filled_sockets%", "0");
        ph.put("%empty_sockets%", "0");
        ph.put("%target_socket%", messages.getPlaceholder("selected-socket.none", "&7Chưa chọn"));
        ph.put("%target_gem_name%", emptyText);
        ph.put("%target_socket_color%", naText);
        ph.put("%chance%", TextUtil.formatChance(chance));
        ph.put("%return_gem%", config.isUnsocketReturnGem()
                ? messages.getPlaceholder("return-gem.yes", "&aHoàn trả ngọc")
                : messages.getPlaceholder("return-gem.no", "&cPhá hủy ngọc"));
        ph.put("%cost%", ItemStackUtil.isEmpty(targetItem)
                ? messages.getPlaceholder("cost.undefined", "&7Chưa xác định")
                : economy.format(provider, cost));
        ph.put("%balance%", economy.formatBalance(player, provider));
        ph.put("%req_amount%", "0");
        ph.put("%cur_amount%", "0");
        ph.put("%status%", messages.getPlaceholder("unsocket-status.missing-item", "&7Đặt trang bị cần gỡ ngọc"));

        if (ItemStackUtil.isEmpty(targetItem)) {
            return new UnsocketPreview(false, "unsocket.missing-item", ph, Collections.emptyList(), -1, null, chance, cost, 0);
        }
        if (targetItem.getAmount() != 1) {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.stack-not-allowed", "&cChỉ gỡ ngọc cho từng trang bị (số lượng = 1)"));
            return new UnsocketPreview(false, "unsocket.stack-not-allowed", ph, Collections.emptyList(), -1, null, chance, cost, 0);
        }
        if (!mmoItems.isMMOItem(targetItem)) {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.invalid-mmoitem", "&cKhông phải trang bị MMOItems"));
            return new UnsocketPreview(false, "unsocket.invalid-mmoitem", ph, Collections.emptyList(), -1, null, chance, cost, 0);
        }

        List<SocketSlotInfo> sockets = mmoItems.inspectSockets(targetItem);
        int filledCount = 0;
        int emptyCount = 0;
        int lastFilledIdx = -1;
        for (int i = 0; i < sockets.size(); i++) {
            if (sockets.get(i).filled()) {
                filledCount++;
                lastFilledIdx = i;
            } else {
                emptyCount++;
            }
        }
        ph.put("%socket_count%", String.valueOf(sockets.size()));
        ph.put("%filled_sockets%", String.valueOf(filledCount));
        ph.put("%empty_sockets%", String.valueOf(emptyCount));

        if (filledCount <= 0) {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.no-filled-gem", "&cTrang bị này chưa khảm viên ngọc nào!"));
            return new UnsocketPreview(false, "unsocket.no-filled-gem", ph, sockets, -1, null, chance, cost, 0);
        }

        // Resolve target filled gem according to configured mode:
        //   DESCENDING -> always picks the highest-index (last) filled gem automatically
        //   SELECT     -> uses player's clicked filled slot (or auto-selects last filled if enabled)
        int selectedIdx = -1;
        SocketSlotInfo targetGem = null;

        if (config.getUnsocketMode() == ConfigManager.UnsocketMode.DESCENDING) {
            selectedIdx = lastFilledIdx;
            targetGem = sockets.get(lastFilledIdx);
        } else {
            if (requestedSocketIndex >= 0 && requestedSocketIndex < sockets.size() && sockets.get(requestedSocketIndex).filled()) {
                selectedIdx = requestedSocketIndex;
                targetGem = sockets.get(requestedSocketIndex);
            } else if (config.isUnsocketAutoSelectGem() && lastFilledIdx >= 0) {
                selectedIdx = lastFilledIdx;
                targetGem = sockets.get(lastFilledIdx);
            }
        }

        if (targetGem != null) {
            ph.put("%target_socket%", messages.getPlaceholder("selected-socket.format", "#%index% (%color%)",
                    Map.of("%index%", String.valueOf(targetGem.index()), "%color%", targetGem.socketColor())));
            ph.put("%target_gem_name%", targetGem.gemName());
            ph.put("%target_socket_color%", targetGem.socketColor());
        } else {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.no-gem-selected", "&eHãy chọn một ô ngọc đã khảm ở hàng trên"));
            return new UnsocketPreview(false, "unsocket.no-gem-selected", ph, sockets, -1, null, chance, cost, 0);
        }

        // Evaluate optional material if enabled
        int reqMatAmt = 0;
        if (config.isUnsocketMaterialEnabled()) {
            MMOItemRef defaultRef = config.getUnsocketMaterials().isEmpty() ? null : config.getUnsocketMaterials().iterator().next();
            int hintAmt = defaultRef != null ? defaultRef.amount() : 1;
            ph.put("%req_amount%", String.valueOf(hintAmt));

            if (ItemStackUtil.isEmpty(materialItem)) {
                ph.put("%status%", messages.getPlaceholder("unsocket-status.missing-material", "&eHãy đặt vật phẩm hỗ trợ gỡ ngọc"));
                return new UnsocketPreview(false, "unsocket.missing-material", ph, sockets, selectedIdx, targetGem, chance, cost, hintAmt);
            }
            MMOItemRef matRef = mmoItems.isMMOItem(materialItem)
                    ? config.matchUnsocketMaterial(mmoItems.getTypeId(materialItem), mmoItems.getItemId(materialItem))
                    : null;
            if (matRef == null) {
                ph.put("%status%", messages.getPlaceholder("unsocket-status.invalid-material", "&cVật phẩm gỡ ngọc không hợp lệ"));
                return new UnsocketPreview(false, "unsocket.invalid-material", ph, sockets, selectedIdx, targetGem, chance, cost, hintAmt);
            }
            reqMatAmt = matRef.amount();
            ph.put("%req_amount%", String.valueOf(reqMatAmt));
            ph.put("%cur_amount%", String.valueOf(materialItem.getAmount()));
            if (materialItem.getAmount() < reqMatAmt) {
                ph.put("%status%", messages.getPlaceholder("unsocket-status.not-enough-material", "&cKhông đủ vật phẩm gỡ ngọc (%cur%/%req%)",
                        Map.of("%cur%", String.valueOf(materialItem.getAmount()), "%req%", String.valueOf(reqMatAmt))));
                return new UnsocketPreview(false, "unsocket.not-enough-material", ph, sockets, selectedIdx, targetGem, chance, cost, reqMatAmt);
            }
        }

        if (!economy.isAvailableForFeature(provider, config.isUnsocketEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.economy-unavailable", "&cHệ thống tiền tệ chưa sẵn sàng"));
            return new UnsocketPreview(false, "general.economy-unavailable", ph, sockets, selectedIdx, targetGem, chance, cost, reqMatAmt);
        }
        if (!economy.hasEnough(player, provider, config.isUnsocketEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("unsocket-status.not-enough-money", "&cKhông đủ tiền (%cost%)",
                    Map.of("%cost%", economy.format(provider, cost))));
            return new UnsocketPreview(false, "general.not-enough-money", ph, sockets, selectedIdx, targetGem, chance, cost, reqMatAmt);
        }

        ph.put("%status%", messages.getPlaceholder("unsocket-status.ready", "&aSẵn sàng gỡ ngọc!"));
        return new UnsocketPreview(true, null, ph, sockets, selectedIdx, targetGem, chance, cost, reqMatAmt);
    }
}
