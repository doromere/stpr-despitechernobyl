package ru.despitechernobyl.mc.inventory;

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
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.PlayerInventory;

/**
 * Привязка инвентаря-сетки к игроку (capability Forge): живёт вместе с игроком и сохраняется в его данных.
 * Сами правила в {@link PlayerInventory}; здесь только хранение.
 */
public class PlayerInventoryHolder implements ICapabilitySerializable<NBTTagCompound> {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String KEY = "grid";

    @CapabilityInject(PlayerInventoryHolder.class)
    public static Capability<PlayerInventoryHolder> CAPABILITY = null;

    private PlayerInventory inventory = new PlayerInventory();

    public PlayerInventory getInventory() {
        return inventory;
    }

    public void setInventory(PlayerInventory inventory) {
        this.inventory = inventory;
    }

    /** Инвентарь игрока или null (только если игрок ещё без capability). */
    public static PlayerInventory of(EntityPlayer player) {
        PlayerInventoryHolder holder = player.getCapability(CAPABILITY, null);
        return holder == null ? null : holder.inventory;
    }

    public static PlayerInventoryHolder holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerInventoryHolder.class, new Capability.IStorage<PlayerInventoryHolder>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerInventoryHolder> capability, PlayerInventoryHolder instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerInventoryHolder> capability, PlayerInventoryHolder instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerInventoryHolder::new);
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
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByteArray(KEY, InventoryCodec.encode(inventory));
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        if (!tag.hasKey(KEY)) {
            return;
        }
        try {
            InventoryCodec.Decoded decoded = InventoryCodec.decode(tag.getByteArray(KEY), ModItemCatalog.get());
            inventory = decoded.getInventory();
            if (!decoded.getLost().isEmpty()) {
                LOG.warn("Inventory loaded, but some items did not fit and were lost: {}", decoded.getLost());
            }
        } catch (IllegalArgumentException e) {
            LOG.error("Player inventory data is damaged, starting with an empty inventory", e);
        }
    }
}
