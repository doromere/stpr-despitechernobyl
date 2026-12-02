package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.quest.QuestSerializer;

/**
 * Сервер -> клиент: синхронизация актуального каталога квестов/диалогов мира и команда открыть визуальный редактор.
 */
public class PacketQuestCatalogSync implements IMessage {

    private String catalogJson = "{}";
    private boolean openEditor;
    private String initialTargetId = "";

    public PacketQuestCatalogSync() {
    }

    public PacketQuestCatalogSync(String catalogJson, boolean openEditor, String initialTargetId) {
        this.catalogJson = catalogJson == null || catalogJson.isEmpty() ? "{}" : catalogJson;
        this.openEditor = openEditor;
        this.initialTargetId = initialTargetId == null ? "" : initialTargetId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        catalogJson = QuestSerializer.readLargeUtf8(buf);
        openEditor = buf.readBoolean();
        initialTargetId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        QuestSerializer.writeLargeUtf8(buf, catalogJson);
        buf.writeBoolean(openEditor);
        ByteBufUtils.writeUTF8String(buf, initialTargetId);
    }

    public static class Handler implements IMessageHandler<PacketQuestCatalogSync, IMessage> {
        @Override
        public IMessage onMessage(PacketQuestCatalogSync message, MessageContext ctx) {
            ru.despitechernobyl.mc.client.quest.ClientQuestState.receiveCatalog(
                    message.catalogJson, message.openEditor, message.initialTargetId);
            return null;
        }
    }
}
