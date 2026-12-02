package ru.despitechernobyl.core.npc;

import org.junit.Test;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactStat;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** Проверка роли учёного, мгновенного изучения за деньги, скупки с эффективностью и динамических категорий торговли. */
public class ScientistAndTabsTest {

    private static final ItemSpec CONTAINER = new ItemSpec("test:art_box", 2, 2, 1, 1.0, false, SlotKind.ARTIFACT_CONTAINER);
    private static final ItemSpec COMMON_ART = new ItemSpec("test:art_common", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT);
    private static final ItemSpec EPIC_ART = new ItemSpec("test:art_epic", 1, 1, 1, 0.5, false, SlotKind.ARTIFACT);

    private static ArtifactCatalog withTestArtifacts() {
        ArtifactCatalog prev = ArtifactCatalog.current();
        EnumMap<ArtifactStat, Double> commonFx = new EnumMap<>(ArtifactStat.class);
        commonFx.put(ArtifactStat.CAPACITY, 2.0); // 0.2 очка -> COMMON
        EnumMap<ArtifactStat, Double> epicFx = new EnumMap<>(ArtifactStat.class);
        epicFx.put(ArtifactStat.CAPACITY, 30.0); // 3.0 очка -> EPIC
        ArtifactCatalog.setCurrent(new ArtifactCatalog(
                Arrays.asList(
                        new ArtifactSpec("test:art_common", commonFx, Collections.<ArtifactSpec.SpawnRule>emptyList()),
                        new ArtifactSpec("test:art_epic", epicFx, Collections.<ArtifactSpec.SpawnRule>emptyList())
                ),
                Collections.singletonMap("test:art_box", 2)
        ));
        return prev;
    }

    @Test
    public void scientistRoleIsolationAndRarityPricing() {
        TraderProfile scientist = new TraderProfile.Builder("sci")
                .role(NpcRole.SCIENTIST)
                .research(ResearchServiceSpec.DEFAULT.withPriceMultiplier(1.5))
                .build();

        assertTrue(scientist.isScientist());
        assertTrue(scientist.canResearchArtifacts());
        assertFalse(scientist.canSellGoods());
        assertFalse(scientist.canBuyFromPlayer());
        assertFalse(scientist.canRepair());

        ArtifactCatalog prev = withTestArtifacts();
        try {
            ArtifactCatalog cat = ArtifactCatalog.current();
            ArtifactSpec common = cat.get("test:art_common");
            ArtifactSpec epic = cat.get("test:art_epic");
            assertEquals(Rarity.COMMON, common.getRarity());
            assertEquals(Rarity.EPIC, epic.getRarity());

            long commonPrice = scientist.getResearch().priceFor(common);
            long epicPrice = scientist.getResearch().priceFor(epic);
            assertEquals(450L, commonPrice); // 300 * 1.5
            assertEquals(3750L, epicPrice);  // 2500 * 1.5
            assertTrue(epicPrice > commonPrice);
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }

    @Test
    public void instantStudyWorksInGridAndBeltAndScalesBuyerPrice() {
        ArtifactCatalog prev = withTestArtifacts();
        try {
            PlayerInventory inv = new PlayerInventory();
            inv.getLoadout().equip(CONTAINER, SlotKind.BACKPACK, 0);
            inv.getLoadout().equip(COMMON_ART, SlotKind.ARTIFACT, 0, ItemState.NEW);
            inv.getGrid().add(EPIC_ART, 1, ItemState.NEW);

            MoneyBalance balance = new MoneyBalance(3000L);
            ResearchServiceSpec spec = ResearchServiceSpec.DEFAULT;
            List<ArtifactResearch.Candidate> list = ArtifactResearch.candidates(inv, spec);
            assertEquals(2, list.size());
            assertTrue(list.get(0).isEquipped());
            assertFalse(list.get(1).isEquipped());

            ArtifactResearch.Result r1 = ArtifactResearch.study(
                    inv, ArtifactResearch.Target.equipped(0), COMMON_ART.getId(), spec, balance, new Random(42L));
            assertEquals(ArtifactResearch.Status.OK, r1.getStatus());
            assertEquals(300L, r1.getCost());
            assertEquals(2700L, balance.getBalance());
            ItemState studiedBelt = inv.getLoadout().getState(SlotKind.ARTIFACT, 0);
            assertTrue(studiedBelt.isStudied());
            assertTrue(studiedBelt.getEfficiency() >= 0.0F && studiedBelt.getEfficiency() <= 100.0F);

            ArtifactResearch.Result dup = ArtifactResearch.study(
                    inv, ArtifactResearch.Target.equipped(0), COMMON_ART.getId(), spec, balance, new Random(1L));
            assertEquals(ArtifactResearch.Status.ALREADY_STUDIED, dup.getStatus());
            assertEquals(2700L, balance.getBalance());

            PlacedItem gridArt = inv.getGrid().items().get(0);
            ArtifactResearch.Result r2 = ArtifactResearch.study(
                    inv, ArtifactResearch.Target.grid(gridArt.getX(), gridArt.getY()), EPIC_ART.getId(), spec, balance, new Random(7L));
            assertEquals(ArtifactResearch.Status.OK, r2.getStatus());
            assertEquals(200L, balance.getBalance());
            assertTrue(inv.getGrid().items().get(0).getState().isStudied());

            inv.getGrid().add(COMMON_ART, 1, ItemState.NEW);
            PlacedItem third = inv.getGrid().itemAt(1, 0);
            ArtifactResearch.Result poor = ArtifactResearch.study(
                    inv, ArtifactResearch.Target.grid(third.getX(), third.getY()), COMMON_ART.getId(), spec, balance, new Random(3L));
            assertEquals(ArtifactResearch.Status.NO_FUNDS, poor.getStatus());
            assertEquals(300L, poor.getCost());
            assertEquals(200L, balance.getBalance());
            assertFalse(third.getState().isStudied());

            BuybackOffer offer = new BuybackOffer(COMMON_ART.getId(), 1000L, "artifact");
            InventoryGrid probeGrid = new InventoryGrid(4, 4, false);
            probeGrid.add(COMMON_ART, 1, ItemState.of(40.0F));
            PlacedItem unstudiedWorn = probeGrid.itemAt(0, 0);
            assertEquals(1000L, offer.unitPriceFor(unstudiedWorn));

            probeGrid.setState(0, 0, ItemState.NEW.withStudied(60.0F));
            PlacedItem studiedEff = probeGrid.itemAt(0, 0);
            assertEquals(600L, offer.unitPriceFor(studiedEff));
        } finally {
            ArtifactCatalog.setCurrent(prev);
        }
    }

    @Test
    public void dynamicCategoryTabsHideEmptyCategoriesAndAppearOnAdd() {
        List<TraderOffer> techOffers = Arrays.asList(
                new TraderOffer("despitechernobyl:repair_kit_pistol", 1, 700L, 4, "gear"),
                new TraderOffer("despitechernobyl:scrap_metal", 2, 280L, 8, "misc")
        );
        TraderCategoryTabs.Tabs tabs = TraderCategoryTabs.forOffers(techOffers);
        assertArrayEquals(new String[]{"all", "gear", "misc"}, tabs.getKeys());
        assertArrayEquals(new String[]{"Все", "Снаряжение", "Прочее"}, tabs.getLabels());

        List<TraderOffer> expanded = Arrays.asList(
                new TraderOffer("despitechernobyl:bandage", 1, 120L, 5, "meds"),
                new TraderOffer("despitechernobyl:repair_kit_pistol", 1, 700L, 4, "gear"),
                new TraderOffer("despitechernobyl:scrap_metal", 2, 280L, 8, "misc")
        );
        TraderCategoryTabs.Tabs withMeds = TraderCategoryTabs.forOffers(expanded);
        assertArrayEquals(new String[]{"all", "meds", "gear", "misc"}, withMeds.getKeys());

        List<BuybackOffer> buyback = Arrays.asList(
                new BuybackOffer("despitechernobyl:bolt", 50L, "junk"),
                new BuybackOffer("despitechernobyl:art", 1500L, "artifact")
        );
        TraderCategoryTabs.Tabs buyTabs = TraderCategoryTabs.forBuyback(buyback);
        assertArrayEquals(new String[]{"all", "junk", "artifact"}, buyTabs.getKeys());
        assertEquals(0, buyTabs.resolveIndex("mutant"));
        assertEquals(2, buyTabs.resolveIndex("artifact"));
    }
}
