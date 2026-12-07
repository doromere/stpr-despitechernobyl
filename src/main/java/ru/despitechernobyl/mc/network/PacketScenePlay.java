package ru.despitechernobyl.mc.network;

import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.mc.client.scene.ClientScenePlayer;
import ru.despitechernobyl.mc.quest.QuestSerializer;

/**
 * Сервер -> клиент: запускает проигрывание скриптовой сцены (мини-катсцены) для этого игрока.
 */
public class PacketScenePlay implements IMessage {

    private String sceneJson = "";
    private int dialogNpcEntityId = -1;
    private String returnNodeId = "";
    private int[] resolvedNpcIds = new int[0];

    public PacketScenePlay() {
    }

    public PacketScenePlay(SceneDefinition scene, int dialogNpcEntityId, String returnNodeId, int[] resolvedNpcIds) {
        this.sceneJson = scene == null ? "" : QuestSerializer.serializeScene(scene).toString();
        this.dialogNpcEntityId = dialogNpcEntityId;
        this.returnNodeId = returnNodeId == null ? "" : returnNodeId;
        this.resolvedNpcIds = resolvedNpcIds == null ? new int[0] : resolvedNpcIds;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        sceneJson = QuestSerializer.readLargeUtf8(buf);
        dialogNpcEntityId = buf.readInt();
        returnNodeId = ByteBufUtils.readUTF8String(buf);
        int n = buf.readUnsignedShort();
        resolvedNpcIds = new int[n];
        for (int i = 0; i < n; i++) {
            resolvedNpcIds[i] = buf.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        QuestSerializer.writeLargeUtf8(buf, sceneJson);
        buf.writeInt(dialogNpcEntityId);
        ByteBufUtils.writeUTF8String(buf, returnNodeId);
        buf.writeShort(resolvedNpcIds.length);
        for (int id : resolvedNpcIds) {
            buf.writeInt(id);
        }
    }

    public SceneDefinition decodeScene() {
        if (sceneJson == null || sceneJson.isEmpty()) {
            return null;
        }
        try {
            return QuestSerializer.parseScene(new JsonParser().parse(sceneJson).getAsJsonObject());
        } catch (Exception e) {
            return null;
        }
    }

    public int getDialogNpcEntityId() {
        return dialogNpcEntityId;
    }

    public String getReturnNodeId() {
        return returnNodeId;
    }

    public int[] getResolvedNpcIds() {
        return resolvedNpcIds;
    }

    public static final class Handler implements IMessageHandler<PacketScenePlay, IMessage> {
        @Override
        public IMessage onMessage(PacketScenePlay message, MessageContext ctx) {
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                SceneDefinition scene = message.decodeScene();
                if (scene != null) {
                    ClientScenePlayer.start(scene, message.getDialogNpcEntityId(),
                            message.getReturnNodeId(), message.getResolvedNpcIds());
                }
            });
            return null;
        }
    }
}
