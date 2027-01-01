package com.thanhtist.tistmmoitemsforge.gemstone;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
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
 * Evaluates equipment sockets, selected empty socket, Gem Stone compatibility, and economy for Gem Insertion.
 */
public final class GemstoneManager {

    public record GemstonePreview(
            boolean valid,
            String errorMessageKey,
            Map<String, String> placeholders,
            List<SocketSlotInfo> sockets,
            int resolvedSelectedIndex,
            SocketSlotInfo selectedSocket,
            String gemColor,
            double cost
    ) {
    }

    private final ConfigManager config;
    private final MessageManager messages;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public GemstoneManager(ConfigManager config, MessageManager messages, MMOItemsHook mmoItems, EconomyManager economy) {
        this.config = config;
        this.messages = messages;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public GemstonePreview evaluate(Player player, ItemStack targetItem, ItemStack gemItem, int requestedSocketIndex) {
        double cost = economy.getEffectiveCost(config.isGemstoneEconomyEnabled(), config.getGemstoneCost());
        String emptyText = messages.getPlaceholder("empty-item", "&7Trống");
        String naText = messages.getPlaceholder("not-available", "N/A");

        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", ItemStackUtil.isEmpty(targetItem) ? emptyText : TextUtil.getItemDisplayNameLegacy(targetItem));
        ph.put("%gem_name%", ItemStackUtil.isEmpty(gemItem) ? emptyText : TextUtil.getItemDisplayNameLegacy(gemItem));
        ph.put("%gem_color%", naText);
        ph.put("%socket_count%", "0");
        ph.put("%empty_sockets%", "0");
        ph.put("%filled_sockets%", "0");
        ph.put("%selected_socket%", messages.getPlaceholder("selected-socket.none", "&7Chưa chọn"));
        ph.put("%selected_socket_color%", naText);
        var provider = config.getGemstoneEconomyProvider();
        ph.put("%cost%", ItemStackUtil.isEmpty(targetItem)
                ? messages.getPlaceholder("cost.undefined", "&7Chưa xác định")
                : economy.format(provider, cost));
        ph.put("%balance%", economy.formatBalance(player, provider));
        ph.put("%status%", messages.getPlaceholder("gemstone-status.missing-item", "&7Đặt trang bị cần khảm ngọc"));

        if (ItemStackUtil.isEmpty(targetItem)) {
            return new GemstonePreview(false, "gemstone.missing-item", ph, Collections.emptyList(), -1, null, naText, cost);
        }
        if (targetItem.getAmount() != 1) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.stack-not-allowed", "&cChỉ khảm ngọc cho từng trang bị (số lượng = 1)"));
            return new GemstonePreview(false, "gemstone.stack-not-allowed", ph, Collections.emptyList(), -1, null, naText, cost);
        }
        if (!mmoItems.isMMOItem(targetItem)) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.invalid-mmoitem", "&cKhông phải trang bị MMOItems"));
            return new GemstonePreview(false, "gemstone.invalid-mmoitem", ph, Collections.emptyList(), -1, null, naText, cost);
        }

        List<SocketSlotInfo> sockets = mmoItems.inspectSockets(targetItem);
        int filledCount = 0;
        int emptyCount = 0;
        for (SocketSlotInfo s : sockets) {
            if (s.filled()) {
                filledCount++;
            } else {
                emptyCount++;
            }
        }
        ph.put("%socket_count%", String.valueOf(sockets.size()));
        ph.put("%empty_sockets%", String.valueOf(emptyCount));
        ph.put("%filled_sockets%", String.valueOf(filledCount));

        if (emptyCount <= 0) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.no-empty-socket", "&cTrang bị không còn lỗ ngọc trống!"));
            return new GemstonePreview(false, "gemstone.no-empty-socket", ph, sockets, -1, null, naText, cost);
        }

        int selectedIdx = -1;
        SocketSlotInfo selectedInfo = null;
        if (requestedSocketIndex >= 0 && requestedSocketIndex < sockets.size()) {
            SocketSlotInfo candidate = sockets.get(requestedSocketIndex);
            if (!candidate.filled()) {
                selectedIdx = requestedSocketIndex;
                selectedInfo = candidate;
            }
        }

        boolean hasGem = !ItemStackUtil.isEmpty(gemItem);
        boolean validGem = hasGem && mmoItems.isGemStone(gemItem);
        String gemColor = validGem ? mmoItems.getGemColor(gemItem) : naText;
        ph.put("%gem_color%", gemColor);

        if (selectedInfo == null && config.isGemstoneAutoSelectSocket()) {
            for (int i = 0; i < sockets.size(); i++) {
                SocketSlotInfo candidate = sockets.get(i);
                if (!candidate.filled()) {
                    if (!validGem || mmoItems.isSocketColorCompatible(gemColor, candidate.socketColor())) {
                        selectedIdx = i;
                        selectedInfo = candidate;
                        break;
                    }
                }
            }
            if (selectedInfo == null) {
                for (int i = 0; i < sockets.size(); i++) {
                    if (!sockets.get(i).filled()) {
                        selectedIdx = i;
                        selectedInfo = sockets.get(i);
                        break;
                    }
                }
            }
        }

        if (selectedInfo != null) {
            ph.put("%selected_socket%", messages.getPlaceholder("selected-socket.format", "#%index% (%color%)",
                    Map.of("%index%", String.valueOf(selectedInfo.index()), "%color%", selectedInfo.socketColor())));
            ph.put("%selected_socket_color%", selectedInfo.socketColor());
        }

        if (!hasGem) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.missing-gem", "&eHãy đặt Gem Stone vào ô ngọc"));
            return new GemstonePreview(false, "gemstone.missing-gem", ph, sockets, selectedIdx, selectedInfo, naText, cost);
        }
        if (!validGem) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.invalid-gem", "&cVật phẩm không phải Gem Stone MMOItems"));
            return new GemstonePreview(false, "gemstone.invalid-gem", ph, sockets, selectedIdx, selectedInfo, naText, cost);
        }
        if (selectedInfo == null) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.no-socket-selected", "&eHãy chọn một lỗ ngọc trống ở hàng trên"));
            return new GemstonePreview(false, "gemstone.no-socket-selected", ph, sockets, -1, null, gemColor, cost);
        }

        if (!mmoItems.isSocketColorCompatible(gemColor, selectedInfo.socketColor())) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.incompatible-socket", "&cMàu ngọc không khớp lỗ ngọc đã chọn"));
            return new GemstonePreview(false, "gemstone.incompatible-socket", ph, sockets, selectedIdx, selectedInfo, gemColor, cost);
        }

        if (!economy.isAvailableForFeature(provider, config.isGemstoneEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.economy-unavailable", "&cHệ thống tiền tệ chưa sẵn sàng"));
            return new GemstonePreview(false, "general.economy-unavailable", ph, sockets, selectedIdx, selectedInfo, gemColor, cost);
        }
        if (!economy.hasEnough(player, provider, config.isGemstoneEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("gemstone-status.not-enough-money", "&cKhông đủ tiền (%cost%)",
                    Map.of("%cost%", economy.format(provider, cost))));
            return new GemstonePreview(false, "general.not-enough-money", ph, sockets, selectedIdx, selectedInfo, gemColor, cost);
        }

        ph.put("%status%", messages.getPlaceholder("gemstone-status.ready", "&aSẵn sàng khảm ngọc (100% thành công)!"));
        return new GemstonePreview(true, null, ph, sockets, selectedIdx, selectedInfo, gemColor, cost);
    }
}
