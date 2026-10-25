package ru.despitechernobyl.mc.tile;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ContainerType;
import ru.despitechernobyl.core.RespawnClock;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.props.ObjectTransform;
import ru.despitechernobyl.mc.inventory.ItemCondition;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/**
 * Хранит содержимое контейнера (сетка предметов, как у рюкзака) и логику респавна лута.
 *
 * Респавн сделан «лениво», без постоянных тиков (экономит ресурсы сервера):
 * при открытии проверяем, прошло ли время. Если прошло, старое содержимое стирается
 * и заново бросается таблица лута (обычные таблицы Minecraft, результат раскладывается в сетку). Время хранится в тиках мира и сохраняется в NBT.
 */
public class TileEntityLootContainer extends TileEntity {

    private ContainerType type;
    private InventoryGrid grid;
    /** Тик мира, начиная с которого лут можно обновить. -1 = ещё ни разу не заполнялся. */
    private long nextRefillTick = RespawnClock.NEVER_FILLED;

    /** Размер, поворот и смещение модели, заданные редактором объектов (по умолчанию ничего не изменено). */
    private ObjectTransform transform = ObjectTransform.IDENTITY;

    /** Нужен Minecraft'у для загрузки из файла сохранения: тип восстановится из NBT. */
    public TileEntityLootContainer() {
        this(ContainerType.WOODEN_CRATE);
    }

    public TileEntityLootContainer(ContainerType type) {
        setType(type);
    }

    private void setType(ContainerType type) {
        this.type = type;
        this.grid = new InventoryGrid(type.getGridWidth(), type.getGridHeight(), ru.despitechernobyl.core.inventory.InventoryDefaults.ALLOW_ROTATION);
    }

    /** Вызывать на сервере перед открытием окна. */
    public void prepareForOpen() {
        long now = world.getTotalWorldTime();
        if (RespawnClock.isDue(now, nextRefillTick)) {
            setType(type); // пустая сетка
            fillWithLoot();
            nextRefillTick = RespawnClock.nextRefillAfter(now, type.getRespawnTicks());
            markDirty();
        }
    }

    /** Бросает таблицу лута контейнера и раскладывает выпавшее по сетке (что не поместилось, пропадает). */
    private void fillWithLoot() {
        if (!(world instanceof WorldServer)) {
            return;
        }
        LootTable table = world.getLootTableManager().getLootTableFromLocation(new ResourceLocation(Reference.MOD_ID, type.getLootTablePath()));
        LootContext context = new LootContext.Builder((WorldServer) world).build();
        for (ItemStack stack : table.generateLootForPools(world.rand, context)) {
            if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
                continue;
            }
            grid.add(ModItemCatalog.get().get(stack.getItem().getRegistryName().toString()), stack.getCount(), ItemCondition.readState(stack));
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

    /**
     * Блок меняет состояние (редактор переключает {@code edited}, поворот), а ящик с лутом и настройками модели остаётся прежним.
     * По умолчанию Forge пересоздаёт TileEntity мода при любой смене состояния и всё содержимое пропадает, поэтому обновляем только при смене самого блока.
     */
    @Override
    public boolean shouldRefresh(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, net.minecraft.block.state.IBlockState oldState,
                                 net.minecraft.block.state.IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    public ObjectTransform getTransform() {
        return transform;
    }

    /** Новые настройки модели. На сервере вызывайте через {@link ru.despitechernobyl.mc.block.BlockLootContainer#applyTransform}: он ещё переключит способ рисования и разошлёт клиентам. */
    public void setTransform(ObjectTransform newTransform) {
        transform = newTransform == null ? ObjectTransform.IDENTITY : newTransform;
        markDirty();
    }

    private static NBTTagCompound transformToNbt(ObjectTransform t) {
        NBTTagCompound tag = new NBTTagCompound();
        double[] v = t.toArray();
        String[] names = {"sx", "sy", "sz", "yaw", "pitch", "roll", "ox", "oy", "oz"};
        for (int i = 0; i < v.length; i++) {
            tag.setFloat(names[i], (float) v[i]);
        }
        return tag;
    }

    private static ObjectTransform transformFromNbt(NBTTagCompound tag) {
        String[] names = {"sx", "sy", "sz", "yaw", "pitch", "roll", "ox", "oy", "oz"};
        double[] v = ObjectTransform.IDENTITY.toArray();
        for (int i = 0; i < v.length; i++) {
            if (tag.hasKey(names[i])) {
                v[i] = tag.getFloat(names[i]);
            }
        }
        return ObjectTransform.fromArray(v);
    }

    // --- Синхронизация с клиентами: только настройки модели (содержимое ящика клиентам не отправляется) ---

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = super.writeToNBT(new NBTTagCompound()); // только тип блока и координаты
        tag.setTag("Xf", transformToNbt(transform));
        return tag;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        handleUpdateTag(packet.getNbtCompound());
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        transform = tag.hasKey("Xf") ? transformFromNbt(tag.getCompoundTag("Xf")) : ObjectTransform.IDENTITY;
    }

    /** Модель может торчать за пределы блока (увеличенная или сдвинутая): рисуем и в соседних блоках. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).grow(3.0);
    }

    public ContainerType getContainerType() {
        return type;
    }

    /** Содержимое контейнера. Изменив его, вызовите {@link #markDirty()}. */
    public InventoryGrid getGrid() {
        return grid;
    }

    /** Ключ перевода названия контейнера (container.despitechernobyl.<имя>). */
    public String getNameKey() {
        return "container." + Reference.MOD_ID + "." + type.getName();
    }

    /** Содержимое как обычные стопки Minecraft (чтобы выбросить при разрушении блока). Предметы, которых нет в игре, пропускаются. */
    public List<ItemStack> toItemStacks() {
        List<ItemStack> result = new ArrayList<>();
        for (PlacedItem placed : grid.items()) {
            ItemStack stack = ItemCondition.toStack(placed, placed.getCount());
            if (stack != null) {
                result.add(stack);
            }
        }
        return result;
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
        transform = compound.hasKey("Xf") ? transformFromNbt(compound.getCompoundTag("Xf")) : ObjectTransform.IDENTITY;
        nextRefillTick = compound.hasKey("NextRefill") ? compound.getLong("NextRefill") : RespawnClock.NEVER_FILLED;
        if (compound.hasKey("Grid")) {
            try {
                grid = GridCodec.decode(compound.getByteArray("Grid"), type.getGridWidth(), type.getGridHeight(), ModItemCatalog.get());
            } catch (IllegalArgumentException e) {
                nextRefillTick = RespawnClock.NEVER_FILLED; // повреждённое содержимое: при открытии лут бросится заново
            }
        } else if (compound.hasKey("Items")) {
            // сохранение до перехода на сетку: обычные стопки Minecraft кладём в сетку
            NonNullList<ItemStack> legacy = NonNullList.withSize(64, ItemStack.EMPTY);
            ItemStackHelper.loadAllItems(compound, legacy);
            for (ItemStack stack : legacy) {
                if (!stack.isEmpty() && stack.getItem().getRegistryName() != null) {
                    grid.add(ModItemCatalog.get().get(stack.getItem().getRegistryName().toString()), stack.getCount());
                }
            }
        } else if (compound.hasKey("LootTable")) {
            nextRefillTick = RespawnClock.NEVER_FILLED; // ящик ещё не открывали: лут бросится при первом открытии
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setString("DcType", type.getName());
        compound.setLong("NextRefill", nextRefillTick);
        compound.setByteArray("Grid", GridCodec.encode(grid));
        if (!transform.isIdentity()) {
            compound.setTag("Xf", transformToNbt(transform));
        }
        return compound;
    }
}
