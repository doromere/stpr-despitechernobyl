package ru.despitechernobyl.core.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HudToggleTest {

    @Test
    public void startsWithEverythingVisible() {
        HudToggle t = new HudToggle();
        assertFalse(t.isHudHidden());
        assertFalse(t.isHandHidden());
    }

    @Test
    public void f1HidesAndShowsTheHudButNotTheHand() {
        HudToggle t = new HudToggle();
        t.pressHudKey();
        assertTrue(t.isHudHidden());
        assertFalse("hand stays visible on F1", t.isHandHidden());
        t.pressHudKey();
        assertFalse(t.isHudHidden());
    }

    @Test
    public void handKeyOnlyWorksWhileTheHudIsHidden() {
        HudToggle t = new HudToggle();
        t.pressHandKey();
        assertFalse("Insert does nothing while the HUD is visible", t.isHandHidden());
        t.pressHudKey();
        t.pressHandKey();
        assertTrue(t.isHandHidden());
        t.pressHandKey();
        assertFalse("second press brings the hand back", t.isHandHidden());
    }

    @Test
    public void f1ShowingTheHudAlsoBringsTheHandBack() {
        HudToggle t = new HudToggle();
        t.pressHudKey();
        t.pressHandKey();
        assertTrue(t.isHandHidden());
        t.pressHudKey();
        assertFalse(t.isHudHidden());
        assertFalse(t.isHandHidden());
        t.pressHudKey(); // снова скрыли интерфейс: рука не должна «вспомнить» старое состояние
        assertFalse(t.isHandHidden());
    }

    @Test
    public void resetShowsEverything() {
        HudToggle t = new HudToggle();
        t.pressHudKey();
        t.pressHandKey();
        t.reset();
        assertFalse(t.isHudHidden());
        assertFalse(t.isHandHidden());
    }
}
