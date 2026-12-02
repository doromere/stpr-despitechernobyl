package ru.despitechernobyl.mc.client.economy;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

/** Баланс рублей игрока на клиенте (для будущего показа в ПДА и окнах торговли). */
@SideOnly(Side.CLIENT)
public final class ClientBalanceState {

    private static volatile long balance;

    private ClientBalanceState() {
    }

    public static long getBalance() {
        return balance;
    }

    /** Вызывается из сетевого потока: переносим обновление в главный поток клиента. */
    public static void receive(final long newBalance) {
        Minecraft.getMinecraft().addScheduledTask(() -> balance = Math.max(0L, newBalance));
    }
}
