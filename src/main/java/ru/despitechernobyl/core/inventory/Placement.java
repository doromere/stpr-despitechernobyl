package ru.despitechernobyl.core.inventory;

/** Найденное место для предмета: левый верхний угол и поворот. */
public final class Placement {

    public final int x;
    public final int y;
    public final boolean rotated;

    public Placement(int x, int y, boolean rotated) {
        this.x = x;
        this.y = y;
        this.rotated = rotated;
    }
}
