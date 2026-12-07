package ru.despitechernobyl.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class ContainerTypeTest {

    @Test
    public void gridIsEightWideWithAtLeastOneRowAndFitsOnScreen() {
        for (ContainerType type : ContainerType.values()) {
            assertEquals(type.getName(), 8, type.getGridWidth());
            assertTrue(type.getName(), type.getGridHeight() >= 1 && type.getGridHeight() <= 6); // на экране видно 6 строк (до 48 клеток)
            assertEquals(type.getGridWidth() * type.getGridHeight(), type.getSize());
        }
    }

    @Test
    public void namesAreUnique() {
        Set<String> names = new HashSet<>();
        for (ContainerType type : ContainerType.values()) {
            assertTrue(type.getName(), names.add(type.getName()));
        }
    }

    @Test
    public void respawnConvertedToTicks() {
        assertEquals(600 * 20, ContainerType.WOODEN_CRATE.getRespawnTicks());
    }
}
