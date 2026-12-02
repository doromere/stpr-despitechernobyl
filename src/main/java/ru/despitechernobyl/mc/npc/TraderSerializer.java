package ru.despitechernobyl.mc.npc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.netty.buffer.ByteBuf;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.npc.BuybackOffer;
import ru.despitechernobyl.core.npc.MedicServiceSpec;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.RepairServiceSpec;
import ru.despitechernobyl.core.npc.ResearchServiceSpec;
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;

/**
 * Преобразование {@link TraderProfile} между JSON ({@code traders.json}), NBT ({@link NpcTraderWorldData}) и сетевыми пакетами.
 */
public final class TraderSerializer {

    private TraderSerializer() {
    }

    public static TraderProfile fromJson(JsonObject o) {
        String id = str(o, "id", "custom");
        TraderProfile.Builder b = new TraderProfile.Builder(id)
                .role(NpcRole.fromId(str(o, "role", NpcRole.TRADER.getId())))
                .displayName(str(o, "displayName", "Торговец"))
                .roleLabel(str(o, "roleLabel", "Торговец"))
                .greeting(str(o, "greeting", "Заходи, не стой на пороге."))
                .dialogId(str(o, "dialogId", ""))
                .restockMinutes(o.has("restockMinutes") ? o.get("restockMinutes").getAsInt() : 30)
                .restockOnEmission(!o.has("restockOnEmission") || o.get("restockOnEmission").getAsBoolean())
                .buyMultiplier(o.has("buyMultiplier") ? o.get("buyMultiplier").getAsDouble() : 1.0)
                .sellMultiplier(o.has("sellMultiplier") ? o.get("sellMultiplier").getAsDouble() : 0.5)
                .minSellCondition(o.has("minSellCondition") ? o.get("minSellCondition").getAsFloat() : 20.0F);
        if (o.has("categoryMultipliers") && o.get("categoryMultipliers").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("categoryMultipliers").entrySet()) {
                b.categoryMultiplier(e.getKey(), e.getValue().getAsDouble());
            }
        }
        if (o.has("medic") && o.get("medic").isJsonObject()) {
            JsonObject m = o.getAsJsonObject("medic");
            b.medic(new MedicServiceSpec(
                    m.has("enabled") && m.get("enabled").getAsBoolean(),
                    m.has("price") ? m.get("price").getAsLong() : 0L,
                    !m.has("healHealth") || m.get("healHealth").getAsBoolean(),
                    !m.has("clearRadiation") || m.get("clearRadiation").getAsBoolean(),
                    !m.has("clearToxic") || m.get("clearToxic").getAsBoolean(),
                    !m.has("clearPsi") || m.get("clearPsi").getAsBoolean(),
                    !m.has("clearThermal") || m.get("clearThermal").getAsBoolean()
            ));
        }
        if (o.has("repair") && o.get("repair").isJsonObject()) {
            JsonObject r = o.getAsJsonObject("repair");
            long rate = r.has("pricePerPercent") ? r.get("pricePerPercent").getAsLong()
                    : RepairServiceSpec.DEFAULT_PRICE_PER_PERCENT;
            Map<String, Double> mults = new LinkedHashMap<>();
            if (r.has("classMultipliers") && r.get("classMultipliers").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : r.getAsJsonObject("classMultipliers").entrySet()) {
                    mults.put(e.getKey(), e.getValue().getAsDouble());
                }
            }
            b.repair(new RepairServiceSpec(rate, mults));
        }
        if (o.has("research") && o.get("research").isJsonObject()) {
            JsonObject res = o.getAsJsonObject("research");
            double mult = res.has("priceMultiplier") ? res.get("priceMultiplier").getAsDouble() : 1.0;
            Map<Rarity, Long> prices = ResearchServiceSpec.defaultPrices();
            if (res.has("rarityPrices") && res.get("rarityPrices").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : res.getAsJsonObject("rarityPrices").entrySet()) {
                    Rarity r = parseRarity(e.getKey());
                    if (r != null) {
                        prices.put(r, e.getValue().getAsLong());
                    }
                }
            }
            b.research(new ResearchServiceSpec(mult, prices));
        }
        if (o.has("offers") && o.get("offers").isJsonArray()) {
            JsonArray arr = o.getAsJsonArray("offers");
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject of = el.getAsJsonObject();
                b.addOffer(new TraderOffer(
                        of.get("itemId").getAsString(),
                        of.has("count") ? of.get("count").getAsInt() : 1,
                        of.get("price").getAsLong(),
                        of.has("maxStock") ? of.get("maxStock").getAsInt() : TraderOffer.UNLIMITED_STOCK,
                        str(of, "category", "misc")
                ));
            }
        }
        if (o.has("buybackOffers") && o.get("buybackOffers").isJsonArray()) {
            JsonArray arr = o.getAsJsonArray("buybackOffers");
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject bf = el.getAsJsonObject();
                b.addBuybackOffer(new BuybackOffer(
                        bf.get("itemId").getAsString(),
                        bf.get("price").getAsLong(),
                        str(bf, "category", BuybackOffer.DEFAULT_CATEGORY)
                ));
            }
        }
        return b.build();
    }

    public static NBTTagCompound toNbt(TraderProfile p) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", p.getId());
        tag.setString("role", p.getRole().getId());
        tag.setString("displayName", p.getDisplayName());
        tag.setString("roleLabel", p.getRoleLabel());
        tag.setString("greeting", p.getGreeting());
        tag.setString("dialogId", p.getDialogId());
        tag.setInteger("restockMinutes", p.getRestockMinutes());
        tag.setBoolean("restockOnEmission", p.isRestockOnEmission());
        tag.setDouble("buyMultiplier", p.getBuyMultiplier());
        tag.setDouble("sellMultiplier", p.getSellMultiplier());
        tag.setFloat("minSellCondition", p.getMinSellCondition());

        NBTTagCompound cats = new NBTTagCompound();
        for (Map.Entry<String, Double> e : p.getCategoryMultipliers().entrySet()) {
            cats.setDouble(e.getKey(), e.getValue());
        }
        tag.setTag("categoryMultipliers", cats);

        MedicServiceSpec m = p.getMedic();
        NBTTagCompound mTag = new NBTTagCompound();
        mTag.setBoolean("enabled", m.isEnabled());
        mTag.setLong("price", m.getPrice());
        mTag.setBoolean("healHealth", m.isHealHealth());
        mTag.setBoolean("clearRadiation", m.isClearRadiation());
        mTag.setBoolean("clearToxic", m.isClearToxic());
        mTag.setBoolean("clearPsi", m.isClearPsi());
        mTag.setBoolean("clearThermal", m.isClearThermal());
        tag.setTag("medic", mTag);

        RepairServiceSpec rep = p.getRepair();
        NBTTagCompound repTag = new NBTTagCompound();
        repTag.setLong("pricePerPercent", rep.getPricePerPercent());
        NBTTagCompound repClasses = new NBTTagCompound();
        for (Map.Entry<String, Double> e : rep.getClassMultipliers().entrySet()) {
            repClasses.setDouble(e.getKey(), e.getValue());
        }
        repTag.setTag("classMultipliers", repClasses);
        tag.setTag("repair", repTag);

        ResearchServiceSpec res = p.getResearch();
        NBTTagCompound resTag = new NBTTagCompound();
        resTag.setDouble("priceMultiplier", res.getPriceMultiplier());
        NBTTagCompound resPrices = new NBTTagCompound();
        for (Map.Entry<Rarity, Long> e : res.getRarityPrices().entrySet()) {
            resPrices.setLong(e.getKey().name().toLowerCase(Locale.ROOT), e.getValue());
        }
        resTag.setTag("rarityPrices", resPrices);
        tag.setTag("research", resTag);

        NBTTagList offersList = new NBTTagList();
        for (TraderOffer of : p.getOffers()) {
            NBTTagCompound ot = new NBTTagCompound();
            ot.setString("itemId", of.getItemId());
            ot.setInteger("count", of.getCount());
            ot.setLong("price", of.getBasePrice());
            ot.setInteger("maxStock", of.getMaxStock());
            ot.setString("category", of.getCategory());
            offersList.appendTag(ot);
        }
        tag.setTag("offers", offersList);

        NBTTagList buyList = new NBTTagList();
        for (BuybackOffer bf : p.getBuybackOffers()) {
            NBTTagCompound bt = new NBTTagCompound();
            bt.setString("itemId", bf.getItemId());
            bt.setLong("price", bf.getUnitPrice());
            bt.setString("category", bf.getCategory());
            buyList.appendTag(bt);
        }
        tag.setTag("buybackOffers", buyList);
        return tag;
    }

    public static TraderProfile fromNbt(NBTTagCompound tag) {
        TraderProfile.Builder b = new TraderProfile.Builder(tag.getString("id"))
                .role(tag.hasKey("role") ? NpcRole.fromId(tag.getString("role")) : NpcRole.TRADER)
                .displayName(tag.getString("displayName"))
                .roleLabel(tag.getString("roleLabel"))
                .greeting(tag.getString("greeting"))
                .dialogId(tag.getString("dialogId"))
                .restockMinutes(tag.getInteger("restockMinutes"))
                .restockOnEmission(tag.getBoolean("restockOnEmission"))
                .buyMultiplier(tag.hasKey("buyMultiplier") ? tag.getDouble("buyMultiplier") : 1.0)
                .sellMultiplier(tag.hasKey("sellMultiplier") ? tag.getDouble("sellMultiplier") : 0.5)
                .minSellCondition(tag.hasKey("minSellCondition") ? tag.getFloat("minSellCondition") : 20.0F);
        NBTTagCompound cats = tag.getCompoundTag("categoryMultipliers");
        for (String key : cats.getKeySet()) {
            b.categoryMultiplier(key, cats.getDouble(key));
        }
        NBTTagCompound m = tag.getCompoundTag("medic");
        b.medic(new MedicServiceSpec(
                m.getBoolean("enabled"),
                m.getLong("price"),
                !m.hasKey("healHealth") || m.getBoolean("healHealth"),
                !m.hasKey("clearRadiation") || m.getBoolean("clearRadiation"),
                !m.hasKey("clearToxic") || m.getBoolean("clearToxic"),
                !m.hasKey("clearPsi") || m.getBoolean("clearPsi"),
                !m.hasKey("clearThermal") || m.getBoolean("clearThermal")
        ));
        if (tag.hasKey("repair")) {
            NBTTagCompound repTag = tag.getCompoundTag("repair");
            long rate = repTag.hasKey("pricePerPercent") ? repTag.getLong("pricePerPercent")
                    : RepairServiceSpec.DEFAULT_PRICE_PER_PERCENT;
            Map<String, Double> repMults = new LinkedHashMap<>();
            NBTTagCompound repClasses = repTag.getCompoundTag("classMultipliers");
            for (String key : repClasses.getKeySet()) {
                repMults.put(key, repClasses.getDouble(key));
            }
            b.repair(new RepairServiceSpec(rate, repMults));
        }
        if (tag.hasKey("research")) {
            NBTTagCompound resTag = tag.getCompoundTag("research");
            double mult = resTag.hasKey("priceMultiplier") ? resTag.getDouble("priceMultiplier") : 1.0;
            Map<Rarity, Long> prices = ResearchServiceSpec.defaultPrices();
            NBTTagCompound resPrices = resTag.getCompoundTag("rarityPrices");
            for (String key : resPrices.getKeySet()) {
                Rarity r = parseRarity(key);
                if (r != null) {
                    prices.put(r, resPrices.getLong(key));
                }
            }
            b.research(new ResearchServiceSpec(mult, prices));
        }
        NBTTagList list = tag.getTagList("offers", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound ot = list.getCompoundTagAt(i);
            String itemId = ot.getString("itemId");
            if (!itemId.isEmpty()) {
                b.addOffer(new TraderOffer(
                        itemId,
                        ot.getInteger("count"),
                        ot.getLong("price"),
                        ot.getInteger("maxStock"),
                        ot.getString("category")
                ));
            }
        }
        NBTTagList buyList = tag.getTagList("buybackOffers", 10);
        for (int i = 0; i < buyList.tagCount(); i++) {
            NBTTagCompound bt = buyList.getCompoundTagAt(i);
            String itemId = bt.getString("itemId");
            if (!itemId.isEmpty()) {
                b.addBuybackOffer(new BuybackOffer(
                        itemId,
                        bt.getLong("price"),
                        bt.getString("category")
                ));
            }
        }
        return b.build();
    }

    public static void writeBuf(ByteBuf buf, TraderProfile p) {
        ByteBufUtils.writeUTF8String(buf, p.getId());
        ByteBufUtils.writeUTF8String(buf, p.getRole().getId());
        ByteBufUtils.writeUTF8String(buf, p.getDisplayName());
        ByteBufUtils.writeUTF8String(buf, p.getRoleLabel());
        ByteBufUtils.writeUTF8String(buf, p.getGreeting());
        ByteBufUtils.writeUTF8String(buf, p.getDialogId());
        buf.writeInt(p.getRestockMinutes());
        buf.writeBoolean(p.isRestockOnEmission());
        buf.writeDouble(p.getBuyMultiplier());
        buf.writeDouble(p.getSellMultiplier());
        buf.writeFloat(p.getMinSellCondition());

        Map<String, Double> cats = p.getCategoryMultipliers();
        buf.writeShort(cats.size());
        for (Map.Entry<String, Double> e : cats.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, e.getKey());
            buf.writeDouble(e.getValue());
        }

        MedicServiceSpec m = p.getMedic();
        buf.writeBoolean(m.isEnabled());
        buf.writeLong(m.getPrice());
        buf.writeBoolean(m.isHealHealth());
        buf.writeBoolean(m.isClearRadiation());
        buf.writeBoolean(m.isClearToxic());
        buf.writeBoolean(m.isClearPsi());
        buf.writeBoolean(m.isClearThermal());

        RepairServiceSpec rep = p.getRepair();
        buf.writeLong(rep.getPricePerPercent());
        Map<String, Double> repClasses = rep.getClassMultipliers();
        buf.writeShort(repClasses.size());
        for (Map.Entry<String, Double> e : repClasses.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, e.getKey());
            buf.writeDouble(e.getValue());
        }

        ResearchServiceSpec res = p.getResearch();
        buf.writeDouble(res.getPriceMultiplier());
        Map<Rarity, Long> resPrices = res.getRarityPrices();
        buf.writeShort(resPrices.size());
        for (Map.Entry<Rarity, Long> e : resPrices.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, e.getKey().name());
            buf.writeLong(e.getValue());
        }

        buf.writeShort(p.getOffers().size());
        for (TraderOffer of : p.getOffers()) {
            ByteBufUtils.writeUTF8String(buf, of.getItemId());
            buf.writeInt(of.getCount());
            buf.writeLong(of.getBasePrice());
            buf.writeInt(of.getMaxStock());
            ByteBufUtils.writeUTF8String(buf, of.getCategory());
        }
        buf.writeShort(p.getBuybackOffers().size());
        for (BuybackOffer bf : p.getBuybackOffers()) {
            ByteBufUtils.writeUTF8String(buf, bf.getItemId());
            buf.writeLong(bf.getUnitPrice());
            ByteBufUtils.writeUTF8String(buf, bf.getCategory());
        }
    }

    public static TraderProfile readBuf(ByteBuf buf) {
        TraderProfile.Builder b = new TraderProfile.Builder(ByteBufUtils.readUTF8String(buf))
                .role(NpcRole.fromId(ByteBufUtils.readUTF8String(buf)))
                .displayName(ByteBufUtils.readUTF8String(buf))
                .roleLabel(ByteBufUtils.readUTF8String(buf))
                .greeting(ByteBufUtils.readUTF8String(buf))
                .dialogId(ByteBufUtils.readUTF8String(buf))
                .restockMinutes(buf.readInt())
                .restockOnEmission(buf.readBoolean())
                .buyMultiplier(buf.readDouble())
                .sellMultiplier(buf.readDouble())
                .minSellCondition(buf.readFloat());
        int catCount = buf.readUnsignedShort();
        for (int i = 0; i < catCount; i++) {
            b.categoryMultiplier(ByteBufUtils.readUTF8String(buf), buf.readDouble());
        }
        b.medic(new MedicServiceSpec(
                buf.readBoolean(),
                buf.readLong(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean()
        ));
        long repRate = buf.readLong();
        int repCatCount = buf.readUnsignedShort();
        Map<String, Double> repMults = new LinkedHashMap<>();
        for (int i = 0; i < repCatCount; i++) {
            repMults.put(ByteBufUtils.readUTF8String(buf), buf.readDouble());
        }
        b.repair(new RepairServiceSpec(repRate, repMults));
        double resMult = buf.readDouble();
        int resCount = buf.readUnsignedShort();
        Map<Rarity, Long> resPrices = ResearchServiceSpec.defaultPrices();
        for (int i = 0; i < resCount; i++) {
            Rarity r = parseRarity(ByteBufUtils.readUTF8String(buf));
            long price = buf.readLong();
            if (r != null) {
                resPrices.put(r, price);
            }
        }
        b.research(new ResearchServiceSpec(resMult, resPrices));
        int offerCount = buf.readUnsignedShort();
        for (int i = 0; i < offerCount; i++) {
            b.addOffer(new TraderOffer(
                    ByteBufUtils.readUTF8String(buf),
                    buf.readInt(),
                    buf.readLong(),
                    buf.readInt(),
                    ByteBufUtils.readUTF8String(buf)
            ));
        }
        int buyCount = buf.readUnsignedShort();
        for (int i = 0; i < buyCount; i++) {
            b.addBuybackOffer(new BuybackOffer(
                    ByteBufUtils.readUTF8String(buf),
                    buf.readLong(),
                    ByteBufUtils.readUTF8String(buf)
            ));
        }
        return b.build();
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }

    private static Rarity parseRarity(String raw) {
        if (raw == null) {
            return null;
        }
        for (Rarity r : Rarity.values()) {
            if (r.name().equalsIgnoreCase(raw.trim())) {
                return r;
            }
        }
        return null;
    }
}
