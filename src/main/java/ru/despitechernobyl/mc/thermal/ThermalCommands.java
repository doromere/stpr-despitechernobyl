package ru.despitechernobyl.mc.thermal;

import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.radiation.RadiationZones;

/**
 * Админская диагностика термического заражения (подкоманды /dc therm ...):
 *   /dc therm                показать дозу
 *   /dc therm cure <число>   снизить дозу
 *   /dc therm set <число>    задать дозу (для проверки)
 * Токсичную зону ставит та же команда, что и радиационную: /dc rad zone add <радиус> <уровень> chem.
 */
public final class ThermalCommands {

    private ThermalCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        RadiationState state = PlayerThermal.of(player);
        if (state == null) {
            throw new CommandException("Данные термического заражения игрока не найдены");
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
            default:
                throw new WrongUsageException("/dc therm [status | cure <число> | set <число>]");
        }
    }

    private static void status(EntityPlayerMP player, RadiationState state) {
        ThermalSync.send(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.THERMAL);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ, PlayerThermal.SETTINGS, rating,
                HazardType.THERMAL);
        say(player, String.format("Перегрев: доза %.2f из %.0f, уровень %s. Защита от жара %.0f, набор здесь %.2f ед/с",
                state.getDose(), PlayerThermal.SETTINGS.getMaxDose(), state.getLevel(), rating, perSecond));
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
