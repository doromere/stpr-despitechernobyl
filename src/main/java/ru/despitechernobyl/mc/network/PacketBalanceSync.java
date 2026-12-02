package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;

/** Сервер -> клиент: текущий баланс рублей игрока. */
public class PacketBalanceSync implements IMessage {

    private long balance;

    public PacketBalanceSync() {
    }

    public PacketBalanceSync(long balance) {
        this.balance = balance;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        balance = buf.readLong();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(balance);
    }

    public static class Handler implements IMessageHandler<PacketBalanceSync, IMessage> {
        @Override
        public IMessage onMessage(PacketBalanceSync message, MessageContext ctx) {
            ClientBalanceState.receive(message.balance);
            return null;
        }
    }
}
