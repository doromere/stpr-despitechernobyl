package ru.despitechernobyl.core.weapon;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WeaponClipsTest {

    @Test
    public void durationsFollowFramesAndFps() {
        WeaponClips c = WeaponTestData.clips();
        assertEquals(3.5, c.reloadSeconds(), 1e-9);
        assertEquals(229.0 / 60.0, c.inspectSeconds(), 1e-9);
        assertEquals(8.0 / 60.0, c.shotSeconds(), 1e-9);
        assertEquals(0.75, c.casingSeconds(), 1e-9);
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyRangeIsRejected() {
        new WeaponClips(60, 100, 170, 248, 248, 491, 720, 166, 174, 160, 205);
    }
}
