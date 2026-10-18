package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.radiation.ClientRadiationState;

/** Сервер → клиент: накопленная доза радиации игрока (для окна радиации на экране). */
public class PacketRadiationDose implements IMessage {

    private float dose;

    public PacketRadiationDose() {
    }

    public PacketRadiationDose(float dose) {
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

    public static class Handler implements IMessageHandler<PacketRadiationDose, IMessage> {
        @Override
        public IMessage onMessage(PacketRadiationDose message, MessageContext ctx) {
            // Клиентский код вынесен в отдельный класс: на выделенном сервере он не загружается.
            ClientRadiationState.receive(message.dose);
            return null;
        }
    }
}
