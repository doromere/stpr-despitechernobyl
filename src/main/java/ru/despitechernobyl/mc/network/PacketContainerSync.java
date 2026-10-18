package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.container.ClientContainerState;

/** Сервер → клиент: актуальное содержимое открытого контейнера (после любого изменения). */
public class PacketContainerSync implements IMessage {

    private byte[] grid = new byte[0];

    public PacketContainerSync() {
    }

    public PacketContainerSync(byte[] grid) {
        this.grid = grid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        grid = new byte[Math.min(buf.readableBytes(), buf.readUnsignedShort())];
        buf.readBytes(grid);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeShort(grid.length);
        buf.writeBytes(grid);
    }

    public static class Handler implements IMessageHandler<PacketContainerSync, IMessage> {
        @Override
        public IMessage onMessage(PacketContainerSync message, MessageContext ctx) {
            ClientContainerState.update(message.grid);
            return null;
        }
    }
}
