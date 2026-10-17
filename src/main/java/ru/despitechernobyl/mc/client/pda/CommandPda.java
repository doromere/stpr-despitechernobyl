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
 * Клиентская команда подгонки ПДА (работает только у вас, на сервер не уходит).
 *
 *   /dcpda show               текущие значения
 *   /dcpda fov x              вертикальное поле зрения руки, градусы (22.9 = как камера Blender)
 *   /dcpda shift x y          сдвиг картинки (доля экрана: x вправо, y вверх)
 *   /dcpda light x            фоновая яркость рук и ПДА, 0..1 (0.4 = ванильная, 0.8 = светлее)
 *   /dcpda speed s            скорость анимации (1 = как нарисована)
 *   /dcpda frame N | off      показать застывший кадр N (для проверки) или отключить
 *   /dcpda play               то же, что клавиша P
 *   /dcpda reset              вернуть значения по умолчанию
 */
public class CommandPda extends CommandBase {

    @Override
    public String getName() {
        return "dcpda";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcpda show | fov x | shift x y | light x | speed s | frame N|off | play | reset";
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
            case "fov":
                need(args, 2);
                p.fov = clampValue(parseDouble(args[1]), 5, 90);
                break;
            case "shift":
                need(args, 3);
                p.shiftX = clampValue(parseDouble(args[1]), -1, 1);
                p.shiftY = clampValue(parseDouble(args[2]), -1, 1);
                break;
            case "light":
                need(args, 2);
                p.lightAmbient = clampValue(parseDouble(args[1]), 0, 1);
                break;
            case "speed":
                need(args, 2);
                p.speed = clampValue(parseDouble(args[1]), 0.1, 3);
                break;
            case "frame":
                need(args, 2);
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
                p.fov = ModConfig.Pda.DEFAULT_FOV;
                p.shiftX = 0.0;
                p.shiftY = 0.0;
                p.speed = 1.0;
                p.lightAmbient = ModConfig.Pda.DEFAULT_LIGHT_AMBIENT;
                break;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
        ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
        sender.sendMessage(new TextComponentString(String.format(
                "PDA: fov %.2f | shift %.3f %.3f | light %.2f | speed %.2f | frame %s",
                p.fov, p.shiftX, p.shiftY, p.lightAmbient, p.speed,
                Double.isNaN(PdaHandler.getDebugFrame()) ? "off" : String.valueOf(PdaHandler.getDebugFrame()))));
    }

    private static void need(String[] args, int count) throws CommandException {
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
            return getListOfStringsMatchingLastWord(args, Arrays.asList("show", "fov", "shift", "light", "speed", "frame", "play", "reset"));
        }
        return Collections.emptyList();
    }
}
