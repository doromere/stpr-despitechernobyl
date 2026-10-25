package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.anomaly.AnomalyEffects;

/** Сервер → клиент: аномалия сработала (пыль, листья, обломки и ударная волна в искажении воздуха). */
public class PacketAnomalyTrigger implements IMessage {

    private long pos;
    private int radius;

    public PacketAnomalyTrigger() {
    }

    public PacketAnomalyTrigger(BlockPos pos, int radius) {
        this.pos = pos.toLong();
        this.radius = radius;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        radius = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        buf.writeInt(radius);
    }

    public static class Handler implements IMessageHandler<PacketAnomalyTrigger, IMessage> {
        @Override
        public IMessage onMessage(PacketAnomalyTrigger message, MessageContext ctx) {
            AnomalyEffects.trigger(BlockPos.fromLong(message.pos), message.radius);
            return null;
        }
    }
}
