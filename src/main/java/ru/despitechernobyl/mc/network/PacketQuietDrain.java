package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.radiation.ClientQuietDrain;

/**
 * Сервер → клиент: «здоровье сейчас упадёт тихо» (медленная потеря от заражения). Minecraft на любую потерю здоровья трясёт камеру,
 * как от удара; для тихой потери клиент эту тряску гасит, чтобы зелёный и жёлтый уровни не выглядели ударами.
 */
public class PacketQuietDrain implements IMessage {

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<PacketQuietDrain, IMessage> {
        @Override
        public IMessage onMessage(PacketQuietDrain message, MessageContext ctx) {
            ClientQuietDrain.mark();
            return null;
        }
    }
}
