package ru.despitechernobyl.core.emission;

/**
 * Что произошло за время, на которое подвинули часы выброса: сменилась фаза или стадия, либо пришёл удар.
 * Неизменяемый класс. Это правила (ядро): без Minecraft.
 */
public final class EmissionEvent {

    public enum Type {
        /** Началось предупреждение 1. */
        WARNING_1,
        /** Началось предупреждение 2. */
        WARNING_2,
        /** Началась волна (первая стадия). */
        WAVE_START,
        /** Началась следующая стадия волны (вторая или третья). */
        STAGE,
        /** Удар: все, кто на открытом месте, получают урон по стадии. */
        PULSE,
        /** Выброс закончился, начался покой. */
        END
    }

    private final Type type;
    private final int stage;

    public EmissionEvent(Type type, int stage) {
        this.type = type;
        this.stage = stage;
    }

    public Type getType() {
        return type;
    }

    /** Стадия волны 1..3 (для событий волны), иначе 0. */
    public int getStage() {
        return stage;
    }

    @Override
    public String toString() {
        return type + (stage > 0 ? "(" + stage + ")" : "");
    }
}
