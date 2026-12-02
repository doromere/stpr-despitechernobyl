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
import ru.despitechernobyl.core.anomaly.PlasmaRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Плазма» (шар Теслы, по мотивам S.T.A.L.K.E.R.). Не заряжается и не перезаряжается: каждые полсекунды бьёт молнией по каждому
 * живому существу в зоне, пока оно там. Урон проходит мимо брони и режется защитой от электричества ({@link HazardType#ELECTRIC}). Болты,
 * брошенные в зону, сгорают. Правила и числа: {@link PlasmaRules}; настройки: раздел anomaly в gameplay.cfg. Расчёт идёт на сервере.
 */
public class TileEntityPlasma extends TileEntityAnomaly {

    /** Источник урона: броня не спасает (и не изнашивается), в сообщении о смерти «испепелён плазмой». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_plasma").setDamageBypassesArmor();

    public TileEntityPlasma() {
        radius = PlasmaRules.DEFAULT_RADIUS;
    }

    @Override
    public Kind getKind() {
        return Kind.PLASMA;
    }

    @Override
    public void readFromNBT(net.minecraft.nbt.NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (!tag.hasKey("radius")) {
            radius = PlasmaRules.DEFAULT_RADIUS;
        }
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || (world.getTotalWorldTime() + pos.getX() + pos.getZ()) % PlasmaRules.PULSE_TICKS != 0L) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        boolean zapped = false;
        for (Entity entity : entitiesInZone(cx, cy, cz)) {
            if (entity instanceof EntityBolt) {
                entity.setDead(); // болт сгорает в шаре
                zapped = true;
            } else if (entity instanceof EntityLivingBase) {
                zapped = true;
                strike((EntityLivingBase) entity);
            }
        }
        if (zapped) {
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.PLASMA_ZAP),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
        }
    }

    private List<Entity> entitiesInZone(double cx, double cy, double cz) {
        double top = PlasmaRules.zoneHeight(radius);
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - PlasmaRules.ZONE_DEPTH, cz - radius, cx + radius, cy + top, cz + radius);
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (canAffect(entity) && PlasmaRules.inZone(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                found.add(entity);
            }
        }
        return found;
    }

    /** Один удар: урон в секунду за полсекунды, уменьшенный защитой от электричества. */
    private void strike(EntityLivingBase entity) {
        if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
            return;
        }
        double rating = 0.0;
        if (entity instanceof EntityPlayerMP) {
            EntityPlayerMP playerMp = (EntityPlayerMP) entity;
            PlayerInventory inv = PlayerInventoryHolder.of(playerMp);
            rating = inv == null ? 0.0 : inv.protectionRating(HazardType.ELECTRIC);
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(playerMp, HazardType.ELECTRIC,
                    ru.despitechernobyl.core.artifact.ArtifactWear.ANOMALY_PULSE_HALF);
        }
        float damage = (float) PlasmaRules.pulseDamage(GameplayConfig.anomaly.plasmaDamage, rating, GameplayConfig.anomaly.plasmaLevel);
        if (damage > 0.0F) {
            entity.hurtResistantTime = 0;
            entity.attackEntityFrom(SOURCE, damage);
        }
    }

    /** Шар парит выше маркера: рисуем и вне своего блока. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        double top = PlasmaRules.zoneHeight(radius);
        return new AxisAlignedBB(pos.getX() - radius, pos.getY() - 1.0, pos.getZ() - radius, pos.getX() + radius + 1.0, pos.getY() + top + 1.0, pos.getZ() + radius + 1.0);
    }
}
