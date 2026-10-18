package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import java.io.IOException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.inventory.ContainerAction;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.container.ContainerSessions;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Клиент → сервер: «переложи предмет» в открытом контейнере. Сервер сам проверяет, что контейнер открыт и рядом,
 * выполняет правила ядра и в любом случае отвечает актуальным состоянием обеих сеток.
 */
public class PacketContainerAction implements IMessage {

    private ContainerAction action;

    public PacketContainerAction() {
    }

    public PacketContainerAction(ContainerAction action) {
        this.action = action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            action = ContainerAction.read(new ByteBufInputStream(buf));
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

    public static class Handler implements IMessageHandler<PacketContainerAction, IMessage> {
        @Override
        public IMessage onMessage(PacketContainerAction message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final ContainerAction action = message.action;
            player.getServerWorld().addScheduledTask(() -> {
                TileEntityLootContainer tile = ContainerSessions.tileFor(player);
                PlayerInventory inv = PlayerInventoryHolder.of(player);
                if (tile == null || inv == null || action == null) {
                    return;
                }
                if (action.applyTo(inv.getGrid(), tile.getGrid())) {
                    tile.markDirty();
                }
                ModNetwork.syncInventory(player);
                ContainerSessions.syncAll(tile); // и при успехе, и при отказе: клиент всегда видит правду сервера
            });
            return null;
        }
    }
}
