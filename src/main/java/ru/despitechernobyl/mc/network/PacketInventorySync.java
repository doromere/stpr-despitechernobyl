package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;

/** Сервер → клиент: полное состояние инвентаря игрока (байты из InventoryCodec). */
public class PacketInventorySync implements IMessage {

    private static final int MAX_BYTES = 65536;

    private byte[] data = new byte[0];

    public PacketInventorySync() {
    }

    public PacketInventorySync(byte[] data) {
        this.data = data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int length = buf.readInt();
        if (length < 0 || length > MAX_BYTES || length > buf.readableBytes()) {
            data = new byte[0];
            return;
        }
        data = new byte[length];
        buf.readBytes(data);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }

    public static class Handler implements IMessageHandler<PacketInventorySync, IMessage> {
        @Override
        public IMessage onMessage(PacketInventorySync message, MessageContext ctx) {
            // Клиентский код вынесен в отдельный класс: на выделенном сервере он не загружается.
            ClientInventoryState.receive(message.data);
            return null;
        }
    }
}
