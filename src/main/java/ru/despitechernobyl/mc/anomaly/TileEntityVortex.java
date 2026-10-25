package ru.despitechernobyl.mc.anomaly;

import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.VortexCycle;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Воронка» (гравитационная, по мотивам S.T.A.L.K.E.R.). Ждёт, пока в зону войдёт живое существо, предмет или брошенный болт;
 * потом заряжается (около 2.5 секунд), всё это время втягивает к центру всё в радиусе втягивания (с закруткой), а в конце разряжается:
 * то, что оказалось в ядре, сжимается и разрывается (игрок упрощённо может выжить, мобы погибают). Дальше перезарядка и снова ожидание.
 * Правила и числа: {@link VortexRules}, {@link VortexCycle}; настройки: раздел anomaly в gameplay.cfg. Расчёт идёт на сервере каждый тик.
 */
public class TileEntityVortex extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «разорван воронкой». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_vortex").setDamageBypassesArmor();

    private final VortexCycle cycle = new VortexCycle();

    @Override
    public Kind getKind() {
        return Kind.VORTEX;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        double pullRadius = VortexRules.pullRadius(radius, GameplayConfig.anomaly.vortexPullRadiusScale);
        if (cycle.isIdle()) {
            if ((world.getTotalWorldTime() & 1L) != 0L || !somethingInTrigger(cx, cy, cz)) {
                return;
            }
            cycle.trigger(VortexRules.ticks(GameplayConfig.anomaly.vortexChargeSeconds), VortexRules.ticks(GameplayConfig.anomaly.vortexCooldownSeconds));
            sendEvent(PacketAnomalyTrigger.VORTEX_CHARGE, cx, cy, cz);
            return;
        }
        if (cycle.isCharging()) {
            pullEntities(cx, cy, cz, pullRadius, cycle.progress());
        }
        VortexCycle.Event event = cycle.tick(1);
        if (event == VortexCycle.Event.DISCHARGE) {
            discharge(cx, cy, cz);
            sendEvent(PacketAnomalyTrigger.VORTEX_DISCHARGE, cx, cy, cz);
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    private boolean somethingInTrigger(double cx, double cy, double cz) {
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - VortexRules.TRIGGER_DEPTH, cz - radius, cx + radius, cy + VortexRules.TRIGGER_HEIGHT, cz + radius);
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && VortexRules.inTrigger(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                return true;
            }
        }
        return false;
    }

    /** Каждый тик зарядки: прибавка к скорости в сторону центра, с закруткой; горизонтальная скорость ограничена. */
    private void pullEntities(double cx, double cy, double cz, double pullRadius, double progress) {
        AxisAlignedBB box = new AxisAlignedBB(cx - pullRadius, cy - VortexRules.PULL_DEPTH, cz - pullRadius,
                cx + pullRadius, cy + VortexRules.PULL_HEIGHT, cz + pullRadius);
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (!canAffect(entity)) {
                continue;
            }
            double dx = entity.posX - cx;
            double dy = entity.posY - cy;
            double dz = entity.posZ - cz;
            if (!VortexRules.inPull(dx, dy, dz, pullRadius)) {
                continue;
            }
            double[] a = VortexRules.pull(dx, dy, dz, pullRadius, GameplayConfig.anomaly.vortexPullStrength, progress);
            double[] v = VortexRules.clampHorizontal(entity.motionX + a[0], entity.motionZ + a[2], 0.9);
            entity.motionX = v[0];
            entity.motionZ = v[1];
            entity.motionY += a[1];
            entity.velocityChanged = true; // сервер разошлёт скорость игроку и наблюдателям
            entity.fallDistance = 0.0F;
        }
    }

    /** Разряд: всё, что в ядре, разрывается. Предметы и болты в ядре исчезают. */
    private void discharge(double cx, double cy, double cz) {
        double core = VortexRules.coreRadius(radius, GameplayConfig.anomaly.vortexCoreRadius);
        AxisAlignedBB box = new AxisAlignedBB(cx - core, cy - VortexRules.TRIGGER_DEPTH, cz - core, cx + core, cy + VortexRules.TRIGGER_HEIGHT, cz + core);
        List<Entity> inside = world.getEntitiesWithinAABB(Entity.class, box);
        for (Entity entity : inside) {
            if (!canAffect(entity) || !VortexRules.inCore(entity.posX - cx, entity.posY - cy, entity.posZ - cz, core)) {
                continue;
            }
            if (entity instanceof EntityItem || entity instanceof EntityBolt) {
                entity.setDead();
            } else if (entity instanceof EntityLivingBase) {
                boolean player = entity instanceof EntityPlayer;
                float damage = (float) (player ? GameplayConfig.anomaly.vortexPlayerDamage : GameplayConfig.anomaly.vortexMobDamage);
                if (damage > 0.0F && !(player && ((EntityPlayer) entity).capabilities.disableDamage)) {
                    entity.hurtResistantTime = 0;
                    entity.attackEntityFrom(SOURCE, damage);
                }
                entity.motionX = 0.0;
                entity.motionZ = 0.0;
                entity.velocityChanged = true;
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag); // радиус; фаза цикла не сохраняется: после загрузки воронка снова ждёт
    }
}
