package ru.despitechernobyl.mc.client.pda;

import java.util.ArrayList;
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
import ru.despitechernobyl.core.pda.PdaClipId;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Клиентская команда подгонки 3D-ПДА (работает только локально, на сервер не уходит).
 *
 *   /dcpda show                 текущие параметры
 *   /dcpda fov x                FOV в руках (58.72 = как камера Blender)
 *   /dcpda zoomfov x            FOV в зуме (46.0 по умолчанию; меньше = крупнее экран)
 *   /dcpda zoompull m           приближение к глазам в зуме в метрах (0.165 по умолчанию)
 *   /dcpda zoomshift x y        центрирование ПДА в зуме (0.010 0.050 по умолчанию)
 *   /dcpda inertia k            сила инерции рук (1.0 по умолчанию, 0 = выкл)
 *   /dcpda shift x y            проекционный сдвиг картинки
 *   /dcpda light x              фоновая яркость рук и ПДА (0..1)
 *   /dcpda speed s              скорость анимации (1 = 60 FPS)
 *   /dcpda clip <имя|off>       просмотр конкретного клипа (draw, idle, zoom_idle, ...)
 *   /dcpda frame N | off        заморозить кадр N или отпустить
 *   /dcpda play                 то же, что клавиша P
 *   /dcpda reset                вернуть значения по умолчанию
 */
public class CommandPda extends CommandBase {

    @Override
    public String getName() {
        return "dcpda";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcpda show | fov x | handshift x y | handpull m | zoomfov x | zoompull m | zoomshift x y | inertia k | shift x y | light x | speed s | clip <name|off> | frame N|off | play | reset";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true;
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
            case "handshift":
                need(args, 3);
                p.handShiftX = clampValue(parseDouble(args[1]), -0.25, 0.25);
                p.handShiftY = clampValue(parseDouble(args[2]), -0.35, 0.25);
                break;
            case "handpull":
                need(args, 2);
                p.handPull = clampValue(parseDouble(args[1]), -0.35, 0.25);
                break;
            case "zoomfov":
                need(args, 2);
                p.zoomFov = clampValue(parseDouble(args[1]), 20, 75);
                break;
            case "zoompull":
                need(args, 2);
                p.zoomPull = clampValue(parseDouble(args[1]), -0.25, 0.35);
                break;
            case "zoomshift":
                need(args, 3);
                p.zoomShiftX = clampValue(parseDouble(args[1]), -0.2, 0.2);
                p.zoomShiftY = clampValue(parseDouble(args[2]), -0.2, 0.2);
                break;
            case "inertia":
                need(args, 2);
                p.inertia = clampValue(parseDouble(args[1]), 0.0, 2.0);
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
            case "shaders":
                need(args, 2);
                p.shaders = "on".equalsIgnoreCase(args[1]) || "true".equalsIgnoreCase(args[1]) || "1".equals(args[1]);
                break;
            case "clip":
                need(args, 2);
                if ("off".equalsIgnoreCase(args[1])) {
                    PdaHandler.setDebugClip(null);
                } else {
                    PdaClipId cid = PdaClipId.fromKey(args[1]);
                    if (cid == null) {
                        throw new CommandException("Неизвестный клип: " + args[1]);
                    }
                    PdaHandler.setDebugClip(cid);
                }
                break;
            case "frame":
                need(args, 2);
                if ("off".equalsIgnoreCase(args[1])) {
                    PdaHandler.setDebugFrame(Double.NaN);
                } else {
                    int maxFrame = 299;
                    if (PdaHandler.getV2Model() != null) {
                        PdaClipId cid = PdaHandler.getDebugClip() != null
                                ? PdaHandler.getDebugClip()
                                : (PdaHandler.getState() != null ? PdaHandler.getState().getClip() : PdaClipId.IDLE);
                        maxFrame = Math.max(1, PdaHandler.getV2Model().clip(cid).frames - 1);
                    } else if (PdaHandler.getModel() != null) {
                        maxFrame = Math.max(1, PdaHandler.getModel().frames - 1);
                    }
                    PdaHandler.setDebugFrame(clampValue(parseDouble(args[1]), 0, maxFrame));
                }
                break;
            case "play":
                PdaHandler.togglePda();
                break;
            case "reset":
                p.fov = ModConfig.Pda.DEFAULT_FOV;
                p.handShiftX = ModConfig.Pda.DEFAULT_HAND_SHIFT_X;
                p.handShiftY = ModConfig.Pda.DEFAULT_HAND_SHIFT_Y;
                p.handPull = ModConfig.Pda.DEFAULT_HAND_PULL;
                p.zoomFov = ModConfig.Pda.DEFAULT_ZOOM_FOV;
                p.zoomPull = ModConfig.Pda.DEFAULT_ZOOM_PULL;
                p.zoomShiftX = ModConfig.Pda.DEFAULT_ZOOM_SHIFT_X;
                p.zoomShiftY = ModConfig.Pda.DEFAULT_ZOOM_SHIFT_Y;
                p.inertia = 1.0;
                p.shiftX = 0.0;
                p.shiftY = 0.0;
                p.speed = 1.0;
                p.lightAmbient = ModConfig.Pda.DEFAULT_LIGHT_AMBIENT;
                PdaHandler.setDebugClip(null);
                PdaHandler.setDebugFrame(Double.NaN);
                break;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
        ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
        sender.sendMessage(new TextComponentString(String.format(
                "PDA: fov %.1f | hand %.3f %.3f %.3f | zoom %.1f %.3f %.3f %.3f | inertia %.2f | clip %s | frame %s",
                p.fov, p.handShiftX, p.handShiftY, p.handPull,
                p.zoomFov, p.zoomShiftX, p.zoomShiftY, p.zoomPull, p.inertia,
                PdaHandler.getDebugClip() == null ? "off" : PdaHandler.getDebugClip().key,
                Double.isNaN(PdaHandler.getDebugFrame()) ? "off" : String.valueOf(PdaHandler.getDebugFrame()))));
    }

    private static void need(String[] args, int count) throws CommandException {
        if (args.length < count) {
            throw new WrongUsageException("/dcpda " + args[0] + " needs " + (count - 1) + " argument(s)");
        }
    }

    private static double clampValue(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList(
                    "show", "fov", "handshift", "handpull", "zoomfov", "zoompull", "zoomshift", "inertia",
                    "shaders", "shift", "light", "speed", "clip", "frame", "play", "reset"));
        }
        if (args.length == 2 && "shaders".equals(args[0])) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("on", "off"));
        }
        if (args.length == 2 && "clip".equals(args[0])) {
            List<String> names = new ArrayList<>();
            names.add("off");
            for (PdaClipId id : PdaClipId.values()) {
                names.add(id.key);
            }
            return getListOfStringsMatchingLastWord(args, names);
        }
        return Collections.emptyList();
    }
}
