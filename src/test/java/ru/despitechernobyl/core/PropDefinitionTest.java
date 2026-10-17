package ru.despitechernobyl.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PropDefinitionTest {

    private static PropDefinition make(String name, double[] bounds) {
        return PropDefinition.create(name, bounds, new String[1]);
    }

    @Test
    public void acceptsGoodNamesAndRejectsBadOnes() {
        assertNotNull(make("ammo_crate", null));
        assertNotNull(make("a1", null));
        assertNull(make("Ammo", null));
        assertNull(make("ammo crate", null));
        assertNull(make("", null));
        assertNull(make(null, null));
        assertNull(make("ящик", null));
        assertNull(make("x/y", null));
        assertNull(make("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", null));
    }

    @Test
    public void validatesBounds() {
        assertNotNull(make("p", new double[]{0, 0, 0, 1, 0.5, 1}));
        assertNull(make("p", new double[]{0, 0, 0, 1, 0.5}));
        assertNull(make("p", new double[]{0, 0, 0, 1.2, 0.5, 1}));
        assertNull(make("p", new double[]{0, 0, 0, 0, 0.5, 1}));
        assertNull(make("p", new double[]{0.6, 0, 0, 0.5, 0.5, 1}));
        assertNull(make("p", new double[]{Double.NaN, 0, 0, 1, 1, 1}));
    }

    @Test
    public void reportsReasonAndCopiesBounds() {
        String[] error = new String[1];
        assertNull(PropDefinition.create("Bad", null, error));
        assertTrue(error[0].contains("bad name"));
        double[] b = {0, 0, 0, 1, 1, 1};
        PropDefinition def = make("ok", b);
        b[3] = 0.5;
        assertArrayEquals(new double[]{0, 0, 0, 1, 1, 1}, def.getBounds(), 0.0);
        def.getBounds()[0] = 0.9;
        assertEquals(0.0, def.getBounds()[0], 0.0);
        assertNull(make("full", null).getBounds());
    }
}
