package ru.despitechernobyl.mc.stash;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.StashDefaults;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/**
 * Хранит официальный личный схрон игрока (capability Forge): привязан к UUID игрока,
 * сохраняется в playerdata, переживает смерть и доступен с любого блока официального схрона.
 */
public class PlayerStashHolder implements ICapabilitySerializable<NBTTagCompound> {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String KEY_GRID = "grid";
    private static final String KEY_WIDTH = "width";
    private static final String KEY_HEIGHT = "height";

    @CapabilityInject(PlayerStashHolder.class)
    public static Capability<PlayerStashHolder> CAPABILITY = null;

    private InventoryGrid grid = StashDefaults.createGrid(GameplayConfig.stash.gridRows, GameplayConfig.stash.maxWeightKg);

    /** Возвращает сетку, при необходимости подгоняя её размер и предел веса под актуальный конфиг без потери предметов. */
    public InventoryGrid ensureConfigured() {
        int rows = GameplayConfig.stash.gridRows;
        double maxW = GameplayConfig.stash.maxWeightKg;
        if (grid == null || grid.getWidth() != StashDefaults.GRID_WIDTH
                || grid.getHeight() != rows
                || Math.abs(grid.getMaxWeight() - maxW) > 0.001) {
            grid = StashDefaults.resizeAndLimit(grid, rows, maxW);
        }
        return grid;
    }

    public void setGrid(InventoryGrid newGrid) {
        this.grid = newGrid != null
                ? StashDefaults.resizeAndLimit(newGrid, GameplayConfig.stash.gridRows, GameplayConfig.stash.maxWeightKg)
                : StashDefaults.createGrid(GameplayConfig.stash.gridRows, GameplayConfig.stash.maxWeightKg);
    }

    public static InventoryGrid of(EntityPlayer player) {
        PlayerStashHolder holder = holder(player);
        return holder == null ? null : holder.ensureConfigured();
    }

    public static PlayerStashHolder holder(EntityPlayer player) {
        return player == null ? null : player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerStashHolder.class, new Capability.IStorage<PlayerStashHolder>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerStashHolder> capability, PlayerStashHolder instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerStashHolder> capability, PlayerStashHolder instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerStashHolder::new);
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CAPABILITY;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        return capability == CAPABILITY ? (T) this : null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        InventoryGrid active = ensureConfigured();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(KEY_WIDTH, active.getWidth());
        tag.setInteger(KEY_HEIGHT, active.getHeight());
        tag.setByteArray(KEY_GRID, GridCodec.encode(active));
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        if (!tag.hasKey(KEY_GRID)) {
            return;
        }
        int w = tag.hasKey(KEY_WIDTH) ? Math.max(1, tag.getInteger(KEY_WIDTH)) : StashDefaults.GRID_WIDTH;
        int h = tag.hasKey(KEY_HEIGHT) ? Math.max(1, tag.getInteger(KEY_HEIGHT)) : GameplayConfig.stash.gridRows;
        try {
            InventoryGrid decoded = GridCodec.decode(tag.getByteArray(KEY_GRID), w, h, GameplayConfig.stash.maxWeightKg, ModItemCatalog.get());
            grid = StashDefaults.resizeAndLimit(decoded, GameplayConfig.stash.gridRows, GameplayConfig.stash.maxWeightKg);
        } catch (IllegalArgumentException e) {
            LOG.error("Player stash data is damaged, starting with an empty stash", e);
        }
    }
}
