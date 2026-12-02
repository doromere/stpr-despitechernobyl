package ru.despitechernobyl.core.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TraderRulesTest {

    @Test
    public void effectivePriceAppliesCategoryAndBuyMultipliers() {
        TraderProfile profile = new TraderProfile.Builder("medic")
                .buyMultiplier(1.2)
                .categoryMultiplier("meds", 0.5)
                .addOffer(new TraderOffer("despitechernobyl:medkit", 1, 500L, 5, "meds"))
                .addOffer(new TraderOffer("despitechernobyl:canned_food", 2, 100L, -1, "food"))
                .build();

        TraderOffer meds = profile.getOffers().get(0);
        TraderOffer food = profile.getOffers().get(1);
        assertEquals(300L, meds.effectivePrice(profile)); // 500 * 1.2 * 0.5
        assertEquals(120L, food.effectivePrice(profile)); // 100 * 1.2 * 1.0
        assertEquals(600L, meds.totalPrice(profile, 2));
    }

    @Test
    public void sellPriceAccountsForConditionAndThreshold() {
        TraderProfile profile = new TraderProfile.Builder("gear")
                .sellMultiplier(0.5)
                .minSellCondition(25.0F)
                .categoryMultiplier("gear", 1.2)
                .build();

        assertEquals(0L, profile.sellPrice(1000L, "gear", 24.9F));
        assertEquals(300L, profile.sellPrice(1000L, "gear", 50.0F)); // 1000 * 0.5 * 1.2 * 0.5
        assertEquals(600L, profile.sellPrice(1000L, "gear", 100.0F));
    }

    @Test
    public void stockConsumesAndRestocksOnTimerOrEmission() {
        TraderOffer medkit = new TraderOffer("despitechernobyl:medkit", 1, 400L, 3, "meds");
        TraderOffer bolt = new TraderOffer("despitechernobyl:bolt", 4, 50L, TraderOffer.UNLIMITED_STOCK, "misc");
        TraderProfile profile = new TraderProfile.Builder("t")
                .restockMinutes(10)
                .restockOnEmission(true)
                .addOffer(medkit)
                .addOffer(bolt)
                .build();

        TraderStockState stock = new TraderStockState();
        assertTrue(stock.restockIfNeeded(profile, 0L, 0));
        assertEquals(3, stock.remaining(0, medkit));
        assertEquals(TraderOffer.UNLIMITED_STOCK, stock.remaining(1, bolt));

        assertTrue(stock.consume(0, medkit, 2));
        assertEquals(1, stock.remaining(0, medkit));
        assertFalse(stock.canBuy(0, medkit, 2));
        assertTrue(stock.consume(1, bolt, 10));

        // До истечения 10 минут (12000 тиков) и при том же выбросе не обновляется
        assertFalse(stock.restockIfNeeded(profile, 11999L, 0));
        assertEquals(1, stock.remaining(0, medkit));

        // После выброса обновляется сразу
        assertTrue(stock.restockIfNeeded(profile, 5000L, 1));
        assertEquals(3, stock.remaining(0, medkit));

        assertTrue(stock.consume(0, medkit, 3));
        assertEquals(0, stock.remaining(0, medkit));

        // После 10 минут от прошлого обновления (5000 + 12000 = 17000) снова пополняется
        assertTrue(stock.restockIfNeeded(profile, 17000L, 1));
        assertEquals(3, stock.remaining(0, medkit));
    }

    @Test
    public void buyerOnlyBuysAcceptedItemsWithoutNormalWearPenalty() {
        BuybackOffer scrap = new BuybackOffer("despitechernobyl:scrap_metal", 80L, "junk");
        BuybackOffer art = new BuybackOffer("despitechernobyl:porcupine", 1800L, "artifact");
        TraderProfile buyer = new TraderProfile.Builder("fence")
                .role(NpcRole.BUYER)
                .addBuybackOffer(scrap)
                .addBuybackOffer(art)
                .build();

        assertTrue(buyer.isBuyer());
        assertFalse(buyer.canSellGoods());
        assertTrue(buyer.canBuyFromPlayer());
        assertEquals(scrap, buyer.findBuyback("despitechernobyl:scrap_metal"));
        assertEquals(null, buyer.findBuyback("despitechernobyl:medkit"));

        // Обычный износ не режет цену; неизученный артефакт стоит полную цену;
        // снижение срабатывает только у изученного артефакта с низкой эффективностью.
        assertEquals(80L, scrap.unitPriceFor(false, true, 15.0F));
        assertEquals(1800L, art.unitPriceFor(true, false, 30.0F));
        assertEquals(540L, art.unitPriceFor(true, true, 30.0F));
        assertEquals(400L, BuybackOffer.totalPrice(80L, 5));
    }

    @Test
    public void normalTraderCannotActAsBuyer() {
        BuybackOffer scrap = new BuybackOffer("despitechernobyl:scrap_metal", 80L, "junk");
        TraderProfile trader = new TraderProfile.Builder("trader")
                .role(NpcRole.TRADER)
                .addBuybackOffer(scrap)
                .build();

        assertTrue(trader.canSellGoods());
        assertFalse(trader.canBuyFromPlayer());
        assertFalse(trader.canRepair());
        assertEquals(null, trader.findBuyback("despitechernobyl:scrap_metal"));
    }

    @Test
    public void technicianRepairsForMoneyAndSellsGoodsWithoutBuyback() {
        TraderProfile tech = new TraderProfile.Builder("tech")
                .role(NpcRole.TECHNICIAN)
                .repair(new RepairServiceSpec(15L))
                .addOffer(new TraderOffer("despitechernobyl:repair_kit_armor_light", 1, 900L, 4, "gear"))
                .addBuybackOffer(new BuybackOffer("despitechernobyl:scrap_metal", 80L, "junk"))
                .build();

        assertTrue(tech.isTechnician());
        assertTrue(tech.canRepair());
        assertTrue(tech.canSellGoods());
        assertFalse(tech.canBuyFromPlayer());
        assertEquals(15L, tech.getRepair().getPricePerPercent());
        assertEquals(null, tech.findBuyback("despitechernobyl:scrap_metal"));
    }
}
