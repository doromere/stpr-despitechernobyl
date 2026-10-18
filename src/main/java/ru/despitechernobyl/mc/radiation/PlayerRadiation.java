package ru.despitechernobyl.mc.radiation;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import ru.despitechernobyl.core.radiation.RadiationSettings;
import ru.despitechernobyl.core.radiation.RadiationState;

/**
 * Привязка дозы радиации к игроку (capability Forge): живёт вместе с игроком и сохраняется в его данных.
 * Сами правила в {@link RadiationState}; здесь только хранение.
 */
public class PlayerRadiation implements ICapabilitySerializable<NBTTagCompound> {

    public static final RadiationSettings SETTINGS = RadiationSettings.defaults();
    private static final String KEY = "dose";

    @CapabilityInject(PlayerRadiation.class)
    public static Capability<PlayerRadiation> CAPABILITY = null;

    private RadiationState state = new RadiationState(SETTINGS);

    public RadiationState getState() {
        return state;
    }

    public void setState(RadiationState state) {
        this.state = state;
    }

    /** Состояние радиации игрока или null (только если у игрока ещё нет capability). */
    public static RadiationState of(EntityPlayer player) {
        PlayerRadiation holder = holder(player);
        return holder == null ? null : holder.state;
    }

    public static PlayerRadiation holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerRadiation.class, new Capability.IStorage<PlayerRadiation>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerRadiation> capability, PlayerRadiation instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerRadiation> capability, PlayerRadiation instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerRadiation::new);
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
        tag.setDouble(KEY, state.getDose());
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        state = new RadiationState(SETTINGS, tag.getDouble(KEY)); // нет записи: 0, лишнее обрежет RadiationState
    }
}
