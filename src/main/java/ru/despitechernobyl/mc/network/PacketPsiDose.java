package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.psi.ClientPsiState;

/** Сервер → клиент: накопленная доза пси-излучения (для окна «Химия» и эффектов на экране). */
public class PacketPsiDose implements IMessage {

    private float dose;

    public PacketPsiDose() {
    }

    public PacketPsiDose(float dose) {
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

    public static class Handler implements IMessageHandler<PacketPsiDose, IMessage> {
        @Override
        public IMessage onMessage(PacketPsiDose message, MessageContext ctx) {
            ClientPsiState.receive(message.dose);
            return null;
        }
    }
}
