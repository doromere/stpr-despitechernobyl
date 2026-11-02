package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.emission.ClientEmissionState;

/**
 * Сервер → клиент, раз в секунду во время выброса и при входе: фаза, стадия, сколько секунд осталось до следующего этапа
 * (до начала волны в предупреждениях, до конца волны в самой волне) и стоит ли игрок под крышей.
 */
public class PacketEmissionState implements IMessage {

    private int phase;
    private int stage;
    private float seconds;
    private boolean covered;

    public PacketEmissionState() {
    }

    public PacketEmissionState(int phase, int stage, float seconds, boolean covered) {
        this.phase = phase;
        this.stage = stage;
        this.seconds = seconds;
        this.covered = covered;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        phase = buf.readByte();
        stage = buf.readByte();
        seconds = buf.readFloat();
        covered = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(phase);
        buf.writeByte(stage);
        buf.writeFloat(seconds);
        buf.writeBoolean(covered);
    }

    public static class Handler implements IMessageHandler<PacketEmissionState, IMessage> {
        @Override
        public IMessage onMessage(PacketEmissionState message, MessageContext ctx) {
            ClientEmissionState.receiveState(message.phase, message.stage, message.seconds, message.covered);
            return null;
        }
    }
}
