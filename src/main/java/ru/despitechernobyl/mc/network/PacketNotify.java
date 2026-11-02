package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.notify.ClientNotifications;

/**
 * Сервер → клиент: показать уведомление в окне сообщений (обмен, друзья, отряд, предупреждения и так далее). Тексты это ключи
 * перевода (клиент переводит их сам) с подстановками; ключ, начинающийся с «=», выводится как есть. Тот же {@code key} заменяет
 * прежнее уведомление, а не добавляет новое.
 */
public class PacketNotify implements IMessage {

    private int kind;
    private float seconds;
    private String key = "";
    private String titleKey = "";
    private String bodyKey = "";
    private String[] args = new String[0];

    public PacketNotify() {
    }

    public PacketNotify(int kind, float seconds, String key, String titleKey, String bodyKey, String... args) {
        this.kind = kind;
        this.seconds = seconds;
        this.key = key == null ? "" : key;
        this.titleKey = titleKey == null ? "" : titleKey;
        this.bodyKey = bodyKey == null ? "" : bodyKey;
        this.args = args == null ? new String[0] : args;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        kind = buf.readByte();
        seconds = buf.readFloat();
        key = ByteBufUtils.readUTF8String(buf);
        titleKey = ByteBufUtils.readUTF8String(buf);
        bodyKey = ByteBufUtils.readUTF8String(buf);
        int n = Math.max(0, Math.min(8, buf.readByte()));
        args = new String[n];
        for (int i = 0; i < n; i++) {
            args[i] = ByteBufUtils.readUTF8String(buf);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(kind);
        buf.writeFloat(seconds);
        ByteBufUtils.writeUTF8String(buf, key);
        ByteBufUtils.writeUTF8String(buf, titleKey);
        ByteBufUtils.writeUTF8String(buf, bodyKey);
        int n = Math.min(8, args.length);
        buf.writeByte(n);
        for (int i = 0; i < n; i++) {
            ByteBufUtils.writeUTF8String(buf, args[i] == null ? "" : args[i]);
        }
    }

    public static class Handler implements IMessageHandler<PacketNotify, IMessage> {
        @Override
        public IMessage onMessage(PacketNotify message, MessageContext ctx) {
            ClientNotifications.receive(message.kind, message.seconds, message.key, message.titleKey, message.bodyKey, message.args);
            return null;
        }
    }
}
