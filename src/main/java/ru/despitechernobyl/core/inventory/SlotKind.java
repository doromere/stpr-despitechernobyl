package ru.despitechernobyl.core.inventory;

/** Виды слотов экипировки. Сколько слотов каждого вида, решает {@link EquipmentLoadout}. */
public enum SlotKind {
    DETECTOR,
    NIGHT_VISION,
    KNIFE,
    PRIMARY_WEAPON,
    SIDEARM,
    ARMOR,
    BACKPACK,
    /** Контейнер артефактов (пристёгивается к рюкзаку): артефакты внутри дают свойства. */
    ARTIFACT_CONTAINER,
    GRENADE,
    /** Приборы и улучшения: бронеплита, титановая сетка и т.п. */
    DEVICE
}
