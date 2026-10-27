package ru.despitechernobyl.mc.anomaly;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Точка выхода пространственного пузыря: невидимый маркер (видно только строителю). Тот, кого унёс пузырь, появляется в центре блока и смотрит в
 * направлении {@link #getYaw()}. Выходов может быть сколько угодно, на один выход могут вести несколько пузырей. Сам ничего не делает.
 */
public class TileEntityBubbleExit extends TileEntityAnomaly {

    private float yaw;

    public TileEntityBubbleExit() {
        radius = 1;
    }

    @Override
    public Kind getKind() {
        return Kind.BUBBLE_EXIT;
    }

    /** Куда смотрит появившийся: градусы Minecraft (0 = на юг, +Z). */
    public float getYaw() {
        return yaw;
    }

    public void setYaw(float newYaw) {
        yaw = newYaw;
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    @Override
    public void update() {
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        yaw = tag.getFloat("yaw");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setFloat("yaw", yaw);
        return tag;
    }
}
