package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.anomaly.AnomalyEffects;

/** Сервер → клиент: аномалия сработала (трамплин: пыль, листья, обломки и ударная волна; воронка: начало втягивания и разряд; электра: искры заряда и разряд молний; жарка: разогрев и столб пламени). */
public class PacketAnomalyTrigger implements IMessage {

    /** Что случилось: трамплин подбросил, воронка начала втягивать, воронка разрядилась, электра зарядилась, электра ударила, жарка разогревается, жарка выбросила пламя. */
    public static final int SPRINGBOARD_LAUNCH = 0;
    public static final int VORTEX_CHARGE = 1;
    public static final int VORTEX_DISCHARGE = 2;
    public static final int ELECTRA_CHARGE = 3;
    public static final int ELECTRA_DISCHARGE = 4;
    public static final int FRY_CHARGE = 5;
    public static final int FRY_ERUPT = 6;

    private long pos;
    private int radius;
    private int event;

    public PacketAnomalyTrigger() {
    }

    public PacketAnomalyTrigger(BlockPos pos, int radius, int event) {
        this.pos = pos.toLong();
        this.radius = radius;
        this.event = event;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        radius = buf.readInt();
        event = buf.readUnsignedByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        buf.writeInt(radius);
        buf.writeByte(event);
    }

    public static class Handler implements IMessageHandler<PacketAnomalyTrigger, IMessage> {
        @Override
        public IMessage onMessage(PacketAnomalyTrigger message, MessageContext ctx) {
            AnomalyEffects.trigger(BlockPos.fromLong(message.pos), message.radius, message.event);
            return null;
        }
    }
}
