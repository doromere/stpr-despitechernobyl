package ru.despitechernobyl.mc.radiation;

import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import ru.despitechernobyl.core.radiation.HazardLevels;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationZone;

/**
 * Данные маркера зоны радиации: радиус и уровень (1..5). Хранится в блоке, поэтому зоны сохраняются вместе с картой
 * и их видно и можно менять при строительстве. Клиенту данные передаются, чтобы нарисовать сферу.
 */
public class TileEntityRadiationZone extends TileEntity {

    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = (int) RadiationZone.MAX_RADIUS;

    private int radius = 10;
    private int level = 1;
    private HazardType hazard = HazardType.RADIATION; // вид заражения: радиация или химия (токсичная зона)
    private RadiationZone zone; // готовый объект для расчётов, сбрасывается при изменении

    public int getRadius() {
        return radius;
    }

    public int getLevel() {
        return level;
    }

    /** Вид заражения зоны: {@link HazardType#RADIATION} (по умолчанию) или {@link HazardType#CHEMICAL} (токсичная зона). */
    public HazardType getHazard() {
        return hazard;
    }

    /** Новые значения (обрезаются до допустимых). Вид зоны не меняется. */
    public void configure(int newRadius, int newLevel) {
        configure(newRadius, newLevel, hazard);
    }

    /** Новые значения и вид зоны (допустимы радиация и химия, остальное считается радиацией). Только на сервере: дальше блок сам отправит их клиентам. */
    public void configure(int newRadius, int newLevel, HazardType newHazard) {
        radius = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, newRadius));
        level = HazardLevels.clamp(newLevel);
        hazard = newHazard == HazardType.CHEMICAL ? HazardType.CHEMICAL : HazardType.RADIATION;
        zone = null;
        markDirty();
        if (world != null && !world.isRemote) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    /** Зона для расчётов: центр в середине блока. */
    public RadiationZone getZone() {
        if (zone == null) {
            zone = new RadiationZone(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, radius, level);
        }
        return zone;
    }

    @Override
    public void onLoad() {
        RadiationZoneRegistry.register(this);
    }

    @Override
    public void onChunkUnload() {
        RadiationZoneRegistry.unregister(this);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        RadiationZoneRegistry.unregister(this);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        radius = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, tag.hasKey("radius") ? tag.getInteger("radius") : 10));
        level = HazardLevels.clamp(tag.hasKey("level") ? tag.getInteger("level") : 1);
        hazard = "CHEMICAL".equals(tag.getString("hazard")) ? HazardType.CHEMICAL : HazardType.RADIATION; // нет записи (старые карты): радиация
        zone = null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("radius", radius);
        tag.setInteger("level", level);
        tag.setString("hazard", hazard.name());
        return tag;
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readFromNBT(packet.getNbtCompound());
    }
}
