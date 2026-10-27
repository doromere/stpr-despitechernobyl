package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntitySteam;

/** Маркер аномалии «Пар» для строителей карты: ставится и настраивается как «Жарка» (невидим, радиус 1..8 по правому клику в творческом режиме). Аномалия своя: {@link TileEntitySteam}. */
public class BlockAnomalySteam extends BlockAnomalySpringboard {

    public BlockAnomalySteam() {
        super("anomaly_steam");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntitySteam();
    }
}
