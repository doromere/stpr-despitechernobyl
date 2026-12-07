package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.mc.client.npc.ClientNpcVisibility;
import ru.despitechernobyl.mc.npc.NpcStudioCodec;

/**
 * Сервер -> клиент: синхронизация правил видимости NPC (по флагам квестов и времени суток).
 */
public class PacketNpcVisibilitySync implements IMessage {

    private Map<UUID, NpcVisibilityRule> rules = new LinkedHashMap<>();

    public PacketNpcVisibilitySync() {
    }

    public PacketNpcVisibilitySync(Map<UUID, NpcVisibilityRule> rules) {
        if (rules != null) {
            this.rules.putAll(rules);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readUnsignedShort();
        rules = new LinkedHashMap<>(n);
        for (int i = 0; i < n; i++) {
            long most = buf.readLong();
            long least = buf.readLong();
            NpcVisibilityRule rule = NpcStudioCodec.readVisibility(buf);
            rules.put(new UUID(most, least), rule);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeShort(rules.size());
        for (Map.Entry<UUID, NpcVisibilityRule> e : rules.entrySet()) {
            buf.writeLong(e.getKey().getMostSignificantBits());
            buf.writeLong(e.getKey().getLeastSignificantBits());
            NpcStudioCodec.writeVisibility(buf, e.getValue());
        }
    }

    public Map<UUID, NpcVisibilityRule> getRules() {
        return rules;
    }

    public static final class Handler implements IMessageHandler<PacketNpcVisibilitySync, IMessage> {
        @Override
        public IMessage onMessage(PacketNpcVisibilitySync message, MessageContext ctx) {
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                    () -> ClientNpcVisibility.receive(message.getRules()));
            return null;
        }
    }
}
