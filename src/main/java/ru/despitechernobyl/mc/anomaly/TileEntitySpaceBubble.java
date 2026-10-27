package ru.despitechernobyl.mc.anomaly;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.SpaceBubbleRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Пространственный пузырь»: стеклянный шар над маркером, который переносит вошедшего на точку выхода ({@link TileEntityBubbleExit}).
 * Выход задаётся парой: инструмент «Связыватель пузырей» хранит в пузыре координаты выхода, на один выход могут вести много пузырей. Тот, кто
 * вошёл внутрь шара, заряжается {@code bubbleDelaySeconds} (шар белеет и сжимается; вышел из шара, и перенос отменён), потом вспышка и перенос.
 * После переноса существо {@link SpaceBubbleRules#IMMUNITY_TICKS} тиков не замечают никакие пузыри. Без выхода (или если блок выхода пропал) пузырь спит.
 * Переносит игроков, мобов только при {@code bubbleAffectMobs}. Расчёт идёт на сервере.
 */
public class TileEntitySpaceBubble extends TileEntityAnomaly {

    private static final String IMMUNE_TAG = "dcBubbleUntil";

    @Nullable
    private BlockPos target;
    /** Сколько тиков каждое существо уже заряжается внутри шара (только сервер). */
    private final Map<UUID, Integer> charging = new HashMap<>();

    public TileEntitySpaceBubble() {
        radius = SpaceBubbleRules.DEFAULT_RADIUS;
    }

    @Override
    public Kind getKind() {
        return Kind.BUBBLE;
    }

    @Nullable
    public BlockPos getTarget() {
        return target;
    }

    public void setTarget(@Nullable BlockPos newTarget) {
        target = newTarget == null ? null : newTarget.toImmutable();
        charging.clear();
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private TileEntityBubbleExit exit() {
        if (target == null || world == null || !world.isBlockLoaded(target)) {
            return null;
        }
        net.minecraft.tileentity.TileEntity t = world.getTileEntity(target);
        return t instanceof TileEntityBubbleExit ? (TileEntityBubbleExit) t : null;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || (world.getTotalWorldTime() + pos.getX() + pos.getZ()) % SpaceBubbleRules.CHECK_TICKS != 0L) {
            return;
        }
        TileEntityBubbleExit exit = exit();
        if (exit == null) {
            charging.clear();
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        double reach = SpaceBubbleRules.ballRadius(radius) + 1.0;
        double top = SpaceBubbleRules.centerHeight(radius) + reach;
        AxisAlignedBB box = new AxisAlignedBB(cx - reach, cy - 1.0, cz - reach, cx + reach, cy + top, cz + reach);
        int delay = SpaceBubbleRules.delayTicks(GameplayConfig.anomaly.bubbleDelaySeconds);
        Set<UUID> present = new HashSet<>();
        double maxProgress = 0.0;
        for (EntityLivingBase entity : world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (!canTeleport(entity)) {
                continue;
            }
            double dy = entity.posY + entity.height * 0.5 - cy;
            if (!SpaceBubbleRules.inside(entity.posX - cx, dy, entity.posZ - cz, radius)) {
                continue;
            }
            present.add(entity.getUniqueID());
            int ticks = charging.getOrDefault(entity.getUniqueID(), 0) + SpaceBubbleRules.CHECK_TICKS;
            charging.put(entity.getUniqueID(), ticks);
            double progress = SpaceBubbleRules.progress(ticks, delay);
            maxProgress = Math.max(maxProgress, progress);
            if (ticks >= delay) {
                teleport(entity, exit, cx, cy, cz);
                present.remove(entity.getUniqueID());
                charging.remove(entity.getUniqueID());
            }
        }
        for (Iterator<UUID> it = charging.keySet().iterator(); it.hasNext(); ) {
            if (!present.contains(it.next())) {
                it.remove(); // вышел из шара: заряд сброшен
            }
        }
        if (!present.isEmpty()) {
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.BUBBLE_CHARGE, (int) Math.round(maxProgress * 100.0), 0),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 64.0));
        }
    }

    /** Кого пузырь переносит: игроков (не в творческом режиме, если не включено {@code affectCreative}), мобов по настройке; не недавно перенесённых. */
    private boolean canTeleport(EntityLivingBase entity) {
        if (entity.isDead || entity.isRiding()) {
            return false;
        }
        if (entity.getEntityData().getLong(IMMUNE_TAG) > world.getTotalWorldTime()) {
            return false;
        }
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            return !player.isSpectator() && (!player.isCreative() || GameplayConfig.anomaly.affectCreative);
        }
        return GameplayConfig.anomaly.bubbleAffectMobs;
    }

    private void teleport(EntityLivingBase entity, TileEntityBubbleExit exit, double cx, double cy, double cz) {
        BlockPos at = exit.getPos();
        double x = at.getX() + 0.5;
        double y = at.getY();
        double z = at.getZ() + 0.5;
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.BUBBLE_DEPART),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 64.0));
        entity.getEntityData().setLong(IMMUNE_TAG, world.getTotalWorldTime() + SpaceBubbleRules.IMMUNITY_TICKS);
        entity.fallDistance = 0.0F;
        if (entity instanceof EntityPlayerMP) {
            ((EntityPlayerMP) entity).connection.setPlayerLocation(x, y, z, exit.getYaw(), entity.rotationPitch);
        } else {
            entity.setLocationAndAngles(x, y, z, exit.getYaw(), entity.rotationPitch);
            entity.setPositionAndUpdate(x, y, z);
        }
        entity.motionX = 0.0;
        entity.motionY = 0.0;
        entity.motionZ = 0.0;
        entity.velocityChanged = true;
        ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(at, 1, PacketAnomalyTrigger.BUBBLE_ARRIVE),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), x, y, z, 64.0));
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        target = tag.hasKey("target") ? BlockPos.fromLong(tag.getLong("target")) : null;
        if (!tag.hasKey("radius")) {
            radius = SpaceBubbleRules.DEFAULT_RADIUS;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (target != null) {
            tag.setLong("target", target.toLong());
        }
        return tag;
    }

    /** Шар парит выше маркера, а выход может быть где угодно (линия связи рисуется до него). */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        double r = SpaceBubbleRules.ballRadius(radius) + 1.0;
        return new AxisAlignedBB(pos.getX() + 0.5 - r, pos.getY() - 1.0, pos.getZ() + 0.5 - r, pos.getX() + 0.5 + r, pos.getY() + 2.0 * r + 1.0, pos.getZ() + 0.5 + r);
    }
}
