package ru.despitechernobyl.mc.thermal;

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
import ru.despitechernobyl.core.radiation.ThermalEffects;

/**
 * Доза термического заражения (перегрева в горячих зонах) у игрока: capability Forge, живёт с игроком и сохраняется в его данных.
 * Правила дозы те же, что у радиации ({@link RadiationState}), числа свои ({@link ThermalEffects#settings()}).
 */
public class PlayerThermal implements ICapabilitySerializable<NBTTagCompound> {

    public static final RadiationSettings SETTINGS = ThermalEffects.settings();
    private static final String KEY = "dose";

    @CapabilityInject(PlayerThermal.class)
    public static Capability<PlayerThermal> CAPABILITY = null;

    private RadiationState state = new RadiationState(SETTINGS);

    public RadiationState getState() {
        return state;
    }

    public void setState(RadiationState state) {
        this.state = state;
    }

    /** Состояние перегрева игрока или null (если у игрока ещё нет capability). */
    public static RadiationState of(EntityPlayer player) {
        PlayerThermal holder = holder(player);
        return holder == null ? null : holder.state;
    }

    public static PlayerThermal holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerThermal.class, new Capability.IStorage<PlayerThermal>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerThermal> capability, PlayerThermal instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerThermal> capability, PlayerThermal instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerThermal::new);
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
        state = new RadiationState(SETTINGS, tag.getDouble(KEY));
    }
}
