package ru.despitechernobyl.core.anomaly;

/**
 * Цикл «Жарки»: ждёт (IDLE), после срабатывания разогревается (CHARGING), потом столб пламени горит и бьёт огнём (ACTIVE), потом перезарядка
 * (COOLDOWN) и снова ожидание. Считает время в тиках. Без Minecraft (тесты {@code FryCycleTest}).
 */
public final class FryCycle {

    public enum Phase {
        IDLE, CHARGING, ACTIVE, COOLDOWN
    }

    public enum Event {
        NONE, ERUPT, END, READY
    }

    private Phase phase = Phase.IDLE;
    private int left;
    private int activeTicks = 1;
    private int cooldownTicks;
    private int elapsedActive;

    public Phase getPhase() {
        return phase;
    }

    public boolean isIdle() {
        return phase == Phase.IDLE;
    }

    public boolean isCharging() {
        return phase == Phase.CHARGING;
    }

    public boolean isActive() {
        return phase == Phase.ACTIVE;
    }

    /** Сколько тиков горит столб (0 в первый тик горения, дальше растёт); у остальных фаз 0. */
    public int activeElapsed() {
        return phase == Phase.ACTIVE ? elapsedActive : 0;
    }

    /** Запускает разогрев. false, если сейчас не ожидание. */
    public boolean trigger(int chargeTicks, int activeTicks, int cooldownTicks) {
        if (phase != Phase.IDLE) {
            return false;
        }
        phase = Phase.CHARGING;
        left = Math.max(1, chargeTicks);
        this.activeTicks = Math.max(1, activeTicks);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        elapsedActive = 0;
        return true;
    }

    /**
     * Проходит {@code ticks} тиков (по одному за вызов удобнее всего). ERUPT: разогрев закончился, столб вспыхнул (ровно один раз);
     * END: столб погас; READY: перезарядка закончилась. После ERUPT в тот же тик уже {@link #isActive()} и {@link #activeElapsed()} равно 0.
     */
    public Event tick(int ticks) {
        if (phase == Phase.IDLE || ticks <= 0) {
            return Event.NONE;
        }
        if (phase == Phase.ACTIVE) {
            elapsedActive += ticks;
        }
        left -= ticks;
        if (left > 0) {
            return Event.NONE;
        }
        switch (phase) {
            case CHARGING:
                phase = Phase.ACTIVE;
                left = activeTicks;
                elapsedActive = 0;
                return Event.ERUPT;
            case ACTIVE:
                if (cooldownTicks > 0) {
                    phase = Phase.COOLDOWN;
                    left = cooldownTicks;
                } else {
                    phase = Phase.IDLE;
                }
                return Event.END;
            default:
                phase = Phase.IDLE;
                return Event.READY;
        }
    }
}
