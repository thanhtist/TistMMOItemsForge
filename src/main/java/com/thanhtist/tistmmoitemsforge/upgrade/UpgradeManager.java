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
            boolean hasProtection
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
        ph.put("%cost%", economy.format(0.0));
        ph.put("%balance%", economy.formatBalance(player));
        ph.put("%downgrade_risk%", "&aKhông");
        ph.put("%downgrade_amount%", String.valueOf(config.getDowngradeAmount()));
        ph.put("%protection_status%", "&7Không sử dụng");
        ph.put("%material_status%", "&cThiếu nguyên liệu");
        ph.put("%req_amount%", "1");
        ph.put("%cur_amount%", "0");
        ph.put("%status%", "&7Đặt trang bị cần nâng cấp");

        // Validate optional protection scroll first so player gets immediate feedback
        boolean hasValidProtection = false;
        int reqProtectAmt = 0;
        if (!ItemStackUtil.isEmpty(protectionItem)) {
            MMOItemRef protectRef = mmoItems.isMMOItem(protectionItem)
                    ? config.matchProtectionScroll(mmoItems.getTypeId(protectionItem), mmoItems.getItemId(protectionItem))
                    : null;
            if (protectRef == null) {
                ph.put("%protection_status%", "&cKhông hợp lệ");
                ph.put("%status%", "&cBùa bảo hộ không hợp lệ");
                return invalid("upgrade.invalid-protection-scroll", ph);
            }
            if (protectionItem.getAmount() < protectRef.amount()) {
                ph.put("%protection_status%", "&cKhông đủ (" + protectionItem.getAmount() + "/" + protectRef.amount() + ")");
                ph.put("%status%", "&cKhông đủ bùa bảo hộ");
                return invalid("upgrade.not-enough-protection-scroll", ph);
            }
            hasValidProtection = true;
            reqProtectAmt = protectRef.amount();
            ph.put("%protection_status%", "&bĐã kích hoạt");
        }

        // Validate optional lucky stone
        double luckyBonus = 0.0;
        int reqLuckyAmt = 0;
        if (!ItemStackUtil.isEmpty(luckyItem)) {
            MMOItemRef luckyRef = mmoItems.isMMOItem(luckyItem)
                    ? config.matchLuckyStone(mmoItems.getTypeId(luckyItem), mmoItems.getItemId(luckyItem))
                    : null;
            if (luckyRef == null) {
                ph.put("%status%", "&cĐá may mắn không hợp lệ");
                return invalid("upgrade.invalid-lucky-stone", ph);
            }
            if (luckyItem.getAmount() < luckyRef.amount()) {
                ph.put("%status%", "&cKhông đủ đá may mắn");
                return invalid("upgrade.not-enough-lucky-stone", ph);
            }
            luckyBonus = luckyRef.bonusChance();
            reqLuckyAmt = luckyRef.amount();
            ph.put("%lucky_bonus%", TextUtil.formatChance(luckyBonus));
        }

        // Validate equipment item
        if (ItemStackUtil.isEmpty(targetItem)) {
            ph.put("%status%", "&7Hãy đặt trang bị cần nâng cấp");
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
        if (upgradeData == null || upgradeData.getTemplate() == null) {
            ph.put("%status%", "&cTrang bị thiếu Upgrade Template");
            return invalid("upgrade.no-upgrade-template", ph);
        }

        int currentLevel = upgradeData.getLevel();
        int mmoMax = upgradeData.getMax();
        int effectiveMax = (mmoMax > 0) ? Math.min(config.getUpgradeMaxLevel(), mmoMax) : config.getUpgradeMaxLevel();
        int minLevelFloor = Math.max(config.getUpgradeMinLevel(), upgradeData.getMin());
        int nextLevel = currentLevel + 1;

        ph.put("%current_level%", String.valueOf(currentLevel));
        ph.put("%next_level%", String.valueOf(Math.min(effectiveMax, nextLevel)));
        ph.put("%max_level%", String.valueOf(effectiveMax));

        if (currentLevel >= effectiveMax) {
            ph.put("%next_level%", "MAX");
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

        ItemStack previewStack = buildPreviewItem ? mmoItems.applyUpgradeLevel(targetItem, nextLevel) : null;

        // Validate upgrade material strictly by MMOItems Type + ID
        if (ItemStackUtil.isEmpty(materialItem)) {
            int reqHint = config.getUpgradeMaterialAmount(currentLevel, null);
            ph.put("%req_amount%", String.valueOf(reqHint));
            ph.put("%cur_amount%", "0");
            ph.put("%material_status%", "&cThiếu nguyên liệu");
            ph.put("%status%", "&eHãy đặt nguyên liệu nâng cấp");
            return new UpgradePreview(false, "upgrade.missing-material", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqHint, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
        }

        MMOItemRef matRef = mmoItems.isMMOItem(materialItem)
                ? config.matchUpgradeMaterial(mmoItems.getTypeId(materialItem), mmoItems.getItemId(materialItem))
                : null;
        if (matRef == null) {
            ph.put("%material_status%", "&cKhông hợp lệ");
            ph.put("%status%", "&cNguyên liệu nâng cấp không hợp lệ");
            return new UpgradePreview(false, "upgrade.invalid-material", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, 1, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
        }

        int reqMatAmt = config.getUpgradeMaterialAmount(currentLevel, matRef);
        int curMatAmt = materialItem.getAmount();
        ph.put("%req_amount%", String.valueOf(reqMatAmt));
        ph.put("%cur_amount%", String.valueOf(curMatAmt));

        if (curMatAmt < reqMatAmt) {
            ph.put("%material_status%", "&cThiếu (" + curMatAmt + "/" + reqMatAmt + ")");
            ph.put("%status%", "&cKhông đủ nguyên liệu (" + curMatAmt + "/" + reqMatAmt + ")");
            return new UpgradePreview(false, "upgrade.not-enough-material", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
        }
        ph.put("%material_status%", "&aĐủ (" + curMatAmt + "/" + reqMatAmt + ")");

        // Validate economy (fail-closed if Vault/Economy missing while enabled)
        if (!economy.isAvailableForFeature(config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", "&cHệ thống tiền tệ chưa sẵn sàng");
            return new UpgradePreview(false, "general.economy-unavailable", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
        }
        if (!economy.hasEnough(player, config.isUpgradeEconomyEnabled(), cost)) {
            ph.put("%status%", "&cKhông đủ tiền (" + economy.format(cost) + ")");
            return new UpgradePreview(false, "general.not-enough-money", ph, previewStack,
                    currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                    baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
        }

        ph.put("%status%", "&aSẵn sàng nâng cấp!");
        return new UpgradePreview(true, null, ph, previewStack,
                currentLevel, nextLevel, effectiveMax, minLevelFloor, reqMatAmt, reqLuckyAmt, reqProtectAmt,
                baseChance, luckyBonus, totalChance, cost, downgradeRisk, hasValidProtection);
    }

    private UpgradePreview invalid(String errorKey, Map<String, String> ph) {
        return new UpgradePreview(false, errorKey, ph, null,
                0, 1, config.getUpgradeMaxLevel(), config.getUpgradeMinLevel(),
                1, 0, 0, 0.0, 0.0, 0.0, 0.0, false, false);
    }
}
