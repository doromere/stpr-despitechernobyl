package ru.despitechernobyl.mc.economy;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.economy.MoneyBalance;

/**
 * Админское управление балансом рублей для тестов (подкоманды /dc money ...):
 *   /dc money                      показать свой баланс
 *   /dc money get [игрок]          показать баланс игрока
 *   /dc money add <сумма> [игрок]  выдать рубли (синоним give)
 *   /dc money take <сумма> [игрок] списать рубли
 *   /dc money set <сумма> [игрок]  задать баланс
 */
public final class MoneyCommands {

    private static final String USAGE = "/dc money [get [игрок] | add <сумма> [игрок] | take <сумма> [игрок] | set <сумма> [игрок]]";

    private MoneyCommands() {
    }

    public static void execute(MinecraftServer server, ICommandSender sender, EntityPlayerMP self, String[] args)
            throws CommandException {
        String sub = args.length >= 2 ? args[1] : "get";
        switch (sub) {
            case "get": {
                EntityPlayerMP target = args.length >= 3 ? CommandBase.getPlayer(server, sender, args[2]) : self;
                MoneyBalance balance = requireBalance(target);
                say(self, "Баланс игрока " + target.getName() + ": " + MoneyBalance.format(balance.getBalance()));
                return;
            }
            case "add":
            case "give": {
                need(args, 3);
                long amount = CommandBase.parseLong(args[2], 1L, Long.MAX_VALUE);
                EntityPlayerMP target = args.length >= 4 ? CommandBase.getPlayer(server, sender, args[3]) : self;
                MoneyBalance balance = requireBalance(target);
                balance.add(amount);
                BalanceSync.send(target);
                say(self, "Выдано " + MoneyBalance.format(amount) + " игроку " + target.getName()
                        + ". Баланс: " + MoneyBalance.format(balance.getBalance()));
                return;
            }
            case "take": {
                need(args, 3);
                long amount = CommandBase.parseLong(args[2], 1L, Long.MAX_VALUE);
                EntityPlayerMP target = args.length >= 4 ? CommandBase.getPlayer(server, sender, args[3]) : self;
                MoneyBalance balance = requireBalance(target);
                if (!balance.spend(amount)) {
                    throw new CommandException("Недостаточно средств у " + target.getName()
                            + ": сейчас " + MoneyBalance.format(balance.getBalance()));
                }
                BalanceSync.send(target);
                say(self, "Списано " + MoneyBalance.format(amount) + " у игрока " + target.getName()
                        + ". Баланс: " + MoneyBalance.format(balance.getBalance()));
                return;
            }
            case "set": {
                need(args, 3);
                long amount = CommandBase.parseLong(args[2], 0L, Long.MAX_VALUE);
                EntityPlayerMP target = args.length >= 4 ? CommandBase.getPlayer(server, sender, args[3]) : self;
                MoneyBalance balance = requireBalance(target);
                balance.setBalance(amount);
                BalanceSync.send(target);
                say(self, "Баланс игрока " + target.getName() + " установлен: "
                        + MoneyBalance.format(balance.getBalance()));
                return;
            }
            default:
                throw new WrongUsageException(USAGE);
        }
    }

    private static MoneyBalance requireBalance(EntityPlayerMP player) throws CommandException {
        MoneyBalance balance = PlayerBalance.of(player);
        if (balance == null) {
            throw new CommandException("Баланс игрока не найден");
        }
        return balance;
    }

    private static void need(String[] args, int count) throws CommandException {
        if (args.length < count) {
            throw new WrongUsageException(USAGE);
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
