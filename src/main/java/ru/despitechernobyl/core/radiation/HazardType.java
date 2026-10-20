package ru.despitechernobyl.core.radiation;

/** Виды опасностей Зоны. От каждой защищает свой рейтинг (костюм, модули). В игре работают радиация и химия (токсичные зоны, отравление). */
public enum HazardType {
    RADIATION,
    CHEMICAL,
    PSIONIC,
    THERMAL
}
