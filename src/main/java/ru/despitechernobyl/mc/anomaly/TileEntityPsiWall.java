package ru.despitechernobyl.mc.anomaly;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import ru.despitechernobyl.core.anomaly.PsiWallRules;

/**
 * Маркер аномалии «Пси-искажение»: вертикальная длинная стена дрожащего воздуха для пси-зон. Работает только как атмосфера: ничего не делает с
 * игроками (урона и дозы нет), весь вид рисует клиент ({@code PsiWallRenderer}). Хранит ось (0 вдоль X, 1 вдоль Z) и высоту; длина берётся из «радиуса»
 * маркера ({@link PsiWallRules#length}).
 */
public class TileEntityPsiWall extends TileEntityAnomaly {

    private int axis;
    private int height = PsiWallRules.DEFAULT_HEIGHT;

    public TileEntityPsiWall() {
        radius = PsiWallRules.DEFAULT_RADIUS;
    }

    @Override
    public Kind getKind() {
        return Kind.PSI_WALL;
    }

    public int getAxis() {
        return axis;
    }

    /** Высота стены в блоках (из списка {@link PsiWallRules#HEIGHTS}). */
    public int getHeight() {
        return height;
    }

    public void setHeight(int newHeight) {
        height = PsiWallRules.clampHeight(newHeight);
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    public void setAxis(int newAxis) {
        axis = newAxis == 1 ? 1 : 0;
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    /** Ничего не делает: это атмосфера, а не ловушка (базовая аномалия подбрасывала бы всех подряд). */
    @Override
    public void update() {
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        axis = tag.getInteger("axis") == 1 ? 1 : 0;
        height = tag.hasKey("height") ? PsiWallRules.clampHeight(tag.getInteger("height")) : PsiWallRules.DEFAULT_HEIGHT;
        if (!tag.hasKey("radius")) {
            radius = PsiWallRules.DEFAULT_RADIUS;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("axis", axis);
        tag.setInteger("height", height);
        return tag;
    }

    /** Стена длинная: рисуется вне своего блока. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        double[] f = PsiWallRules.footprint(axis, pos.getX() + 0.5, pos.getZ() + 0.5, radius);
        return new AxisAlignedBB(f[0] - 1.0, pos.getY() - 1.0, f[1] - 1.0, f[2] + 1.0, pos.getY() + height + 1.0, f[3] + 1.0);
    }
}
