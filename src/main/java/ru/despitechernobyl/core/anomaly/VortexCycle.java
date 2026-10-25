package ru.despitechernobyl.core.anomaly;

/**
 * Цикл работы воронки: ждёт (IDLE), после срабатывания заряжается и тянет (CHARGING), в конце разряжается, потом перезаряжается (COOLDOWN)
 * и снова ждёт. Считает время в тиках. Это правила (ядро): без Minecraft.
 */
public final class VortexCycle {

    public enum Phase {
        IDLE, CHARGING, COOLDOWN
    }

    public enum Event {
        NONE, DISCHARGE, READY
    }

    private Phase phase = Phase.IDLE;
    private int left;
    private int total = 1;
    private int cooldownTicks;

    public Phase getPhase() {
        return phase;
    }

    public boolean isIdle() {
        return phase == Phase.IDLE;
    }

    public boolean isCharging() {
        return phase == Phase.CHARGING;
    }

    /** Запускает зарядку. false, если воронка сейчас не ждёт (уже заряжается или перезаряжается). */
    public boolean trigger(int chargeTicks, int cooldownTicks) {
        if (phase != Phase.IDLE) {
            return false;
        }
        phase = Phase.CHARGING;
        total = Math.max(1, chargeTicks);
        left = total;
        this.cooldownTicks = Math.max(0, cooldownTicks);
        return true;
    }

    /** Доля зарядки 0..1 (во время зарядки растёт, иначе 0). */
    public double progress() {
        return phase == Phase.CHARGING ? 1.0 - (double) left / total : 0.0;
    }

    /** Проходит {@code ticks} тиков. DISCHARGE, когда зарядка закончилась (ровно один раз); READY, когда перезарядка закончилась. */
    public Event tick(int ticks) {
        if (phase == Phase.IDLE || ticks <= 0) {
            return Event.NONE;
        }
        left -= ticks;
        if (left > 0) {
            return Event.NONE;
        }
        if (phase == Phase.CHARGING) {
            if (cooldownTicks > 0) {
                phase = Phase.COOLDOWN;
                left = cooldownTicks;
            } else {
                phase = Phase.IDLE;
            }
            return Event.DISCHARGE;
        }
        phase = Phase.IDLE;
        return Event.READY;
    }
}
