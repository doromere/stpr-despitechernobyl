package ru.despitechernobyl.core.radiation;

/** Виды опасностей Зоны. От каждой защищает свой рейтинг (костюм, модули). В игре работают радиация, химия (токсичные зоны), пси и электричество (аномалия «Электра»). */
public enum HazardType {
    RADIATION,
    CHEMICAL,
    PSIONIC,
    THERMAL,
    ELECTRIC
}
