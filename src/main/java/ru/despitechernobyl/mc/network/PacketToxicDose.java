package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.toxic.ClientToxicState;

/** Сервер → клиент: накопленная доза отравления химией (для окна «Химия» и эффектов на экране). */
public class PacketToxicDose implements IMessage {

    private float dose;

    public PacketToxicDose() {
    }

    public PacketToxicDose(float dose) {
        this.dose = dose;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dose = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(dose);
    }

    public static class Handler implements IMessageHandler<PacketToxicDose, IMessage> {
        @Override
        public IMessage onMessage(PacketToxicDose message, MessageContext ctx) {
            ClientToxicState.receive(message.dose);
            return null;
        }
    }
}
