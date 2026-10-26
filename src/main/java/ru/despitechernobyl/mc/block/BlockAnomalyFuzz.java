package ru.despitechernobyl.mc.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityFuzz;

/**
 * Маркер аномалии «Жгучий пух» для строителей карты. Ставится на потолок: нужно нажать на нижнюю грань блока перекрытия, маркер встанет в воздух под ним,
 * и пух повиснет от верхней грани маркера вниз до пола. Поведение блока как у трамплина (невидим, радиус 1..8 по правому клику в творческом режиме,
 * новый маркер узкий: радиус 1), но рамка выделения у верхней половины блока (у потолка), куда и надо целиться. Аномалия своя: {@link TileEntityFuzz}.
 */
public class BlockAnomalyFuzz extends BlockAnomalySpringboard {

    private static final AxisAlignedBB SELECTION = new AxisAlignedBB(0.25, 0.5, 0.25, 0.75, 1.0, 0.75);

    public BlockAnomalyFuzz() {
        super("anomaly_fuzz");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityFuzz();
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SELECTION;
    }
}
