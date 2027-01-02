package com.thanhtist.tistmmoitemsforge.integration;

import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import com.thanhtist.tistmmoitemsforge.model.SocketSlotInfo;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.Indyuce.mmoitems.ItemStats;
import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import net.Indyuce.mmoitems.api.UpgradeTemplate;
import net.Indyuce.mmoitems.api.interaction.GemStone;
import net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem;
import net.Indyuce.mmoitems.api.item.mmoitem.MMOItem;
import net.Indyuce.mmoitems.stat.data.GemSocketsData;
import net.Indyuce.mmoitems.stat.data.GemstoneData;
import net.Indyuce.mmoitems.stat.data.UpgradeData;
import net.Indyuce.mmoitems.stat.type.ItemStat;
import net.Indyuce.mmoitems.stat.type.StatHistory;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Official MMOItems 6.10.1+ & MythicLib 1.7.1+ integration layer.
 * All item identity checks strictly use MMOItems Type + ID via NBTItem (never Display Name or Lore).
 */
public final class MMOItemsHook {

    public record GemApplyOutcome(boolean success, boolean rejected, ItemStack resultItem) {
    }

    public record GemUnsocketOutcome(
            boolean success,
            ItemStack updatedItem,
            ItemStack extractedGem,
            String gemName,
            String socketColor
    ) {
    }

    private String mmoItemsVersion = "Not Installed";
    private String mythicLibVersion = "Not Installed";
    private boolean ready = false;

    public boolean hook() {
        Plugin mythicLib = Bukkit.getPluginManager().getPlugin("MythicLib");
        Plugin mmoItems = Bukkit.getPluginManager().getPlugin("MMOItems");

        boolean mythicOk = mythicLib != null && mythicLib.isEnabled();
        boolean mmoOk = mmoItems != null && mmoItems.isEnabled() && MMOItems.plugin != null;

        this.mythicLibVersion = mythicLib != null ? mythicLib.getPluginMeta().getVersion() : "Not Installed";
        this.mmoItemsVersion = mmoItems != null ? mmoItems.getPluginMeta().getVersion() : "Not Installed";
        this.ready = mythicOk && mmoOk;
        return this.ready;
    }

    public boolean isReady() {
        return ready && MMOItems.plugin != null;
    }

    public String getMMOItemsVersion() {
        return mmoItemsVersion;
    }

    public String getMythicLibVersion() {
        return mythicLibVersion;
    }

    /**
     * Retrieves a fresh ItemStack from MMOItems by exact Type and ID.
     */
    public static ItemStack getItemStack(String typeId, String itemId) {
        if (MMOItems.plugin == null || typeId == null || itemId == null) {
            return null;
        }
        Type type = MMOItems.plugin.getTypes().get(typeId.trim().toUpperCase(Locale.ROOT));
        if (type == null) {
            return null;
        }
        return MMOItems.plugin.getItem(type, itemId.trim().toUpperCase(Locale.ROOT));
    }

    public boolean itemExists(MMOItemRef ref) {
        if (!isReady() || ref == null) {
            return false;
        }
        Type type = MMOItems.plugin.getTypes().get(ref.type());
        if (type == null) {
            return false;
        }
        return MMOItems.plugin.getTemplates().hasTemplate(type, ref.id());
    }

    public boolean isMMOItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return false;
        }
        NBTItem nbt = NBTItem.get(stack);
        return nbt != null && nbt.hasType();
    }

    public String getTypeId(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        NBTItem nbt = NBTItem.get(stack);
        if (nbt == null || !nbt.hasType()) {
            return null;
        }
        String type = nbt.getType();
        return type != null && !type.isBlank() ? type.toUpperCase(Locale.ROOT) : null;
    }

    public String getItemId(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        NBTItem nbt = NBTItem.get(stack);
        if (nbt == null || !nbt.hasType()) {
            return null;
        }
        String id = nbt.getString("MMOITEMS_ITEM_ID");
        return id != null && !id.isBlank() ? id.toUpperCase(Locale.ROOT) : null;
    }

    /**
     * Strictly verifies an ItemStack against an MMOItemRef by Type + ID (anti-spoof).
     */
    public boolean matches(ItemStack stack, MMOItemRef ref) {
        if (ref == null || !isMMOItem(stack)) {
            return false;
        }
        return ref.matches(getTypeId(stack), getItemId(stack));
    }

    public Type getType(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        return MMOItems.getType(stack);
    }

    public LiveMMOItem toLiveMMOItem(ItemStack stack) {
        if (!isMMOItem(stack)) {
            return null;
        }
        NBTItem nbt = NBTItem.get(stack);
        return nbt != null ? new LiveMMOItem(nbt) : null;
    }

    public UpgradeData getUpgradeData(LiveMMOItem live) {
        if (live == null || !live.hasData(ItemStats.UPGRADE)) {
            return null;
        }
        if (live.getData(ItemStats.UPGRADE) instanceof UpgradeData data) {
            return data;
        }
        return null;
    }

    public GemSocketsData getGemSocketsData(LiveMMOItem live) {
        if (live == null || !live.hasData(ItemStats.GEM_SOCKETS)) {
            return null;
        }
        if (live.getData(ItemStats.GEM_SOCKETS) instanceof GemSocketsData data) {
            return data;
        }
        return null;
    }

    public int getTotalSockets(GemSocketsData data) {
        if (data == null) {
            return 0;
        }
        return data.getEmptySlots().size() + data.getGems().size();
    }

    /**
     * Builds an ordered list of all sockets (filled first, then empty) for GUI rendering and selection.
     */
    public List<SocketSlotInfo> inspectSockets(ItemStack stack) {
        List<SocketSlotInfo> result = new ArrayList<>();
        LiveMMOItem live = toLiveMMOItem(stack);
        GemSocketsData data = getGemSocketsData(live);
        if (data == null) {
            return result;
        }

        int index = 1;
        for (GemstoneData gem : data.getGems()) {
            String gemName = gem.getName() != null && !gem.getName().isBlank() ? gem.getName() : "Gem Stone";
            String rawColor = gem.getSocketColor();
            String color = rawColor != null && !rawColor.isBlank()
                    ? rawColor
                    : GemSocketsData.getUncoloredGemSlot();
            String gemId = gem.getMMOItemID() != null ? gem.getMMOItemID() : "";
            result.add(SocketSlotInfo.filled(index++, color, gemName, gemId, gem.getHistoricUUID()));
        }
        for (String emptyColor : data.getEmptySlots()) {
            String displayColor = emptyColor != null && !emptyColor.isBlank()
                    ? emptyColor
                    : GemSocketsData.getUncoloredGemSlot();
            result.add(SocketSlotInfo.empty(index++, displayColor));
        }
        return result;
    }

    public boolean isGemStone(ItemStack stack) {
        if (!isMMOItem(stack)) {
            return false;
        }
        Type type = getType(stack);
        if (type != null && Type.GEM_STONE.corresponds(type)) {
            return true;
        }
        String typeId = getTypeId(stack);
        return "GEM_STONE".equalsIgnoreCase(typeId);
    }

    public String getGemColor(ItemStack gemStack) {
        if (gemStack == null || gemStack.getType().isAir()) {
            return GemSocketsData.getUncoloredGemSlot();
        }
        NBTItem nbt = NBTItem.get(gemStack);
        if (nbt == null) {
            return GemSocketsData.getUncoloredGemSlot();
        }
        String color = nbt.getString("MMOITEMS_GEM_COLOR");
        if (color == null || color.isBlank()) {
            return GemSocketsData.getUncoloredGemSlot();
        }
        return color;
    }

    public String resolveSocketColorName(String configuredColor) {
        if (configuredColor == null || configuredColor.isBlank()
                || "Uncolored".equalsIgnoreCase(configuredColor.trim())) {
            return GemSocketsData.getUncoloredGemSlot();
        }
        return configuredColor.trim();
    }

    public boolean isUncolored(String color) {
        if (color == null || color.isBlank()) {
            return true;
        }
        String uncolored = GemSocketsData.getUncoloredGemSlot();
        return "Uncolored".equalsIgnoreCase(color.trim())
                || (uncolored != null && uncolored.equalsIgnoreCase(color.trim()));
    }

    public boolean isSocketColorCompatible(String gemColor, String socketColor) {
        if (isUncolored(socketColor) || isUncolored(gemColor)) {
            return true;
        }
        return gemColor.trim().equalsIgnoreCase(socketColor.trim());
    }

    public boolean templateExists(String templateId) {
        if (!isReady() || templateId == null || templateId.isBlank()) {
            return false;
        }
        return MMOItems.plugin.getUpgrades().getTemplate(templateId.trim()) != null;
    }

    public UpgradeTemplate getUpgradeTemplate(String templateId) {
        if (!isReady() || templateId == null || templateId.isBlank()) {
            return null;
        }
        return MMOItems.plugin.getUpgrades().getTemplate(templateId.trim());
    }

    /**
     * Builds an official MMOItems UpgradeData backed by an existing MMOItems UpgradeTemplate.
     */
    public UpgradeData createFallbackUpgradeData(String templateId, int maxLevel, int minLevel) {
        if (!templateExists(templateId)) {
            return null;
        }
        MemoryConfiguration section = new MemoryConfiguration();
        section.set("template", templateId.trim());
        section.set("max", Math.max(1, maxLevel));
        section.set("min", Math.max(0, minLevel));
        section.set("workbench", false);
        section.set("destroy", false);
        section.set("success", 100.0);
        return new UpgradeData(section);
    }

    /**
     * Upgrades or downgrades an MMOItem to `targetLevel` using MMOItems' official
     * UpgradeTemplate & StatHistory APIs, preserving all gems, modifiers, NBT, and metadata.
     */
    public ItemStack applyUpgradeLevel(ItemStack original, int targetLevel) {
        return applyUpgradeLevel(original, targetLevel, null, 0, 0);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public ItemStack applyUpgradeLevel(
            ItemStack original,
            int targetLevel,
            String fallbackTemplateId,
            int fallbackMaxLevel,
            int fallbackMinLevel
    ) {
        if (original == null || original.getType().isAir()) {
            return null;
        }
        ItemStack working = original.clone();
        LiveMMOItem live = toLiveMMOItem(working);
        if (live == null) {
            return null;
        }
        UpgradeData data = getUpgradeData(live);
        if (data == null || data.getTemplate() == null) {
            if (fallbackTemplateId == null || fallbackTemplateId.isBlank()) {
                return null;
            }
            data = createFallbackUpgradeData(fallbackTemplateId, fallbackMaxLevel, fallbackMinLevel);
            if (data == null || data.getTemplate() == null) {
                return null;
            }
            live.setData(ItemStats.UPGRADE, data);
        }

        UpgradeTemplate template = data.getTemplate();
        for (ItemStat stat : live.getStats()) {
            if (template.getUpgradeInfo(stat) != null) {
                StatHistory history = StatHistory.from(live, stat);
                live.setStatHistory(stat, history);
            }
        }

        template.upgradeTo(live, targetLevel);

        UpgradeData updatedData = getUpgradeData(live);
        if (updatedData != null && updatedData.getLevel() != targetLevel) {
            updatedData.setLevel(targetLevel);
            live.setData(ItemStats.UPGRADE, updatedData);
        }

        ItemStack built = live.newBuilder().build();
        if (built == null || built.getType().isAir()) {
            return null;
        }
        built.setAmount(original.getAmount());
        return built;
    }

    public ItemStack addEmptySocket(ItemStack original, String configuredColor) {
        return addEmptySockets(original, 1, configuredColor);
    }

    public int getCurrentUpgradeLevel(ItemStack stack) {
        LiveMMOItem live = toLiveMMOItem(stack);
        UpgradeData data = getUpgradeData(live);
        return data != null ? Math.max(0, data.getLevel()) : 0;
    }

    public int getEmptySocketCount(ItemStack stack) {
        LiveMMOItem live = toLiveMMOItem(stack);
        GemSocketsData data = getGemSocketsData(live);
        return data != null ? data.getEmptySlots().size() : 0;
    }

    public int getFilledSocketCount(ItemStack stack) {
        LiveMMOItem live = toLiveMMOItem(stack);
        GemSocketsData data = getGemSocketsData(live);
        return data != null ? data.getGems().size() : 0;
    }

    /**
     * Adds `count` empty sockets to an MMOItem via official GemSocketsData API without altering
     * existing upgrades, gemstones, modifiers, or NBT data.
     */
    public ItemStack addEmptySockets(ItemStack original, int count, String configuredColor) {
        if (original == null || original.getType().isAir() || count <= 0) {
            return original != null ? original.clone() : null;
        }
        ItemStack working = original.clone();
        LiveMMOItem live = toLiveMMOItem(working);
        if (live == null) {
            return null;
        }

        GemSocketsData socketData = getGemSocketsData(live);
        if (socketData == null) {
            socketData = new GemSocketsData(new ArrayList<>());
        }

        String internalColor = resolveSocketColorName(configuredColor);
        for (int i = 0; i < count; i++) {
            socketData.addEmptySlot(internalColor);
        }
        live.setData(ItemStats.GEM_SOCKETS, socketData);

        ItemStack built = live.newBuilder().build();
        if (built == null || built.getType().isAir()) {
            return null;
        }
        built.setAmount(original.getAmount());
        return built;
    }

    /**
     * Removes up to `count` empty sockets from an MMOItem without touching any already-socketed Gem Stones.
     */
    public ItemStack removeEmptySockets(ItemStack original, int count) {
        if (original == null || original.getType().isAir() || count <= 0) {
            return original != null ? original.clone() : null;
        }
        ItemStack working = original.clone();
        LiveMMOItem live = toLiveMMOItem(working);
        if (live == null) {
            return null;
        }

        GemSocketsData socketData = getGemSocketsData(live);
        if (socketData == null || socketData.getEmptySlots().isEmpty()) {
            return original.clone();
        }

        List<String> emptySlots = socketData.getEmptySlots();
        int toRemove = Math.min(count, emptySlots.size());
        for (int i = 0; i < toRemove; i++) {
            emptySlots.remove(emptySlots.size() - 1);
        }
        live.setData(ItemStats.GEM_SOCKETS, socketData);

        ItemStack built = live.newBuilder().build();
        if (built == null || built.getType().isAir()) {
            return null;
        }
        built.setAmount(original.getAmount());
        return built;
    }

    /**
     * Sets the exact number of empty sockets on an MMOItem (preserving all already-socketed Gem Stones).
     */
    public ItemStack setEmptySockets(ItemStack original, int targetEmptyCount, String configuredColor) {
        if (original == null || original.getType().isAir()) {
            return null;
        }
        int safeTarget = Math.max(0, targetEmptyCount);
        int currentEmpty = getEmptySocketCount(original);
        if (safeTarget > currentEmpty) {
            return addEmptySockets(original, safeTarget - currentEmpty, configuredColor);
        }
        if (safeTarget < currentEmpty) {
            return removeEmptySockets(original, currentEmpty - safeTarget);
        }
        return original.clone();
    }

    /**
     * Applies a Gem Stone onto an MMOItem natively using MMOItems' GemStone#applyOntoItem API.
     * Guaranteed 100% success per specification (no failure chance, no upgrade level alteration).
     */
    public GemApplyOutcome applyGemStone(Player player, ItemStack targetItem, ItemStack gemItem) {
        if (player == null || !isMMOItem(targetItem) || !isGemStone(gemItem)) {
            return new GemApplyOutcome(false, true, null);
        }

        ItemStack singleGem = gemItem.clone();
        singleGem.setAmount(1);
        NBTItem gemNbt = NBTItem.get(singleGem);
        if (gemNbt == null) {
            return new GemApplyOutcome(false, true, null);
        }
        // Force 100% success rate inside MMOItems per specification (Section 7.1)
        gemNbt.setDouble("MMOITEMS_SUCCESS_RATE", 100.0);

        ItemStack targetClone = targetItem.clone();
        NBTItem targetNbt = NBTItem.get(targetClone);
        Type targetType = getType(targetClone);
        if (targetNbt == null || targetType == null) {
            return new GemApplyOutcome(false, true, null);
        }

        GemStone gemStone = new GemStone(player, gemNbt);
        GemStone.ApplyResult applyResult = gemStone.applyOntoItem(targetNbt, targetType);
        if (applyResult == null || applyResult.getType() != GemStone.ResultType.SUCCESS) {
            return new GemApplyOutcome(false, true, null);
        }

        ItemStack output = applyResult.getResult();
        if (output == null || output.getType().isAir()) {
            return new GemApplyOutcome(false, true, null);
        }
        output.setAmount(targetItem.getAmount());
        return new GemApplyOutcome(true, false, output);
    }

    /**
     * Removes a specific socketed Gem Stone using MMOItems' official removeGemStone & extractGemstones APIs.
     * Restores the original empty socket color, purges the gem's StatHistory modifiers cleanly,
     * and optionally returns the exact original Gem Stone ItemStack (preserving its rolled stats).
     */
    public GemUnsocketOutcome unsocketGemStone(ItemStack original, UUID gemHistoricUuid, boolean returnGemItem) {
        if (original == null || original.getType().isAir() || gemHistoricUuid == null) {
            return new GemUnsocketOutcome(false, null, null, "", "");
        }
        ItemStack working = original.clone();
        LiveMMOItem live = toLiveMMOItem(working);
        if (live == null) {
            return new GemUnsocketOutcome(false, null, null, "", "");
        }

        GemSocketsData socketData = getGemSocketsData(live);
        if (socketData == null || socketData.getGems().isEmpty()) {
            return new GemUnsocketOutcome(false, null, null, "", "");
        }

        GemstoneData targetGem = null;
        for (GemstoneData gem : socketData.getGems()) {
            if (gemHistoricUuid.equals(gem.getHistoricUUID())) {
                targetGem = gem;
                break;
            }
        }
        if (targetGem == null) {
            return new GemUnsocketOutcome(false, null, null, "", "");
        }

        String gemName = targetGem.getName() != null && !targetGem.getName().isBlank() ? targetGem.getName() : "Gem Stone";
        String socketColor = targetGem.getSocketColor() != null && !targetGem.getSocketColor().isBlank()
                ? targetGem.getSocketColor()
                : GemSocketsData.getUncoloredGemSlot();

        // Extract the exact original gem ItemStack (with original rolled stats) BEFORE removing it from live item
        ItemStack extractedGemStack = null;
        if (returnGemItem) {
            try {
                for (Pair<GemstoneData, MMOItem> pair : live.extractGemstones()) {
                    if (pair.getKey() != null && gemHistoricUuid.equals(pair.getKey().getHistoricUUID()) && pair.getValue() != null) {
                        ItemStack builtGem = pair.getValue().newBuilder().build();
                        if (builtGem != null && !builtGem.getType().isAir()) {
                            builtGem.setAmount(1);
                            extractedGemStack = builtGem;
                        }
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // Fallback below if template reconstruction fails
            }
            if (extractedGemStack == null && targetGem.getMMOItemType() != null && targetGem.getMMOItemID() != null) {
                ItemStack fallbackGem = getItemStack(targetGem.getMMOItemType(), targetGem.getMMOItemID());
                if (fallbackGem != null && !fallbackGem.getType().isAir()) {
                    fallbackGem = fallbackGem.clone();
                    fallbackGem.setAmount(1);
                    extractedGemStack = fallbackGem;
                }
            }
        }

        // Remove the gem via official MMOItems API (reverts StatHistory & restores empty socket color)
        live.removeGemStone(targetGem.getHistoricUUID(), targetGem.getSocketColor());

        ItemStack built = live.newBuilder().build();
        if (built == null || built.getType().isAir()) {
            return new GemUnsocketOutcome(false, null, null, gemName, socketColor);
        }
        built.setAmount(original.getAmount());
        return new GemUnsocketOutcome(true, built, extractedGemStack, gemName, socketColor);
    }
}
