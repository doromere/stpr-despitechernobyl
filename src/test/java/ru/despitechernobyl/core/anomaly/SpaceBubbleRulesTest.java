package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpaceBubbleRulesTest {

    @Test
    public void ballGrowsWithRadiusAndIsClamped() {
        assertEquals(0.8, SpaceBubbleRules.ballRadius(1), 1e-9);
        assertEquals(2.2, SpaceBubbleRules.ballRadius(8), 1e-9);
        assertEquals(2.2, SpaceBubbleRules.ballRadius(99), 1e-9);
        assertEquals(0.8, SpaceBubbleRules.ballRadius(-3), 1e-9);
    }

    @Test
    public void insideMeansInsideTheFloatingBallWithAMargin() {
        double r = 2;
        double cy = SpaceBubbleRules.centerHeight(r);
        assertTrue(SpaceBubbleRules.inside(0.0, cy, 0.0, r));
        assertTrue(SpaceBubbleRules.inside(SpaceBubbleRules.ballRadius(r) + 0.2, cy, 0.0, r)); // запас на ширину тела
        assertFalse(SpaceBubbleRules.inside(SpaceBubbleRules.ballRadius(r) + 0.4, cy, 0.0, r));
        assertFalse(SpaceBubbleRules.inside(0.0, cy + SpaceBubbleRules.ballRadius(r) + 0.5, 0.0, r));
        // игрок стоит на земле рядом с маркером: ноги ниже центра шара, но шар парит невысоко, поэтому касаются нижней части
        assertTrue(SpaceBubbleRules.inside(0.0, 0.2, 0.0, r));
    }

    @Test
    public void progressAndDelay() {
        assertEquals(24, SpaceBubbleRules.delayTicks(1.2));
        assertEquals(2, SpaceBubbleRules.delayTicks(0.0));
        assertEquals(0.0, SpaceBubbleRules.progress(0, 24), 1e-9);
        assertEquals(0.5, SpaceBubbleRules.progress(12, 24), 1e-9);
        assertEquals(1.0, SpaceBubbleRules.progress(99, 24), 1e-9);
    }
}
