package ru.despitechernobyl.core.radiation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class FloaterFieldTest {

    private static void run(FloaterField f, double seconds, double strength) {
        for (int i = 0; i < seconds * 20; i++) {
            f.update(0.05, strength, 0.0, 0.0);
        }
    }

    @Test
    public void noFloatersWithoutStrength() {
        FloaterField f = new FloaterField(12, 4, 1L);
        run(f, 5, 0.0);
        assertEquals(0, f.visible().size());
    }

    @Test
    public void floatersFadeInGraduallyAndCountFollowsStrength() {
        FloaterField f = new FloaterField(12, 4, 1L);
        f.update(0.05, 1.0, 0, 0);
        List<FloaterField.Floater> first = f.visible();
        assertEquals(12, first.size());
        assertTrue(first.get(0).getPresence() < 0.1); // появляются плавно, не сразу
        run(f, 4, 1.0);
        assertEquals(1.0, f.visible().get(0).getPresence(), 1e-9);
        FloaterField weak = new FloaterField(12, 4, 1L);
        run(weak, 4, 0.01);
        assertEquals(1, weak.visible().size()); // даже малая сила даёт хотя бы одно пятно
        run(f, 4, 0.5);
        run(f, 5, 0.5);
        assertEquals(6, f.visible().size());
    }

    @Test
    public void floatersFadeOutWhenStrengthDrops() {
        FloaterField f = new FloaterField(8, 3, 5L);
        run(f, 5, 1.0);
        run(f, 6, 0.0);
        assertEquals(0, f.visible().size());
    }

    @Test
    public void turningHeadRightPushesFloatersLeftThenTheyDrift() {
        FloaterField f = new FloaterField(1, 1, 2L);
        run(f, 4, 1.0);
        FloaterField.Floater fl = f.visible().get(0);
        double x0 = fl.getX();
        for (int i = 0; i < 4; i++) {
            f.update(0.05, 1.0, 20.0, 0.0); // резкий поворот вправо
        }
        assertTrue("пятно должно сместиться влево", fl.getX() < x0 - 0.01);
    }

    @Test
    public void lookingDownPushesFloatersUpOnScreen() {
        FloaterField f = new FloaterField(1, 1, 3L);
        run(f, 4, 1.0);
        FloaterField.Floater fl = f.visible().get(0);
        double y0 = fl.getY();
        for (int i = 0; i < 4; i++) {
            f.update(0.05, 1.0, 0.0, 20.0); // pitch растёт вниз
        }
        assertTrue(fl.getY() > y0 + 0.01);
    }

    @Test
    public void floatersStayNearTheScreenForALongTime() {
        FloaterField f = new FloaterField(14, 5, 9L);
        for (int i = 0; i < 20 * 600; i++) {
            f.update(0.05, 1.0, Math.sin(i * 0.1) * 5.0, Math.cos(i * 0.07) * 3.0);
            for (FloaterField.Floater fl : f.visible()) {
                assertTrue(Math.abs(fl.getX()) <= 1.4 && Math.abs(fl.getY()) <= 1.4);
                assertTrue(fl.getShape() >= 0 && fl.getShape() < 5);
            }
        }
        assertTrue(f.visible().size() > 0);
    }

    @Test
    public void sameSeedGivesSamePictureAndBadInputIsIgnored() {
        FloaterField a = new FloaterField(6, 3, 77L);
        FloaterField b = new FloaterField(6, 3, 77L);
        run(a, 3, 1.0);
        run(b, 3, 1.0);
        assertEquals(a.visible().get(2).getX(), b.visible().get(2).getX(), 1e-12);
        a.update(0.0, 1.0, 0, 0);
        a.update(-1.0, 1.0, 0, 0);
        a.update(0.05, Double.NaN, 0, 0);
        assertTrue(a.visible().size() >= 0);
    }
}
