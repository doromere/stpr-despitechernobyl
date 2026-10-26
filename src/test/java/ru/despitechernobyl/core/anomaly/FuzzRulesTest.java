package ru.despitechernobyl.core.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FuzzRulesTest {

    @Test
    public void columnHangsFromTheTopOfTheMarkerBlockDown() {
        assertEquals(9.0, FuzzRules.top(8), 0.0);
        assertEquals(4.0, FuzzRules.bottom(8, 5), 0.0);
        assertEquals(8.0, FuzzRules.bottom(8, 1), 0.0);
    }

    @Test
    public void lengthIsTheFreeSpaceDownToTheFloorButCapped() {
        assertEquals(3, FuzzRules.columnLength(3, 5));
        assertEquals(5, FuzzRules.columnLength(20, 5));
        assertEquals(1, FuzzRules.columnLength(0, 5)); // всегда видна хотя бы одна клетка
        assertEquals(FuzzRules.MAX_LENGTH, FuzzRules.columnLength(100, 100)); // настройка не может задать больше предела
        assertEquals(1, FuzzRules.columnLength(7, 0));
    }

    @Test
    public void touchNeedsOverlapInBothTheCircleAndTheHeight() {
        double bottom = 4.0;
        double top = 9.0;
        // игрок стоит на полу под столбом: тело 4..5.8, шириной 0.6
        assertTrue(FuzzRules.touches(0.0, 0.0, 0.3, 4.0, 5.8, 1.0, bottom, top));
        // сбоку у края: центр на 1.2 от оси, половина ширины 0.3: касается
        assertTrue(FuzzRules.touches(1.2, 0.0, 0.3, 4.0, 5.8, 1.0, bottom, top));
        // чуть дальше: не касается
        assertFalse(FuzzRules.touches(1.4, 0.0, 0.3, 4.0, 5.8, 1.0, bottom, top));
        // выше потолка и ниже конца столба: не касается
        assertFalse(FuzzRules.touches(0.0, 0.0, 0.3, 9.0, 10.8, 1.0, bottom, top));
        assertFalse(FuzzRules.touches(0.0, 0.0, 0.3, 2.0, 3.9, 1.0, bottom, top));
        // столб короткий: игрок под его концом не касается (прошёл под нависающим пухом)
        assertFalse(FuzzRules.touches(0.0, 0.0, 0.3, 4.0, 5.8, 1.0, 7.0, 9.0));
        assertTrue(FuzzRules.touches(0.0, 0.0, 0.3, 4.0, 7.2, 1.0, 7.0, 9.0));
    }

    @Test
    public void damagePerSecondAddsUpAndThermalProtectionCutsIt() {
        double sum = 0.0;
        for (int i = 0; i < 20 / FuzzRules.PULSE_TICKS; i++) {
            sum += FuzzRules.pulseDamage(3.0, 0.0, 1);
        }
        assertEquals(3.0, sum, 1e-9);
        assertEquals(0.0, FuzzRules.pulseDamage(3.0, 100.0, 1), 1e-9); // уровень 1: рейтинг 100 гасит целиком
        double part = FuzzRules.pulseDamage(3.0, 50.0, 1);
        assertTrue(part > 0.0 && part < FuzzRules.pulseDamage(3.0, 0.0, 1));
        assertEquals(0.0, FuzzRules.pulseDamage(0.0, 0.0, 1), 0.0);
    }
}
