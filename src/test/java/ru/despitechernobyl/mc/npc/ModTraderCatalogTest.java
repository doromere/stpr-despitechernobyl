package ru.despitechernobyl.mc.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import ru.despitechernobyl.core.npc.BuybackOffer;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

public class ModTraderCatalogTest {

    @Test
    public void tradersJsonLoadsValidProfilesAndItems() {
        TraderCatalog catalog = ModTraderCatalog.load();
        assertFalse("traders.json must contain at least one profile", catalog.all().isEmpty());
        assertNotNull(catalog.get("trader_general"));
        assertNotNull(catalog.get("medic_zone"));
        assertNotNull(catalog.get("fence_junk"));
        assertNotNull(catalog.get("tech_repair"));
        assertTrue(catalog.get("medic_zone").getMedic().isEnabled());
        assertTrue(catalog.get("fence_junk").isBuyer());
        assertFalse(catalog.get("fence_junk").canSellGoods());
        assertTrue(catalog.get("tech_repair").isTechnician());
        assertTrue(catalog.get("tech_repair").canRepair());
        assertTrue(catalog.get("tech_repair").canSellGoods());
        assertFalse(catalog.get("tech_repair").canBuyFromPlayer());
        assertNotNull(catalog.get("scientist_zone"));
        assertTrue(catalog.get("scientist_zone").isScientist());
        assertTrue(catalog.get("scientist_zone").canResearchArtifacts());
        assertFalse(catalog.get("scientist_zone").canSellGoods());
        assertFalse(catalog.get("scientist_zone").canBuyFromPlayer());
        assertFalse(catalog.get("scientist_zone").canRepair());
        assertNotNull(catalog.get("stalker_guide"));
        assertTrue(catalog.get("stalker_guide").isQuestGiver());
        assertFalse(catalog.get("stalker_guide").canSellGoods());
        assertTrue(catalog.get("stalker_guide").hasDialog());

        for (TraderProfile p : catalog.all()) {
            assertFalse(p.getDisplayName().trim().isEmpty());
            assertFalse(p.getGreeting().trim().isEmpty());
            if (p.isBuyer()) {
                assertTrue("Buyer profile must not sell goods: " + p.getId(), p.getOffers().isEmpty());
                assertFalse("Buyer profile must configure buybackOffers: " + p.getId(), p.getBuybackOffers().isEmpty());
            } else if (p.isScientist()) {
                assertTrue("Scientist profile must not sell goods: " + p.getId(), p.getOffers().isEmpty());
            } else if (p.isQuestGiver()) {
                assertTrue("Quest giver profile must not sell goods: " + p.getId(), p.getOffers().isEmpty());
                assertTrue("Quest giver profile must configure dialogId: " + p.getId(), p.hasDialog());
            } else {
                assertFalse("Trader profile must configure offers: " + p.getId(), p.getOffers().isEmpty());
            }
            for (TraderOffer offer : p.getOffers()) {
                assertTrue("Unknown itemId in traders.json offers: " + offer.getItemId(),
                        ModItemCatalog.get().contains(offer.getItemId()));
            }
            for (BuybackOffer buy : p.getBuybackOffers()) {
                assertTrue("Unknown itemId in traders.json buybackOffers: " + buy.getItemId(),
                        ModItemCatalog.get().contains(buy.getItemId()));
            }
        }
    }

    @Test
    public void nbtRoundTripPreservesBuyerRoleAndBuybackOffers() {
        TraderProfile original = ModTraderCatalog.load().get("fence_junk");
        NBTTagCompound tag = TraderSerializer.toNbt(original);
        TraderProfile decoded = TraderSerializer.fromNbt(tag);

        assertEquals(ru.despitechernobyl.core.npc.NpcRole.BUYER, decoded.getRole());
        assertTrue(decoded.isBuyer());
        assertEquals(original.getBuybackOffers().size(), decoded.getBuybackOffers().size());
        assertEquals(original.getBuybackOffers().get(0).getItemId(), decoded.getBuybackOffers().get(0).getItemId());
        assertEquals(original.getBuybackOffers().get(0).getUnitPrice(), decoded.getBuybackOffers().get(0).getUnitPrice());
        assertEquals(original.getBuybackOffers().get(0).getCategory(), decoded.getBuybackOffers().get(0).getCategory());
    }

    @Test
    public void nbtRoundTripPreservesTechnicianRoleAndRepairSettings() {
        TraderProfile original = ModTraderCatalog.load().get("tech_repair");
        NBTTagCompound tag = TraderSerializer.toNbt(original);
        TraderProfile decoded = TraderSerializer.fromNbt(tag);

        assertEquals(ru.despitechernobyl.core.npc.NpcRole.TECHNICIAN, decoded.getRole());
        assertTrue(decoded.isTechnician());
        assertTrue(decoded.canRepair());
        assertTrue(decoded.canSellGoods());
        assertEquals(original.getRepair().getPricePerPercent(), decoded.getRepair().getPricePerPercent());
        assertEquals(original.getOffers().size(), decoded.getOffers().size());
    }

    @Test
    public void nbtRoundTripPreservesScientistRoleAndResearchSettings() {
        TraderProfile original = ModTraderCatalog.load().get("scientist_zone");
        NBTTagCompound tag = TraderSerializer.toNbt(original);
        TraderProfile decoded = TraderSerializer.fromNbt(tag);

        assertEquals(ru.despitechernobyl.core.npc.NpcRole.SCIENTIST, decoded.getRole());
        assertTrue(decoded.isScientist());
        assertTrue(decoded.canResearchArtifacts());
        assertFalse(decoded.canSellGoods());
        assertEquals(original.getResearch().getPriceMultiplier(), decoded.getResearch().getPriceMultiplier(), 0.001);
        assertEquals(original.getResearch().basePrice(ru.despitechernobyl.core.Rarity.RARE),
                decoded.getResearch().basePrice(ru.despitechernobyl.core.Rarity.RARE));
    }
}
