package ru.despitechernobyl.mc.anomaly;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import ru.despitechernobyl.core.anomaly.FuzzRules;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Маркер аномалии «Жгучий пух» (по мотивам S.T.A.L.K.E.R.: занавес из пуха, свисающий с потолка, самая лёгкая аномалия). Ставится на потолок: блок
 * маркера стоит в воздухе прямо под перекрытием, а пух свисает от его верхней грани вниз до пола (длина считается по блокам, но не больше
 * {@code fuzzMaxLength}). Работает всё время, без срабатывания: каждое живое существо, которое касается пуха, каждые 5 тиков получает небольшой ожог.
 * Не поджигает и не реагирует на болты (как в оригинале). Обычная броня не спасает, урон режет только защита от жара.
 * Правила: {@link FuzzRules}; настройки: раздел anomaly в gameplay.cfg. Длину считает сервер раз в секунду и передаёт клиенту вместе с радиусом.
 */
public class TileEntityFuzz extends TileEntityAnomaly {

    /** Источник урона: броня не спасает, это ожог (в сообщении о смерти «обожжён жгучим пухом»). */
    public static final DamageSource SOURCE = new DamageSource("anomaly_fuzz").setDamageBypassesArmor().setFireDamage();

    /** Длина пуха, блоков; -1 пока сервер её не посчитал (клиент до первого сообщения рисует по настройке). */
    private int length = -1;

    public TileEntityFuzz() {
        radius = FuzzRules.DEFAULT_RADIUS;
    }

    @Override
    public Kind getKind() {
        return Kind.FUZZ;
    }

    /** Длина пуха в блоках (клиент берёт то, что передал сервер). */
    public int length() {
        int max = Math.max(FuzzRules.MIN_LENGTH, Math.min(FuzzRules.MAX_LENGTH, GameplayConfig.anomaly.fuzzMaxLength));
        return length > 0 ? length : max;
    }

    /** Высота верхней грани пуха (потолок), блоков. */
    public double top() {
        return FuzzRules.top(pos.getY());
    }

    /** Высота нижнего конца пуха, блоков. */
    public double bottom() {
        return FuzzRules.bottom(pos.getY(), length());
    }

    /** Считает длину по блокам: сколько клеток от маркера вниз до пола (пол это первый блок, который не пропускает ходьбу). */
    private void refreshLength() {
        int max = Math.max(FuzzRules.MIN_LENGTH, Math.min(FuzzRules.MAX_LENGTH, GameplayConfig.anomaly.fuzzMaxLength));
        int free = 0;
        while (free < max && !world.getBlockState(pos.down(free)).getMaterial().blocksMovement()) {
            free++;
        }
        int now = FuzzRules.columnLength(free, max);
        if (now != length) {
            length = now;
            markDirty();
            net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3); // клиенту уйдёт новая длина
        }
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        long time = world.getTotalWorldTime();
        if (length < 0 || (time + pos.getX() + pos.getZ()) % 20L == 0L) {
            refreshLength();
        }
        if (time % FuzzRules.PULSE_TICKS != 0L) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double top = top();
        double bottom = bottom();
        AxisAlignedBB box = new AxisAlignedBB(cx - radius - 1.0, bottom, cz - radius - 1.0, cx + radius + 1.0, top, cz + radius + 1.0);
        boolean touched = false;
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, box)) {
            if (!(entity instanceof EntityLivingBase) || !canAffect(entity)) {
                continue; // болты и предметы пух не замечает
            }
            AxisAlignedBB bb = entity.getEntityBoundingBox();
            if (!FuzzRules.touches(entity.posX - cx, entity.posZ - cz, entity.width * 0.5, bb.minY, bb.maxY, radius, bottom, top)) {
                continue;
            }
            touched = true;
            burn((EntityLivingBase) entity);
        }
        if (touched) {
            ModNetwork.CHANNEL.sendToAllAround(new PacketAnomalyTrigger(pos, radius, PacketAnomalyTrigger.FUZZ_TOUCH),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), cx, pos.getY(), cz, 64.0));
        }
    }

    /** Один ожог: урон в секунду режется защитой от жара. */
    private void burn(EntityLivingBase entity) {
        if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) {
            return;
        }
        double rating = 0.0;
        if (entity instanceof EntityPlayerMP) {
            EntityPlayerMP playerMp = (EntityPlayerMP) entity;
            PlayerInventory inv = PlayerInventoryHolder.of(playerMp);
            rating = inv == null ? 0.0 : inv.protectionRating(HazardType.THERMAL);
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearHazard(playerMp, HazardType.THERMAL,
                    ru.despitechernobyl.core.artifact.ArtifactWear.ANOMALY_PULSE_FAST);
        }
        float damage = (float) FuzzRules.pulseDamage(GameplayConfig.anomaly.fuzzDamage, rating, GameplayConfig.anomaly.fuzzLevel);
        if (damage > 0.0F) {
            entity.hurtResistantTime = 0;
            entity.attackEntityFrom(SOURCE, damage);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        length = tag.hasKey("length") ? tag.getInteger("length") : -1;
        if (!tag.hasKey("radius")) {
            radius = FuzzRules.DEFAULT_RADIUS;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("length", length);
        return tag;
    }

    /** Рисуется и вне своего блока: пух свисает вниз. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos.getX() - radius, bottom(), pos.getZ() - radius, pos.getX() + radius + 1.0, top(), pos.getZ() + radius + 1.0);
    }
}
