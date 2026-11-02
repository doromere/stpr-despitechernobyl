package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.emission.ClientEmissionState;

/**
 * Сервер → клиент: что произошло с выбросом (началось предупреждение, пришёл удар, выброс закончился). Тип это номер
 * {@code EmissionEvent.Type}; {@code covered}: был ли игрок под крышей в момент события (важно для удара).
 */
public class PacketEmissionEvent implements IMessage {

    private int type;
    private int stage;
    private boolean covered;

    public PacketEmissionEvent() {
    }

    public PacketEmissionEvent(int type, int stage, boolean covered) {
        this.type = type;
        this.stage = stage;
        this.covered = covered;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        type = buf.readByte();
        stage = buf.readByte();
        covered = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(type);
        buf.writeByte(stage);
        buf.writeBoolean(covered);
    }

    public static class Handler implements IMessageHandler<PacketEmissionEvent, IMessage> {
        @Override
        public IMessage onMessage(PacketEmissionEvent message, MessageContext ctx) {
            ClientEmissionState.receiveEvent(message.type, message.stage, message.covered);
            return null;
        }
    }
}
