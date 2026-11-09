package ru.despitechernobyl.core.weapon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AttachmentSetTest {

    @Test
    public void newWeaponHasTacticalBlockWithLaserOn() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertTrue(set.has("tactical_block"));
        assertTrue(set.isEnabled("tactical_block"));
        assertTrue(set.isGroupVisible("laser"));
        assertTrue(set.isGroupVisible("laser_beam"));
        assertEquals(1, set.installedIds().size());
    }

    @Test
    public void baseAndArmsAreAlwaysVisibleOthersHidden() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertTrue(set.isGroupVisible("base"));
        assertTrue(set.isGroupVisible("arms"));
        assertFalse(set.isGroupVisible("suppressor"));
        assertFalse(set.isGroupVisible("launcher"));
        assertFalse(set.isGroupVisible("foregrip"));
        assertFalse(set.isGroupVisible("mag45"));
        assertFalse(set.isGroupVisible("unknown_group"));
    }

    @Test
    public void standardMagazineIsShownUntilAnotherIsInstalled() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertTrue(set.isGroupVisible("mag30"));
        assertEquals(30, set.magazineCapacity("magazine"));
        assertTrue(set.install("mag_45"));
        assertFalse(set.isGroupVisible("mag30"));
        assertTrue(set.isGroupVisible("mag45"));
        assertEquals(45, set.magazineCapacity("magazine"));
        assertTrue(set.remove("mag_45"));
        assertTrue(set.isGroupVisible("mag30"));
        assertEquals(30, set.magazineCapacity("magazine"));
    }

    @Test
    public void magazinesExcludeEachOther() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        set.install("mag_45");
        set.install("mag_60");
        assertFalse(set.has("mag_45"));
        assertTrue(set.has("mag_60"));
        assertFalse(set.isGroupVisible("mag45"));
        assertTrue(set.isGroupVisible("mag60"));
        assertEquals(60, set.magazineCapacity("magazine"));
    }

    @Test
    public void foregripAndGrenadeLauncherShareOneSlot() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        set.install("foregrip");
        assertTrue(set.isGroupVisible("foregrip"));
        set.install("grenade_launcher");
        assertFalse(set.has("foregrip"));
        assertFalse(set.isGroupVisible("foregrip"));
        assertTrue(set.isGroupVisible("launcher"));
        set.install("foregrip");
        assertFalse(set.has("grenade_launcher"));
        assertFalse(set.isGroupVisible("launcher"));
    }

    @Test
    public void attachmentsOfDifferentSlotsCoexist() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        set.install("suppressor");
        set.install("grenade_launcher");
        set.install("mag_60");
        assertTrue(set.isGroupVisible("suppressor"));
        assertTrue(set.isGroupVisible("launcher"));
        assertTrue(set.isGroupVisible("mag60"));
        assertTrue(set.isGroupVisible("laser"));
    }

    @Test
    public void laserCanBeSwitchedOffAndBeamHides() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertTrue(set.setEnabled("tactical_block", false));
        assertTrue(set.isGroupVisible("laser"));
        assertFalse(set.isGroupVisible("laser_beam"));
        assertFalse(set.isEnabled("tactical_block"));
        set.setEnabled("tactical_block", true);
        assertTrue(set.isGroupVisible("laser_beam"));
    }

    @Test
    public void removingTacticalBlockHidesBlockAndBeam() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertTrue(set.remove("tactical_block"));
        assertFalse(set.isGroupVisible("laser"));
        assertFalse(set.isGroupVisible("laser_beam"));
        assertFalse(set.setEnabled("tactical_block", true));
    }

    @Test
    public void unknownAttachmentIsRejected() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        assertFalse(set.install("rocket_launcher"));
        assertFalse(set.remove("suppressor"));
    }

    @Test
    public void clearRemovesEverything() {
        AttachmentSet set = new AttachmentSet(WeaponTestData.layout());
        set.install("suppressor");
        set.clear();
        assertTrue(set.installedIds().isEmpty());
        assertFalse(set.isGroupVisible("laser"));
        assertTrue(set.isGroupVisible("mag30"));
    }
}
