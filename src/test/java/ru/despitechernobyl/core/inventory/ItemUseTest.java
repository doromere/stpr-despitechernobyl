package ru.despitechernobyl.core.inventory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.junit.Test;
import ru.despitechernobyl.core.radiation.RadiationSettings;
import ru.despitechernobyl.core.radiation.RadiationState;

public class ItemUseTest {

    private static final ItemSpec ANTI_RAD = new ItemSpec("anti_rad", 1, 1, 4, 0.2, false).withUse(30.0, 2.0);
    private static final ItemSpec BANDAGE = new ItemSpec("bandage", 1, 1, 8, 0.1, false);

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
    public void useActionRoundTripsAndDoesNotChangeInventory() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        InventoryAction.use(3, 4).write(new DataOutputStream(bytes));
        InventoryAction back = InventoryAction.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(InventoryAction.Type.USE, back.getType());
        assertEquals(3, back.getCellX());
        assertEquals(4, back.getCellY());
        PlayerInventory inv = new PlayerInventory();
        inv.getGrid().place(ANTI_RAD, 1, 3, 4, false);
        assertFalse(inv.apply(back)); // применение выполняет слой Minecraft с таймером
        assertEquals(1, inv.getGrid().totalCount("anti_rad"));
    }
}
