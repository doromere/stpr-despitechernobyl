package ru.despitechernobyl.mc.emission;

import java.util.List;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.emission.EmissionClock;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;

/**
 * Админская проверка выброса (подкоманды /dc emission ...):
 *   /dc emission                 состояние: включён ли, фаза, сколько осталось
 *   /dc emission on | off        включить или выключить выброс (выключенный не идёт; по умолчанию выключен); off ещё и завершает идущий
 *   /dc emission start           сразу предупреждение 1 (включает выброс)
 *   /dc emission warn2           сразу предупреждение 2
 *   /dc emission wave            сразу волна, стадия 1
 *   /dc emission stop            отменить идущий выброс и начать покой заново
 *   /dc emission next <минуты>   в покое: сколько минут до предупреждения 1
 * Правила и числа: docs/30-emission-design.md.
 */
public final class EmissionCommands {

    private EmissionCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        EmissionData data = EmissionData.get(player.world);
        EmissionClock clock = data.getClock();
        String sub = args.length >= 2 ? args[1] : "status";
        switch (sub) {
            case "status":
                status(player, data);
                return;
            case "on":
                data.setEnabled(true);
                say(player, "Выброс включён");
                status(player, data);
                return;
            case "off":
                data.setEnabled(false);
                finish(player, data, clock.stop(Math.random()));
                say(player, "Выброс выключен");
                return;
            case "start":
                data.setEnabled(true);
                run(player, data, clock.startWarning());
                return;
            case "warn2":
                data.setEnabled(true);
                run(player, data, clock.startWarning2());
                return;
            case "wave":
                data.setEnabled(true);
                run(player, data, clock.startWave());
                return;
            case "stop":
                finish(player, data, clock.stop(Math.random()));
                say(player, "Выброс остановлен, покой начался заново");
                status(player, data);
                return;
            case "next":
                if (args.length < 3) {
                    throw new WrongUsageException("/dc emission next <минуты>");
                }
                if (clock.getPhase() != EmissionPhase.CALM) {
                    throw new CommandException("Сейчас идёт выброс: сначала /dc emission stop");
                }
                clock.setCalmRemaining(number(args[2]) * 60.0);
                data.markDirty();
                status(player, data);
                return;
            default:
                throw new WrongUsageException("/dc emission [status | on | off | start | warn2 | wave | stop | next <минуты>]");
        }
    }

    private static void run(EntityPlayerMP player, EmissionData data, List<EmissionEvent> events) {
        data.markDirty();
        EmissionHandler.handle(player.world, events);
        status(player, data);
    }

    private static void finish(EntityPlayerMP player, EmissionData data, List<EmissionEvent> events) {
        data.markDirty();
        EmissionHandler.handle(player.world, events);
    }

    private static void status(EntityPlayerMP player, EmissionData data) {
        EmissionClock c = data.getClock();
        String state = data.isEnabled() ? "включён" : "выключен (команда /dc emission on)";
        String phase;
        switch (c.getPhase()) {
            case CALM:
                phase = String.format("покой, до предупреждения %.1f мин", c.secondsToWarning() / 60.0);
                break;
            case WARNING_1:
                phase = String.format("предупреждение 1, до предупреждения 2 %.0f с", c.secondsToNextPhase() - c.getSettings().getWarning2Seconds());
                break;
            case WARNING_2:
                phase = String.format("предупреждение 2, до волны %.0f с", c.secondsToNextPhase());
                break;
            default:
                phase = String.format("волна, стадия %d из 3, до конца %.0f с, следующий удар через %.0f с", c.getStage(), c.secondsToNextPhase(),
                        Math.max(0.0, c.secondsToNextPulse()));
                break;
        }
        boolean covered = ShelterCheck.isCovered(player.world, player);
        say(player, "Выброс " + state + ": " + phase + ". Вы " + (covered ? "под крышей" : "на открытом месте"));
    }

    private static double number(String s) throws CommandException {
        try {
            double v = Double.parseDouble(s);
            if (v < 0.0 || Double.isNaN(v) || Double.isInfinite(v)) {
                throw new CommandException("Нужно число от нуля: " + s);
            }
            return v;
        } catch (NumberFormatException e) {
            throw new CommandException("Не число: " + s);
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
