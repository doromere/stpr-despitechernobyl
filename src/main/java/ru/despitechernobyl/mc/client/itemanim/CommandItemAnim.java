package ru.despitechernobyl.mc.client.itemanim;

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
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.itemanim.ItemAnimData;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/**
 * Просмотр ролика применения без траты предмета (только у вас):
 *   /dcanim play <имя> [секунды]  проиграть (без числа: с родной скоростью записи; в игре ролик идёт за useSeconds из items.json)
 *   /dcanim frame <имя> N         застыть на кадре N записи
 *   /dcanim off                   выключить просмотр
 * Имя это короткое имя предмета: anti_rad, medkit (Tab подсказывает все предметы с роликом).
 */
public class CommandItemAnim extends CommandBase {

    @Override
    public String getName() {
        return "dcanim";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcanim play <имя> [секунды] | frame <имя> N | off";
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
        if ("off".equals(args[0])) {
            ItemAnimHandler.stopPreview();
            return;
        }
        if (args.length < 2) {
            throw new WrongUsageException(getUsage(sender));
        }
        ItemAnimData m = ItemAnimHandler.model(args[1]);
        if (m == null) {
            sender.sendMessage(new TextComponentString("Нет ролика для " + args[1] + " (item_anims/" + args[1] + "/anim.json)"));
            return;
        }
        switch (args[0]) {
            case "play":
                ItemAnimHandler.preview(args[1], args.length > 2 ? parseDouble(args[2], 0.1, 60) : m.clip.nativeSeconds());
                break;
            case "frame":
                if (args.length < 3) {
                    throw new WrongUsageException(getUsage(sender));
                }
                ItemAnimHandler.freeze(args[1], parseDouble(args[2]));
                break;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("play", "frame", "off"));
        }
        if (args.length == 2) {
            List<String> ids = new ArrayList<>();
            for (ItemSpec spec : ModItemCatalog.get().all()) {
                String id = spec.getId().substring(spec.getId().indexOf(':') + 1);
                if (spec.isUsable() && ItemAnimLoader.exists(id)) {
                    ids.add(id);
                }
            }
            Collections.sort(ids);
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return Collections.emptyList();
    }
}
