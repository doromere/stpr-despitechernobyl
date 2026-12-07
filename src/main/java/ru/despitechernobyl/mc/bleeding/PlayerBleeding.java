package ru.despitechernobyl.mc.bleeding;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import ru.despitechernobyl.core.bleeding.BleedingSettings;
import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Кровотечение у игрока: capability Forge, сохраняется в данных игрока (обнуляется при смерти).
 */
public class PlayerBleeding implements ICapabilitySerializable<NBTTagCompound> {

    private static final String KEY = "level";

    @CapabilityInject(PlayerBleeding.class)
    public static Capability<PlayerBleeding> CAPABILITY = null;

    private BleedingState state = new BleedingState();

    public static BleedingSettings currentSettings() {
        GameplayConfig.Bleeding c = GameplayConfig.bleeding;
        return new BleedingSettings(
                c.baseHitChance, c.chancePerDamage, c.minPhysicalDamage, c.amountPerDamage,
                c.lightDecayPerSecond, c.mediumDecayPerSecond, c.heavyDecayPerSecond,
                c.lightDamagePerSecond, c.mediumDamagePerSecond, c.heavyDamagePerSecond);
    }

    public BleedingState getState() {
        return state;
    }

    public void setState(BleedingState state) {
        this.state = state == null ? new BleedingState() : state;
    }

    public static BleedingState of(EntityPlayer player) {
        PlayerBleeding holder = holder(player);
        return holder == null ? null : holder.state;
    }

    public static PlayerBleeding holder(EntityPlayer player) {
        return player == null ? null : player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerBleeding.class, new Capability.IStorage<PlayerBleeding>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerBleeding> capability, PlayerBleeding instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerBleeding> capability, PlayerBleeding instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerBleeding::new);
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
        tag.setDouble(KEY, state.getLevel());
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        state = new BleedingState(tag.getDouble(KEY));
    }
}
