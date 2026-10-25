package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.crafting.ClientCraftingState;

/** Сервер → клиент: какие рецепты изучены, идущий крафт (рецепт и доля готовности) и результат последнего действия (код). */
public class PacketWorkbenchState implements IMessage {

    private List<String> learned = new ArrayList<>();
    private String jobRecipe = "";
    private float progress;
    private int notice;

    public PacketWorkbenchState() {
    }

    public PacketWorkbenchState(List<String> learned, String jobRecipe, float progress, int notice) {
        this.learned = learned;
        this.jobRecipe = jobRecipe == null ? "" : jobRecipe;
        this.progress = progress;
        this.notice = notice;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readUnsignedShort();
        learned = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            learned.add(ByteBufUtils.readUTF8String(buf));
        }
        jobRecipe = ByteBufUtils.readUTF8String(buf);
        progress = buf.readFloat();
        notice = buf.readUnsignedByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeShort(Math.min(learned.size(), 65535));
        for (int i = 0; i < Math.min(learned.size(), 65535); i++) {
            ByteBufUtils.writeUTF8String(buf, learned.get(i));
        }
        ByteBufUtils.writeUTF8String(buf, jobRecipe);
        buf.writeFloat(progress);
        buf.writeByte(notice);
    }

    public static class Handler implements IMessageHandler<PacketWorkbenchState, IMessage> {
        @Override
        public IMessage onMessage(PacketWorkbenchState message, MessageContext ctx) {
            ClientCraftingState.receive(message.learned, message.jobRecipe, message.progress, message.notice);
            return null;
        }
    }
}
