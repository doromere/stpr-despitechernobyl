package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.item.ClientItemUse;

/**
 * Сервер → клиент: началось применение предмета (например, антирада) или закончилось/прервалось.
 * Это та точка, куда потом подключится анимация: клиент знает, какой предмет и сколько секунд длится применение.
 */
public class PacketItemUse implements IMessage {

    private String itemId = "";
    private float seconds; // 0: применение закончено или прервано

    public PacketItemUse() {
    }

    public PacketItemUse(String itemId, float seconds) {
        this.itemId = itemId;
        this.seconds = seconds;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        itemId = ByteBufUtils.readUTF8String(buf);
        seconds = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, itemId);
        buf.writeFloat(seconds);
    }

    public static class Handler implements IMessageHandler<PacketItemUse, IMessage> {
        @Override
        public IMessage onMessage(PacketItemUse message, MessageContext ctx) {
            ClientItemUse.receive(message.itemId, message.seconds);
            return null;
        }
    }
}
