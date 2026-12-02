package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.quest.QuestSerializer;
import ru.despitechernobyl.mc.quest.QuestService;

/**
 * Клиент -> сервер: команды визуального редактора схем квестов и диалогов (только OP).
 */
public class PacketQuestEditorAction implements IMessage {

    public static final int SAVE_WORLD = 0;
    public static final int EXPORT_JSON = 1;
    public static final int RESET_WORLD = 2;
    public static final int TEST_RESET_SELF = 3;
    public static final int TEST_START_QUEST = 4;

    private int action;
    private String payload = "";

    public PacketQuestEditorAction() {
    }

    public PacketQuestEditorAction(int action, String payload) {
        this.action = action;
        this.payload = payload == null ? "" : payload;
    }

    public static PacketQuestEditorAction saveWorld(String catalogJson) {
        return new PacketQuestEditorAction(SAVE_WORLD, catalogJson);
    }

    public static PacketQuestEditorAction exportJson(String catalogJson) {
        return new PacketQuestEditorAction(EXPORT_JSON, catalogJson);
    }

    public static PacketQuestEditorAction resetWorld() {
        return new PacketQuestEditorAction(RESET_WORLD, "");
    }

    public static PacketQuestEditorAction testResetSelf() {
        return new PacketQuestEditorAction(TEST_RESET_SELF, "");
    }

    public static PacketQuestEditorAction testStartQuest(String questId) {
        return new PacketQuestEditorAction(TEST_START_QUEST, questId);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readUnsignedByte();
        payload = QuestSerializer.readLargeUtf8(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        QuestSerializer.writeLargeUtf8(buf, payload);
    }

    public static class Handler implements IMessageHandler<PacketQuestEditorAction, IMessage> {
        @Override
        public IMessage onMessage(PacketQuestEditorAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() ->
                    QuestService.handleEditorAction(player, message.action, message.payload));
            return null;
        }
    }
}
