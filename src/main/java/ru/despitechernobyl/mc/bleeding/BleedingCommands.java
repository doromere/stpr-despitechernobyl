package ru.despitechernobyl.mc.bleeding;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.bleeding.BleedingSettings;
import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Админ-команда /dc bleed info | set <0..100> | add <0..100> | clear для проверки кровотечения и HUD в игре.
 */
public final class BleedingCommands {

    private BleedingCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        BleedingState state = PlayerBleeding.of(player);
        if (state == null) {
            return;
        }
        if (args.length < 2 || "info".equalsIgnoreCase(args[1])) {
            BleedingSettings s = PlayerBleeding.currentSettings();
            PlayerInventory inv = PlayerInventoryHolder.of(player);
            double armorProt = inv == null ? 0.0 : inv.bleedProtection();
            double artChance = inv == null ? 0.0 : inv.getLoadout().artifactBleedChance();
            player.sendMessage(new TextComponentString(String.format(Locale.US,
                    "[Кровотечение] %.1f%% (%s) · урон %.2f HP/с · защита брони %.0f%% · артефакты +%.0f%%",
                    state.getLevel(), state.getKind(s).name(), state.damagePerSecond(s), armorProt, artChance)));
            return;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        if ("clear".equals(sub)) {
            state.clear();
            BleedingSync.send(player);
            player.sendMessage(new TextComponentString("[Кровотечение] Остановлено (0%)."));
            return;
        }
        if ("set".equals(sub) && args.length >= 3) {
            double v = CommandBase.parseDouble(args[2], 0.0, 100.0);
            state.setLevel(v);
            BleedingSync.send(player);
            player.sendMessage(new TextComponentString(String.format(Locale.US,
                    "[Кровотечение] Установлено: %.1f%% (%s).", state.getLevel(), state.getKind(PlayerBleeding.currentSettings()).name())));
            return;
        }
        if ("add".equals(sub) && args.length >= 3) {
            double v = CommandBase.parseDouble(args[2], 0.0, 100.0);
            state.add(v);
            BleedingSync.send(player);
            player.sendMessage(new TextComponentString(String.format(Locale.US,
                    "[Кровотечение] Текущий уровень: %.1f%% (%s).", state.getLevel(), state.getKind(PlayerBleeding.currentSettings()).name())));
            return;
        }
        throw new WrongUsageException("/dc bleed <info|set <0..100>|add <0..100>|clear>");
    }

    public static List<String> tabComplete(String[] args) {
        if (args.length == 2) {
            return CommandBase.getListOfStringsMatchingLastWord(args, Arrays.asList("info", "set", "add", "clear"));
        }
        if (args.length == 3 && ("set".equalsIgnoreCase(args[1]) || "add".equalsIgnoreCase(args[1]))) {
            return CommandBase.getListOfStringsMatchingLastWord(args, Arrays.asList("20", "50", "85", "100"));
        }
        return Collections.emptyList();
    }
}
