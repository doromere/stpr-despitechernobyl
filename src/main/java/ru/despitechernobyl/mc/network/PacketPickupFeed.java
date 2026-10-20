package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.hud.PickupFeedHud;

/**
 * Сервер → клиент: строка ленты подбора. {@code count} больше 0: подобран предмет {@code itemId}; 0: «Нет места» (идентификатор не нужен).
 */
public class PacketPickupFeed implements IMessage {

    private String itemId = "";
    private int count;

    public PacketPickupFeed() {
    }

    public PacketPickupFeed(String itemId, int count) {
        this.itemId = itemId == null ? "" : itemId;
        this.count = count;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        itemId = ByteBufUtils.readUTF8String(buf);
        count = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, itemId);
        buf.writeInt(count);
    }

    public static class Handler implements IMessageHandler<PacketPickupFeed, IMessage> {
        @Override
        public IMessage onMessage(PacketPickupFeed message, MessageContext ctx) {
            final String id = message.itemId;
            final int count = message.count;
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                if (count > 0) {
                    PickupFeedHud.pickup(id, count);
                } else {
                    PickupFeedHud.noSpace();
                }
            });
            return null;
        }
    }
}
