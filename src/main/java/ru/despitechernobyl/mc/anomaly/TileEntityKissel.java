package ru.despitechernobyl.mc.anomaly;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.KisselRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Кисель» (по мотивам S.T.A.L.K.E.R.): светящаяся вязкая лужа. Работает всё время, без срабатывания: каждое живое существо
 * внутри вязнет (зелье замедления, которое со временем усиливается: чем дольше стоишь, тем крепче держит) и каждые полсекунды получает удар
 * химии. Обычная броня не спасает, урон режет только защита от химии. Брошенные болты растворяются. Есть два вида: зелёный и бирюзовый
 * ({@link #cyan}); бирюзовый бьёт сильнее, держит крепче и требует защиты выше. Правила: {@link KisselRules}; настройки: раздел anomaly в gameplay.cfg.
 * Расчёт на сервере раз в два тика (удары каждые {@link KisselRules#PULSE_TICKS}).
 */
public class TileEntityKissel extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «растворён киселём». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_kissel").setDamageBypassesArmor();

    private final boolean cyan;
    /** Сколько тиков кто стоит в луже подряд: от этого зависит, насколько крепко держит. */
    private final Map<UUID, Integer> inside = new HashMap<>();

    /** Нужен для загрузки из мира (вид берётся из блока). */
    public TileEntityKissel() {
        this(false);
    }

    public TileEntityKissel(boolean cyan) {
        this.cyan = cyan;
    }

    /** Бирюзовая ли лужа: вид задаёт блок (из мира тайл создаётся без параметров), поэтому смотрим на блок, если мир уже есть. */
    public boolean isCyan() {
        if (world != null && world.isBlockLoaded(pos)) {
            net.minecraft.block.Block block = world.getBlockState(pos).getBlock();
            if (block instanceof ru.despitechernobyl.mc.block.BlockAnomalyKissel) {
                return ((ru.despitechernobyl.mc.block.BlockAnomalyKissel) block).isCyan();
            }
        }
        return cyan;
    }

    @Override
    public Kind getKind() {
        return Kind.KISSEL;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || (world.getTotalWorldTime() & 1L) != 0L) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        boolean cyanNow = isCyan();
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - KisselRules.ZONE_DEPTH, cz - radius, cx + radius, cy + KisselRules.ZONE_HEIGHT, cz + radius);
        boolean pulse = world.getTotalWorldTime() % KisselRules.PULSE_TICKS < 2;
        boolean touched = false;
        Set<UUID> present = new HashSet<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (!canAffect(entity) || !KisselRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                continue;
            }
            if (entity instanceof EntityBolt) {
                entity.setDead(); // болт растворился
                touched = true;
                continue;
            }
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            touched = true;
            UUID id = entity.getUniqueID();
            present.add(id);
            int ticks = inside.merge(id, 2, Integer::sum);
            int base = cyanNow ? GameplayConfig.anomaly.kisselCyanSlowLevel : GameplayConfig.anomaly.kisselSlowLevel;
            if (base >= 0) {
                ((EntityLivingBase) entity).addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, KisselRules.SLOW_TICKS,
                        KisselRules.slowAmplifier(base, ticks), false, false));
            }
            if (pulse) {
                corrode((EntityLivingBase) entity, cyanNow);
            }
        }
        inside.keySet().retainAll(present); // вышедшие из лужи перестают вязнуть сильнее
        if (touched && pulse) {
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.KISSEL_STIR),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 64.0));
        }
    }

    /** Удар химии по одному существу: урон в секунду режется защитой от химии. */
    private void corrode(EntityLivingBase entity, boolean cyanNow) {
        if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
            return;
        }
        double rating = 0.0;
        if (entity instanceof EntityPlayerMP) {
            PlayerInventory inv = PlayerInventoryHolder.of((EntityPlayerMP) entity);
            rating = inv == null ? 0.0 : inv.protectionRating(HazardType.CHEMICAL);
        }
        double perSecond = cyanNow ? GameplayConfig.anomaly.kisselCyanDamage : GameplayConfig.anomaly.kisselDamage;
        int level = cyanNow ? GameplayConfig.anomaly.kisselCyanLevel : GameplayConfig.anomaly.kisselLevel;
        float damage = (float) KisselRules.pulseDamage(perSecond, rating, level);
        if (damage > 0.0F) {
            entity.hurtResistantTime = 0;
            entity.attackEntityFrom(SOURCE, damage);
        }
    }
}
