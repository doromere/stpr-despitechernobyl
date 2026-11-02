package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;

/**
 * Выброс на клиенте: что прислал сервер (фаза, стадия, в укрытии ли игрок) и недавний удар (для вспышки и тряски). Только для показа:
 * правду считает сервер. Сообщения о выбросе показывает окно сообщений ({@link EmissionNotifications}): по событиям сервера, а если
 * игрок зашёл посреди выброса (событий он не видел), по присланному состоянию. Пока идёт стадия, окно держится всю её длину, а если
 * игрок перебежал под крышу или вышел из-под неё, текст в нём меняется на месте.
 */
@SideOnly(Side.CLIENT)
public final class ClientEmissionState {

    private static volatile EmissionPhase phase = EmissionPhase.CALM;
    private static volatile int stage;
    private static volatile float seconds;
    private static volatile boolean covered = true;
    private static volatile long stateNanos;

    private static volatile long pulseNanos = -1L;
    private static volatile int pulseStage;
    private static volatile boolean pulseCovered;

    /** Какое сообщение сейчас показано (фаза и стадия), чтобы не показывать одно и то же дважды. -1: никакого. */
    private static int noteKey = -1;
    private static EmissionEvent.Type noteType = EmissionEvent.Type.END;
    private static int noteStage;
    private static boolean noteCovered = true;
    private static long noteEndNanos;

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

    private static int keyOf(EmissionPhase p, int s) {
        return p.ordinal() * 10 + (p == EmissionPhase.WAVE ? Math.max(1, s) : 0);
    }

    public static void receiveState(final int newPhase, final int newStage, final float newSeconds, final boolean newCovered) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            EmissionPhase p = EmissionPhase.values()[Math.max(0, Math.min(EmissionPhase.values().length - 1, newPhase))];
            long now = System.nanoTime();
            phase = p;
            stage = newStage;
            seconds = newSeconds;
            covered = newCovered;
            stateNanos = now;
            if (p == EmissionPhase.CALM) {
                return;
            }
            int key = keyOf(p, newStage);
            if (key != noteKey) { // зашли посреди выброса или событие потерялось: показываем сообщение по состоянию
                EmissionEvent.Type type = p == EmissionPhase.WARNING_1 ? EmissionEvent.Type.WARNING_1
                        : p == EmissionPhase.WARNING_2 ? EmissionEvent.Type.WARNING_2 : EmissionEvent.Type.STAGE;
                note(type, newStage, newCovered, newSeconds);
            } else if (p == EmissionPhase.WAVE && newCovered != noteCovered) { // перебежал под крышу или вышел: меняем текст в том же окне
                note(noteType, noteStage, newCovered, Math.max(1.0, (noteEndNanos - now) / 1.0e9));
            }
        });
    }

    public static void receiveEvent(final int type, final int eventStage, final boolean eventCovered, final float eventSeconds) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            EmissionEvent.Type t = EmissionEvent.Type.values()[Math.max(0, Math.min(EmissionEvent.Type.values().length - 1, type))];
            long now = System.nanoTime();
            EmissionSounds.onEvent(t, eventStage, eventCovered);
            if (t == EmissionEvent.Type.PULSE) {
                EmissionStorm.burst(eventStage);
                pulseNanos = now;
                pulseStage = eventStage;
                pulseCovered = eventCovered;
            } else {
                note(t, eventStage, eventCovered, eventSeconds);
                if (t == EmissionEvent.Type.END) {
                    noteKey = keyOf(EmissionPhase.CALM, 0);
                }
            }
        });
    }

    /** Показывает (или обновляет на месте) окно сообщения о выбросе и запоминает, какое сейчас показано. */
    private static void note(EmissionEvent.Type type, int eventStage, boolean eventCovered, double lifetimeSeconds) {
        long now = System.nanoTime();
        noteType = type;
        noteStage = eventStage;
        noteCovered = eventCovered;
        noteEndNanos = now + (long) (Math.max(1.0, lifetimeSeconds) * 1.0e9);
        switch (type) {
            case WARNING_1:
                noteKey = keyOf(EmissionPhase.WARNING_1, 0);
                break;
            case WARNING_2:
                noteKey = keyOf(EmissionPhase.WARNING_2, 0);
                break;
            case WAVE_START:
            case STAGE:
                noteKey = keyOf(EmissionPhase.WAVE, eventStage);
                break;
            default:
                break;
        }
        EmissionNotifications.announce(type, eventStage, eventCovered, lifetimeSeconds);
    }

    /** Сброс при выходе из мира. */
    public static void reset() {
        phase = EmissionPhase.CALM;
        stage = 0;
        pulseNanos = -1L;
        noteKey = -1;
    }
}
