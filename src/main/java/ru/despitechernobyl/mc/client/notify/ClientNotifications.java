package ru.despitechernobyl.mc.client.notify;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.core.ui.NotificationQueue;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Уведомления игрока на клиенте: очередь ({@link NotificationQueue}, правила времени и порядка в ядре) и приём от сервера.
 * Любой клиентский код может показать окно сообщений через {@link #push}; сервер шлёт пакет {@code PacketNotify}
 * (удобно через {@code Notifier}). Рисует окна {@link NotificationHud} по макету автора art/ui/notification-mockup-v1.png.
 */
@SideOnly(Side.CLIENT)
public final class ClientNotifications {

    /** Сколько окон видно одновременно: пришло больше, самое старое гаснет. */
    public static final int MAX_VISIBLE = 3;

    private static final NotificationQueue QUEUE = new NotificationQueue(MAX_VISIBLE);

    private ClientNotifications() {
    }

    public static NotificationQueue queue() {
        return QUEUE;
    }

    /** Приём от сервера: ключи переводятся здесь, на клиенте, на языке игрока. */
    public static void receive(final int kind, final float seconds, final String key, final String titleKey, final String bodyKey, final String[] args) {
        Minecraft.getMinecraft().addScheduledTask(() -> push(NotificationKind.fromOrdinal(kind), seconds, key.isEmpty() ? null : key,
                text(titleKey, args), text(bodyKey, args)));
    }

    /**
     * Показать окно. {@code title} и {@code body} уже переведены. Шапка («Внимание · КПК»), подпись под значком и время
     * подставляются отсюда. Одинаковый {@code key} заменяет прежнее окно.
     */
    public static void push(NotificationKind kind, double seconds, String key, String title, String body) {
        if (!ModConfig.ui.showNotifications) {
            return;
        }
        String name = kind.name().toLowerCase();
        String header = I18n.format("ui.despitechernobyl.notify.header." + name) + " · " + I18n.format("ui.despitechernobyl.notify.source");
        String label = I18n.format("ui.despitechernobyl.notify.label." + name);
        QUEUE.add(key, kind, header, label, title, body, worldClock(), seconds);
    }

    /** Ключ перевода с подстановками; ключ с «=» в начале выводится как есть. */
    static String text(String key, String[] args) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        if (key.charAt(0) == '=') {
            return key.substring(1);
        }
        return I18n.format(key, (Object[]) args);
    }

    /** Игровое время в углу окна: день в игре начинается в 6:00, 1000 тактов это час. */
    static String worldClock() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return "";
        }
        long t = Math.floorMod(mc.world.getWorldTime(), 24000L);
        int hour = (int) ((t / 1000L + 6L) % 24L);
        int minute = (int) ((t % 1000L) * 60L / 1000L);
        return String.format("%02d:%02d", hour, minute);
    }
}
