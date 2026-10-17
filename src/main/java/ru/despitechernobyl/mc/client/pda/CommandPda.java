package ru.despitechernobyl.mc.client.pda;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Клиентская команда подгонки положения ПДА перед камерой (работает только у вас, на сервер не уходит).
 *
 *   /dcpda show                    текущие значения
 *   /dcpda offset x y z            сдвиг сцены от глаза (блоки): x вправо, y вверх, z вперёд это минус
 *   /dcpda rot x y z               поворот сцены (градусы)
 *   /dcpda scale s                 масштаб
 *   /dcpda speed s                 скорость анимации (1 = как нарисована)
 *   /dcpda frame N | off           показать застывший кадр N (для подгонки) или отключить
 *   /dcpda play                    то же, что клавиша P
 *   /dcpda reset                   вернуть положение по умолчанию
 */
public class CommandPda extends CommandBase {

    @Override
    public String getName() {
        return "dcpda";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcpda show | offset x y z | rot x y z | scale s | speed s | frame N|off | play | reset";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true; // клиентская команда
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(getUsage(sender));
        }
        ModConfig.Pda p = ModConfig.pda;
        switch (args[0]) {
            case "show":
                break;
            case "offset":
                need(args, 4, sender);
                p.offsetX = clampValue(parseDouble(args[1]), -5, 5);
                p.offsetY = clampValue(parseDouble(args[2]), -5, 5);
                p.offsetZ = clampValue(parseDouble(args[3]), -5, 5);
                break;
            case "rot":
                need(args, 4, sender);
                p.rotX = clampValue(parseDouble(args[1]), -180, 180);
                p.rotY = clampValue(parseDouble(args[2]), -180, 180);
                p.rotZ = clampValue(parseDouble(args[3]), -180, 180);
                break;
            case "scale":
                need(args, 2, sender);
                p.scale = clampValue(parseDouble(args[1]), 0.02, 5);
                break;
            case "speed":
                need(args, 2, sender);
                p.speed = clampValue(parseDouble(args[1]), 0.1, 3);
                break;
            case "frame":
                need(args, 2, sender);
                PdaModel model = PdaHandler.getModel();
                if ("off".equals(args[1])) {
                    PdaHandler.setDebugFrame(Double.NaN);
                } else if (model != null) {
                    PdaHandler.setDebugFrame(clampValue(parseDouble(args[1]), 0, model.frames - 1));
                }
                break;
            case "play":
                if (PdaHandler.getPlayback() != null) {
                    PdaHandler.getPlayback().toggle();
                }
                break;
            case "reset":
                p.offsetX = 0.0;
                p.offsetY = ModConfig.Pda.DEFAULT_OFFSET_Y;
                p.offsetZ = ModConfig.Pda.DEFAULT_OFFSET_Z;
                p.rotX = ModConfig.Pda.DEFAULT_ROT_X;
                p.rotY = 0.0;
                p.rotZ = 0.0;
                p.scale = ModConfig.Pda.DEFAULT_SCALE;
                p.speed = 1.0;
                break;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
        ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
        sender.sendMessage(new TextComponentString(String.format(
                "PDA: offset %.3f %.3f %.3f | rot %.1f %.1f %.1f | scale %.3f | speed %.2f | frame %s",
                p.offsetX, p.offsetY, p.offsetZ, p.rotX, p.rotY, p.rotZ, p.scale, p.speed,
                Double.isNaN(PdaHandler.getDebugFrame()) ? "off" : String.valueOf(PdaHandler.getDebugFrame()))));
    }

    private static void need(String[] args, int count, ICommandSender sender) throws CommandException {
        if (args.length < count) {
            throw new WrongUsageException("/dcpda " + args[0] + " needs " + (count - 1) + " number(s)");
        }
    }

    private static double clampValue(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args,
                    Arrays.asList("show", "offset", "rot", "scale", "speed", "frame", "play", "reset"));
        }
        return Collections.emptyList();
    }
}
