package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;

/**
 * Выброс на клиенте: что прислал сервер (фаза, стадия, сколько секунд осталось, в укрытии ли игрок) и недавние события
 * (последний удар для вспышки, конец выброса для надписи). Только для показа: правду считает сервер.
 */
@SideOnly(Side.CLIENT)
public final class ClientEmissionState {

    private static volatile EmissionPhase phase = EmissionPhase.CALM;
    private static volatile int stage;
    private static volatile float seconds;
    private static volatile boolean covered = true;
    private static volatile long stateNanos;
    private static volatile long phaseSinceNanos;

    private static volatile long pulseNanos = -1L;
    private static volatile int pulseStage;
    private static volatile boolean pulseCovered;
    private static volatile long endNanos = -1L;
    private static volatile long announceNanos = -1L;
    private static volatile EmissionEvent.Type announceType = EmissionEvent.Type.END;
    private static volatile int announceStage;

    private ClientEmissionState() {
    }

    public static EmissionPhase getPhase() {
        return phase;
    }

    public static int getStage() {
        return stage;
    }

    public static boolean isCovered() {
        return covered;
    }

    /** Идёт ли выброс (не покой). */
    public static boolean isActive() {
        return phase != EmissionPhase.CALM;
    }

    /** Сколько секунд осталось до следующего этапа (до начала волны в предупреждениях, до конца волны в самой волне). */
    public static double secondsLeft() {
        double passed = (System.nanoTime() - stateNanos) / 1.0e9;
        return Math.max(0.0, seconds - passed);
    }

    /** Сколько секунд назад началась текущая фаза (для плавного появления надписи). */
    public static double phaseAge() {
        return (System.nanoTime() - phaseSinceNanos) / 1.0e9;
    }

    /** Секунд с последнего удара, или очень много, если ударов не было. */
    public static double secondsSincePulse() {
        long t = pulseNanos;
        return t < 0 ? 1.0e9 : (System.nanoTime() - t) / 1.0e9;
    }

    public static int getPulseStage() {
        return pulseStage;
    }

    public static boolean wasPulseCovered() {
        return pulseCovered;
    }

    /** Секунд с конца выброса (для надписи «выброс закончился»), или очень много. */
    public static double secondsSinceEnd() {
        long t = endNanos;
        return t < 0 ? 1.0e9 : (System.nanoTime() - t) / 1.0e9;
    }

    /** Секунд с последней крупной надписи по центру экрана (смена этапа), или очень много. */
    public static double secondsSinceAnnounce() {
        long t = announceNanos;
        return t < 0 ? 1.0e9 : (System.nanoTime() - t) / 1.0e9;
    }

    /** Какое событие объявлено крупной надписью (предупреждение, стадия, конец). */
    public static EmissionEvent.Type getAnnounceType() {
        return announceType;
    }

    public static int getAnnounceStage() {
        return announceStage;
    }

    public static void receiveState(final int newPhase, final int newStage, final float newSeconds, final boolean newCovered) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            EmissionPhase p = EmissionPhase.values()[Math.max(0, Math.min(EmissionPhase.values().length - 1, newPhase))];
            long now = System.nanoTime();
            if (p != phase) {
                phaseSinceNanos = now;
            }
            phase = p;
            stage = newStage;
            seconds = newSeconds;
            covered = newCovered;
            stateNanos = now;
        });
    }

    public static void receiveEvent(final int type, final int eventStage, final boolean eventCovered) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            EmissionEvent.Type t = EmissionEvent.Type.values()[Math.max(0, Math.min(EmissionEvent.Type.values().length - 1, type))];
            long now = System.nanoTime();
            if (t == EmissionEvent.Type.PULSE) {
                pulseNanos = now;
                pulseStage = eventStage;
                pulseCovered = eventCovered;
            } else {
                if (t == EmissionEvent.Type.END) {
                    endNanos = now;
                }
                announceNanos = now;
                announceType = t;
                announceStage = eventStage;
            }
        });
    }

    /** Сброс при выходе из мира. */
    public static void reset() {
        phase = EmissionPhase.CALM;
        stage = 0;
        pulseNanos = -1L;
        endNanos = -1L;
        announceNanos = -1L;
    }
}
