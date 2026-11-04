package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.artifact;

import java.util.List;
import org.junit.Test;

public class ArtifactTextTest {

    @Test
    public void numbersHaveNoTrailingZerosAndKeepSign() {
        assertEquals("150", ArtifactText.number(150.0));
        assertEquals("0.15", ArtifactText.number(0.15));
        assertEquals("-0.15", ArtifactText.number(-0.15));
        assertEquals("-2.5", ArtifactText.number(-2.5));
        assertEquals("2.35", ArtifactText.number(2.345));
        assertEquals("0", ArtifactText.number(0.0));
        assertEquals("0", ArtifactText.number(0.001));
    }

    @Test
    public void valuesCarryUnits() {
        assertEquals("+8%", ArtifactText.value(ArtifactStat.SPEED, 8, true));
        assertEquals("-5 кг", ArtifactText.value(ArtifactStat.CAPACITY, -5, true));
        assertEquals("-5 kg", ArtifactText.value(ArtifactStat.CAPACITY, -5, false));
        assertEquals("+0.15/с", ArtifactText.value(ArtifactStat.RADIATION_REMOVAL, 0.15, true));
        assertEquals("+0.15/s", ArtifactText.value(ArtifactStat.RADIATION_REMOVAL, 0.15, false));
        assertEquals("+150", ArtifactText.value(ArtifactStat.PROTECTION_THERMAL, 150, true));
        assertEquals("+25%", ArtifactText.value(ArtifactStat.BLEED_CHANCE, 25, true));
    }

    @Test
    public void everyStatHasLabelsInBothLanguages() {
        for (ArtifactStat stat : ArtifactStat.values()) {
            assertFalse(stat + " ru", ArtifactText.label(stat, true).equals(stat.getKey()));
            assertFalse(stat + " en", ArtifactText.label(stat, false).equals(stat.getKey()));
        }
    }

    @Test
    public void goodLinesComeFirstAndBleedingPlusIsBad() {
        ArtifactSpec porcupine = artifact("mod:porcupine", ArtifactStat.BLEED_CHANCE, 25, ArtifactStat.RADIATION_REMOVAL, 0.15);
        List<ArtifactText.Line> lines = ArtifactText.lines(porcupine, true);
        assertEquals(2, lines.size());
        assertEquals("Вывод радиации: +0.15/с", lines.get(0).getText());
        assertTrue(lines.get(0).isGood());
        assertEquals("Шанс кровотечения: +25%", lines.get(1).getText());
        assertFalse(lines.get(1).isGood());
    }

    @Test
    public void minusOnAGoodStatIsBad() {
        ArtifactSpec slug = artifact("mod:slug", ArtifactStat.PROTECTION_CHEMICAL, 150, ArtifactStat.SPEED, -5);
        List<ArtifactText.Line> lines = ArtifactText.lines(slug, false);
        assertEquals("Chemical protection: +150", lines.get(0).getText());
        assertEquals("Speed: -5%", lines.get(1).getText());
        assertFalse(lines.get(1).isGood());
    }

    @Test
    public void ruptureAndRadiationTexts() {
        ArtifactSpec dummy = artifact("mod:dummy", ArtifactStat.RUPTURE_RESIST, 8, ArtifactStat.RADIATION, 5);
        List<ArtifactText.Line> lines = ArtifactText.lines(dummy, true);
        assertEquals("Защита от разрыва: +8%", lines.get(0).getText());
        assertTrue(lines.get(0).isGood());
        assertEquals("Радиация: +5", lines.get(1).getText());
        assertFalse("radiation of the artifact itself is a minus", lines.get(1).isGood());
        List<ArtifactText.Line> en = ArtifactText.lines(dummy, false);
        assertEquals("Rupture protection: +8%", en.get(0).getText());
        assertEquals("Radiation: +5", en.get(1).getText());
    }
}
