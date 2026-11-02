package ru.despitechernobyl.core.emission;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class EmissionClockTest {

    private static final EmissionSettings S = EmissionSettings.defaults();

    private static EmissionClock clock(double calmSeconds) {
        return new EmissionClock(S, calmSeconds);
    }

    private static String names(List<EmissionEvent> events) {
        StringBuilder sb = new StringBuilder();
        for (EmissionEvent e : events) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(e);
        }
        return sb.toString();
    }

    @Test
    public void calmThenFirstWarningAtTheRightMoment() {
        EmissionClock c = clock(100.0);
        assertEquals(EmissionPhase.CALM, c.getPhase());
        assertTrue(c.advance(99.0, () -> 0.5).isEmpty());
        assertEquals(1.0, c.secondsToWarning(), 1e-9);
        assertEquals("WARNING_1", names(c.advance(1.0, () -> 0.5)));
        assertEquals(EmissionPhase.WARNING_1, c.getPhase());
        assertEquals(S.getWarning1Seconds(), c.secondsToNextPhase(), 1e-9);
    }

    @Test
    public void bigStepGivesAllEventsInOrder() {
        EmissionClock c = clock(10.0);
        List<EmissionEvent> events = c.advance(10.0 + S.getWarning1Seconds() + S.getWarning2Seconds() + 40.0, () -> 0.5);
        // 40 секунд волны: удары стадии 1 каждые 15 секунд (15 и 30)
        assertEquals("WARNING_1 WARNING_2 WAVE_START(1) PULSE(1) PULSE(1)", names(events));
        assertEquals(EmissionPhase.WAVE, c.getPhase());
        assertEquals(1, c.getStage());
    }

    @Test
    public void waveHasThreeStagesWithTenPulsesAndEndsInCalm() {
        EmissionClock c = clock(0.0);
        List<EmissionEvent> all = new ArrayList<>();
        all.addAll(c.advance(1.0e-3, () -> 0.0)); // покой нулевой длины: сразу предупреждение 1
        all.addAll(c.advance(S.getWarning1Seconds() + S.getWarning2Seconds() + S.waveSeconds() + 5.0, () -> 1.0));
        assertEquals("WARNING_1 WARNING_2 WAVE_START(1)"
                + " PULSE(1) PULSE(1) PULSE(1) STAGE(2)"
                + " PULSE(2) PULSE(2) PULSE(2) STAGE(3)"
                + " PULSE(3) PULSE(3) PULSE(3) PULSE(3) END", names(all));
        assertEquals(EmissionPhase.CALM, c.getPhase());
        assertEquals(S.getCalmMaxSeconds(), c.getCalmLength(), 1e-9); // random01 = 1: самый длинный покой
        assertEquals(10, count(all, EmissionEvent.Type.PULSE));
        assertEquals(0, c.getStage());
    }

    @Test
    public void smallStepsGiveTheSameEventsAsOneBigStep() {
        EmissionClock fine = clock(1.0);
        EmissionClock big = clock(1.0);
        double total = 1.0 + S.getWarning1Seconds() + S.getWarning2Seconds() + S.waveSeconds() + 1.0;
        List<EmissionEvent> a = new ArrayList<>();
        for (int i = 0; i < (int) Math.round(total * 20); i++) { // тики по 0.05 с, как в игре
            a.addAll(fine.advance(0.05, () -> 0.5));
        }
        List<EmissionEvent> b = big.advance(total, () -> 0.5);
        assertEquals(names(b), names(a));
        assertEquals(EmissionPhase.CALM, fine.getPhase());
    }

    @Test
    public void secondsToNextPhaseAndPulseInTheWave() {
        EmissionClock c = clock(0.0);
        c.startWave();
        assertEquals(S.waveSeconds(), c.secondsToNextPhase(), 1e-9);
        assertEquals(15.0, c.secondsToNextPulse(), 1e-9);
        c.advance(20.0, () -> 0.5);
        assertEquals(S.waveSeconds() - 20.0, c.secondsToNextPhase(), 1e-9);
        assertEquals(10.0, c.secondsToNextPulse(), 1e-9);
        c.advance(25.0, () -> 0.5); // 45 с: конец стадии 1, удар на самой границе уже был
        assertEquals(2, c.getStage());
        assertEquals(15.0, c.secondsToNextPulse(), 1e-9);
    }

    @Test
    public void operatorCommandsJumpBetweenPhases() {
        EmissionClock c = clock(1000.0);
        assertEquals("WARNING_1", names(c.startWarning()));
        assertEquals(EmissionPhase.WARNING_1, c.getPhase());
        assertEquals("WARNING_2", names(c.startWarning2()));
        assertEquals("WAVE_START(1)", names(c.startWave()));
        assertEquals(1, c.getStage());
        assertEquals("END", names(c.stop(0.0)));
        assertEquals(EmissionPhase.CALM, c.getPhase());
        assertEquals(S.getCalmMinSeconds(), c.getCalmLength(), 1e-9);
        assertTrue(c.stop(0.5).isEmpty()); // в покое остановка ничего не говорит
    }

    @Test
    public void setCalmRemainingOnlyWorksInCalm() {
        EmissionClock c = clock(1000.0);
        c.advance(100.0, () -> 0.5);
        c.setCalmRemaining(30.0);
        assertEquals(30.0, c.secondsToWarning(), 1e-9);
        c.startWarning();
        c.setCalmRemaining(5.0);
        assertEquals(EmissionPhase.WARNING_1, c.getPhase());
    }

    @Test
    public void restoreClampsEverythingToValidValues() {
        EmissionClock c = clock(0.0);
        c.restore(EmissionPhase.WAVE, 12.0, 500.0, 7, 99);
        assertEquals(EmissionPhase.WAVE, c.getPhase());
        assertEquals(3, c.getStage());
        assertEquals(S.pulsesIn(3), c.getPulses());
        c.restore(EmissionPhase.WARNING_2, Double.NaN, -5.0, 2, 3);
        assertEquals(0, c.getStage());
        assertEquals(0.0, c.getElapsed(), 1e-12);
        assertEquals(0.0, c.getCalmLength(), 1e-12);
        c.restore(null, 1.0, 10.0, 0, 0);
        assertEquals(EmissionPhase.CALM, c.getPhase());
    }

    @Test
    public void badSettingsAreRejected() {
        try {
            new EmissionSettings(10, 5, 1, 1, new double[] {1, 1, 1}, 1, 1, 1, 1);
            org.junit.Assert.fail("максимум покоя меньше минимума");
        } catch (IllegalArgumentException expected) {
            // ожидаемо
        }
        try {
            new EmissionSettings(1, 2, 1, 1, new double[] {1, 0, 1}, 1, 1, 1, 1);
            org.junit.Assert.fail("нулевая стадия");
        } catch (IllegalArgumentException expected) {
            // ожидаемо
        }
        try {
            new EmissionSettings(1, 2, 1, 1, new double[] {1, 1, 1}, 0, 1, 1, 1);
            org.junit.Assert.fail("нулевой интервал ударов");
        } catch (IllegalArgumentException expected) {
            // ожидаемо
        }
    }

    @Test
    public void defaultsMatchWhatTheAuthorAsked() {
        assertEquals(3 * 3600.0, (S.getCalmMinSeconds() + S.getCalmMaxSeconds()) / 2.0, 1e-9); // покой примерно три часа
        assertEquals(3, EmissionSettings.STAGES);
        assertEquals(150.0, S.waveSeconds(), 1e-9);
        assertEquals(3, S.pulsesIn(1));
        assertEquals(3, S.pulsesIn(2));
        assertEquals(4, S.pulsesIn(3));
    }

    private static int count(List<EmissionEvent> events, EmissionEvent.Type type) {
        int n = 0;
        for (EmissionEvent e : events) {
            if (e.getType() == type) {
                n++;
            }
        }
        return n;
    }
}
