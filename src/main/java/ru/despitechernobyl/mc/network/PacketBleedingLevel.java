package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.bleeding.ClientBleedingState;

/** Сервер -> клиент: текущий уровень кровотечения игрока (0..100%). */
public class PacketBleedingLevel implements IMessage {

    private float level;

    public PacketBleedingLevel() {
    }

    public PacketBleedingLevel(float level) {
        this.level = level;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        level = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(level);
    }

    public static class Handler implements IMessageHandler<PacketBleedingLevel, IMessage> {
        @Override
        public IMessage onMessage(PacketBleedingLevel message, MessageContext ctx) {
            final float value = message.level;
            Minecraft.getMinecraft().addScheduledTask(() -> ClientBleedingState.setLevel(value));
            return null;
        }
    }
}
