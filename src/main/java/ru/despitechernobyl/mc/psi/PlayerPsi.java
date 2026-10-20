package ru.despitechernobyl.mc.psi;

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
import ru.despitechernobyl.core.radiation.PsiEffects;

/**
 * Доза пси-излучения (пси-зоны) у игрока: capability Forge, живёт с игроком и сохраняется в его данных.
 * Правила дозы те же, что у радиации ({@link RadiationState}), числа свои ({@link PsiEffects#settings()}).
 */
public class PlayerPsi implements ICapabilitySerializable<NBTTagCompound> {

    public static final RadiationSettings SETTINGS = PsiEffects.settings();
    private static final String KEY = "dose";

    @CapabilityInject(PlayerPsi.class)
    public static Capability<PlayerPsi> CAPABILITY = null;

    private RadiationState state = new RadiationState(SETTINGS);

    public RadiationState getState() {
        return state;
    }

    public void setState(RadiationState state) {
        this.state = state;
    }

    /** Состояние пси-излучения игрока или null (если у игрока ещё нет capability). */
    public static RadiationState of(EntityPlayer player) {
        PlayerPsi holder = holder(player);
        return holder == null ? null : holder.state;
    }

    public static PlayerPsi holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerPsi.class, new Capability.IStorage<PlayerPsi>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerPsi> capability, PlayerPsi instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerPsi> capability, PlayerPsi instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerPsi::new);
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
