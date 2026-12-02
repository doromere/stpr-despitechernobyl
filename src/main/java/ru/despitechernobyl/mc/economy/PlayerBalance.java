package ru.despitechernobyl.mc.economy;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import ru.despitechernobyl.core.economy.MoneyBalance;

/**
 * Привязка денежного баланса (рублей) к игроку (capability Forge).
 * Правила счёта находятся в {@link MoneyBalance}.
 */
public class PlayerBalance implements ICapabilitySerializable<NBTTagCompound> {

    private static final String KEY = "balance";

    @CapabilityInject(PlayerBalance.class)
    public static Capability<PlayerBalance> CAPABILITY = null;

    private MoneyBalance balance = new MoneyBalance();

    public MoneyBalance getBalance() {
        return balance;
    }

    public void setBalance(MoneyBalance balance) {
        this.balance = balance != null ? balance : new MoneyBalance();
    }

    public static MoneyBalance of(EntityPlayer player) {
        PlayerBalance holder = holder(player);
        return holder == null ? null : holder.balance;
    }

    public static PlayerBalance holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerBalance.class, new Capability.IStorage<PlayerBalance>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerBalance> capability, PlayerBalance instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerBalance> capability, PlayerBalance instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerBalance::new);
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
        tag.setLong(KEY, balance.getBalance());
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        balance = new MoneyBalance(tag.getLong(KEY));
    }
}
