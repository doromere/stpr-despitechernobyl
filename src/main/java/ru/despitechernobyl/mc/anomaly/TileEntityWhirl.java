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
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.core.anomaly.WhirlRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Карусель» (по мотивам S.T.A.L.K.E.R.). Ждёт, пока в зону войдёт живое существо или брошенный болт. Потом несколько секунд
 * (по умолчанию 4) затягивает всё вокруг к центру: сначала едва заметно (легко уйти), потом всё сильнее, к концу уйти уже нельзя. Кто остался
 * в зоне, того она хватает: несколько секунд (по умолчанию 5.5) держит над землёй, раскручивает по кругу, понемногу нанося урон, а в конце
 * швыряет наружу с большим ударом и вспышкой. Если все успели убежать, она просто успокаивается. Урон большой, но не смертельный (по умолчанию
 * 12 из 20 тому, кого крутило всё время). Обычная броня не спасает. Правила и числа: {@link WhirlRules}; настройки: раздел anomaly в gameplay.cfg.
 * Расчёт идёт на сервере каждый тик.
 */
public class TileEntityWhirl extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «закручен каруселью». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_whirl").setDamageBypassesArmor();

    private enum Stage {
        IDLE, PULL, SPIN, COOLDOWN
    }

    private Stage stage = Stage.IDLE;
    private int pullTicks = 1;
    private int spinTicks = 1;
    private int elapsed;
    private int left;
    /** Кого схватила карусель (те, кто остался в зоне, когда кончилось затягивание): только их она крутит и швыряет. */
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
        switch (stage) {
            case IDLE:
                if ((world.getTotalWorldTime() & 1L) != 0L || !somethingInZone(cx, cy, cz)) {
                    return;
                }
                pullTicks = VortexRules.ticks(GameplayConfig.anomaly.whirlPullSeconds);
                spinTicks = VortexRules.ticks(GameplayConfig.anomaly.whirlSpinSeconds);
                elapsed = 0;
                captured.clear();
                stage = Stage.PULL;
                sendEvent(PacketAnomalyTrigger.WHIRL_PULL, cx, cy, cz, pullTicks, spinTicks);
                return;
            case PULL:
                pull(cx, cy, cz, elapsed / (double) pullTicks);
                if (++elapsed >= pullTicks) {
                    capture(cx, cy, cz);
                }
                return;
            case SPIN:
                spin(cx, cy, cz, elapsed / (double) spinTicks, elapsed);
                if (++elapsed >= spinTicks) {
                    throwAll(cx, cy, cz);
                    sendEvent(PacketAnomalyTrigger.WHIRL_THROW, cx, cy, cz, 0, 0);
                    stage = Stage.COOLDOWN;
                    left = VortexRules.ticks(GameplayConfig.anomaly.whirlCooldownSeconds);
                }
                return;
            default:
                if (--left <= 0) {
                    stage = Stage.IDLE;
                }
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz, int a, int b) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event, a, b),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    /** Кого карусель замечает на расстоянии {@code reach} от центра (цилиндр до {@link WhirlRules#ZONE_HEIGHT}). */
    private List<Entity> entitiesWithin(double cx, double cy, double cz, double reach) {
        AxisAlignedBB box = new AxisAlignedBB(cx - reach, cy - WhirlRules.ZONE_DEPTH, cz - reach, cx + reach, cy + WhirlRules.ZONE_HEIGHT, cz + reach);
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && WhirlRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, reach)) {
                found.add(entity);
            }
        }
        return found;
    }

    private boolean somethingInZone(double cx, double cy, double cz) {
        for (Entity entity : entitiesWithin(cx, cy, cz, radius)) {
            if (entity instanceof EntityLivingBase || entity instanceof EntityBolt) {
                return true; // предметы на земле карусель не включают
            }
        }
        return false;
    }

    private static boolean takesDamage(Entity entity) {
        return entity instanceof EntityLivingBase && !(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage);
    }

    /** Каждый тик затягивания: всех вокруг сносит к центру с нарастающей силой (сначала едва заметно). */
    private void pull(double cx, double cy, double cz, double progress) {
        double reach = WhirlRules.pullRadius(radius);
        double strength = GameplayConfig.anomaly.whirlPullStrength;
        for (Entity entity : entitiesWithin(cx, cy, cz, reach)) {
            double[] a = WhirlRules.pullAcceleration(entity.posX - cx, entity.posZ - cz, reach, progress, strength);
            double[] v = VortexRules.clampHorizontal(entity.motionX + a[0], entity.motionZ + a[1], WhirlRules.MAX_PULL_SPEED);
            entity.motionX = v[0];
            entity.motionZ = v[1];
            entity.velocityChanged = true; // сервер разошлёт скорость игроку и наблюдателям
        }
    }

    /** Конец затягивания: схватывает тех, кто остался в зоне; если никого нет (все убежали), успокаивается. */
    private void capture(double cx, double cy, double cz) {
        for (Entity entity : entitiesWithin(cx, cy, cz, radius * 1.25)) {
            captured.add(entity.getUniqueID());
        }
        elapsed = 0;
        if (captured.isEmpty()) {
            stage = Stage.COOLDOWN;
            left = WhirlRules.REST_TICKS;
            sendEvent(PacketAnomalyTrigger.WHIRL_REST, cx, cy, cz, 0, 0);
        } else {
            stage = Stage.SPIN;
            sendEvent(PacketAnomalyTrigger.WHIRL_SPIN, cx, cy, cz, spinTicks, 0);
        }
    }

    /** Каждый тик кручения: схваченных ведёт по кругу на нужной высоте; раз в полсекунды небольшой удар. */
    private void spin(double cx, double cy, double cz, double progress, int tick) {
        double lift = GameplayConfig.anomaly.whirlLiftHeight;
        double target = WhirlRules.liftTarget(progress, tick, lift);
        boolean pulse = tick % WhirlRules.SPIN_PULSE_TICKS == 0;
        float pulseDamage = (float) WhirlRules.spinPulseDamage(GameplayConfig.anomaly.whirlDamage, WhirlRules.spinPulses(spinTicks));
        for (Entity entity : entitiesWithin(cx, cy, cz, WhirlRules.pullRadius(radius))) {
            if (!captured.contains(entity.getUniqueID())) {
                continue;
            }
            double[] v = WhirlRules.spinVelocity(entity.posX - cx, entity.posZ - cz, radius, progress);
            entity.motionX = v[0];
            entity.motionZ = v[1];
            entity.motionY = WhirlRules.liftVelocity(entity.posY - cy, target);
            entity.velocityChanged = true;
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
        for (Entity entity : entitiesWithin(cx, cy, cz, WhirlRules.pullRadius(radius))) {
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
        captured.clear();
    }
}
