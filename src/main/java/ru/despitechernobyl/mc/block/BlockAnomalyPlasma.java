package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityPlasma;

/**
 * Маркер аномалии «Плазма» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику в творческом режиме);
 * аномалия своя: {@link TileEntityPlasma}. Шар парит над землёй над маркером.
 */
public class BlockAnomalyPlasma extends BlockAnomalySpringboard {

    public BlockAnomalyPlasma() {
        super("anomaly_plasma");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityPlasma();
    }
}
