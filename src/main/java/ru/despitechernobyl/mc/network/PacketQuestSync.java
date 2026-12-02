package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCodec;

/**
 * Сервер -> клиент: полная синхронизация квестов игрока и мировых переопределений точек.
 */
public class PacketQuestSync implements IMessage {

    private byte[] dataBytes = new byte[0];
    private Map<String, AreaPoint> pointOverrides = new LinkedHashMap<>();

    public PacketQuestSync() {
    }

    public PacketQuestSync(PlayerQuestData data, Map<String, AreaPoint> pointOverrides) {
        this.dataBytes = QuestCodec.encode(data);
        if (pointOverrides != null) {
            this.pointOverrides.putAll(pointOverrides);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int len = Math.max(0, buf.readInt());
        dataBytes = new byte[len];
        if (len > 0) {
            buf.readBytes(dataBytes);
        }
        int count = buf.readUnsignedShort();
        pointOverrides = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            String key = ByteBufUtils.readUTF8String(buf);
            int dim = buf.readInt();
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            double r = buf.readDouble();
            pointOverrides.put(key, new AreaPoint(dim, x, y, z, r));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dataBytes.length);
        if (dataBytes.length > 0) {
            buf.writeBytes(dataBytes);
        }
        buf.writeShort(pointOverrides.size());
        for (Map.Entry<String, AreaPoint> e : pointOverrides.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, e.getKey());
            AreaPoint p = e.getValue();
            buf.writeInt(p.getDimension());
            buf.writeDouble(p.getX());
            buf.writeDouble(p.getY());
            buf.writeDouble(p.getZ());
            buf.writeDouble(p.getRadius());
        }
    }

    public static class Handler implements IMessageHandler<PacketQuestSync, IMessage> {
        @Override
        public IMessage onMessage(PacketQuestSync message, MessageContext ctx) {
            ru.despitechernobyl.mc.client.quest.ClientQuestState.receive(message.dataBytes, message.pointOverrides);
            return null;
        }
    }
}
