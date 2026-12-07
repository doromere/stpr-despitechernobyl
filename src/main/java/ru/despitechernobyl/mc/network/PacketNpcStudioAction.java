package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.mc.npc.NpcStudioCodec;
import ru.despitechernobyl.mc.npc.NpcStudioService;

/**
 * Клиент -> сервер: действия из Студии NPC v2 (открыть, сохранить, удалить, пресеты, инструменты маппера, переходы).
 */
public class PacketNpcStudioAction implements IMessage {

    public static final int ACTION_REQUEST_OPEN = 1;
    public static final int ACTION_SAVE = 2;
    public static final int ACTION_OPEN_TRADE_ADMIN = 3;
    public static final int ACTION_OPEN_QUEST_EDITOR = 4;
    public static final int ACTION_DELETE_NPC = 5;
    public static final int ACTION_SAVE_PRESET = 6;
    public static final int ACTION_DELETE_PRESET = 7;
    public static final int ACTION_MAPPER_SET_HOME = 8;
    public static final int ACTION_MAPPER_PULL_HERE = 9;

    private int action;
    private int entityId;
    private NpcStudioData data;
    private String textArg = "";

    public PacketNpcStudioAction() {
    }

    public PacketNpcStudioAction(int action, int entityId, NpcStudioData data, String textArg) {
        this.action = action;
        this.entityId = entityId;
        this.data = data;
        this.textArg = textArg == null ? "" : textArg;
    }

    public static PacketNpcStudioAction requestOpen(int entityId) {
        return new PacketNpcStudioAction(ACTION_REQUEST_OPEN, entityId, null, "");
    }

    public static PacketNpcStudioAction save(int entityId, NpcStudioData data) {
        return new PacketNpcStudioAction(ACTION_SAVE, entityId, data, "");
    }

    public static PacketNpcStudioAction openTradeAdmin(int entityId, NpcStudioData data) {
        return new PacketNpcStudioAction(ACTION_OPEN_TRADE_ADMIN, entityId, data, "");
    }

    public static PacketNpcStudioAction openQuestEditor(int entityId, NpcStudioData data) {
        return new PacketNpcStudioAction(ACTION_OPEN_QUEST_EDITOR, entityId, data, "");
    }

    public static PacketNpcStudioAction deleteNpc(int entityId) {
        return new PacketNpcStudioAction(ACTION_DELETE_NPC, entityId, null, "");
    }

    public static PacketNpcStudioAction savePreset(int entityId, NpcStudioData data, String label) {
        return new PacketNpcStudioAction(ACTION_SAVE_PRESET, entityId, data, label);
    }

    public static PacketNpcStudioAction deletePreset(int entityId, String presetId) {
        return new PacketNpcStudioAction(ACTION_DELETE_PRESET, entityId, null, presetId);
    }

    public static PacketNpcStudioAction setHomeHere(int entityId, NpcStudioData data) {
        return new PacketNpcStudioAction(ACTION_MAPPER_SET_HOME, entityId, data, "");
    }

    public static PacketNpcStudioAction pullNpcHere(int entityId, NpcStudioData data) {
        return new PacketNpcStudioAction(ACTION_MAPPER_PULL_HERE, entityId, data, "");
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readUnsignedByte();
        entityId = buf.readInt();
        textArg = ByteBufUtils.readUTF8String(buf);
        if (buf.readBoolean()) {
            data = NpcStudioCodec.readStudioData(buf);
        } else {
            data = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        buf.writeInt(entityId);
        ByteBufUtils.writeUTF8String(buf, textArg);
        if (data != null) {
            buf.writeBoolean(true);
            NpcStudioCodec.writeStudioData(buf, data);
        } else {
            buf.writeBoolean(false);
        }
    }

    public int getAction() {
        return action;
    }

    public int getEntityId() {
        return entityId;
    }

    public NpcStudioData getData() {
        return data;
    }

    public String getTextArg() {
        return textArg;
    }

    public static final class Handler implements IMessageHandler<PacketNpcStudioAction, IMessage> {
        @Override
        public IMessage onMessage(PacketNpcStudioAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> NpcStudioService.handleAction(player, message));
            return null;
        }
    }
}
