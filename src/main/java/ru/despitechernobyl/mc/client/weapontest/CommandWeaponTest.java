package ru.despitechernobyl.mc.client.weapontest;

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
import ru.despitechernobyl.mc.client.pda.PdaModel;

/**
 * ВРЕМЕННАЯ клиентская команда показа тестового оружия (только у вас).
 *
 *   /dcgun                включить или выключить показ
 *   /dcgun cam [N]        следующая камера или камера N (0 = 3/4 сзади справа, 1 = сбоку, 2 = от первого лица)
 *   /dcgun fov x          поле зрения (0 = как у камеры)
 *   /dcgun shift x y      сдвиг картинки (доля экрана)
 *   /dcgun light x        фоновая яркость 0..1
 *   /dcgun speed s        скорость анимации
 *   /dcgun frame N | off  застывший кадр или проигрывание по кругу
 */
public class CommandWeaponTest extends CommandBase {

    @Override
    public String getName() {
        return "dcgun";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcgun | cam [N] | fov x | shift x y | light x | speed s | frame N|off";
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
        PdaModel model = WeaponTestHandler.model();
        if (model == null) {
            sender.sendMessage(new TextComponentString("Weapon test: weapon_test/weapon.json not found or broken (see latest.log)"));
            return;
        }
        if (args.length == 0) {
            WeaponTestHandler.visible = !WeaponTestHandler.visible;
        } else {
            switch (args[0]) {
                case "cam":
                    WeaponTestHandler.camera = args.length > 1 ? parseInt(args[1], 0, Math.max(0, model.cameras.size() - 1)) : WeaponTestHandler.camera + 1;
                    WeaponTestHandler.visible = true;
                    break;
                case "fov":
                    need(args, 2);
                    WeaponTestHandler.fov = clamp(parseDouble(args[1]), 0, 90);
                    break;
                case "shift":
                    need(args, 3);
                    WeaponTestHandler.shiftX = clamp(parseDouble(args[1]), -1, 1);
                    WeaponTestHandler.shiftY = clamp(parseDouble(args[2]), -1, 1);
                    break;
                case "light":
                    need(args, 2);
                    WeaponTestHandler.light = clamp(parseDouble(args[1]), 0, 1);
                    break;
                case "speed":
                    need(args, 2);
                    WeaponTestHandler.speed = clamp(parseDouble(args[1]), 0.05, 3);
                    break;
                case "frame":
                    need(args, 2);
                    WeaponTestHandler.frozenFrame = "off".equals(args[1]) ? Double.NaN : clamp(parseDouble(args[1]), 0, model.frames - 1);
                    WeaponTestHandler.visible = true;
                    break;
                default:
                    throw new WrongUsageException(getUsage(sender));
            }
        }
        String cam = model.cameras.isEmpty() ? "-" : model.cameras.get(Math.floorMod(WeaponTestHandler.camera, model.cameras.size())).name;
        sender.sendMessage(new TextComponentString(String.format("Weapon test: %s | camera %s | fov %s | shift %.2f %.2f | light %.2f | speed %.2f | frame %s",
                WeaponTestHandler.visible ? "ON" : "off", cam, WeaponTestHandler.fov > 0 ? String.valueOf(WeaponTestHandler.fov) : "auto",
                WeaponTestHandler.shiftX, WeaponTestHandler.shiftY, WeaponTestHandler.light, WeaponTestHandler.speed,
                Double.isNaN(WeaponTestHandler.frozenFrame) ? "loop" : String.valueOf(WeaponTestHandler.frozenFrame))));
    }

    private static void need(String[] args, int count) throws CommandException {
        if (args.length < count) {
            throw new WrongUsageException("/dcgun " + args[0] + " needs " + (count - 1) + " number(s)");
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("cam", "fov", "shift", "light", "speed", "frame"));
        }
        return Collections.emptyList();
    }
}
