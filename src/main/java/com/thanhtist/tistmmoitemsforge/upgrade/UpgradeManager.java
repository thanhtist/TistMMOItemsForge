package com.thanhtist.tistmmoitemsforge.upgrade;

import com.thanhtist.tistmmoitemsforge.config.ConfigManager;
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
 * Always evaluates equipment stats, chance, and cost BEFORE reporting optional/material errors
 * so the GUI never displays misleading "0%" or "Miễn phí" values.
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
    private final MMOItemsHook mmoItems;
    private final EconomyManager economy;

    public UpgradeManager(ConfigManager config, MMOItemsHook mmoItems, EconomyManager economy) {
        this.config = config;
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
        Map<String, String> ph = new HashMap<>();
        ph.put("%item_name%", TextUtil.getItemDisplayNameLegacy(targetItem));
        ph.put("%current_level%", "0");
        ph.put("%next_level%", "1");
        ph.put("%max_level%", String.valueOf(config.getUpgradeMaxLevel()));
        ph.put("%base_chance%", "0");
        ph.put("%lucky_bonus%", "0");
        ph.put("%total_chance%", "0");
        ph.put("%cost%", "&7Chưa xác định");
        ph.put("%balance%", economy.formatBalance(player));
        ph.put("%downgrade_risk%", "&aKhông");
        ph.put("%downgrade_amount%", String.valueOf(config.getDowngradeAmount()));
        ph.put("%protection_status%", "&7Không sử dụng");
        ph.put("%material_status%", "&cThiếu nguyên liệu");
        ph.put("%req_amount%", "1");
        ph.put("%cur_amount%", "0");
        ph.put("%status%", "&7Đặt vật phẩm cần nâng cấp");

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
                luckyErrorStatus = "&cĐá may mắn không hợp lệ";
            } else if (luckyItem.getAmount() < luckyRef.amount()) {
                luckyErrorKey = "upgrade.not-enough-lucky-stone";
                luckyErrorStatus = "&cKhông đủ đá may mắn";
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
                ph.put("%protection_status%", "&cKhông hợp lệ");
                protectErrorKey = "upgrade.invalid-protection-scroll";
                protectErrorStatus = "&cBùa bảo hộ không hợp lệ";
            } else if (protectionItem.getAmount() < protectRef.amount()) {
                ph.put("%protection_status%", "&cKhông đủ (" + protectionItem.getAmount() + "/" + protectRef.amount() + ")");
                protectErrorKey = "upgrade.not-enough-protection-scroll";
                protectErrorStatus = "&cKhông đủ bùa bảo hộ";
            } else {
                hasValidProtection = true;
                reqProtectAmt = protectRef.amount();
                ph.put("%protection_status%", "&bĐã kích hoạt");
            }
        }

        // 3. Evaluate target equipment item FIRST so level, chance, cost, and preview always populate
        if (ItemStackUtil.isEmpty(targetItem)) {
            ph.put("%status%", "&7Hãy đặt vật phẩm cần nâng cấp");
            return invalid("upgrade.missing-item", ph);
        }
        if (targetItem.getAmount() != 1) {
            ph.put("%status%", "&cChỉ nâng cấp từng trang bị (số lượng = 1)");
            return invalid("upgrade.stack-not-allowed", ph);
        }
        if (!mmoItems.isMMOItem(targetItem)) {
            ph.put("%status%", "&cKhông phải trang bị MMOItems");
            return invalid("upgrade.invalid-mmoitem", ph);
        }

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
                ph.put("%status%", "&cLoại trang bị này không thể nâng cấp");
                return invalid("upgrade.type-not-allowed", ph);
            }
            if (!mmoItems.templateExists(resolved)) {
                ph.put("%status%", "&cKhông tìm thấy Upgrade Template '" + resolved + "'");
                return invalid("upgrade.no-upgrade-template", ph);
            }
            fallbackTemplateId = resolved;
            currentLevel = 0;
            effectiveMax = config.getUpgradeMaxLevel();
            minLevelFloor = config.getUpgradeMinLevel();
        } else {
            ph.put("%status%", "&cTrang bị thiếu Upgrade Template");
            return invalid("upgrade.no-upgrade-template", ph);
        }

        int nextLevel = currentLevel + 1;

        ph.put("%current_level%", String.valueOf(currentLevel));
        ph.put("%next_level%", String.valueOf(Math.min(effectiveMax, nextLevel)));
        ph.put("%max_level%", String.valueOf(effectiveMax));

        if (currentLevel >= effectiveMax) {
            ph.put("%next_level%", "MAX");
            ph.put("%cost%", "&7—");
            ph.put("%status%", "&6Đã đạt cấp nâng cấp tối đa!");
            return invalid("upgrade.max-level-reached", ph);
        }

        double baseChance = config.getUpgradeBaseChance(currentLevel);
        double totalChance = UpgradeCalculator.computeTotalChance(baseChance, luckyBonus, config.getLuckyStoneMaxChance());
        boolean downgradeRisk = UpgradeCalculator.isDowngradeRisk(config.isDowngradeEnabled(), config.getDowngradeLevels(), currentLevel);
        double cost = economy.getEffectiveCost(config.isUpgradeEconomyEnabled(), config.getUpgradeCost(currentLevel));

        ph.put("%base_chance%", TextUtil.formatChance(baseChance));
        ph.put("%lucky_bonus%", TextUtil.formatChance(luckyBonus));
        ph.put("%total_chance%", TextUtil.formatChance(totalChance));
        ph.put("%cost%", economy.format(cost));
        if (downgradeRisk) {
            ph.put("%downgrade_risk%", hasValidProtection && config.isProtectionPreventDowngrade()
                    ? "&bCó (Đã được bảo hộ)"
                    : "&cCó (-" + config.getDowngradeAmount() + " cấp)");
        } else {
            ph.put("%downgrade_risk%", "&aKhông");
        }

        ItemStack previewStack = buildPreviewItem
                ? mmoItems.applyUpgradeLevel(targetItem, nextLevel, fallbackTemplateId, effectiveMax, minLevelFloor)
                : null;

        // 4. Evaluate required upgrade material strictly by MMOItems Type + ID
        int reqMatAmt = config.getUpgradeMaterialAmount(currentLevel, null);
        int curMatAmt = 0;
        String matErrorKey = null;
        String matErrorStatus = null;

        if (ItemStackUtil.isEmpty(materialItem)) {
            ph.put("%req_amount%", String.valueOf(reqMatAmt));
            ph.put("%cur_amount%", "0");
            ph.put("%material_status%", "&cThiếu nguyên liệu");
            matErrorKey = "upgrade.missing-material";
            matErrorStatus = "&eHãy đặt nguyên liệu nâng cấp";
        } else {
            MMOItemRef matRef = mmoItems.isMMOItem(materialItem)
                    ? config.matchUpgradeMaterial(mmoItems.getTypeId(materialItem), mmoItems.getItemId(materialItem))
                    : null;
            if (matRef == null) {
                ph.put("%req_amount%", String.valueOf(reqMatAmt));
                ph.put("%cur_amount%", "0");
                ph.put("%material_status%", "&cKhông hợp lệ");
                matErrorKey = "upgrade.invalid-material";
                matErrorStatus = "&cNguyên liệu nâng cấp không hợp lệ";
            } else {
                reqMatAmt = config.getUpgradeMaterialAmount(currentLevel, matRef);
                curMatAmt = materialItem.getAmount();
                ph.put("%req_amount%", String.valueOf(reqMatAmt));
                ph.put("%cur_amount%", String.valueOf(curMatAmt));
                if (curMatAmt < reqMatAmt) {
                    ph.put("%material_status%", "&cThiếu (" + curMatAmt + "/" + reqMatAmt + ")");
                    matErrorKey = "upgrade.not-enough-material";
                    matErrorStatus = "&cKhông đủ nguyên liệu (" + curMatAmt + "/" + reqMatAmt + ")";
                } else {
                    ph.put("%material_status%", "&aĐủ (" + curMatAmt + "/" + reqMatAmt + ")");
                }
            }
        }

        // Report first blocking error while keeping ALL accurate stats, cost, and preview intact!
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

        // 5. Evaluate economy (fail-closed if Vault/Economy missing while enabled)
        if (!economy.isAvailableForFeature(config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", "&cHệ thống tiền tệ chưa sẵn sàng");
            return new UpgradePreview(false, "general.economy-unavailable", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }
        if (!economy.hasEnough(player, config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", "&cKhông đủ tiền (" + economy.format(cost) + ")");
            return new UpgradePreview(false, "general.not-enough-money", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection, fallbackTemplateId);
        }

        ph.put("%status%", "&aSẵn sàng nâng cấp!");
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
