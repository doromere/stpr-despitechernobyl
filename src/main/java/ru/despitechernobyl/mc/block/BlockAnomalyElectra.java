package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityElectra;

/** Маркер аномалии «Электра» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику), аномалия своя: {@link TileEntityElectra}. */
public class BlockAnomalyElectra extends BlockAnomalySpringboard {

    public BlockAnomalyElectra() {
        super("anomaly_electra");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityElectra();
    }
}
