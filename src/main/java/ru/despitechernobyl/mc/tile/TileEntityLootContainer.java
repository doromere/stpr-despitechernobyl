package ru.despitechernobyl.mc.tile;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityLockableLoot;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ContainerType;
import ru.despitechernobyl.core.RespawnClock;

/**
 * Хранит предметы контейнера и логику респавна лута.
 *
 * Респавн сделан «лениво», без постоянных тиков (экономит ресурсы сервера):
 * при открытии проверяем, прошло ли время. Если прошло, старое содержимое стирается
 * и заново бросается таблица лута. Время хранится в тиках мира и сохраняется в NBT.
 */
public class TileEntityLootContainer extends TileEntityLockableLoot {

    private ContainerType type;
    private NonNullList<ItemStack> items;
    /** Тик мира, начиная с которого лут можно обновить. -1 = ещё ни разу не заполнялся. */
    private long nextRefillTick = RespawnClock.NEVER_FILLED;

    /** Нужен Minecraft'у для загрузки из файла сохранения: тип восстановится из NBT. */
    public TileEntityLootContainer() {
        this(ContainerType.WOODEN_CRATE);
    }

    public TileEntityLootContainer(ContainerType type) {
        setType(type);
    }

    private void setType(ContainerType type) {
        this.type = type;
        this.items = NonNullList.withSize(type.getSize(), ItemStack.EMPTY);
    }

    /** Вызывать на сервере перед открытием GUI. */
    public void prepareForOpen() {
        long now = world.getTotalWorldTime();
        if (RespawnClock.isDue(now, nextRefillTick)) {
            items.clear();
            setLootTable(new ResourceLocation(Reference.MOD_ID, type.getLootTablePath()), world.rand.nextLong());
            nextRefillTick = RespawnClock.nextRefillAfter(now, type.getRespawnTicks());
            markDirty();
        }
    }

    /**
     * Админская команда: сделать так, чтобы при следующем открытии лут сразу бросился заново.
     * Само содержимое меняется при открытии, поэтому здесь достаточно сбросить время.
     */
    public void forceRefill() {
        nextRefillTick = RespawnClock.NEVER_FILLED;
        markDirty();
    }

    /** Сколько тиков осталось до возможного обновления. 0 = при следующем открытии обновится. */
    public long getTicksUntilRefill() {
        return RespawnClock.ticksUntil(world.getTotalWorldTime(), nextRefillTick);
    }

    public ContainerType getContainerType() {
        return type;
    }

    // --- Инвентарь ---

    @Override
    public int getSizeInventory() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    public String getName() {
        return hasCustomName() ? customName : "container." + Reference.MOD_ID + "." + type.getName();
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public String getGuiID() {
        return "minecraft:chest";
    }

    @Override
    public Container createContainer(InventoryPlayer playerInventory, EntityPlayer player) {
        fillWithLoot(player);
        return new ContainerChest(playerInventory, this, player);
    }

    // --- Сохранение ---

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        ContainerType loaded = ContainerType.WOODEN_CRATE;
        for (ContainerType candidate : ContainerType.values()) {
            if (candidate.getName().equals(compound.getString("DcType"))) {
                loaded = candidate;
            }
        }
        setType(loaded);
        nextRefillTick = compound.hasKey("NextRefill") ? compound.getLong("NextRefill") : RespawnClock.NEVER_FILLED;
        if (!checkLootAndRead(compound)) {
            ItemStackHelper.loadAllItems(compound, items);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setString("DcType", type.getName());
        compound.setLong("NextRefill", nextRefillTick);
        if (!checkLootAndWrite(compound)) {
            ItemStackHelper.saveAllItems(compound, items);
        }
        return compound;
    }
}
