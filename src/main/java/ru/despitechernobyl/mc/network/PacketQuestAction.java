package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.quest.QuestService;

/**
 * Клиент -> сервер: действия игрока в журнале квестов (отслеживать или отказаться).
 */
public class PacketQuestAction implements IMessage {

    public static final int TRACK = 0;
    public static final int ABANDON = 1;

    private int action;
    private String questId = "";

    public PacketQuestAction() {
    }

    public PacketQuestAction(int action, String questId) {
        this.action = action;
        this.questId = questId == null ? "" : questId;
    }

    public static PacketQuestAction track(String questId) {
        return new PacketQuestAction(TRACK, questId);
    }

    public static PacketQuestAction abandon(String questId) {
        return new PacketQuestAction(ABANDON, questId);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readUnsignedByte();
        questId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        ByteBufUtils.writeUTF8String(buf, questId);
    }

    public static class Handler implements IMessageHandler<PacketQuestAction, IMessage> {
        @Override
        public IMessage onMessage(PacketQuestAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> QuestService.handleClientAction(player, message.action, message.questId));
            return null;
        }
    }
}
