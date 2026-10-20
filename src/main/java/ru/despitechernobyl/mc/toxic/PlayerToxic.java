package ru.despitechernobyl.mc.toxic;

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
import ru.despitechernobyl.core.radiation.ToxicEffects;

/**
 * Доза отравления химией (токсичные зоны) у игрока: capability Forge, живёт с игроком и сохраняется в его данных.
 * Правила дозы те же, что у радиации ({@link RadiationState}), числа свои ({@link ToxicEffects#settings()}).
 */
public class PlayerToxic implements ICapabilitySerializable<NBTTagCompound> {

    public static final RadiationSettings SETTINGS = ToxicEffects.settings();
    private static final String KEY = "dose";

    @CapabilityInject(PlayerToxic.class)
    public static Capability<PlayerToxic> CAPABILITY = null;

    private RadiationState state = new RadiationState(SETTINGS);

    public RadiationState getState() {
        return state;
    }

    public void setState(RadiationState state) {
        this.state = state;
    }

    /** Состояние отравления игрока или null (если у игрока ещё нет capability). */
    public static RadiationState of(EntityPlayer player) {
        PlayerToxic holder = holder(player);
        return holder == null ? null : holder.state;
    }

    public static PlayerToxic holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerToxic.class, new Capability.IStorage<PlayerToxic>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerToxic> capability, PlayerToxic instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerToxic> capability, PlayerToxic instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerToxic::new);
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
