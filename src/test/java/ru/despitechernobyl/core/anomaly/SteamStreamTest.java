package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SteamStreamTest {

    private static final double FRAME = 1.0 / 60.0;
    private static final double BURST = 3.5;
    private static final double FADE = 2.5;
    private static final long SEED = 99L;
    private static final double CLOCK0 = 500.21;

    @Test
    public void everyPuffMovesSmoothlyWithoutPopping() {
        SteamStream.Puff p = new SteamStream.Puff();
        for (int i = 0; i < SteamStream.PUFFS; i++) {
            boolean had = false;
            double px = 0;
            double py = 0;
            double pz = 0;
            double pw = 0;
            double pa = 0;
            for (double t = -1.0; t < BURST + FADE + 3.0; t += FRAME) {
                double level = SteamStream.level(t < 0.0 ? 1.0 : 0.0, t);
                boolean vis = SteamStream.puff(p, SEED, i, CLOCK0 + t, level, t, BURST, FADE);
                if (vis) {
                    assertTrue(p.alpha >= 0.0 && p.alpha <= 1.0);
                    assertTrue(p.halfWidth > 0.0 && p.halfWidth < 3.0);
                    assertTrue(p.frame >= 0 && p.frame < SteamStream.FRAMES);
                    if (had && p.alpha > 0.02 && pa > 0.02) {
                        assertTrue("x jump " + Math.abs(p.x - px), Math.abs(p.x - px) < 0.06);
                        assertTrue("y jump " + Math.abs(p.y - py), Math.abs(p.y - py) < 0.06);
                        assertTrue("z jump " + Math.abs(p.z - pz), Math.abs(p.z - pz) < 0.06);
                        assertTrue("size jump", Math.abs(p.halfWidth - pw) < 0.05);
                    }
                    if (had) {
                        assertTrue("alpha jump " + Math.abs(p.alpha - pa), Math.abs(p.alpha - pa) < 0.12);
                    }
                    px = p.x;
                    py = p.y;
                    pz = p.z;
                    pw = p.halfWidth;
                    pa = p.alpha;
                    had = true;
                } else {
                    had = false;
                }
            }
        }
    }

    @Test
    public void jetThinsOutWhenItFades() {
        SteamStream.Puff p = new SteamStream.Puff();
        double full = 0.0;
        double late = 0.0;
        for (int i = 0; i < SteamStream.PUFFS; i++) {
            if (SteamStream.puff(p, SEED, i, CLOCK0 + 2.0, 1.0, 2.0, BURST, FADE)) {
                full += p.alpha;
            }
            if (SteamStream.puff(p, SEED, i, CLOCK0 + BURST + FADE + 3.5, 1.0, BURST + FADE + 3.5, BURST, FADE)) {
                late += p.alpha;
            }
        }
        assertTrue("many puffs while the jet is strong: " + full, full > 4.0);
        assertEquals(0.0, late, 1e-9); // после ослабления струи не осталось
    }

    @Test
    public void levelRisesWithoutJumps() {
        assertEquals(0.0, SteamStream.level(0.0, -1.0), 1e-9);
        assertEquals(0.3, SteamStream.level(1.0, -1.0), 1e-9);
        assertEquals(0.3, SteamStream.level(1.0, 0.0), 1e-9); // нет скачка на выбросе
        assertEquals(1.0, SteamStream.level(0.0, 1.0), 1e-9);
    }

    @Test
    public void burstPuffsStartAndEndInvisible() {
        SteamStream.Puff p = new SteamStream.Puff();
        for (int k = 0; k < SteamStream.BURST; k++) {
            double prev = 0.0;
            for (double t = 0.0; t < SteamStream.BURST_SECONDS + 0.5; t += FRAME) {
                if (SteamStream.burst(p, SEED, k, t)) {
                    assertTrue(Math.abs(p.alpha - prev) < 0.35);
                    prev = p.alpha;
                } else {
                    prev = 0.0;
                }
            }
        }
    }

    @Test
    public void brightnessFollowsMinecraftLightCurve() {
        assertEquals(1.0, SteamStream.brightness(15), 1e-9);
        assertEquals(0.18, SteamStream.brightness(0), 1e-9);
        double prev = 0.0;
        for (int l = 0; l <= 15; l++) {
            assertTrue(SteamStream.brightness(l) >= prev);
            prev = SteamStream.brightness(l);
        }
    }
}
