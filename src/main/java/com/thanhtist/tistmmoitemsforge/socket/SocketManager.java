package com.thanhtist.tistmmoitemsforge.socket;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem;
import net.Indyuce.mmoitems.stat.data.GemSocketsData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Validates equipment & optional materials for Gem Socketing and produces GUI preview metadata.
 */
public final class SocketManager {

    public record SocketPreview(
            boolean valid,
            String errorMessageKey,
            Map<String, String> placeholders,
            ItemStack previewItem,
            int currentSockets,
            int maxSockets,
            String socketColor,
            double chance,
            double cost,
            int requiredMaterialAmount
    ) {
    }

    private final ConfigManager config;
    private final MessageManager messages;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public SocketManager(ConfigManager config, MessageManager messages, MMOItemsHook mmoItems, EconomyManager economy) {
        this.config = config;
        this.messages = messages;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public SocketPreview evaluate(Player player, ItemStack targetItem, ItemStack materialItem, boolean buildPreviewItem) {
        int maxSockets = config.getSocketMaxSockets();
        String color = config.getSocketDefaultColor();
        double defaultChance = config.getSocketSuccessChance(0);
        String listSep = messages.getPlaceholder("list-separator", "&7, ");
        String emptyText = messages.getPlaceholder("empty-item", "&7Trống");
        String socketMatNames = config.resolveItemListNames(config.getSocketMaterials(), mmoItems, listSep, emptyText);

        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", ItemStackUtil.isEmpty(targetItem) ? emptyText : TextUtil.getItemDisplayNameLegacy(targetItem));
        ph.put("%req_name%", socketMatNames);
        ph.put("%socket_material_name%", socketMatNames);
        ph.put("%socket_count%", "0");
        ph.put("%next_socket%", "1");
        ph.put("%max_sockets%", String.valueOf(maxSockets));
        ph.put("%socket_color%", color);
        ph.put("%chance%", TextUtil.formatChance(defaultChance));
        var provider = config.getSocketEconomyProvider();
        ph.put("%cost%", messages.getPlaceholder("cost.undefined", "&7Chưa xác định"));
        ph.put("%balance%", economy.formatBalance(player, provider));
        ph.put("%req_amount%", "0");
        ph.put("%cur_amount%", "0");
        ph.put("%material_required%", config.isSocketMaterialEnabled()
                ? messages.getPlaceholder("material-required.yes", "&eCó")
                : messages.getPlaceholder("material-required.no", "&aKhông yêu cầu"));
        ph.put("%status%", messages.getPlaceholder("socket-status.missing-item", "&7Đặt trang bị cần đục lỗ ngọc"));

        if (ItemStackUtil.isEmpty(targetItem)) {
            return new SocketPreview(false, "socket.missing-item", ph, null, 0, maxSockets, color, defaultChance, 0.0, 0);
        }
        if (targetItem.getAmount() != 1) {
            ph.put("%status%", messages.getPlaceholder("socket-status.stack-not-allowed", "&cChỉ đục lỗ cho từng trang bị (số lượng = 1)"));
            return new SocketPreview(false, "socket.stack-not-allowed", ph, null, 0, maxSockets, color, defaultChance, 0.0, 0);
        }
        if (!mmoItems.isMMOItem(targetItem)) {
            ph.put("%status%", messages.getPlaceholder("socket-status.invalid-mmoitem", "&cKhông phải trang bị MMOItems"));
            return new SocketPreview(false, "socket.invalid-mmoitem", ph, null, 0, maxSockets, color, defaultChance, 0.0, 0);
        }

        String typeId = mmoItems.getTypeId(targetItem);
        if (!config.isSocketTypeAllowed(typeId)) {
            ph.put("%status%", messages.getPlaceholder("socket-status.type-not-allowed", "&cLoại trang bị này không hỗ trợ đục lỗ"));
            return new SocketPreview(false, "socket.type-not-allowed", ph, null, 0, maxSockets, color, defaultChance, 0.0, 0);
        }

        LiveMMOItem live = mmoItems.toLiveMMOItem(targetItem);
        GemSocketsData socketData = mmoItems.getGemSocketsData(live);
        int currentSockets = mmoItems.getTotalSockets(socketData);
        double chance = config.getSocketSuccessChance(currentSockets);
        double cost = economy.getEffectiveCost(config.isSocketEconomyEnabled(), config.getSocketCost(currentSockets));

        ph.put("%socket_count%", String.valueOf(currentSockets));
        ph.put("%next_socket%", String.valueOf(Math.min(maxSockets, currentSockets + 1)));
        ph.put("%chance%", TextUtil.formatChance(chance));
        ph.put("%cost%", economy.format(provider, cost));

        if (currentSockets >= maxSockets) {
            ph.put("%next_socket%", messages.getPlaceholder("max-level", "MAX"));
            ph.put("%cost%", messages.getPlaceholder("cost.max", "&7—"));
            ph.put("%chance%", "0");
            ph.put("%status%", messages.getPlaceholder("socket-status.max-sockets-reached", "&6Đã đạt giới hạn lỗ ngọc tối đa!"));
            return new SocketPreview(false, "socket.max-sockets-reached", ph, null, currentSockets, maxSockets, color, 0.0, cost, 0);
        }

        ItemStack previewStack = buildPreviewItem ? mmoItems.addEmptySocket(targetItem, color) : null;

        int reqMatAmt = 0;
        if (config.isSocketMaterialEnabled()) {
            if (ItemStackUtil.isEmpty(materialItem)) {
                ph.put("%status%", messages.getPlaceholder("socket-status.missing-material", "&eHãy đặt nguyên liệu đục lỗ"));
                return new SocketPreview(false, "socket.missing-material", ph, previewStack, currentSockets, maxSockets, color, chance, cost, 1);
            }
            MMOItemRef matRef = mmoItems.isMMOItem(materialItem)
                    ? config.matchSocketMaterial(mmoItems.getTypeId(materialItem), mmoItems.getItemId(materialItem))
                    : null;
            if (matRef == null) {
                ph.put("%status%", messages.getPlaceholder("socket-status.invalid-material", "&cNguyên liệu đục lỗ không hợp lệ"));
                return new SocketPreview(false, "socket.invalid-material", ph, previewStack, currentSockets, maxSockets, color, chance, cost, 1);
            }
            reqMatAmt = matRef.amount();
            ph.put("%req_amount%", String.valueOf(reqMatAmt));
            ph.put("%cur_amount%", String.valueOf(materialItem.getAmount()));
            if (materialItem.getAmount() < reqMatAmt) {
                ph.put("%status%", messages.getPlaceholder("socket-status.not-enough-material", "&cKhông đủ nguyên liệu (%cur%/%req%)",
                        Map.of("%cur%", String.valueOf(materialItem.getAmount()), "%req%", String.valueOf(reqMatAmt))));
                return new SocketPreview(false, "socket.not-enough-material", ph, previewStack, currentSockets, maxSockets, color, chance, cost, reqMatAmt);
            }
        }

        if (!economy.isAvailableForFeature(provider, config.isSocketEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("socket-status.economy-unavailable", "&cHệ thống tiền tệ chưa sẵn sàng"));
            return new SocketPreview(false, "general.economy-unavailable", ph, previewStack, currentSockets, maxSockets, color, chance, cost, reqMatAmt);
        }
        if (!economy.hasEnough(player, provider, config.isSocketEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("socket-status.not-enough-money", "&cKhông đủ tiền (%cost%)",
                    Map.of("%cost%", economy.format(provider, cost))));
            return new SocketPreview(false, "general.not-enough-money", ph, previewStack, currentSockets, maxSockets, color, chance, cost, reqMatAmt);
        }

        ph.put("%status%", messages.getPlaceholder("socket-status.ready", "&aSẵn sàng đục lỗ ngọc!"));
        return new SocketPreview(true, null, ph, previewStack, currentSockets, maxSockets, color, chance, cost, reqMatAmt);
    }
}
