package ru.despitechernobyl.mc.anomaly;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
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
 * Маркер аномалии «Кисель» (по мотивам S.T.A.L.K.E.R.): ядовитая плёнка на земле. Работает всё время, без срабатывания: каждое живое
 * существо внутри каждые полсекунды получает удар химии (замедления нет). Обычная броня не спасает, урон режет только защита от химии.
 * Брошенные болты растворяются. Есть два вида: жёлтый и бирюзовый ({@link #isCyan()}); бирюзовый бьёт сильнее и требует защиты выше.
 * Правила: {@link KisselRules}; настройки: раздел anomaly в gameplay.cfg. Расчёт на сервере раз в {@link KisselRules#PULSE_TICKS} тиков.
 */
public class TileEntityKissel extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, в сообщении о смерти «растворён киселём». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_kissel").setDamageBypassesArmor();

    private final boolean cyan;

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
        if (world == null || world.isRemote || world.getTotalWorldTime() % KisselRules.PULSE_TICKS != 0L) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        boolean cyanNow = isCyan();
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - KisselRules.ZONE_DEPTH, cz - radius, cx + radius, cy + KisselRules.ZONE_HEIGHT, cz + radius);
        boolean touched = false;
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (!canAffect(entity) || !KisselRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                continue;
            }
            if (entity instanceof EntityBolt) {
                entity.setDead(); // болт растворился
                touched = true;
            } else if (entity instanceof EntityLivingBase) {
                touched = true;
                corrode((EntityLivingBase) entity, cyanNow);
            }
        }
        if (touched) {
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
            EntityPlayerMP playerMp = (EntityPlayerMP) entity;
            PlayerInventory inv = PlayerInventoryHolder.of(playerMp);
            rating = inv == null ? 0.0 : inv.protectionRating(HazardType.CHEMICAL);
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(playerMp, HazardType.CHEMICAL,
                    ru.despitechernobyl.core.artifact.ArtifactWear.ANOMALY_PULSE_HALF);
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
