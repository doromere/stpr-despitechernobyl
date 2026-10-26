package ru.despitechernobyl.mc.anomaly;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.VortexCycle;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.core.anomaly.WhirlRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Карусель» (по мотивам S.T.A.L.K.E.R.). Ждёт, пока в зону войдёт живое существо или брошенный болт; потом полторы секунды
 * «просыпается» (никого не трогает: можно убежать), хватает тех, кто остался в зоне, и несколько секунд (по умолчанию 5.5) держит их над
 * землёй и раскручивает по кругу, понемногу нанося урон, а в конце швыряет наружу
 * с большим ударом и вспышкой. Урон большой, но не смертельный (по умолчанию 12 из 20 тому, кого крутило всё время). Обычная броня не
 * спасает. Дальше перезарядка. Правила и числа: {@link WhirlRules}; цикл тот же, что у воронки ({@link VortexCycle}: кручение это «зарядка»,
 * бросок это «разряд»); настройки: раздел anomaly в gameplay.cfg. Расчёт идёт на сервере каждый тик.
 */
public class TileEntityWhirl extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «закручен каруселью». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_whirl").setDamageBypassesArmor();

    private final VortexCycle cycle = new VortexCycle();
    private int spinTicks = 1;
    private int warnTicks;
    private int elapsed;
    /** Кого схватила карусель (те, кто остался в зоне, когда кончилось время «пробуждения»): только их она крутит и швыряет. */
    private final Set<UUID> captured = new HashSet<>();

    @Override
    public Kind getKind() {
        return Kind.WHIRL;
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
            spinTicks = VortexRules.ticks(GameplayConfig.anomaly.whirlSpinSeconds);
            warnTicks = (int) Math.round(GameplayConfig.anomaly.whirlWarnSeconds * 20.0);
            elapsed = 0;
            captured.clear();
            // «пробуждение» и кручение это одна фаза цикла: первые warnTicks тиков карусель только показывает, что проснулась
            cycle.trigger(warnTicks + spinTicks, VortexRules.ticks(GameplayConfig.anomaly.whirlCooldownSeconds));
            sendEvent(PacketAnomalyTrigger.WHIRL_SPIN, cx, cy, cz, spinTicks, warnTicks);
            return;
        }
        if (cycle.isCharging()) {
            if (elapsed == warnTicks) {
                for (Entity entity : entitiesInZone(cx, cy, cz)) {
                    captured.add(entity.getUniqueID()); // схвачены те, кто не убежал
                }
            }
            if (elapsed >= warnTicks) {
                spin(cx, cy, cz, (elapsed - warnTicks) / (double) spinTicks, elapsed - warnTicks);
            }
            elapsed++;
        }
        if (cycle.tick(1) == VortexCycle.Event.DISCHARGE) {
            throwAll(cx, cy, cz);
            sendEvent(PacketAnomalyTrigger.WHIRL_THROW, cx, cy, cz, 0, 0);
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz, int a, int b) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event, a, b),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    private List<Entity> entitiesInZone(double cx, double cy, double cz) {
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - WhirlRules.ZONE_DEPTH, cz - radius, cx + radius, cy + WhirlRules.ZONE_HEIGHT, cz + radius);
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && WhirlRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                found.add(entity);
            }
        }
        return found;
    }

    private boolean somethingInZone(double cx, double cy, double cz) {
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityLivingBase || entity instanceof EntityBolt) {
                return true; // предметы на земле карусель не включают
            }
        }
        return false;
    }

    private static boolean takesDamage(Entity entity) {
        return entity instanceof EntityLivingBase && !(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage);
    }

    /** Каждый тик кручения: всех в зоне ведёт по кругу на нужной высоте; раз в полсекунды небольшой удар. */
    private void spin(double cx, double cy, double cz, double progress, int tick) {
        double lift = GameplayConfig.anomaly.whirlLiftHeight;
        double target = WhirlRules.liftTarget(progress, tick, lift);
        boolean pulse = tick % WhirlRules.SPIN_PULSE_TICKS == 0;
        float pulseDamage = (float) WhirlRules.spinPulseDamage(GameplayConfig.anomaly.whirlDamage, WhirlRules.spinPulses(spinTicks));
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (!captured.contains(entity.getUniqueID())) {
                continue; // пришёл уже после «пробуждения»: не схвачен
            }
            double dx = entity.posX - cx;
            double dz = entity.posZ - cz;
            double[] v = WhirlRules.spinVelocity(dx, dz, radius, progress);
            entity.motionX = v[0];
            entity.motionZ = v[1];
            entity.motionY = WhirlRules.liftVelocity(entity.posY - cy, target);
            entity.velocityChanged = true; // сервер разошлёт скорость игроку и наблюдателям
            entity.fallDistance = 0.0F;
            if (pulse && pulseDamage > 0.0F && takesDamage(entity)) {
                entity.hurtResistantTime = 0;
                entity.attackEntityFrom(SOURCE, pulseDamage);
            }
        }
    }

    /** Бросок: всех схваченных швыряет наружу с ударом; их болты исчезают во вспышке. */
    private void throwAll(double cx, double cy, double cz) {
        float damage = (float) WhirlRules.throwDamage(GameplayConfig.anomaly.whirlDamage);
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (!captured.contains(entity.getUniqueID())) {
                continue;
            }
            if (entity instanceof EntityBolt) {
                entity.setDead();
                continue;
            }
            if (!(entity instanceof EntityLivingBase || entity instanceof EntityItem)) {
                continue;
            }
            double[] v = WhirlRules.throwVelocity(entity.posX - cx, entity.posZ - cz, GameplayConfig.anomaly.whirlThrowSpeed);
            entity.motionX = v[0];
            entity.motionY = v[1];
            entity.motionZ = v[2];
            entity.velocityChanged = true;
            entity.onGround = false;
            entity.fallDistance = 0.0F;
            if (damage > 0.0F && takesDamage(entity)) {
                entity.hurtResistantTime = 0;
                entity.attackEntityFrom(SOURCE, damage);
            }
        }
    }
}
