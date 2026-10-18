package ru.despitechernobyl.core.radiation;

/** Виды опасностей Зоны. От каждой защищает свой рейтинг (костюм, модули). Сейчас в игре работает только радиация. */
public enum HazardType {
    RADIATION,
    CHEMICAL,
    PSIONIC,
    THERMAL
}
