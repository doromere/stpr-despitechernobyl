package ru.despitechernobyl.mc.client.sky;

import java.util.Arrays;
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
 * Клиентская команда для подбора неба на глаз (только у вас; значения сохраняются в config/despitechernobyl-client.cfg).
 *
 *   /dcsky                 что сейчас
 *   /dcsky list            какие небеса есть
 *   /dcsky cloudy_3        сменить небо (плавный переход)
 *   /dcsky on | off        включить или выключить своё небо
 *   /dcsky bright x        яркость днём (1 как в файле)
 *   /dcsky night x         яркость ночью 0..1
 *   /dcsky speed x         скорость вращения облаков (0 стоят)
 *   /dcsky fog on | off    красить ли туман вдали в цвет горизонта
 */
public class CommandSky extends CommandBase {

    private static final List<String> SKIES = Arrays.asList("cloudy_3", "cloudy_4", "cloudy_5");

    @Override
    public String getName() {
        return "dcsky";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcsky | list | <небо> | on | off | bright x | night x | speed x | fog on|off";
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
        ModConfig.Sky s = ModConfig.sky;
        if (args.length == 0) {
            say(sender, String.format("небо: %s (%s), днём %.2f, ночью %.2f, вращение %.2f, туман по небу: %s", s.name, s.enabled ? "вкл" : "выкл", s.brightness,
                    s.nightBrightness, s.rotationSpeed, s.fogFromSky ? "да" : "нет"));
            return;
        }
        String a = args[0].toLowerCase();
        if (a.equals("list")) {
            say(sender, "небеса: " + String.join(", ", SKIES));
        } else if (a.equals("on") || a.equals("off")) {
            s.enabled = a.equals("on");
            say(sender, "своё небо " + (s.enabled ? "включено" : "выключено"));
        } else if (a.equals("bright") || a.equals("night") || a.equals("speed")) {
            if (args.length < 2) {
                throw new WrongUsageException(getUsage(sender));
            }
            double v = parseDouble(args[1], 0.0, a.equals("night") ? 1.0 : 20.0);
            if (a.equals("bright")) {
                s.brightness = v;
            } else if (a.equals("night")) {
                s.nightBrightness = v;
            } else {
                s.rotationSpeed = v;
            }
            say(sender, a + " = " + v);
        } else if (a.equals("fog")) {
            if (args.length < 2) {
                throw new WrongUsageException(getUsage(sender));
            }
            s.fogFromSky = args[1].equalsIgnoreCase("on");
            say(sender, "туман по небу: " + (s.fogFromSky ? "да" : "нет"));
        } else if (SKIES.contains(a)) {
            s.name = a;
            s.enabled = true;
            say(sender, "небо: " + a);
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
        ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
    }

    private static void say(ICommandSender sender, String text) {
        sender.sendMessage(new TextComponentString("[dcsky] " + text));
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            List<String> all = new java.util.ArrayList<>(SKIES);
            all.addAll(Arrays.asList("list", "on", "off", "bright", "night", "speed", "fog"));
            return getListOfStringsMatchingLastWord(args, all);
        }
        return java.util.Collections.emptyList();
    }
}
