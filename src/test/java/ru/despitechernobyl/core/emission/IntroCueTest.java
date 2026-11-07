package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import ru.despitechernobyl.core.emission.IntroCue.Decision;

public class IntroCueTest {

    private static final double INTRO = 25.7;

    @Test
    public void waitsWhileThereIsMoreTimeThanTheIntroLasts() {
        assertEquals(Decision.WAIT, IntroCue.decide(60.0, INTRO));
        assertEquals(Decision.WAIT, IntroCue.decide(INTRO + 1.0, INTRO));
    }

    @Test
    public void playsWhenTheRemainingTimeEqualsTheIntroLength() {
        assertEquals(Decision.PLAY, IntroCue.decide(INTRO, INTRO));
        assertEquals(Decision.PLAY, IntroCue.decide(INTRO + 0.04, INTRO)); // чуть раньше расчёта
        assertEquals(Decision.PLAY, IntroCue.decide(INTRO - 2.9, INTRO));  // зашли с небольшим опозданием
    }

    @Test
    public void skipsWhenTooLateOrNoFile() {
        assertEquals(Decision.SKIP, IntroCue.decide(INTRO - 3.5, INTRO));
        assertEquals(Decision.SKIP, IntroCue.decide(5.0, INTRO));
        assertEquals(Decision.SKIP, IntroCue.decide(40.0, -1.0));
        assertEquals(Decision.SKIP, IntroCue.decide(40.0, 0.0));
    }

    @Test
    public void shortWarningSkipsInsteadOfOverlappingTheWave() {
        // предупреждение 2 по настройкам короче вступления: сразу пропускаем, волна начнётся без нарастания
        assertEquals(Decision.SKIP, IntroCue.decide(10.0, INTRO));
    }
}
