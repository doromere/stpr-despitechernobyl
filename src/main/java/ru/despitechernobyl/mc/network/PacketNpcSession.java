package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.mc.client.npc.ClientNpcState;
import ru.despitechernobyl.mc.npc.TraderSerializer;
import ru.despitechernobyl.mc.quest.QuestSerializer;

/**
 * Сервер -> клиент: открытие или обновление окна диалога, торговли или админ-редактора NPC.
 */
public class PacketNpcSession implements IMessage {

    public static final int MODE_CLOSE = 0;
    public static final int MODE_DIALOG = 1;
    public static final int MODE_TRADE = 2;
    public static final int MODE_ADMIN = 3;
    public static final int MODE_BUYBACK = 4;
    public static final int MODE_REPAIR = 5;
    public static final int MODE_RESEARCH = 6;

    private int mode;
    private int entityId;
    private String npcEntityName = "";
    private TraderProfile profile;
    private int[] remainingStock = new int[0];
    private String notice = "";
    private boolean noticeError;
    private boolean canEdit;
    private List<String> availableProfiles = new ArrayList<>();
    private DialogView dialogView;
    private List<String> availableDialogs = new ArrayList<>();

    public PacketNpcSession() {
    }

    public PacketNpcSession(int mode, int entityId, String npcEntityName, TraderProfile profile,
                            int[] remainingStock, String notice, boolean noticeError,
                            boolean canEdit, List<String> availableProfiles) {
        this(mode, entityId, npcEntityName, profile, remainingStock, notice, noticeError,
                canEdit, availableProfiles, null, null);
    }

    public PacketNpcSession(int mode, int entityId, String npcEntityName, TraderProfile profile,
                            int[] remainingStock, String notice, boolean noticeError,
                            boolean canEdit, List<String> availableProfiles,
                            DialogView dialogView, List<String> availableDialogs) {
        this.mode = mode;
        this.entityId = entityId;
        this.npcEntityName = npcEntityName == null ? "" : npcEntityName;
        this.profile = profile;
        this.remainingStock = remainingStock == null ? new int[0] : remainingStock;
        this.notice = notice == null ? "" : notice;
        this.noticeError = noticeError;
        this.canEdit = canEdit;
        if (availableProfiles != null) {
            this.availableProfiles.addAll(availableProfiles);
        }
        this.dialogView = dialogView;
        if (availableDialogs != null) {
            this.availableDialogs.addAll(availableDialogs);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        mode = buf.readUnsignedByte();
        entityId = buf.readInt();
        npcEntityName = ByteBufUtils.readUTF8String(buf);
        boolean hasProfile = buf.readBoolean();
        if (hasProfile) {
            profile = TraderSerializer.readBuf(buf);
            int n = buf.readUnsignedShort();
            remainingStock = new int[n];
            for (int i = 0; i < n; i++) {
                remainingStock[i] = buf.readInt();
            }
        } else {
            profile = null;
            remainingStock = new int[0];
        }
        notice = ByteBufUtils.readUTF8String(buf);
        noticeError = buf.readBoolean();
        canEdit = buf.readBoolean();
        int pn = buf.readUnsignedShort();
        availableProfiles = new ArrayList<>(pn);
        for (int i = 0; i < pn; i++) {
            availableProfiles.add(ByteBufUtils.readUTF8String(buf));
        }
        dialogView = QuestSerializer.readDialogView(buf);
        int dn = buf.readUnsignedShort();
        availableDialogs = new ArrayList<>(dn);
        for (int i = 0; i < dn; i++) {
            availableDialogs.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(mode);
        buf.writeInt(entityId);
        ByteBufUtils.writeUTF8String(buf, npcEntityName);
        buf.writeBoolean(profile != null);
        if (profile != null) {
            TraderSerializer.writeBuf(buf, profile);
            buf.writeShort(remainingStock.length);
            for (int s : remainingStock) {
                buf.writeInt(s);
            }
        }
        ByteBufUtils.writeUTF8String(buf, notice);
        buf.writeBoolean(noticeError);
        buf.writeBoolean(canEdit);
        buf.writeShort(availableProfiles.size());
        for (String id : availableProfiles) {
            ByteBufUtils.writeUTF8String(buf, id);
        }
        QuestSerializer.writeDialogView(buf, dialogView);
        buf.writeShort(availableDialogs.size());
        for (String id : availableDialogs) {
            ByteBufUtils.writeUTF8String(buf, id);
        }
    }

    public static class Handler implements IMessageHandler<PacketNpcSession, IMessage> {
        @Override
        public IMessage onMessage(PacketNpcSession message, MessageContext ctx) {
            ClientNpcState.receive(message.mode, message.entityId, message.npcEntityName,
                    message.profile, message.remainingStock, message.notice,
                    message.noticeError, message.canEdit, message.availableProfiles,
                    message.dialogView, message.availableDialogs);
            return null;
        }
    }
}
