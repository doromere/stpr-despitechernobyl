package ru.despitechernobyl.mc.economy;

import net.minecraft.entity.player.EntityPlayerMP;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketBalanceSync;

/** Отправка баланса рублей клиенту для показа в ПДА и будущих окнах торговли. */
public final class BalanceSync {

    private BalanceSync() {
    }

    public static void send(EntityPlayerMP player) {
        MoneyBalance balance = PlayerBalance.of(player);
        if (balance != null) {
            ModNetwork.CHANNEL.sendTo(new PacketBalanceSync(balance.getBalance()), player);
        }
    }
}
