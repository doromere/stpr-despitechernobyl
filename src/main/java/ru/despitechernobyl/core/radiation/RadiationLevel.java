package ru.despitechernobyl.core.radiation;

/**
 * Уровень лучевой болезни. Определяется дозой игрока: чем выше доза, тем хуже самочувствие.
 * Пороги лежат в {@link RadiationSettings}, а не здесь, чтобы баланс менять без правки правил.
 */
public enum RadiationLevel {
    NONE,
    LOW,
    MEDIUM,
    HIGH,
    LETHAL
}
