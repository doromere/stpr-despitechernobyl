package ru.despitechernobyl.mc.notify;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNotify;

/**
 * Одно место, откуда сервер показывает игрокам уведомления в окне сообщений (макет автора {@code art/ui/notification-mockup-v1.png}).
 * Например: {@code Notifier.send(player, NotificationKind.TRADE, 12, "trade:" + id, "ui.despitechernobyl.trade.title", "ui.despitechernobyl.trade.body", name)}.
 * Тексты это ключи перевода (клиент переведёт сам), подстановки {@code args} идут и в заголовок, и в текст. Ключ, начинающийся с «=»,
 * показывается как есть (для проверок). Одинаковый {@code key} заменяет прежнее окно (повтор не плодит копии), null: всегда новое.
 */
public final class Notifier {

    /** Сколько секунд по умолчанию держится окно. */
    public static final int DEFAULT_SECONDS = 8;

    private Notifier() {
    }

    public static void send(EntityPlayerMP player, NotificationKind kind, int seconds, String key, String titleKey, String bodyKey, String... args) {
        ModNetwork.CHANNEL.sendTo(new PacketNotify(kind.ordinal(), seconds, key, titleKey, bodyKey, args), player);
    }

    /** То же всем игрокам на сервере. */
    public static void broadcast(MinecraftServer server, NotificationKind kind, int seconds, String key, String titleKey, String bodyKey, String... args) {
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            send(player, kind, seconds, key, titleKey, bodyKey, args);
        }
    }
}
