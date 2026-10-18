package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.stamina.ClientStaminaState;

/** Сервер → клиент: выносливость игрока (для шкалы на экране и запрета бега, когда игрок выдохся). */
public class PacketStamina implements IMessage {

    private float value;
    private float max; // предел сейчас (с учётом болезни)
    private float capacity; // полный запас тела и рюкзака
    private boolean exhausted;

    public PacketStamina() {
    }

    public PacketStamina(float value, float max, float capacity, boolean exhausted) {
        this.value = value;
        this.max = max;
        this.capacity = capacity;
        this.exhausted = exhausted;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        value = buf.readFloat();
        max = buf.readFloat();
        capacity = buf.readFloat();
        exhausted = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(value);
        buf.writeFloat(max);
        buf.writeFloat(capacity);
        buf.writeBoolean(exhausted);
    }

    public static class Handler implements IMessageHandler<PacketStamina, IMessage> {
        @Override
        public IMessage onMessage(PacketStamina message, MessageContext ctx) {
            ClientStaminaState.receive(message.value, message.max, message.capacity, message.exhausted);
            return null;
        }
    }
}
