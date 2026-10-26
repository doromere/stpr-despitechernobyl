package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityWhirl;

/** Маркер аномалии «Карусель» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику), аномалия своя: {@link TileEntityWhirl}. */
public class BlockAnomalyWhirl extends BlockAnomalySpringboard {

    public BlockAnomalyWhirl() {
        super("anomaly_whirl");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityWhirl();
    }
}
