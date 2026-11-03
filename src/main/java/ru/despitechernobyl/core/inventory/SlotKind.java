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
    DEVICE,
    /**
     * Ячейка контейнера артефактов: артефакт надевается сюда, только пока надет контейнер, и ячеек столько, сколько у контейнера
     * ({@link ru.despitechernobyl.core.artifact.ArtifactCatalog#containerSlots}). Стоит после рюкзака, чтобы при загрузке сохранения контейнер был надет раньше артефактов.
     */
    ARTIFACT
}
