package ru.despitechernobyl.mc.block;

import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityKissel;

/**
 * Маркер аномалии «Кисель» для строителей карты. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику). Два вида — два
 * блока: зелёный ({@code anomaly_kissel}) и бирюзовый ({@code anomaly_kissel_cyan}, бьёт сильнее). Аномалия своя: {@link TileEntityKissel}.
 */
public class BlockAnomalyKissel extends BlockAnomalySpringboard {

    private final boolean cyan;

    public BlockAnomalyKissel(boolean cyan) {
        super(cyan ? "anomaly_kissel_cyan" : "anomaly_kissel");
        this.cyan = cyan;
    }

    public boolean isCyan() {
        return cyan;
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityKissel(cyan);
    }
}
