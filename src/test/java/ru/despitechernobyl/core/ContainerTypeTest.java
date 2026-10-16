package ru.despitechernobyl.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class ContainerTypeTest {

    @Test
    public void sizeIsMultipleOfNineAndPositive() {
        for (ContainerType type : ContainerType.values()) {
            assertTrue(type.getName(), type.getSize() > 0 && type.getSize() % 9 == 0);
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
