package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.npc.NpcPreset;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.mc.client.npc.ClientNpcStudio;
import ru.despitechernobyl.mc.npc.NpcStudioCodec;

/**
 * Сервер -> клиент: открывает или обновляет Студию NPC v2 ({@code GuiNpcStudio}).
 */
public class PacketNpcStudioOpen implements IMessage {

    private int entityId;
    private NpcStudioData data;
    private float currentHealth;
    private List<String> availableProfiles = new ArrayList<>();
    private List<String> availableDialogs = new ArrayList<>();
    private List<NpcPreset> presets = new ArrayList<>();
    private String notice = "";
    private boolean noticeError;

    public PacketNpcStudioOpen() {
    }

    public PacketNpcStudioOpen(int entityId, NpcStudioData data, float currentHealth,
                               List<String> availableProfiles, List<String> availableDialogs,
                               List<NpcPreset> presets, String notice, boolean noticeError) {
        this.entityId = entityId;
        this.data = data;
        this.currentHealth = currentHealth;
        if (availableProfiles != null) {
            this.availableProfiles.addAll(availableProfiles);
        }
        if (availableDialogs != null) {
            this.availableDialogs.addAll(availableDialogs);
        }
        if (presets != null) {
            this.presets.addAll(presets);
        }
        this.notice = notice == null ? "" : notice;
        this.noticeError = noticeError;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        data = NpcStudioCodec.readStudioData(buf);
        currentHealth = buf.readFloat();
        int pn = buf.readUnsignedShort();
        availableProfiles = new ArrayList<>(pn);
        for (int i = 0; i < pn; i++) {
            availableProfiles.add(ByteBufUtils.readUTF8String(buf));
        }
        int dn = buf.readUnsignedShort();
        availableDialogs = new ArrayList<>(dn);
        for (int i = 0; i < dn; i++) {
            availableDialogs.add(ByteBufUtils.readUTF8String(buf));
        }
        int prn = buf.readUnsignedShort();
        presets = new ArrayList<>(prn);
        for (int i = 0; i < prn; i++) {
            presets.add(NpcStudioCodec.readPreset(buf));
        }
        notice = ByteBufUtils.readUTF8String(buf);
        noticeError = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        NpcStudioCodec.writeStudioData(buf, data);
        buf.writeFloat(currentHealth);
        buf.writeShort(availableProfiles.size());
        for (String p : availableProfiles) {
            ByteBufUtils.writeUTF8String(buf, p == null ? "" : p);
        }
        buf.writeShort(availableDialogs.size());
        for (String d : availableDialogs) {
            ByteBufUtils.writeUTF8String(buf, d == null ? "" : d);
        }
        buf.writeShort(presets.size());
        for (NpcPreset preset : presets) {
            NpcStudioCodec.writePreset(buf, preset);
        }
        ByteBufUtils.writeUTF8String(buf, notice);
        buf.writeBoolean(noticeError);
    }

    public int getEntityId() {
        return entityId;
    }

    public NpcStudioData getData() {
        return data;
    }

    public float getCurrentHealth() {
        return currentHealth;
    }

    public List<String> getAvailableProfiles() {
        return availableProfiles;
    }

    public List<String> getAvailableDialogs() {
        return availableDialogs;
    }

    public List<NpcPreset> getPresets() {
        return presets;
    }

    public String getNotice() {
        return notice;
    }

    public boolean isNoticeError() {
        return noticeError;
    }

    public static final class Handler implements IMessageHandler<PacketNpcStudioOpen, IMessage> {
        @Override
        public IMessage onMessage(PacketNpcStudioOpen message, MessageContext ctx) {
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> ClientNpcStudio.handleOpen(message));
            return null;
        }
    }
}
