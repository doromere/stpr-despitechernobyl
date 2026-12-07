package ru.despitechernobyl.mc.network;

import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.mc.quest.QuestSerializer;
import ru.despitechernobyl.mc.scene.SceneServerService;

/**
 * Клиент -> сервер: окончание сцены на клиенте или запрос оператора на предпросмотр сцены из редактора.
 */
public class PacketSceneControl implements IMessage {

    public static final int ACTION_FINISHED = 1;
    public static final int ACTION_PREVIEW_PLAY = 2;

    private int action;
    private String payload = "";

    public PacketSceneControl() {
    }

    public PacketSceneControl(int action, String payload) {
        this.action = action;
        this.payload = payload == null ? "" : payload;
    }

    public static PacketSceneControl finished() {
        return new PacketSceneControl(ACTION_FINISHED, "");
    }

    public static PacketSceneControl previewPlay(SceneDefinition scene) {
        String json = scene == null ? "" : QuestSerializer.serializeScene(scene).toString();
        return new PacketSceneControl(ACTION_PREVIEW_PLAY, json);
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

    public static final class Handler implements IMessageHandler<PacketSceneControl, IMessage> {
        @Override
        public IMessage onMessage(PacketSceneControl message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (message.action == ACTION_FINISHED) {
                    SceneServerService.onClientFinished(player);
                } else if (message.action == ACTION_PREVIEW_PLAY && player.canUseCommand(2, "")) {
                    try {
                        SceneDefinition scene = QuestSerializer.parseScene(
                                new JsonParser().parse(message.payload).getAsJsonObject());
                        SceneServerService.startSceneDefinition(player, scene, -1, "");
                    } catch (Exception ignored) {
                    }
                }
            });
            return null;
        }
    }
}
