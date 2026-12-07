package ru.despitechernobyl.mc.client.hud;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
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
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Клиентская команда для настройки и предпросмотра HUD прямо в игре (без перезахода):
 *   /dchud                  — авто-масштаб, текущий масштаб, виртуальный холст и разрешение окна
 *   /dchud auto [on|off]    — включить/выключить адаптивное авто-масштабирование под экран
 *   /dchud preview [on|off|crit] — предпросмотр всех виджетов HUD
 *   /dchud <0.5..2.5>       — задать множитель масштаба (например /dchud 1.35)
 *   /dchud scale <0.5..2.5> — то же самое
 *   /dchud + | -            — увеличить или уменьшить масштаб на 0.1
 *   /dchud reset            — сбросить масштаб на 1.0 и включить авто-масштаб
 */
public class CommandHud extends CommandBase {

    private static final double MIN_SCALE = 0.5;
    private static final double MAX_SCALE = 2.5;

    @Override
    public String getName() {
        return "dchud";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dchud [info | auto [on|off] | preview [on|off|crit] | scale <0.5..2.5> | <0.5..2.5> | + | - | reset]";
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
        if (args.length == 0 || "info".equalsIgnoreCase(args[0])) {
            Minecraft mc = Minecraft.getMinecraft();
            HudLayout.Frame hud = HudScreen.current(mc);
            String clampNote = hud.clamped ? " [ограничен под окно]" : "";
            say(sender, String.format(Locale.US,
                    "[HUD] Авто-масштаб: %s · множитель: %.2f (факт. %.2fx%s, холст %.0fx%.0f) · окно %dx%d · предпросмотр: %s",
                    ModConfig.ui.autoScaleHud ? "ВКЛ" : "выкл",
                    ModConfig.ui.hudScale, hud.pixelScale, clampNote, hud.width, hud.height,
                    mc.displayWidth, mc.displayHeight,
                    HudPreviewState.isActive() ? "ВКЛ" : "выкл"));
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if ("auto".equals(sub)) {
            if (args.length >= 2) {
                String mode = args[1].toLowerCase(Locale.ROOT);
                ModConfig.ui.autoScaleHud = !("off".equals(mode) || "false".equals(mode) || "0".equals(mode));
            } else {
                ModConfig.ui.autoScaleHud = !ModConfig.ui.autoScaleHud;
            }
            ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
            say(sender, ModConfig.ui.autoScaleHud
                    ? "[HUD] Авто-масштабирование под разрешение экрана ВКЛЮЧЕНО."
                    : "[HUD] Авто-масштабирование выключено (используется линейный расчёт + /dchud).");
            return;
        }
        if ("preview".equals(sub) || "all".equals(sub) || "demo".equals(sub)) {
            if (args.length >= 2) {
                String mode = args[1].toLowerCase(Locale.ROOT);
                if ("off".equals(mode) || "false".equals(mode) || "0".equals(mode)) {
                    HudPreviewState.set(false, false);
                } else if ("crit".equals(mode) || "critical".equals(mode)) {
                    HudPreviewState.set(true, true);
                } else {
                    HudPreviewState.set(true, false);
                }
            } else {
                HudPreviewState.toggle();
            }
            if (HudPreviewState.isActive()) {
                say(sender, HudPreviewState.isCriticalDemo()
                        ? "[HUD] Режим предпросмотра ВСЕХ элементов HUD включён (критическая радиация 60.00 мЗв/ч). Отключить: /dchud preview off"
                        : "[HUD] Режим предпросмотра ВСЕХ элементов HUD включён. Отключить: /dchud preview (или /dchud preview crit для теста 60 мЗв/ч)");
            } else {
                say(sender, "[HUD] Режим предпросмотра выключен — показан обычный HUD.");
            }
            return;
        }
        double next;
        if ("reset".equals(sub)) {
            next = 1.0;
            ModConfig.ui.autoScaleHud = true;
        } else if ("+".equals(sub) || "up".equals(sub)) {
            next = Math.min(MAX_SCALE, Math.round((ModConfig.ui.hudScale + 0.1) * 100.0) / 100.0);
        } else if ("-".equals(sub) || "down".equals(sub)) {
            next = Math.max(MIN_SCALE, Math.round((ModConfig.ui.hudScale - 0.1) * 100.0) / 100.0);
        } else if ("scale".equals(sub)) {
            if (args.length < 2) {
                throw new WrongUsageException(getUsage(sender));
            }
            next = parseDouble(args[1].replace(',', '.'), MIN_SCALE, MAX_SCALE);
        } else {
            next = parseDouble(sub.replace(',', '.'), MIN_SCALE, MAX_SCALE);
        }
        ModConfig.ui.hudScale = next;
        ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
        say(sender, String.format(Locale.US, "[HUD] Масштаб всего HUD установлен: %.2f (сохранено).", next));
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("preview", "auto", "info", "scale", "+", "-", "reset", "1.0", "1.2", "1.4", "1.6", "1.8"));
        }
        if (args.length == 2 && "auto".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("on", "off"));
        }
        if (args.length == 2 && "preview".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("on", "off", "crit"));
        }
        if (args.length == 2 && "scale".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("0.8", "1.0", "1.2", "1.35", "1.5", "1.75", "2.0"));
        }
        return Collections.emptyList();
    }

    private static void say(ICommandSender sender, String text) {
        sender.sendMessage(new TextComponentString(text));
    }
}
