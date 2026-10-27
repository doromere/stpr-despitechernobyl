package ru.despitechernobyl.mc.anomaly;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.SpringboardRules;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Трамплин»: хранит радиус, следит за зоной и подбрасывает всех, кто в неё вошёл.
 * Проверка идёт на сервере раз в два тика; после срабатывания аномалия перезаряжается (число секунд в настройках).
 * Клиенту передаётся радиус (чтобы нарисовать искажение воздуха нужного размера), а о срабатывании сообщает отдельный пакет.
 */
public class TileEntityAnomaly extends TileEntity implements ITickable {

    /** Источник урона: броня не спасает (как у аномалий в S.T.A.L.K.E.R.), в сообщении о смерти «подброшен аномалией». */
    public static final DamageSource SOURCE = new DamageSource("anomaly_springboard").setDamageBypassesArmor();

    /** Вид аномалии: от него зависит, как её рисует клиент. */
    public enum Kind {
        SPRINGBOARD, VORTEX, ELECTRA, FRY, WHIRL, KISSEL, FUZZ, PLASMA, PSI_WALL, BUBBLE, BUBBLE_EXIT, PENDULUM, STEAM
    }

    protected int radius = SpringboardRules.DEFAULT_RADIUS;
    private int cooldown;

    public Kind getKind() {
        return Kind.SPRINGBOARD;
    }

    public int getRadius() {
        return radius;
    }

    public void setRadius(int newRadius) {
        radius = SpringboardRules.clampRadius(newRadius);
        markDirty();
        if (world != null && !world.isRemote) {
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    @Override
    public void onLoad() {
        AnomalyRegistry.register(this);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        AnomalyRegistry.unregister(this);
    }

    @Override
    public void onChunkUnload() {
        AnomalyRegistry.unregister(this);
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || (world.getTotalWorldTime() & 1L) != 0L) {
            return;
        }
        if (cooldown > 0) {
            cooldown -= 2;
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        AxisAlignedBB box = new AxisAlignedBB(cx - radius, cy - SpringboardRules.ZONE_DEPTH, cz - radius,
                cx + radius, cy + SpringboardRules.ZONE_HEIGHT, cz + radius);
        List<Entity> entities = world.getEntitiesWithinAABB(Entity.class, box);
        boolean triggered = false;
        for (Entity entity : entities) {
            if (!canAffect(entity) || !SpringboardRules.inside(entity.posX - cx, entity.posY - cy, entity.posZ - cz, radius)) {
                continue;
            }
            launch(entity);
            triggered = true;
        }
        if (triggered) {
            cooldown = SpringboardRules.cooldownTicks(GameplayConfig.anomaly.springboardCooldownSeconds);
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.SPRINGBOARD_LAUNCH),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, cy, cz, 96.0));
        }
    }

    /** Кого аномалии вообще замечают: игроков, живых существ, выброшенные предметы и брошенные болты. */
    protected static boolean canAffect(Entity entity) {
        if (entity.isDead || entity.isRiding()) {
            return false;
        }
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            return !player.isSpectator() && (!player.isCreative() || GameplayConfig.anomaly.affectCreative);
        }
        if (entity instanceof ru.despitechernobyl.mc.anomaly.EntityBolt) {
            return true;
        }
        if (entity instanceof EntityItem) {
            return GameplayConfig.anomaly.affectItems;
        }
        return entity instanceof EntityLivingBase;
    }

    /** Резкий подброс вверх с небольшим случайным разбросом в стороны и прямой урон (если задан). */
    private static void launch(Entity entity) {
        java.util.Random rand = entity.world.rand;
        entity.motionY = GameplayConfig.anomaly.springboardLaunchSpeed;
        entity.motionX += (rand.nextDouble() - 0.5) * 0.12;
        entity.motionZ += (rand.nextDouble() - 0.5) * 0.12;
        entity.velocityChanged = true; // сервер разошлёт новую скорость игроку и тем, кто видит объект
        entity.onGround = false;
        entity.fallDistance = 0.0F;
        if (entity instanceof EntityLivingBase && GameplayConfig.anomaly.springboardDamage > 0.0 && !(entity instanceof EntityPlayer
                && ((EntityPlayer) entity).capabilities.disableDamage)) {
            entity.hurtResistantTime = 0;
            entity.attackEntityFrom(SOURCE, (float) GameplayConfig.anomaly.springboardDamage);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        radius = SpringboardRules.clampRadius(tag.hasKey("radius") ? tag.getInteger("radius") : SpringboardRules.DEFAULT_RADIUS);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("radius", radius);
        return tag;
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readFromNBT(packet.getNbtCompound());
    }

    @Override
    public boolean shouldRefresh(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, net.minecraft.block.state.IBlockState oldState,
                                 net.minecraft.block.state.IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    /** Рисуем (искажение воздуха и метки) и вне блока: аномалия больше своего блока. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).grow(radius + 1.0);
    }
}
