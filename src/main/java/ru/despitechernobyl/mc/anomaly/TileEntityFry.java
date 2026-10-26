package ru.despitechernobyl.mc.anomaly;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.FryCycle;
import ru.despitechernobyl.core.anomaly.FryRules;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Жарка» (огненная, по мотивам S.T.A.L.K.E.R.). Ждёт, пока в зону войдёт живое существо или брошенный болт; коротко
 * разогревается; потом выбрасывает столб пламени, который горит около секунды: пока он горит, всё живое в зоне каждые 5 тиков получает
 * удар огня и загорается. Обычная броня не спасает (и не изнашивается), урон и время горения режет только защита от жара
 * ({@link HazardType#THERMAL}). Болты в зоне сгорают. Дальше перезарядка, и если в зоне кто-то остался, она сработает снова.
 * Правила и числа: {@link FryRules}, {@link FryCycle}; настройки: раздел anomaly в gameplay.cfg. Расчёт идёт на сервере.
 */
public class TileEntityFry extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, это огонь (в сообщении о смерти «сгорел в жарке»). */
    public static final DamageSource SOURCE = new DamageSource("anomaly_fry").setDamageBypassesArmor().setFireDamage();

    private final FryCycle cycle = new FryCycle();
    private int pulses = 1;

    @Override
    public Kind getKind() {
        return Kind.FRY;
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
            cycle.trigger(VortexRules.ticks(GameplayConfig.anomaly.fryChargeSeconds), VortexRules.ticks(GameplayConfig.anomaly.fryActiveSeconds),
                    VortexRules.ticks(GameplayConfig.anomaly.fryCooldownSeconds));
            sendEvent(PacketAnomalyTrigger.FRY_CHARGE, cx, cy, cz);
            return;
        }
        FryCycle.Event event = cycle.tick(1);
        if (event == FryCycle.Event.ERUPT) {
            pulses = FryRules.pulses(VortexRules.ticks(GameplayConfig.anomaly.fryActiveSeconds));
            burnBolts(cx, cy, cz);
            sendEvent(PacketAnomalyTrigger.FRY_ERUPT, cx, cy, cz);
            strike(cx, cy, cz); // первый удар сразу
        } else if (cycle.isActive() && cycle.activeElapsed() % FryRules.PULSE_TICKS == 0) {
            strike(cx, cy, cz);
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    private List<Entity> entitiesInZone(double cx, double cy, double cz) {
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - FryRules.ZONE_DEPTH, cz - radius, cx + radius, cy + FryRules.ZONE_HEIGHT, cz + radius);
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && FryRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                found.add(entity);
            }
        }
        return found;
    }

    private boolean somethingInZone(double cx, double cy, double cz) {
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityLivingBase || entity instanceof EntityBolt) {
                return true; // предметы на земле жарку не включают
            }
        }
        return false;
    }

    /** Болты в зоне сгорают в момент вспышки. */
    private void burnBolts(double cx, double cy, double cz) {
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityBolt) {
                entity.setDead();
            }
        }
    }

    /** Один удар огня: каждое живое существо в зоне получает долю общего урона, уменьшенную защитой от жара, и загорается (если защита неполная). */
    private void strike(double cx, double cy, double cz) {
        double total = GameplayConfig.anomaly.fryDamage;
        int level = GameplayConfig.anomaly.fryLevel;
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            boolean player = entity instanceof EntityPlayer;
            if (player && ((EntityPlayer) entity).capabilities.disableDamage) {
                continue;
            }
            double rating = 0.0;
            if (entity instanceof EntityPlayerMP) {
                PlayerInventory inv = PlayerInventoryHolder.of((EntityPlayerMP) entity);
                rating = inv == null ? 0.0 : inv.protectionRating(HazardType.THERMAL);
            }
            int burn = FryRules.burnSeconds(GameplayConfig.anomaly.fryBurnSeconds, rating, level);
            if (burn > 0) {
                entity.setFire(burn);
            }
            float damage = (float) FryRules.pulseDamage(total, pulses, rating, level);
            if (damage > 0.0F) {
                entity.hurtResistantTime = 0;
                entity.attackEntityFrom(SOURCE, damage);
            }
        }
    }
}
