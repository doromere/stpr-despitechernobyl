package ru.despitechernobyl.core.emission;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Часы выброса: в какой фазе мы сейчас и сколько осталось. Двигаются вперёд методом {@link #advance} и сообщают, что произошло
 * (началось предупреждение, пришёл удар и так далее). Одни и те же часы на сервере (правда) и в проверках; клиент получает от сервера
 * готовое состояние и сам только отсчитывает секунды.
 *
 * Порядок: покой, предупреждение 1, предупреждение 2, волна (стадия 1, 2, 3), конец и снова покой. В волне удары идут
 * каждые {@code pulseSeconds} от начала стадии; удар, попавший ровно на конец стадии, считается ударом этой стадии.
 * Это правила (ядро): без Minecraft.
 */
public final class EmissionClock {

    private static final double EPS = 1.0e-6;

    private final EmissionSettings settings;
    private EmissionPhase phase = EmissionPhase.CALM;
    /** Секунд с начала фазы (в волне: с начала стадии). */
    private double elapsed;
    /** Длина нынешнего покоя, секунд. */
    private double calmLength;
    /** Стадия волны 1..3 (вне волны 0). */
    private int stage;
    /** Сколько ударов уже было в нынешней стадии. */
    private int pulses;

    public EmissionClock(EmissionSettings settings, double calmLength) {
        this.settings = settings;
        this.calmLength = Math.max(0.0, calmLength);
    }

    public EmissionSettings getSettings() {
        return settings;
    }

    public EmissionPhase getPhase() {
        return phase;
    }

    /** Стадия волны 1..3, вне волны 0. */
    public int getStage() {
        return stage;
    }

    public double getElapsed() {
        return elapsed;
    }

    public double getCalmLength() {
        return calmLength;
    }

    public int getPulses() {
        return pulses;
    }

    /** Сколько секунд до начала следующей фазы (в волне: до конца всей волны). */
    public double secondsToNextPhase() {
        switch (phase) {
            case CALM:
                return Math.max(0.0, calmLength - elapsed);
            case WARNING_1:
                return Math.max(0.0, settings.getWarning1Seconds() - elapsed);
            case WARNING_2:
                return Math.max(0.0, settings.getWarning2Seconds() - elapsed);
            default: {
                double left = settings.stageSeconds(stage) - elapsed;
                for (int s = stage + 1; s <= EmissionSettings.STAGES; s++) {
                    left += settings.stageSeconds(s);
                }
                return Math.max(0.0, left);
            }
        }
    }

    /** Сколько секунд до следующего удара (только в волне, иначе -1). */
    public double secondsToNextPulse() {
        if (phase != EmissionPhase.WAVE || pulses >= settings.pulsesIn(stage)) {
            return -1.0;
        }
        return Math.max(0.0, (pulses + 1) * settings.getPulseSeconds() - elapsed);
    }

    /** Сколько секунд до начала предупреждения 1 (в покое; иначе 0). */
    public double secondsToWarning() {
        return phase == EmissionPhase.CALM ? Math.max(0.0, calmLength - elapsed) : 0.0;
    }

    /**
     * Двигает часы вперёд на {@code seconds}. Если за это время случилось несколько событий (например, большой шаг через
     * несколько границ), они вернутся по порядку. {@code random01} нужен, чтобы выбрать длину следующего покоя после конца.
     */
    public List<EmissionEvent> advance(double seconds, DoubleSupplier random01) {
        if (!(seconds > 0.0) || Double.isInfinite(seconds)) {
            return Collections.emptyList();
        }
        List<EmissionEvent> events = new ArrayList<>(2);
        double left = seconds;
        int guard = 0;
        while (left > 0.0 && guard++ < 10000) {
            double toBoundary = nextBoundary() - elapsed;
            if (toBoundary > left + EPS) {
                elapsed += left;
                break;
            }
            double step = Math.max(0.0, Math.min(left, toBoundary));
            elapsed += step;
            left -= step;
            fire(events, random01);
        }
        return events;
    }

    /** Секунда фазы, на которой что-то произойдёт: конец фазы или в волне ещё и очередной удар. */
    private double nextBoundary() {
        switch (phase) {
            case CALM:
                return calmLength;
            case WARNING_1:
                return settings.getWarning1Seconds();
            case WARNING_2:
                return settings.getWarning2Seconds();
            default: {
                double end = settings.stageSeconds(stage);
                if (pulses < settings.pulsesIn(stage)) {
                    return Math.min(end, (pulses + 1) * settings.getPulseSeconds());
                }
                return end;
            }
        }
    }

    private void fire(List<EmissionEvent> events, DoubleSupplier random01) {
        switch (phase) {
            case CALM:
                phase = EmissionPhase.WARNING_1;
                elapsed = 0.0;
                events.add(new EmissionEvent(EmissionEvent.Type.WARNING_1, 0));
                return;
            case WARNING_1:
                phase = EmissionPhase.WARNING_2;
                elapsed = 0.0;
                events.add(new EmissionEvent(EmissionEvent.Type.WARNING_2, 0));
                return;
            case WARNING_2:
                phase = EmissionPhase.WAVE;
                stage = 1;
                pulses = 0;
                elapsed = 0.0;
                events.add(new EmissionEvent(EmissionEvent.Type.WAVE_START, 1));
                return;
            default:
                break;
        }
        // волна: сначала удар (если пора), потом конец стадии (если пора)
        if (pulses < settings.pulsesIn(stage) && elapsed >= (pulses + 1) * settings.getPulseSeconds() - EPS) {
            pulses++;
            events.add(new EmissionEvent(EmissionEvent.Type.PULSE, stage));
        }
        if (elapsed >= settings.stageSeconds(stage) - EPS) {
            if (stage < EmissionSettings.STAGES) {
                stage++;
                pulses = 0;
                elapsed = 0.0;
                events.add(new EmissionEvent(EmissionEvent.Type.STAGE, stage));
            } else {
                events.add(new EmissionEvent(EmissionEvent.Type.END, 0));
                toCalm(random01 == null ? 0.5 : random01.getAsDouble());
            }
        }
    }

    private void toCalm(double random) {
        phase = EmissionPhase.CALM;
        stage = 0;
        pulses = 0;
        elapsed = 0.0;
        calmLength = settings.calmFor(random);
    }

    // ---- команды оператора и загрузка ----

    /** Сразу начать предупреждение 1. */
    public List<EmissionEvent> startWarning() {
        phase = EmissionPhase.WARNING_1;
        stage = 0;
        pulses = 0;
        elapsed = 0.0;
        return Collections.singletonList(new EmissionEvent(EmissionEvent.Type.WARNING_1, 0));
    }

    /** Сразу начать предупреждение 2. */
    public List<EmissionEvent> startWarning2() {
        phase = EmissionPhase.WARNING_2;
        stage = 0;
        pulses = 0;
        elapsed = 0.0;
        return Collections.singletonList(new EmissionEvent(EmissionEvent.Type.WARNING_2, 0));
    }

    /** Сразу начать волну с первой стадии. */
    public List<EmissionEvent> startWave() {
        phase = EmissionPhase.WAVE;
        stage = 1;
        pulses = 0;
        elapsed = 0.0;
        return Collections.singletonList(new EmissionEvent(EmissionEvent.Type.WAVE_START, 1));
    }

    /** Отменить выброс и вернуться в покой с новой длиной покоя (если выброс шёл, это событие END). */
    public List<EmissionEvent> stop(double random01) {
        boolean wasRunning = phase != EmissionPhase.CALM;
        toCalm(random01);
        return wasRunning ? Collections.singletonList(new EmissionEvent(EmissionEvent.Type.END, 0)) : Collections.<EmissionEvent>emptyList();
    }

    /** В покое: поставить, что до предупреждения 1 осталось {@code seconds}. Вне покоя ничего не делает. */
    public void setCalmRemaining(double seconds) {
        if (phase == EmissionPhase.CALM) {
            calmLength = elapsed + Math.max(0.0, seconds);
        }
    }

    /** Восстановление из сохранения: значения приводятся к допустимым. */
    public void restore(EmissionPhase restoredPhase, double restoredElapsed, double restoredCalmLength, int restoredStage, int restoredPulses) {
        phase = restoredPhase == null ? EmissionPhase.CALM : restoredPhase;
        calmLength = Math.max(0.0, restoredCalmLength);
        elapsed = Math.max(0.0, Double.isNaN(restoredElapsed) ? 0.0 : restoredElapsed);
        if (phase == EmissionPhase.WAVE) {
            stage = Math.max(1, Math.min(EmissionSettings.STAGES, restoredStage));
            pulses = Math.max(0, Math.min(settings.pulsesIn(stage), restoredPulses));
        } else {
            stage = 0;
            pulses = 0;
        }
    }
}
