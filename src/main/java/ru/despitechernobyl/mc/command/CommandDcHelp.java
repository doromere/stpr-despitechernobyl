package ru.despitechernobyl.mc.command;

import net.minecraft.command.ICommandSender;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

/**
 * Структурированный вывод всех существующих команд мода по категориям (/dc и /dc help [категория]).
 */
public final class CommandDcHelp {

    private CommandDcHelp() {
    }

    public static void sendHelp(ICommandSender sender, String filterRaw) {
        String filter = filterRaw == null ? "" : filterRaw.trim().toLowerCase(java.util.Locale.ROOT);
        if (filter.isEmpty()) {
            say(sender, TextFormatting.GOLD + "=== Команды Despite Chernobyl (/dc) ===");
        }

        boolean all = filter.isEmpty();
        boolean matched = false;

        if (all || matches(filter, "npc", "нпс", "квесты", "quest", "диалоги")) {
            matched = true;
            header(sender, "NPC, диалоги и квесты");
            cmd(sender, "/dc quest editor [id]", "открыть визуальный редактор схем диалогов, квестов и сцен");
            cmd(sender, "/dc scene editor [id] | play <id> | list", "редактор скриптовых сцен (мини-катсцен) и предпросмотр");
            cmd(sender, "/dc quest list | reload | export | resetcatalog", "список, перезагрузка, экспорт в JSON или откат к файлу");
            cmd(sender, "/dc quest assign <dialogId> | setpoint <q> <ст> <ц> [R]", "привязать диалог к NPC / поставить точку на себя");
            cmd(sender, "/dc quest start <id> | complete <id> | reset <id|all> | info", "тестирование квестов и просмотр флагов");
            cmd(sender, "/dc npc spawn [имя] | edit | tradeedit | list | assign <профиль> | restock | clear", "создать/настроить NPC (студия, броня, роль, торговля)");
        }

        if (all || matches(filter, "player", "inv", "money", "artifact", "игрок", "инвентарь", "деньги", "артефакты")) {
            matched = true;
            header(sender, "Игрок, инвентарь, деньги и артефакты");
            cmd(sender, "/dc inv [list | give <предмет> [шт] [%] | condition ... | wear ... | clear]", "сетка инвентаря, выдача и износ");
            cmd(sender, "/dc money [get | add <сумма> | take <сумма> | set <сумма>] [игрок]", "баланс рублей");
            cmd(sender, "/dc artifact [list | build | status | spawn | batch | due | clear]", "артефакты в поясе и спавн по аномалиям");
        }

        if (all || matches(filter, "zone", "rad", "tox", "psi", "therm", "bleed", "emission", "зона", "заражения", "кровотечение", "выброс")) {
            matched = true;
            header(sender, "Зона, заражения и выброс");
            cmd(sender, "/dc rad [status | cure <n> | set <n> | zone add/list/set/remove]", "радиация и маркеры зон (rad/chem/psi/therm)");
            cmd(sender, "/dc tox | /dc psi | /dc therm [status | cure <n> | set <n>]", "химия, пси-излучение и перегрев");
            cmd(sender, "/dc bleed [info | set <0..100> | add <n> | clear]", "уровень кровотечения и защита брони");
            cmd(sender, "/dc emission [status | on | off | start | warn2 | wave | stop | next <мин>]", "управление циклом выброса");
        }

        if (all || matches(filter, "world", "info", "refill", "notify", "client", "мир", "контейнеры", "клиент")) {
            matched = true;
            header(sender, "Мир, уведомления и клиентская отладка");
            cmd(sender, "/dc info | /dc refill [радиус]", "таймер и обновление лута в ящиках под прицелом");
            cmd(sender, "/dc notify <вид | all | text вид заголовок | текст>", "тест всплывающих уведомлений HUD");
            cmd(sender, "/dcpda · /dcsky · /dcweapon · /dcanim · /dchud", "локальные команды настройки ПДА, неба, оружия, анимаций и масштаба HUD");
        }

        if (!matched) {
            say(sender, TextFormatting.RED + "Неизвестная категория справки: " + filterRaw);
            say(sender, TextFormatting.GRAY + "Доступные фильтры: npc, player, zone, world (или просто /dc)");
        } else if (all) {
            say(sender, TextFormatting.DARK_GRAY + "Подсказка: /dc help <npc | player | zone | world> фильтрует нужный раздел.");
        }
    }

    private static boolean matches(String filter, String... keys) {
        for (String k : keys) {
            if (k.startsWith(filter) || filter.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static void header(ICommandSender sender, String title) {
        say(sender, TextFormatting.YELLOW + "[ " + title + " ]");
    }

    private static void cmd(ICommandSender sender, String usage, String desc) {
        say(sender, "  " + TextFormatting.AQUA + usage + TextFormatting.GRAY + " — " + desc);
    }

    private static void say(ICommandSender sender, String text) {
        sender.sendMessage(new TextComponentString(text));
    }
}
