package ru.despitechernobyl.core.pda;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Тесты справочника ПДА (фильтрация и поиск) и расчёта помех для шейдера 3D-экрана. */
public class PdaGuideAndInterferenceTest {

    @Test
    public void guideCatalogFiltersByCategoryAndRussianQuery() {
        PdaGuideEntry e1 = new PdaGuideEntry(
                "controls", "ГАЙД #01", PdaGuideEntry.Category.SURVIVAL,
                "Основы управления", "1 мин", "Движение WASD и ПДА.", "",
                Collections.singletonList(new PdaGuideEntry.Section("1. КЛАВИШИ", Arrays.asList("W A S D — ходьба"), "")),
                "СОВЕТ", "Нажмите P для ПДА.");
        PdaGuideEntry e2 = new PdaGuideEntry(
                "rad", "ГАЙД #02", PdaGuideEntry.Category.ANOMALIES,
                "Радиация и пси-излучение", "3 мин", "Дозиметр и помехи.", "",
                Collections.<PdaGuideEntry.Section>emptyList(), "", "");
        PdaGuideCatalog cat = new PdaGuideCatalog(Arrays.asList(e1, e2));

        assertEquals(2, cat.filter(PdaGuideEntry.Category.ALL, "").size());
        assertEquals(1, cat.filter(PdaGuideEntry.Category.ANOMALIES, "").size());
        assertEquals("rad", cat.filter(PdaGuideEntry.Category.ANOMALIES, "").get(0).id);

        List<PdaGuideEntry> byText = cat.filter(PdaGuideEntry.Category.ALL, "wasd");
        assertEquals(1, byText.size());
        assertEquals("controls", byText.get(0).id);

        List<PdaGuideEntry> byBullet = cat.filter(PdaGuideEntry.Category.SURVIVAL, "ходьба");
        assertEquals(1, byBullet.size());
        assertEquals(0, cat.filter(PdaGuideEntry.Category.GEAR, "").size());
    }

    @Test
    public void interferenceRespondsToBootPsiRadiationAndEmission() {
        // Покой: чистый экран, нулевые помехи
        PdaInterference.State calm = PdaInterference.compute(1.0, 0.0, 0.0, false, false);
        assertEquals(0.0F, calm.staticNoise, 1e-5F);
        assertEquals(0.0F, calm.glitch, 1e-5F);
        assertEquals(0.0F, calm.bootFlash, 1e-5F);

        // Включение экрана: пик вспышки
        PdaInterference.State boot = PdaInterference.compute(0.28, 0.0, 0.0, false, false);
        assertTrue("Expected boot flash during screen power-on", boot.bootFlash > 0.9F);

        // Пси-зона: заметные помехи и глитч
        PdaInterference.State psi = PdaInterference.compute(1.0, 60.0, 0.0, false, false);
        assertTrue(psi.staticNoise > 0.5F);
        assertTrue(psi.glitch > 0.6F);

        // Волна выброса: максимальные помехи
        PdaInterference.State wave = PdaInterference.compute(1.0, 0.0, 0.0, true, false);
        assertTrue(wave.staticNoise >= 0.85F);
        assertTrue(wave.glitch >= 0.90F);
    }

    @Test
    public void signalMeterFluctuatesDropsOutAndReactsToHazards() {
        boolean sawHigh = false;
        boolean sawZero = false;
        for (int i = 0; i < 250; i++) {
            int bars = PdaSignalMeter.barsAt(i * 0.1, 0.0, 0.0, false);
            assertTrue("bars out of range: " + bars, bars >= 0 && bars <= 4);
            if (bars >= 3) {
                sawHigh = true;
            }
            if (bars == 0) {
                sawZero = true;
            }
        }
        assertTrue("Expected normal 3-4 signal bars", sawHigh);
        assertTrue("Expected brief periodic signal dropout to 0 bars", sawZero);

        // При выбросе сигнал максимум 1 полоска
        for (int i = 0; i < 50; i++) {
            int bars = PdaSignalMeter.barsAt(i * 0.2, 0.0, 0.0, true);
            assertTrue("During emission signal should stay <= 1", bars <= 1);
        }
    }
}
