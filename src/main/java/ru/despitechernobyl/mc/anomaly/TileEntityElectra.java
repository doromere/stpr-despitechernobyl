package ru.despitechernobyl.mc.anomaly;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.ElectraRules;
import ru.despitechernobyl.core.anomaly.VortexCycle;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Электра» (электрическая, по мотивам S.T.A.L.K.E.R.). Ждёт, пока в зону войдёт живое существо или брошенный болт;
 * коротко заряжается (потрескивают искры), потом бьёт разрядом по всем в зоне: урон режется только защитой от электричества
 * ({@link HazardType#ELECTRIC}), обычная броня не спасает. Болты в зоне сгорают. Дальше перезарядка, и если в зоне кто-то остался, удар повторится.
 * Правила и числа: {@link ElectraRules}, {@link VortexCycle}; настройки: раздел anomaly в gameplay.cfg. Расчёт идёт на сервере.
 */
public class TileEntityElectra extends TileEntityAnomaly {

    /** Источник урона: броня не спасает (и не изнашивается), в сообщении о смерти «убит разрядом электры». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_electra").setDamageBypassesArmor();

    private final VortexCycle cycle = new VortexCycle();

    @Override
    public Kind getKind() {
        return Kind.ELECTRA;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        if (cycle.isIdle()) {
            if ((world.getTotalWorldTime() & 1L) != 0L || !somethingInZone(cx, cy, cz)) {
                return;
            }
            cycle.trigger(VortexRules.ticks(GameplayConfig.anomaly.electraChargeSeconds), VortexRules.ticks(GameplayConfig.anomaly.electraCooldownSeconds));
            sendEvent(PacketAnomalyTrigger.ELECTRA_CHARGE, cx, cy, cz);
            return;
        }
        if (cycle.tick(1) == VortexCycle.Event.DISCHARGE) {
            discharge(cx, cy, cz);
            sendEvent(PacketAnomalyTrigger.ELECTRA_DISCHARGE, cx, cy, cz);
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    private boolean somethingInZone(double cx, double cy, double cz) {
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityLivingBase || entity instanceof EntityBolt) {
                return true; // предметы электру не включают
            }
        }
        return false;
    }

    private java.util.List<Entity> entitiesInZone(double cx, double cy, double cz) {
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - ElectraRules.ZONE_DEPTH, cz - radius, cx + radius, cy + ElectraRules.ZONE_HEIGHT, cz + radius);
        java.util.List<Entity> found = new java.util.ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && ElectraRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                found.add(entity);
            }
        }
        return found;
    }

    /** Разряд: болты в зоне сгорают, живые получают урон, уменьшенный защитой от электричества. */
    private void discharge(double cx, double cy, double cz) {
        double base = GameplayConfig.anomaly.electraDamage;
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityBolt) {
                entity.setDead();
                continue;
            }
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            double rating = 0.0;
            if (entity instanceof EntityPlayerMP) {
                EntityPlayerMP playerMp = (EntityPlayerMP) entity;
                PlayerInventory inv = PlayerInventoryHolder.of(playerMp);
                rating = inv == null ? 0.0 : inv.protectionRating(HazardType.ELECTRIC);
                if (!playerMp.capabilities.disableDamage) {
                    ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(playerMp, HazardType.ELECTRIC,
                            ru.despitechernobyl.core.artifact.ArtifactWear.ANOMALY_HIT_WEAR);
                }
            }
            float damage = (float) ElectraRules.damage(base, rating, GameplayConfig.anomaly.electraLevel);
            if (damage > 0.0F && !(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage)) {
                entity.hurtResistantTime = 0;
                entity.attackEntityFrom(SOURCE, damage);
            }
        }
    }
}
