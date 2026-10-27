package ru.despitechernobyl.mc.anomaly;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.PendulumRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Маятник»: прямая полоса (коридор, мост) и волна, которая качается по ней туда-обратно ({@link PendulumRules}). Кто окажется под
 * волной, получает удар ({@code pendulumDamage}, броня не спасает) и отбрасывание вдоль движения волны; у концов волна почти стоит, поэтому там
 * безопасное окно. Положение волны считается по времени мира (и сервером, и клиентом), отдельных сообщений о движении нет: клиенту передаётся
 * только вспышка при ударе. Хранит ось (0 вдоль X, 1 вдоль Z) и ширину полосы; длина берётся из «радиуса» маркера. Расчёт идёт на сервере.
 */
public class TileEntityPendulum extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «сбит волной маятника». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_pendulum").setDamageBypassesArmor();

    private static final String HIT_TAG = "dcPendulumUntil";

    private int axis;
    private int width = PendulumRules.DEFAULT_WIDTH;

    public TileEntityPendulum() {
        radius = PendulumRules.DEFAULT_RADIUS;
    }

    @Override
    public Kind getKind() {
        return Kind.PENDULUM;
    }

    public int getAxis() {
        return axis;
    }

    public int getWidth() {
        return width;
    }

    public void setAxis(int newAxis) {
        axis = newAxis == 1 ? 1 : 0;
        sync();
    }

    public void setWidth(int newWidth) {
        width = PendulumRules.clampWidth(newWidth);
        sync();
    }

    private void sync() {
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    /** Время для волны, секунд: по времени мира, поэтому сервер и клиент видят волну в одном месте. */
    public static double waveTime(long worldTime, double partialTicks) {
        return (worldTime + partialTicks) / 20.0;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || (world.getTotalWorldTime() & 1L) != 0L) {
            return;
        }
        double length = PendulumRules.length(radius);
        double period = GameplayConfig.anomaly.pendulumPeriodSeconds;
        double time = waveTime(world.getTotalWorldTime(), 0.0);
        double wavePos = PendulumRules.wavePosition(length, period, time, 0.0);
        double velocity = PendulumRules.waveVelocity(length, period, time, 0.0);
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double[] f = PendulumRules.footprint(axis, cx, cz, radius, width);
        AxisAlignedBB box = new AxisAlignedBB(f[0] - 1.0, pos.getY() - PendulumRules.ZONE_DEPTH - 0.5, f[1] - 1.0, f[2] + 1.0,
                pos.getY() + PendulumRules.ZONE_HEIGHT + 0.5, f[3] + 1.0);
        boolean any = false;
        for (EntityLivingBase entity : world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (!canAffect(entity) || entity.getEntityData().getLong(HIT_TAG) > world.getTotalWorldTime()) {
                continue;
            }
            double ex = entity.posX - cx;
            double ez = entity.posZ - cz;
            double along = (axis == 0 ? ex : ez) + length * 0.5;
            double across = axis == 0 ? ez : ex;
            double dy = entity.posY + entity.height * 0.5 - pos.getY();
            if (!PendulumRules.hits(along, across, dy, entity.width * 0.5, length, width, wavePos)) {
                continue;
            }
            any = true;
            entity.getEntityData().setLong(HIT_TAG, world.getTotalWorldTime() + PendulumRules.HIT_COOLDOWN_TICKS);
            hit(entity, velocity);
        }
        if (any) {
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.PENDULUM_HIT),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, pos.getY(), cz, 96.0));
        }
    }

    /** Удар волны: урон и отбрасывание в сторону, куда сейчас идёт волна (на самом конце, где она стоит, отбрасывает к середине полосы). */
    private void hit(EntityLivingBase entity, double velocity) {
        if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
            return;
        }
        double dir = Math.abs(velocity) < 0.05 ? 0.0 : Math.signum(velocity);
        if (dir == 0.0) {
            double along = (axis == 0 ? entity.posX - (pos.getX() + 0.5) : entity.posZ - (pos.getZ() + 0.5));
            dir = along > 0.0 ? -1.0 : 1.0;
        }
        double knock = GameplayConfig.anomaly.pendulumKnock * 0.5;
        if (knock > 0.0) {
            entity.motionX += axis == 0 ? dir * knock : 0.0;
            entity.motionZ += axis == 1 ? dir * knock : 0.0;
            entity.motionY = Math.max(entity.motionY, 0.3);
            entity.velocityChanged = true;
            entity.onGround = false;
        }
        float damage = (float) GameplayConfig.anomaly.pendulumDamage;
        if (damage > 0.0F) {
            entity.hurtResistantTime = 0;
            entity.attackEntityFrom(SOURCE, damage);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        axis = tag.getInteger("axis") == 1 ? 1 : 0;
        width = tag.hasKey("width") ? PendulumRules.clampWidth(tag.getInteger("width")) : PendulumRules.DEFAULT_WIDTH;
        if (!tag.hasKey("radius")) {
            radius = PendulumRules.DEFAULT_RADIUS;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("axis", axis);
        tag.setInteger("width", width);
        return tag;
    }

    /** Полоса длинная: рисуется вне своего блока. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        double[] f = PendulumRules.footprint(axis, pos.getX() + 0.5, pos.getZ() + 0.5, radius, width);
        return new AxisAlignedBB(f[0] - 2.0, pos.getY() - 1.0, f[1] - 2.0, f[2] + 2.0, pos.getY() + PendulumRules.ZONE_HEIGHT + 1.0, f[3] + 2.0);
    }
}
