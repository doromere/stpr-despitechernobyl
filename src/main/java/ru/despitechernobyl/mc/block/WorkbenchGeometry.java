package ru.despitechernobyl.mc.block;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import ru.despitechernobyl.core.props.BlockBoxes;

/**
 * Размеры и положение двойного блока «Верстак» (стол длиной около полутора блоков). Модель лежит в полосе из двух клеток: главная клетка
 * и клетка-вторая половина справа (в модели без поворота это +X). Все числа посчитал конвертер (tools/glb_to_block_model.py --scene
 * --width-blocks 2 --scale 0.95): стол занимает x от 0.228 до 1.772 и z от 0.009 до 0.991.
 */
final class WorkbenchGeometry {

    /** Высота столешницы с запасом: по ней идут столкновения (игрок упирается в стол, но может запрыгнуть). */
    private static final double TABLE_TOP = 0.85;
    /** Высота выделения: до верха клетки, чтобы можно было навести на приборы на столе. */
    private static final double SELECT_TOP = 1.0;

    private static final double[] MASTER_BOX = {0.228, 0.0, 0.009, 1.0, 1.0, 0.991};
    private static final double[] PART_BOX = {0.0, 0.0, 0.009, 0.772, 1.0, 0.991};

    private WorkbenchGeometry() {
    }

    /** Сколько четвертей оборота у модели для стороны, куда она смотрит (так задано в blockstate: юг без поворота, запад 90, север 180, восток 270). */
    static int quarterTurns(EnumFacing facing) {
        switch (facing) {
            case WEST:
                return 1;
            case NORTH:
                return 2;
            case EAST:
                return 3;
            default:
                return 0;
        }
    }

    /** Где стоит вторая половина относительно главной клетки. */
    static BlockPos partPos(BlockPos masterPos, EnumFacing facing) {
        int[] o = BlockBoxes.partOffset(quarterTurns(facing));
        return masterPos.add(o[0], 0, o[1]);
    }

    /** Где стоит главная клетка относительно второй половины. */
    static BlockPos masterPos(BlockPos partPos, EnumFacing facing) {
        int[] o = BlockBoxes.partOffset(quarterTurns(facing));
        return partPos.add(-o[0], 0, -o[1]);
    }

    static AxisAlignedBB selection(boolean master, EnumFacing facing) {
        return box(master ? MASTER_BOX : PART_BOX, facing, SELECT_TOP);
    }

    static AxisAlignedBB collision(boolean master, EnumFacing facing) {
        return box(master ? MASTER_BOX : PART_BOX, facing, TABLE_TOP);
    }

    private static AxisAlignedBB box(double[] base, EnumFacing facing, double top) {
        double[] b = base.clone();
        b[4] = top;
        double[] r = BlockBoxes.rotateY(b, quarterTurns(facing));
        return new AxisAlignedBB(r[0], r[1], r[2], r[3], r[4], r[5]);
    }
}
