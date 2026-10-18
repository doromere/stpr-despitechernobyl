package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.container.ClientContainerState;

/** Сервер → клиент: окно контейнера нужно закрыть (игрок отошёл, умер, контейнер исчез). */
public class PacketContainerClosed implements IMessage {

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<PacketContainerClosed, IMessage> {
        @Override
        public IMessage onMessage(PacketContainerClosed message, MessageContext ctx) {
            ClientContainerState.closeScreen();
            return null;
        }
    }
}
