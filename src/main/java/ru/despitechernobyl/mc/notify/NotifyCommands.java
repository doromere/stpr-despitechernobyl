package ru.despitechernobyl.mc.notify;

import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import ru.despitechernobyl.core.ui.NotificationKind;

/**
 * Проверка окна сообщений (подкоманды /dc notify ...):
 *   /dc notify <вид>      показать вам пример уведомления этого вида: info, warning, danger, emission, trade, friend, squad
 *   /dc notify all        показать подряд примеры всех видов (видно, как они встают стопкой)
 *   /dc notify text <вид> <заголовок> | <текст>     своё уведомление (удобно смотреть, как переносятся длинные строки)
 * Тексты примеров временные: настоящие придут от систем, которые будут слать уведомления (обмен, друзья, отряды).
 */
public final class NotifyCommands {

    private NotifyCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException("/dc notify <info | warning | danger | emission | trade | friend | squad | all | text <вид> <заголовок> | <текст>>");
        }
        if ("all".equals(args[1])) {
            for (NotificationKind kind : NotificationKind.values()) {
                sample(player, kind);
            }
            return;
        }
        if ("text".equals(args[1])) {
            if (args.length < 4) {
                throw new WrongUsageException("/dc notify text <вид> <заголовок> | <текст>");
            }
            NotificationKind kind = kindOf(args[2]);
            StringBuilder sb = new StringBuilder();
            for (int i = 3; i < args.length; i++) {
                sb.append(i > 3 ? " " : "").append(args[i]);
            }
            String[] parts = sb.toString().split("\\|", 2);
            Notifier.send(player, kind, Notifier.DEFAULT_SECONDS, null, "=" + parts[0].trim(), "=" + (parts.length > 1 ? parts[1].trim() : ""));
            return;
        }
        sample(player, kindOf(args[1]));
    }

    private static NotificationKind kindOf(String word) throws CommandException {
        for (NotificationKind kind : NotificationKind.values()) {
            if (kind.name().equalsIgnoreCase(word)) {
                return kind;
            }
        }
        throw new CommandException("Нет такого вида: " + word);
    }

    private static void sample(EntityPlayerMP player, NotificationKind kind) {
        String name = kind.name().toLowerCase();
        Notifier.send(player, kind, Notifier.DEFAULT_SECONDS, "sample:" + name, "ui.despitechernobyl.notify.sample." + name + ".title",
                "ui.despitechernobyl.notify.sample." + name + ".body", "Волк", "45");
    }
}
