package com.thanhtist.tistmmoitemsforge.upgrade;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
import com.thanhtist.tistmmoitemsforge.config.MessageManager;
import com.thanhtist.tistmmoitemsforge.economy.EconomyManager;
import com.thanhtist.tistmmoitemsforge.integration.MMOItemsHook;
import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import com.thanhtist.tistmmoitemsforge.util.ItemStackUtil;
import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem;
import net.Indyuce.mmoitems.stat.data.UpgradeData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Validates upgrade inputs and produces live preview metadata for the Upgrade GUI.
 * All status/placeholder display strings are configurable in messages.yml -> placeholders.
 */
public final class UpgradeManager {

    public record UpgradePreview(
            boolean valid,
            String errorMessageKey,
            Map<String, String> placeholders,
            ItemStack previewItem,
            int currentLevel,
            int nextLevel,
            int maxLevel,
            int minLevelFloor,
            int requiredMaterialAmount,
            int requiredLuckyAmount,
            int requiredProtectionAmount,
            double baseChance,
            double luckyBonus,
            double totalChance,
            double cost,
            boolean downgradeRisk,
            boolean hasProtection,
            String fallbackTemplateId
    ) {
    }

    private final ConfigManager config;
    private final MessageManager messages;
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public UpgradeManager(ConfigManager config, MessageManager messages, MMOItemsHook mmoItems, EconomyManager economy) {
        this.config = config;
        this.messages = messages;
        this.mmoItems = mmoItems;
        this.economy = economy;
    }

    public UpgradePreview evaluate(
            Player player,
            ItemStack targetItem,
            ItemStack materialItem,
            ItemStack luckyItem,
            ItemStack protectionItem,
            boolean buildPreviewItem
    ) {
        String listSep = messages.getPlaceholder("list-separator", "&7, ");
        String emptyText = messages.getPlaceholder("empty-item", "&7Trống");

        String upgradeMatNames = config.resolveItemListNames(config.getUpgradeMaterials(), mmoItems, listSep, emptyText);
        String luckyStoneNames = config.resolveItemListNames(config.getLuckyStones(), mmoItems, listSep, emptyText);
        String protectScrollNames = config.resolveItemListNames(config.getProtectionScrolls(), mmoItems, listSep, emptyText);

        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", ItemStackUtil.isEmpty(targetItem) ? emptyText : TextUtil.getItemDisplayNameLegacy(targetItem));
        ph.put("%req_name%", upgradeMatNames);
        ph.put("%req_material_name%", upgradeMatNames);
        ph.put("%upgrade_material_name%", upgradeMatNames);
        ph.put("%req_lucky_name%", luckyStoneNames);
        ph.put("%lucky_stone_name%", luckyStoneNames);
        ph.put("%req_protection_name%", protectScrollNames);
        ph.put("%protection_scroll_name%", protectScrollNames);
        ph.put("%current_level%", "0");
        ph.put("%next_level%", "1");
        ph.put("%max_level%", String.valueOf(config.getUpgradeMaxLevel()));
        ph.put("%base_chance%", "0");
        ph.put("%lucky_bonus%", "0");
        ph.put("%total_chance%", "0");
        var provider = config.getUpgradeEconomyProvider();
        ph.put("%cost%", messages.getPlaceholder("cost.undefined", "&7Chưa xác định"));
        ph.put("%balance%", economy.formatBalance(player, provider));
        ph.put("%downgrade_risk%", messages.getPlaceholder("downgrade-risk.none", "&aKhông"));
        ph.put("%downgrade_amount%", String.valueOf(config.getDowngradeAmount()));
        ph.put("%protection_status%", messages.getPlaceholder("protection-status.unused", "&7Không sử dụng"));
        ph.put("%material_status%", messages.getPlaceholder("material-status.missing", "&cThiếu nguyên liệu"));
        ph.put("%req_amount%", "1");
        ph.put("%cur_amount%", "0");
        ph.put("%status%", messages.getPlaceholder("upgrade-status.missing-item", "&7Đặt vật phẩm cần nâng cấp"));

        // 1. Evaluate optional Lucky Stone (never required if empty)
        double luckyBonus = 0.0;
        int reqLuckyAmt = 0;
        String luckyErrorKey = null;
        String luckyErrorStatus = null;
        if (!ItemStackUtil.isEmpty(luckyItem)) {
            MMOItemRef luckyRef = mmoItems.isMMOItem(luckyItem)
                    ? config.matchLuckyStone(mmoItems.getTypeId(luckyItem), mmoItems.getItemId(luckyItem))
                    : null;
            if (luckyRef == null) {
                luckyErrorKey = "upgrade.invalid-lucky-stone";
                luckyErrorStatus = messages.getPlaceholder("upgrade-status.invalid-lucky-stone", "&cĐá may mắn không hợp lệ");
            } else if (luckyItem.getAmount() < luckyRef.amount()) {
                luckyErrorKey = "upgrade.not-enough-lucky-stone";
                luckyErrorStatus = messages.getPlaceholder("upgrade-status.not-enough-lucky-stone", "&cKhông đủ đá may mắn");
            } else {
                luckyBonus = luckyRef.bonusChance();
                reqLuckyAmt = luckyRef.amount();
                ph.put("%lucky_bonus%", TextUtil.formatChance(luckyBonus));
            }
        }

        // 2. Evaluate optional Protection Scroll (never required if empty)
        boolean hasValidProtection = false;
        int reqProtectAmt = 0;
        String protectErrorKey = null;
        String protectErrorStatus = null;
        if (!ItemStackUtil.isEmpty(protectionItem)) {
            MMOItemRef protectRef = mmoItems.isMMOItem(protectionItem)
                    ? config.matchProtectionScroll(mmoItems.getTypeId(protectionItem), mmoItems.getItemId(protectionItem))
                    : null;
            if (protectRef == null) {
                ph.put("%protection_status%", messages.getPlaceholder("protection-status.invalid", "&cKhông hợp lệ"));
                protectErrorKey = "upgrade.invalid-protection-scroll";
                protectErrorStatus = messages.getPlaceholder("upgrade-status.invalid-protection-scroll", "&cBùa bảo hộ không hợp lệ");
            } else if (protectionItem.getAmount() < protectRef.amount()) {
                ph.put("%protection_status%", messages.getPlaceholder("protection-status.not-enough", "&cKhông đủ (%cur%/%req%)",
                        Map.of("%cur%", String.valueOf(protectionItem.getAmount()), "%req%", String.valueOf(protectRef.amount()))));
                protectErrorKey = "upgrade.not-enough-protection-scroll";
                protectErrorStatus = messages.getPlaceholder("upgrade-status.not-enough-protection-scroll", "&cKhông đủ bùa bảo hộ");
            } else {
                hasValidProtection = true;
                reqProtectAmt = protectRef.amount();
                ph.put("%protection_status%", messages.getPlaceholder("protection-status.active", "&bĐã kích hoạt"));
            }
        }

        // 3. Evaluate target equipment item FIRST so level, chance, cost, and preview always populate
        if (ItemStackUtil.isEmpty(targetItem)) {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.missing-item", "&7Đặt vật phẩm cần nâng cấp"));
            return invalid("upgrade.missing-item", ph);
        }
        if (targetItem.getAmount() != 1) {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.stack-not-allowed", "&cChỉ nâng cấp từng trang bị (số lượng = 1)"));
            return invalid("upgrade.stack-not-allowed", ph);
        }
        if (!mmoItems.isMMOItem(targetItem)) {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.invalid-mmoitem", "&cKhông phải trang bị MMOItems"));
            return invalid("upgrade.invalid-mmoitem", ph);
        }

        // Resolve per-equipment-type upgrade materials (falls back to default if type is not configured)
        String targetTypeId = mmoItems.getTypeId(targetItem);
        var acceptedMaterials = config.getUpgradeMaterialsForType(targetTypeId);
        String typeMatNames = config.resolveItemListNames(acceptedMaterials, mmoItems, listSep, emptyText);
        ph.put("%req_name%", typeMatNames);
        ph.put("%req_material_name%", typeMatNames);
        ph.put("%upgrade_material_name%", typeMatNames);

        LiveMMOItem live = mmoItems.toLiveMMOItem(targetItem);
        UpgradeData upgradeData = mmoItems.getUpgradeData(live);

        int currentLevel;
        int effectiveMax;
        int minLevelFloor;
        String fallbackTemplateId = null;

        if (upgradeData != null && upgradeData.getTemplate() != null) {
            currentLevel = upgradeData.getLevel();
            int mmoMax = upgradeData.getMax();
            effectiveMax = (mmoMax > 0) ? Math.min(config.getUpgradeMaxLevel(), mmoMax) : config.getUpgradeMaxLevel();
            minLevelFloor = Math.max(config.getUpgradeMinLevel(), upgradeData.getMin());
        } else if (config.getUpgradeTemplateMode() == ConfigManager.TemplateMode.FALLBACK) {
            String typeId = mmoItems.getTypeId(targetItem);
            String resolved = config.resolveFallbackUpgradeTemplate(typeId);
            if (resolved == null) {
                ph.put("%status%", messages.getPlaceholder("upgrade-status.type-not-allowed", "&cLoại trang bị này không thể nâng cấp"));
                return invalid("upgrade.type-not-allowed", ph);
            }
            if (!mmoItems.templateExists(resolved)) {
                ph.put("%status%", messages.getPlaceholder("upgrade-status.template-not-found",
                        "&cKhông tìm thấy Upgrade Template '%template%'", Map.of("%template%", resolved)));
                return invalid("upgrade.no-upgrade-template", ph);
            }
            fallbackTemplateId = resolved;
            currentLevel = 0;
            effectiveMax = config.getUpgradeMaxLevel();
            minLevelFloor = config.getUpgradeMinLevel();
        } else {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.no-upgrade-template", "&cTrang bị thiếu Upgrade Template"));
            return invalid("upgrade.no-upgrade-template", ph);
        }

        int nextLevel = currentLevel + 1;

        ph.put("%current_level%", String.valueOf(currentLevel));
        ph.put("%next_level%", String.valueOf(Math.min(effectiveMax, nextLevel)));
        ph.put("%max_level%", String.valueOf(effectiveMax));

        if (currentLevel >= effectiveMax) {
            ph.put("%next_level%", messages.getPlaceholder("max-level", "MAX"));
            ph.put("%cost%", messages.getPlaceholder("cost.max", "&7—"));
            ph.put("%status%", messages.getPlaceholder("upgrade-status.max-level-reached", "&6Đã đạt cấp nâng cấp tối đa!"));
            return invalid("upgrade.max-level-reached", ph);
        }

        double baseChance = config.getUpgradeBaseChance(currentLevel);
        double totalChance = UpgradeCalculator.computeTotalChance(baseChance, luckyBonus, config.getLuckyStoneMaxChance());
        boolean downgradeRisk = UpgradeCalculator.isDowngradeRisk(config.isDowngradeEnabled(), config.getDowngradeLevels(), currentLevel);
        double cost = economy.getEffectiveCost(config.isUpgradeEconomyEnabled(), config.getUpgradeCost(currentLevel));

        ph.put("%base_chance%", TextUtil.formatChance(baseChance));
        ph.put("%lucky_bonus%", TextUtil.formatChance(luckyBonus));
        ph.put("%total_chance%", TextUtil.formatChance(totalChance));
        ph.put("%cost%", economy.format(provider, cost));
        if (downgradeRisk) {
            ph.put("%downgrade_risk%", hasValidProtection && config.isProtectionPreventDowngrade()
                    ? messages.getPlaceholder("downgrade-risk.protected", "&bCó (Đã được bảo hộ)")
                    : messages.getPlaceholder("downgrade-risk.yes", "&cCó (-%amount% cấp)",
                    Map.of("%amount%", String.valueOf(config.getDowngradeAmount()))));
        } else {
            ph.put("%downgrade_risk%", messages.getPlaceholder("downgrade-risk.none", "&aKhông"));
        }

        ItemStack previewStack = buildPreviewItem
                ? mmoItems.applyUpgradeLevel(targetItem, nextLevel, fallbackTemplateId, effectiveMax, minLevelFloor)
                : null;

        // 4. Evaluate required upgrade material strictly by MMOItems Type + ID (per equipment type or default)
        MMOItemRef defaultTypeMatRef = acceptedMaterials.isEmpty() ? null : acceptedMaterials.iterator().next();
        int reqMatAmt = config.getUpgradeMaterialAmount(currentLevel, defaultTypeMatRef);
        int curMatAmt = 0;
        String matErrorKey = null;
        String matErrorStatus = null;

        if (ItemStackUtil.isEmpty(materialItem)) {
            ph.put("%req_amount%", String.valueOf(reqMatAmt));
            ph.put("%cur_amount%", "0");
            ph.put("%material_status%", messages.getPlaceholder("material-status.missing", "&cThiếu nguyên liệu"));
            matErrorKey = "upgrade.missing-material";
            matErrorStatus = messages.getPlaceholder("upgrade-status.missing-material", "&eHãy đặt nguyên liệu nâng cấp");
        } else {
            MMOItemRef matRef = mmoItems.isMMOItem(materialItem)
                    ? config.matchUpgradeMaterial(targetTypeId, mmoItems.getTypeId(materialItem), mmoItems.getItemId(materialItem))
                    : null;
            if (matRef == null) {
                ph.put("%req_amount%", String.valueOf(reqMatAmt));
                ph.put("%cur_amount%", "0");
                ph.put("%material_status%", messages.getPlaceholder("material-status.invalid", "&cKhông hợp lệ"));
                matErrorKey = "upgrade.invalid-material";
                matErrorStatus = messages.getPlaceholder("upgrade-status.invalid-material", "&cNguyên liệu nâng cấp không hợp lệ");
            } else {
                reqMatAmt = config.getUpgradeMaterialAmount(currentLevel, matRef);
                curMatAmt = materialItem.getAmount();
                ph.put("%req_amount%", String.valueOf(reqMatAmt));
                ph.put("%cur_amount%", String.valueOf(curMatAmt));
                Map<String, String> amtPh = Map.of("%cur%", String.valueOf(curMatAmt), "%req%", String.valueOf(reqMatAmt));
                if (curMatAmt < reqMatAmt) {
                    ph.put("%material_status%", messages.getPlaceholder("material-status.not-enough", "&cThiếu (%cur%/%req%)", amtPh));
                    matErrorKey = "upgrade.not-enough-material";
                    matErrorStatus = messages.getPlaceholder("upgrade-status.not-enough-material", "&cKhông đủ nguyên liệu (%cur%/%req%)", amtPh);
                } else {
                    ph.put("%material_status%", messages.getPlaceholder("material-status.enough", "&aĐủ (%cur%/%req%)", amtPh));
                }
            }
        }

        if (matErrorKey != null) {
            ph.put("%status%", matErrorStatus);
            return new UpgradePreview(false, matErrorKey, ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }
        if (luckyErrorKey != null) {
            ph.put("%status%", luckyErrorStatus);
            return new UpgradePreview(false, luckyErrorKey, ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }
        if (protectErrorKey != null) {
            ph.put("%status%", protectErrorStatus);
            return new UpgradePreview(false, protectErrorKey, ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }

        // 5. Evaluate economy
        if (!economy.isAvailableForFeature(provider, config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.economy-unavailable", "&cHệ thống tiền tệ chưa sẵn sàng"));
            return new UpgradePreview(false, "general.economy-unavailable", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }
        if (!economy.hasEnough(player, provider, config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", messages.getPlaceholder("upgrade-status.not-enough-money", "&cKhông đủ tiền (%cost%)",
                    Map.of("%cost%", economy.format(provider, cost))));
            return new UpgradePreview(false, "general.not-enough-money", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }

        ph.put("%status%", messages.getPlaceholder("upgrade-status.ready", "&aSẵn sàng nâng cấp!"));
        return new UpgradePreview(true, null, ph, previewStack,
                currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
    }

    private UpgradePreview invalid(String errorKey, Map<String, String> ph) {
        return new UpgradePreview(false, errorKey, ph, null,
                0, 1, config.getUpgradeMaxLevel(), config.getUpgradeMinLevel(),
                1, 0, 0, 0.0, 0.0, 0.0, 0.0, false, false, null);
    }
}
