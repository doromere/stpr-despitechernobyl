package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.thermal.ClientThermalState;

/** Сервер → клиент: накопленная доза термического заражения (для окна «Термо» и эффектов на экране). */
public class PacketThermalDose implements IMessage {

    private float dose;

    public PacketThermalDose() {
    }

    public PacketThermalDose(float dose) {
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

    public static class Handler implements IMessageHandler<PacketThermalDose, IMessage> {
        @Override
        public IMessage onMessage(PacketThermalDose message, MessageContext ctx) {
            ClientThermalState.receive(message.dose);
            return null;
        }
    }
}
