package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import java.io.IOException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/** Клиент → сервер: «переложи предмет». Сервер проверяет сам и в любом случае отвечает актуальным состоянием. */
public class PacketInventoryAction implements IMessage {

    private InventoryAction action;

    public PacketInventoryAction() {
    }

    public PacketInventoryAction(InventoryAction action) {
        this.action = action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            action = InventoryAction.read(new ByteBufInputStream(buf));
        } catch (IOException | RuntimeException e) {
            action = null; // мусор: сервер проигнорирует
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        try {
            action.write(new ByteBufOutputStream(buf));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static class Handler implements IMessageHandler<PacketInventoryAction, IMessage> {
        @Override
        public IMessage onMessage(PacketInventoryAction message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final InventoryAction action = message.action;
            player.getServerWorld().addScheduledTask(() -> {
                PlayerInventory inv = PlayerInventoryHolder.of(player);
                if (inv != null && action != null) {
                    inv.apply(action);
                }
                ModNetwork.syncInventory(player); // и при успехе, и при отказе: клиент всегда видит правду сервера
            });
            return null;
        }
    }
}
