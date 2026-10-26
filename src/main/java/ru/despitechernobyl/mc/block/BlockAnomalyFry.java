package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityFry;

/** Маркер аномалии «Жарка» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику), аномалия своя: {@link TileEntityFry}. */
public class BlockAnomalyFry extends BlockAnomalySpringboard {

    public BlockAnomalyFry() {
        super("anomaly_fry");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityFry();
    }
}
