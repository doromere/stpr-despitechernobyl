package ru.despitechernobyl.mc.quest;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCodec;

/**
 * Capability Forge для хранения состояния квестов, выполнений, кулдаунов и сюжетных флагов игрока.
 */
public class PlayerQuestHolder implements ICapabilitySerializable<NBTTagCompound> {

    private static final String KEY_BYTES = "questData";

    @CapabilityInject(PlayerQuestHolder.class)
    public static Capability<PlayerQuestHolder> CAPABILITY = null;

    private PlayerQuestData data = new PlayerQuestData();

    public PlayerQuestData getData() {
        return data;
    }

    public void setData(PlayerQuestData next) {
        this.data = next == null ? new PlayerQuestData() : next;
    }

    public static PlayerQuestData of(EntityPlayer player) {
        PlayerQuestHolder holder = holder(player);
        return holder == null ? null : holder.getData();
    }

    public static PlayerQuestHolder holder(EntityPlayer player) {
        return player == null ? null : player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerQuestHolder.class, new Capability.IStorage<PlayerQuestHolder>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerQuestHolder> capability, PlayerQuestHolder instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerQuestHolder> capability, PlayerQuestHolder instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerQuestHolder::new);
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
        tag.setByteArray(KEY_BYTES, QuestCodec.encode(data));
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        if (tag != null && tag.hasKey(KEY_BYTES)) {
            this.data = QuestCodec.decode(tag.getByteArray(KEY_BYTES));
        } else {
            this.data = new PlayerQuestData();
        }
    }
}
