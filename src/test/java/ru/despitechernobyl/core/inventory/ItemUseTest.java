package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import ru.despitechernobyl.core.radiation.RadiationSettings;
import ru.despitechernobyl.core.radiation.RadiationState;

public class ItemUseTest {

    private static final ItemSpec ANTI_RAD = new ItemSpec("anti_rad", 1, 1, 4, 0.2, false).withUse(30.0, 2.0);
    private static final ItemSpec BANDAGE = new ItemSpec("bandage", 1, 1, 8, 0.1, false);

    private static final ItemSpec ANTIDOTE = new ItemSpec("antidote", 1, 1, 4, 0.2, false).withUse(new UseProfile(0.0, 0.0, 0.0, 0.0, 2.0, 30.0));

    private static final ItemSpec PSI_BLOCKER = new ItemSpec("psi_blocker", 1, 1, 4, 0.2, false)
            .withUse(new UseProfile(0.0, 0.0, 0.0, 0.0, 2.0, 0.0, 30.0));

    private static final ItemSpec COOLING_GEL = new ItemSpec("cooling_gel", 1, 1, 4, 0.2, false)
            .withUse(new UseProfile(0.0, 0.0, 0.0, 0.0, 2.0, 0.0, 0.0, 30.0));

    private static RadiationState state(double dose) {
        return new RadiationState(RadiationSettings.defaults(), dose);
    }

    @Test
    public void onlyItemsWithEffectAreUsable() {
        assertTrue(ANTI_RAD.isUsable());
        assertFalse(BANDAGE.isUsable());
    }

    @Test
    public void useValuesSurviveOtherCopies() {
        ItemSpec copy = ANTI_RAD.withBonuses(1.0, 1.0).withProtection(ru.despitechernobyl.core.radiation.HazardType.RADIATION, 5.0);
        assertEquals(30.0, copy.getRadiationCure(), 1e-9);
        assertEquals(2.0, copy.getUseSeconds(), 1e-9);
    }

    @Test
    public void cannotStartWithoutDoseOrEffect() {
        assertFalse(ItemUse.canStart(ANTI_RAD, new PlayerNeeds(0.0, 20, 20, 20)));
        assertFalse(ItemUse.canStart(BANDAGE, new PlayerNeeds(50.0, 20, 20, 20)));
        assertTrue(ItemUse.canStart(ANTI_RAD, new PlayerNeeds(5.0, 20, 20, 20)));
    }

    @Test
    public void timerFinishesAfterUseSeconds() {
        ItemUse use = new ItemUse(ANTI_RAD);
        assertFalse(use.advance(1.0));
        assertEquals(0.5, use.progress(), 1e-9);
        assertFalse(use.advance(0.9));
        assertTrue(use.advance(0.1));
        assertEquals(1.0, use.progress(), 1e-9);
    }

    @Test
    public void effectLowersDoseButNotBelowZero() {
        RadiationState s = state(50.0);
        assertEquals(30.0, ItemUse.applyEffect(ANTI_RAD, s), 1e-9);
        assertEquals(20.0, s.getDose(), 1e-9);
        assertEquals(20.0, ItemUse.applyEffect(ANTI_RAD, s), 1e-9);
        assertEquals(0.0, s.getDose(), 1e-9);
    }

    @Test
    public void consumeOneTakesFromFirstStackAndEmptyStackDisappears() {
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ANTI_RAD, 2, 0, 0, false);
        assertTrue(inv.consumeOne("anti_rad"));
        assertEquals(1, inv.getGrid().totalCount("anti_rad"));
        assertTrue(inv.consumeOne("anti_rad"));
        assertEquals(0, inv.getGrid().totalCount("anti_rad"));
        assertFalse(inv.consumeOne("anti_rad"));
    }

    @Test
    public void antidoteNeedsToxicDoseAndKeepsValuesInCopies() {
        assertTrue(ANTIDOTE.isUsable());
        assertEquals(30.0, ANTIDOTE.withBonuses(1.0, 1.0).getToxicCure(), 1e-9);
        assertFalse(ItemUse.canStart(ANTIDOTE, new PlayerNeeds(50.0, 0.0, 20, 20, 20)));
        assertTrue(ItemUse.canStart(ANTIDOTE, new PlayerNeeds(0.0, 5.0, 20, 20, 20)));
        assertFalse(ItemUse.canStart(ANTI_RAD, new PlayerNeeds(0.0, 50.0, 20, 20, 20)));
    }

    @Test
    public void antidoteLowersToxicDoseButNotBelowZero() {
        RadiationState toxic = state(40.0);
        assertEquals(30.0, ItemUse.applyToxicEffect(ANTIDOTE, toxic), 1e-9);
        assertEquals(10.0, ItemUse.applyToxicEffect(ANTIDOTE, toxic), 1e-9);
        assertEquals(0.0, toxic.getDose(), 1e-9);
    }

    @Test
    public void psiBlockerNeedsPsiDoseAndLowersIt() {
        assertTrue(PSI_BLOCKER.isUsable());
        assertEquals(30.0, PSI_BLOCKER.withBonuses(1.0, 1.0).getPsiCure(), 1e-9);
        assertFalse(ItemUse.canStart(PSI_BLOCKER, new PlayerNeeds(50.0, 50.0, 0.0, 20, 20, 20)));
        assertTrue(ItemUse.canStart(PSI_BLOCKER, new PlayerNeeds(0.0, 0.0, 5.0, 20, 20, 20)));
        assertFalse(ItemUse.canStart(ANTIDOTE, new PlayerNeeds(0.0, 0.0, 50.0, 20, 20, 20)));
        RadiationState psi = state(40.0);
        assertEquals(30.0, ItemUse.applyPsiEffect(PSI_BLOCKER, psi), 1e-9);
        assertEquals(10.0, ItemUse.applyPsiEffect(PSI_BLOCKER, psi), 1e-9);
        assertEquals(0.0, psi.getDose(), 1e-9);
    }

    @Test
    public void coolingGelNeedsThermalDoseAndLowersIt() {
        assertTrue(COOLING_GEL.isUsable());
        assertEquals(30.0, COOLING_GEL.getThermalCure(), 1e-9);
        assertEquals(30.0, COOLING_GEL.withBonuses(1.0, 1.0).getThermalCure(), 1e-9);
        // другие дозы геля не интересуют, нужна именно доза перегрева (седьмой аргумент)
        assertFalse(ItemUse.canStart(COOLING_GEL, new PlayerNeeds(50.0, 50.0, 50.0, 0.0, 20, 20, 20)));
        assertTrue(ItemUse.canStart(COOLING_GEL, new PlayerNeeds(0.0, 0.0, 0.0, 5.0, 20, 20, 20)));
        // и антирад, антидот, пси-блокатор на жар не действуют
        assertFalse(ItemUse.canStart(ANTI_RAD, new PlayerNeeds(0.0, 0.0, 0.0, 50.0, 20, 20, 20)));
        assertFalse(ItemUse.canStart(ANTIDOTE, new PlayerNeeds(0.0, 0.0, 0.0, 50.0, 20, 20, 20)));
        assertFalse(ItemUse.canStart(PSI_BLOCKER, new PlayerNeeds(0.0, 0.0, 0.0, 50.0, 20, 20, 20)));
        RadiationState thermal = state(40.0);
        assertEquals(30.0, ItemUse.applyThermalEffect(COOLING_GEL, thermal), 1e-9);
        assertEquals(10.0, ItemUse.applyThermalEffect(COOLING_GEL, thermal), 1e-9);
        assertEquals(0.0, thermal.getDose(), 1e-9);
    }

    @Test
    public void useProfileKeepsThermalCureWhenOtherFieldsChange() {
        ItemSpec changed = COOLING_GEL.withUse(15.0, 3.0); // меняется только антирад и время, гель остаётся
        assertEquals(30.0, changed.getThermalCure(), 1e-9);
        assertEquals(15.0, changed.getRadiationCure(), 1e-9);
    }
}
