package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.mc.client.notify.ClientNotifications;

/**
 * Сообщения о выбросе в окне сообщений (вместо крупной полосы по центру экрана): приближается, начинается, стадия, конец.
 * Окна выброса заменяют друг друга на месте (один ключ {@code emission}), поэтому на экране одно актуальное сообщение о выбросе,
 * а не стопка старых. Текст стадии зависит от того, в укрытии ли игрок в этот момент (пришло с сервера вместе с событием).
 */
@SideOnly(Side.CLIENT)
final class EmissionNotifications {

    private static final String KEY = "emission";

    private EmissionNotifications() {
    }

    /** Показывает окно по событию выброса (удары вспышкой рисуются отдельно, окон на них нет). */
    static void announce(EmissionEvent.Type type, int stage, boolean covered) {
        switch (type) {
            case WARNING_1:
                ClientNotifications.push(NotificationKind.EMISSION, 10, KEY, I18n.format("ui.despitechernobyl.emission.note.w1.title"),
                        I18n.format("ui.despitechernobyl.emission.note.w1.body"));
                return;
            case WARNING_2:
                ClientNotifications.push(NotificationKind.EMISSION, 10, KEY, I18n.format("ui.despitechernobyl.emission.note.w2.title"),
                        I18n.format("ui.despitechernobyl.emission.note.w2.body"));
                return;
            case WAVE_START:
            case STAGE: {
                int s = Math.max(1, Math.min(3, stage));
                String body = s >= 3 ? (covered ? "wave3.covered" : "wave3.exposed") : (covered ? "wave.covered" : "wave.exposed");
                ClientNotifications.push(NotificationKind.EMISSION, 10, KEY, I18n.format("ui.despitechernobyl.emission.note.wave.title", s),
                        I18n.format("ui.despitechernobyl.emission.note." + body));
                return;
            }
            case END:
                ClientNotifications.push(NotificationKind.EMISSION, 9, KEY, I18n.format("ui.despitechernobyl.emission.note.end.title"),
                        I18n.format("ui.despitechernobyl.emission.note.end.body"));
                return;
            default:
                return;
        }
    }
}
