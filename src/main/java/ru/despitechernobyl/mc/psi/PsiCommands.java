package ru.despitechernobyl.mc.psi;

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
 * Админская диагностика пси-излучения (подкоманды /dc psi ...):
 *   /dc psi                  показать дозу
 *   /dc psi cure <число>     снизить дозу
 *   /dc psi set <число>      задать дозу (для проверки)
 * Пси-зону ставит та же команда, что и радиационную: /dc rad zone add <радиус> <уровень> psi.
 */
public final class PsiCommands {

    private PsiCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        RadiationState state = PlayerPsi.of(player);
        if (state == null) {
            throw new CommandException("Данные пси-излучения игрока не найдены");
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
                throw new WrongUsageException("/dc psi [status | cure <число> | set <число>]");
        }
    }

    private static void status(EntityPlayerMP player, RadiationState state) {
        PsiSync.send(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.PSIONIC);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ, PlayerPsi.SETTINGS, rating,
                HazardType.PSIONIC);
        say(player, String.format("Пси-излучение: доза %.2f из %.0f, уровень %s. Защита от пси-излучения %.0f, набор здесь %.2f ед/с",
                state.getDose(), PlayerPsi.SETTINGS.getMaxDose(), state.getLevel(), rating, perSecond));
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
