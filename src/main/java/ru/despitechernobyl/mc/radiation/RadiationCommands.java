package ru.despitechernobyl.mc.radiation;

import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Админская диагностика радиации (подкоманды /dc rad ...):
 *   /dc rad                        показать дозу и уровень
 *   /dc rad cure <число>           снизить дозу
 *   /dc rad set <число>            задать дозу (для проверки)
 *   /dc rad zone add <радиус> <уровень 1..5>   создать зону заражения вокруг вас
 *   /dc rad zone list              список зон этого измерения
 *   /dc rad zone remove <номер>    удалить зону
 */
public final class RadiationCommands {

    private RadiationCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        RadiationState state = PlayerRadiation.of(player);
        if (state == null) {
            throw new CommandException("Данные радиации игрока не найдены");
        }
        String sub = args.length >= 2 ? args[1] : "status";
        switch (sub) {
            case "status":
                status(player, state);
                return;
            case "cure":
                need(args, 3);
                say(player, "Снижено на " + String.format("%.2f", state.cure(number(args[2]))));
                status(player, state);
                return;
            case "set":
                need(args, 3);
                state.setDose(number(args[2]));
                status(player, state);
                return;
            case "zone":
                zone(player, args);
                return;
            default:
                throw new WrongUsageException("/dc rad [status | cure <число> | set <число> | zone add <радиус> <уровень 1-5> | zone list | zone remove <номер>]");
        }
    }

    private static void zone(EntityPlayerMP player, String[] args) throws CommandException {
        need(args, 3);
        RadiationZonesData data = RadiationZonesData.get(player.world);
        switch (args[2]) {
            case "add": {
                need(args, 5);
                double radius = number(args[3]);
                int level = (int) number(args[4]);
                try {
                    int id = data.add(player.posX, player.posY, player.posZ, radius, level);
                    say(player, "Зона №" + id + " создана: радиус " + radius + ", уровень " + level);
                } catch (IllegalArgumentException e) {
                    throw new CommandException("Неверные значения: радиус должен быть больше 0, уровень от 1 до 5");
                }
                return;
            }
            case "list":
                if (data.list().isEmpty()) {
                    say(player, "Зон нет");
                }
                for (RadiationZonesData.Entry e : data.list()) {
                    say(player, String.format("  №%d: (%.0f, %.0f, %.0f) радиус %.0f, уровень %d", e.id, e.zone.getX(), e.zone.getY(),
                            e.zone.getZ(), e.zone.getRadius(), e.zone.getLevel()));
                }
                return;
            case "remove":
                need(args, 4);
                say(player, data.remove((int) number(args[3])) ? "Зона удалена" : "Зоны с таким номером нет");
                return;
            default:
                throw new WrongUsageException("/dc rad zone add <радиус> <уровень 1-5> | list | remove <номер>");
        }
    }

    private static void status(EntityPlayerMP player, RadiationState state) {
        RadiationZonesData data = RadiationZonesData.get(player.world);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.RADIATION);
        double perSecond = data.dosePerSecondAt(player.posX, player.posY, player.posZ, PlayerRadiation.SETTINGS, rating);
        say(player, String.format("Доза %.2f из %.0f, уровень болезни %s. Здесь: уровень зоны %d, защита %.0f, набор %.2f ед/с",
                state.getDose(), PlayerRadiation.SETTINGS.getMaxDose(), state.getLevel(),
                data.strongestLevelAt(player.posX, player.posY, player.posZ), rating, perSecond));
    }

    private static void need(String[] args, int n) throws CommandException {
        if (args.length < n) {
            throw new WrongUsageException("Не хватает аргументов");
        }
    }

    private static double number(String s) throws CommandException {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            throw new CommandException("Не число: " + s);
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
