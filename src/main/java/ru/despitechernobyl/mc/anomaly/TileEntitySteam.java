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
import ru.despitechernobyl.core.anomaly.SteamRules;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Пар» (термическая, родня «Жарки»). Ждёт, пока в зону войдёт живое существо или брошенный болт; коротко набирает давление
 * (шипит, белая дымка у земли); потом выбрасывает столб горячего пара, который несколько секунд бьёт в полную силу и потом ослабевает: пока он идёт,
 * всё живое в зоне каждые 5 тиков получает ожог (при ослаблении слабее). Не поджигает, но бьёт заметно сильнее «Жарки». Обычная броня не спасает,
 * урон режет защита от жара ({@link HazardType#THERMAL}). Болты в зоне не горят, а просто пролетают (пар их не трогает). Дальше перезарядка, и если в зоне
 * кто-то остался, пар сработает снова. Правила: {@link SteamRules}, цикл {@link FryCycle}; настройки: раздел anomaly в gameplay.cfg. Расчёт на сервере.
 */
public class TileEntitySteam extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, это ожог паром (в сообщении о смерти «сварен паром»). */
    public static final DamageSource SOURCE = new DamageSource("anomaly_steam").setDamageBypassesArmor();

    private final FryCycle cycle = new FryCycle();
    private int burstTicks = 1;
    private int fadeTicks = 1;
    private double weightSum = 1.0;

    @Override
    public Kind getKind() {
        return Kind.STEAM;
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
            burstTicks = VortexRules.ticks(GameplayConfig.anomaly.steamBurstSeconds);
            fadeTicks = VortexRules.ticks(GameplayConfig.anomaly.steamFadeSeconds);
            cycle.trigger(VortexRules.ticks(GameplayConfig.anomaly.steamChargeSeconds), burstTicks + fadeTicks,
                    VortexRules.ticks(GameplayConfig.anomaly.steamCooldownSeconds));
            sendEvent(PacketAnomalyTrigger.STEAM_CHARGE, cx, cy, cz, 0, 0);
            return;
        }
        FryCycle.Event event = cycle.tick(1);
        if (event == FryCycle.Event.ERUPT) {
            weightSum = SteamRules.weightSum(burstTicks, fadeTicks);
            sendEvent(PacketAnomalyTrigger.STEAM_ERUPT, cx, cy, cz, burstTicks, fadeTicks);
            strike(cx, cy, cz, 0); // первый ожог сразу
        } else if (cycle.isActive() && cycle.activeElapsed() % SteamRules.PULSE_TICKS == 0) {
            strike(cx, cy, cz, cycle.activeElapsed() / SteamRules.PULSE_TICKS);
        }
    }

    private void sendEvent(int event, double cx, double cy, double cz, int a, int b) {
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, event, a, b),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
    }

    private List<Entity> entitiesInZone(double cx, double cy, double cz) {
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - SteamRules.ZONE_DEPTH, cz - radius, cx + radius, cy + SteamRules.ZONE_HEIGHT, cz + radius);
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && SteamRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                found.add(entity);
            }
        }
        return found;
    }

    private boolean somethingInZone(double cx, double cy, double cz) {
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityLivingBase || entity instanceof EntityBolt) {
                return true; // предметы на земле пар не включают
            }
        }
        return false;
    }

    /** Один ожог номер {@code pulse}: каждое живое существо в зоне получает долю общего урона (по силе струи в этот момент), уменьшенную защитой от жара. */
    private void strike(double cx, double cy, double cz, int pulse) {
        double total = GameplayConfig.anomaly.steamDamage;
        int level = GameplayConfig.anomaly.steamLevel;
        double strength = SteamRules.pulseStrength(pulse, burstTicks, fadeTicks);
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
                continue;
            }
            double rating = 0.0;
            if (entity instanceof EntityPlayerMP) {
                EntityPlayerMP playerMp = (EntityPlayerMP) entity;
                PlayerInventory inv = PlayerInventoryHolder.of(playerMp);
                rating = inv == null ? 0.0 : inv.protectionRating(HazardType.THERMAL);
                ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(playerMp, HazardType.THERMAL,
                        ru.despitechernobyl.core.artifact.ArtifactWear.ANOMALY_PULSE_FAST);
            }
            float damage = (float) SteamRules.pulseDamage(total, strength, weightSum, rating, level);
            if (damage > 0.0F) {
                entity.hurtResistantTime = 0;
                entity.attackEntityFrom(SOURCE, damage);
            }
        }
    }
}
