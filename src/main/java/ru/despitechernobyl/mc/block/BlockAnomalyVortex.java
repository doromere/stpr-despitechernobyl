package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityVortex;

/** Маркер аномалии «Воронка» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику), аномалия своя: {@link TileEntityVortex}. */
public class BlockAnomalyVortex extends BlockAnomalySpringboard {

    public BlockAnomalyVortex() {
        super("anomaly_vortex");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityVortex();
    }
}
