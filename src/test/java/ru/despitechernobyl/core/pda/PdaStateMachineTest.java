package ru.despitechernobyl.core.pda;

import java.util.EnumMap;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Тесты конечного автомата 60 FPS 3D-ПДА (все 10 клипов, переходы, зум, спринт, прерывания). */
public class PdaStateMachineTest {

    private static PdaStateMachine newMachine() {
        Map<PdaClipId, Integer> counts = new EnumMap<>(PdaClipId.class);
        counts.put(PdaClipId.DRAW, 90);
        counts.put(PdaClipId.IDLE, 300);
        counts.put(PdaClipId.HOLSTER, 45);
        counts.put(PdaClipId.TAB_NEXT, 32);
        counts.put(PdaClipId.TAB_PREV, 32);
        counts.put(PdaClipId.MAP_CLICK, 28);
        counts.put(PdaClipId.ZOOM_IN, 30);
        counts.put(PdaClipId.ZOOM_IDLE, 300);
        counts.put(PdaClipId.ZOOM_TAB_NEXT, 32);
        counts.put(PdaClipId.ZOOM_TAB_PREV, 32);
        counts.put(PdaClipId.ZOOM_MAP_CLICK, 28);
        counts.put(PdaClipId.ZOOM_OUT, 28);
        return new PdaStateMachine(60.0, counts);
    }

    @Test
    public void drawLoopsIntoIdleAndScreenPowersOn() {
        PdaStateMachine sm = newMachine();
        assertFalse(sm.isVisible());
        sm.toggle();
        assertTrue(sm.isVisible());
        assertEquals(PdaClipId.DRAW, sm.getClip());
        assertEquals(0.0, sm.getScreenPower(), 1e-6);

        // Полсекунды — ещё достаётся, экран начинает загораться позже
        sm.update(0.3);
        assertEquals(PdaClipId.DRAW, sm.getClip());
        assertEquals(0.0, sm.getScreenPower(), 1e-6);

        // После 1.5 сек DRAW завершается и переходит в зацикленный IDLE
        sm.update(1.3);
        assertEquals(PdaClipId.IDLE, sm.getClip());
        assertEquals(1.0, sm.getScreenPower(), 1e-6);
        assertEquals(0.0, sm.getZoomBlend(), 1e-6);

        // IDLE зацикливается бесконечно
        sm.update(10.0);
        assertTrue(sm.isVisible());
        assertEquals(PdaClipId.IDLE, sm.getClip());
    }

    @Test
    public void zoomCycleAndActionsReturnToCorrectIdle() {
        PdaStateMachine sm = newMachine();
        sm.toggle();
        sm.update(2.0); // -> IDLE

        // Клик и смена вкладок (вперёд/назад) в руках -> возвращаются в IDLE
        assertTrue(sm.triggerTabNext());
        assertEquals(PdaClipId.TAB_NEXT, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.IDLE, sm.getClip());

        assertTrue(sm.triggerTabPrev());
        assertEquals(PdaClipId.TAB_PREV, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.IDLE, sm.getClip());

        assertTrue(sm.triggerMapClick());
        assertEquals(PdaClipId.MAP_CLICK, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.IDLE, sm.getClip());

        // ПКМ -> ZOOM_IN -> ZOOM_IDLE
        sm.toggleZoom();
        assertEquals(PdaClipId.ZOOM_IN, sm.getClip());
        assertTrue(sm.isZoomedOrZoomingIn());
        sm.update(0.25);
        assertTrue(sm.getZoomBlend() > 0.1 && sm.getZoomBlend() < 0.9);
        sm.update(0.40);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());
        assertEquals(1.0, sm.getZoomBlend(), 1e-6);
        assertTrue(sm.isZoomInteractive());

        // Вкладки (вперёд/назад) и клик в зуме -> ZOOM_TAB_NEXT / ZOOM_TAB_PREV / ZOOM_MAP_CLICK -> ZOOM_IDLE
        assertTrue(sm.triggerTabNext());
        assertEquals(PdaClipId.ZOOM_TAB_NEXT, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());

        assertTrue(sm.triggerTabPrev());
        assertEquals(PdaClipId.ZOOM_TAB_PREV, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());

        assertTrue(sm.triggerMapClick());
        assertEquals(PdaClipId.ZOOM_MAP_CLICK, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());

        // ПКМ -> ZOOM_OUT -> IDLE
        sm.toggleZoom();
        assertEquals(PdaClipId.ZOOM_OUT, sm.getClip());
        sm.update(1.0);
        assertEquals(PdaClipId.IDLE, sm.getClip());
        assertEquals(0.0, sm.getZoomBlend(), 1e-6);
    }

    @Test
    public void toggleInZoomChainsZoomOutThenHolsterThenHidden() {
        PdaStateMachine sm = newMachine();
        sm.toggle();
        sm.update(2.0);
        sm.setZoom(true);
        sm.update(1.0);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());

        // Нажали P в зуме -> сначала ZOOM_OUT, потом HOLSTER (замедленный ~1.2 с), потом скрыт
        sm.toggle();
        assertEquals(PdaClipId.ZOOM_OUT, sm.getClip());
        sm.update(0.6);
        assertEquals(PdaClipId.HOLSTER, sm.getClip());
        // Через 0.8 с ещё убирается (замедление 0.62×)
        sm.update(0.8);
        assertTrue(sm.isVisible());
        assertEquals(PdaClipId.HOLSTER, sm.getClip());
        sm.update(0.6);
        assertFalse(sm.isVisible());
    }

    @Test
    public void sprintKeepsZoomActive() {
        PdaStateMachine sm = newMachine();
        sm.toggle();
        sm.update(2.0);
        sm.setZoom(true);
        sm.update(1.0);
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());

        sm.onSprint(true);
        sm.update(0.5);
        assertTrue(sm.isVisible());
        assertEquals(PdaClipId.ZOOM_IDLE, sm.getClip());
    }

    @Test
    public void midDrawInterruptSwitchesSmoothlyToHolsterWithCrossfade() {
        PdaStateMachine sm = newMachine();
        sm.toggle();
        sm.update(0.75); // ~половина DRAW
        assertEquals(PdaClipId.DRAW, sm.getClip());

        sm.toggle();
        assertEquals(PdaClipId.HOLSTER, sm.getClip());
        assertEquals(PdaClipId.DRAW, sm.getPreviousClip());
        assertTrue(sm.getCrossFadeWeight() < 0.2);

        sm.update(0.1);
        assertEquals(1.0, sm.getCrossFadeWeight(), 1e-6);
        sm.update(1.0);
        assertFalse(sm.isVisible());
    }

    @Test
    public void forceHolsterAndResetWork() {
        PdaStateMachine sm = newMachine();
        sm.toggle();
        sm.update(2.0);
        sm.forceHolster();
        assertEquals(PdaClipId.HOLSTER, sm.getClip());

        sm.reset();
        assertFalse(sm.isVisible());
        assertEquals(0.0, sm.getZoomBlend(), 1e-6);
        assertEquals(0.0, sm.getScreenPower(), 1e-6);
    }
}
