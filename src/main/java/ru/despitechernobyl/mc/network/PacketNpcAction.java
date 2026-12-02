package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.npc.NpcTradeService;
import ru.despitechernobyl.mc.npc.TraderSerializer;

/**
 * Клиент -> сервер: действия игрока в диалоге, окне торговли и админ-редакторе NPC.
 */
public class PacketNpcAction implements IMessage {

    public static final int OPEN_DIALOG = 0;
    public static final int OPEN_TRADE = 1;
    public static final int OPEN_ADMIN = 2;
    public static final int MEDIC_HEAL = 3;
    public static final int BUY = 4;
    public static final int ADMIN_ASSIGN = 5;
    public static final int ADMIN_RESTOCK = 6;
    public static final int ADMIN_SAVE = 7;
    public static final int ADMIN_CLEAR = 8;
    public static final int OPEN_BUYBACK = 9;
    public static final int SELL = 10;
    public static final int OPEN_REPAIR = 11;
    public static final int REPAIR_ITEM = 12;
    public static final int REPAIR_ALL = 13;
    public static final int OPEN_RESEARCH = 14;
    public static final int RESEARCH_ARTIFACT = 15;
    public static final int DIALOG_CHOICE = 16;
    public static final int DIALOG_ROOT = 17;
    public static final int OPEN_QUEST_EDITOR = 18;

    private int entityId;
    private int action;
    private int arg1;
    private int arg2;
    private int arg3;
    private String text = "";
    private TraderProfile profile;

    public PacketNpcAction() {
    }

    public PacketNpcAction(int entityId, int action, int arg1, int arg2, String text, TraderProfile profile) {
        this(entityId, action, arg1, arg2, 0, text, profile);
    }

    public PacketNpcAction(int entityId, int action, int arg1, int arg2, int arg3, String text, TraderProfile profile) {
        this.entityId = entityId;
        this.action = action;
        this.arg1 = arg1;
        this.arg2 = arg2;
        this.arg3 = arg3;
        this.text = text == null ? "" : text;
        this.profile = profile;
    }

    public static PacketNpcAction simple(int entityId, int action) {
        return new PacketNpcAction(entityId, action, 0, 0, 0, "", null);
    }

    public static PacketNpcAction buy(int entityId, int offerIndex, int quantity) {
        return new PacketNpcAction(entityId, BUY, offerIndex, quantity, 0, "", null);
    }

    public static PacketNpcAction sell(int entityId, int gridX, int gridY, int quantity, String itemId) {
        return new PacketNpcAction(entityId, SELL, gridX, gridY, quantity, itemId, null);
    }

    public static PacketNpcAction repairGrid(int entityId, int gridX, int gridY, String itemId) {
        return new PacketNpcAction(entityId, REPAIR_ITEM, 0, gridX, gridY, itemId, null);
    }

    public static PacketNpcAction repairEquipped(int entityId, int kindOrdinal, int slotIndex, String itemId) {
        return new PacketNpcAction(entityId, REPAIR_ITEM, 1, kindOrdinal, slotIndex, itemId, null);
    }

    public static PacketNpcAction researchGrid(int entityId, int gridX, int gridY, String itemId) {
        return new PacketNpcAction(entityId, RESEARCH_ARTIFACT, 0, gridX, gridY, itemId, null);
    }

    public static PacketNpcAction researchEquipped(int entityId, int slotIndex, String itemId) {
        return new PacketNpcAction(entityId, RESEARCH_ARTIFACT, 1, slotIndex, 0, itemId, null);
    }

    public static PacketNpcAction assign(int entityId, String profileId) {
        return new PacketNpcAction(entityId, ADMIN_ASSIGN, 0, 0, 0, profileId, null);
    }

    public static PacketNpcAction saveProfile(int entityId, TraderProfile profile, boolean restock) {
        return new PacketNpcAction(entityId, ADMIN_SAVE, restock ? 1 : 0, 0, 0, "", profile);
    }

    public static PacketNpcAction dialogChoice(int entityId, String nodeId, String choiceId) {
        String combined = (nodeId == null ? "" : nodeId) + "\n" + (choiceId == null ? "" : choiceId);
        return new PacketNpcAction(entityId, DIALOG_CHOICE, 0, 0, 0, combined, null);
    }

    public static PacketNpcAction dialogRoot(int entityId) {
        return new PacketNpcAction(entityId, DIALOG_ROOT, 0, 0, 0, "", null);
    }

    public static PacketNpcAction openQuestEditor(int entityId, String dialogId) {
        return new PacketNpcAction(entityId, OPEN_QUEST_EDITOR, 0, 0, 0, dialogId, null);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        action = buf.readUnsignedByte();
        arg1 = buf.readInt();
        arg2 = buf.readInt();
        arg3 = buf.readInt();
        text = ByteBufUtils.readUTF8String(buf);
        if (buf.readBoolean()) {
            profile = TraderSerializer.readBuf(buf);
        } else {
            profile = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeByte(action);
        buf.writeInt(arg1);
        buf.writeInt(arg2);
        buf.writeInt(arg3);
        ByteBufUtils.writeUTF8String(buf, text);
        buf.writeBoolean(profile != null);
        if (profile != null) {
            TraderSerializer.writeBuf(buf, profile);
        }
    }

    public static class Handler implements IMessageHandler<PacketNpcAction, IMessage> {
        @Override
        public IMessage onMessage(PacketNpcAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> NpcTradeService.handleAction(
                    player, message.entityId, message.action,
                    message.arg1, message.arg2, message.arg3, message.text, message.profile));
            return null;
        }
    }
}
