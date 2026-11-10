package ru.despitechernobyl.mc.client.weapon;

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
import ru.despitechernobyl.core.weapon.Attachment;

/**
 * Клиентская команда оружия (только у вас), пока нет предметов-обвесов и окна установки:
 *
 *   /dcwpn draw [имя]      достать оружие (по умолчанию первое из weapons.json), даже если его нет в слоте
 *   /dcwpn holster         убрать
 *   /dcwpn attach <обвес>  поставить обвес (имена из weapons.json)
 *   /dcwpn detach <обвес>  снять обвес
 *   /dcwpn clear           снять все обвесы
 *   /dcwpn laser on|off    включить или выключить лазер (у поставленного тактического блока)
 *   /dcwpn reload | inspect | ammo N | fire on|off | frame N|off | info
 */
public class CommandWeapon extends CommandBase {

    @Override
    public String getName() {
        return "dcwpn";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/dcwpn draw [имя] | holster | attach <обвес> | detach <обвес> | clear | laser on|off | reload | inspect | ammo N | fire on|off | frame N|off | info";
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
        WeaponHandler.Instance cur = WeaponHandler.drawn();
        switch (args[0]) {
            case "draw": {
                java.util.Collection<String> known = ru.despitechernobyl.mc.weapon.WeaponCatalog.all().keySet();
                String id = args.length > 1 ? args[1] : (known.isEmpty() ? "" : known.iterator().next());
                if (id.isEmpty()) {
                    say(sender, "В игре пока нет оружия (weapons.json пуст)");
                    return;
                }
                if (!WeaponHandler.draw(id, true)) {
                    say(sender, "Нет оружия или модели: " + id + " (см. latest.log)");
                } else {
                    say(sender, "Оружие в руках: " + id);
                }
                return;
            }
            case "holster":
                WeaponHandler.holster();
                say(sender, "Оружие убрано");
                return;
            case "frame":
                if (args.length < 2) {
                    throw new WrongUsageException(getUsage(sender));
                }
                WeaponHandler.setFrozenFrame("off".equals(args[1]) ? Double.NaN : parseDouble(args[1]));
                return;
            case "fire":
                WeaponHandler.setVirtualTrigger(args.length > 1 && "on".equals(args[1]));
                return;
            default:
                break;
        }
        if (cur == null) {
            say(sender, "Сначала достаньте оружие: /dcwpn draw");
            return;
        }
        switch (args[0]) {
            case "attach":
                need(args, 2, sender);
                say(sender, cur.attachments.install(args[1]) ? "Поставлен: " + args[1] : "Нет такого обвеса: " + args[1]);
                cur.syncCapacity();
                break;
            case "detach":
                need(args, 2, sender);
                say(sender, cur.attachments.remove(args[1]) ? "Снят: " + args[1] : "Не стоит: " + args[1]);
                cur.syncCapacity();
                break;
            case "clear":
                cur.attachments.clear();
                cur.syncCapacity();
                say(sender, "Обвесы сняты");
                break;
            case "laser":
                need(args, 2, sender);
                say(sender, cur.attachments.setEnabled("tactical_block", "on".equals(args[1]))
                        ? "Лазер: " + args[1] : "Тактический блок не стоит");
                break;
            case "reload":
                say(sender, cur.animator.reload() ? "Перезарядка" : "Перезарядка не нужна или идёт другое действие");
                break;
            case "inspect":
                say(sender, cur.animator.inspect() ? "Осмотр" : "Сейчас нельзя");
                break;
            case "ammo":
                need(args, 2, sender);
                cur.animator.setAmmo(parseInt(args[1]));
                break;
            case "info": {
                StringBuilder sb = new StringBuilder(cur.spec.id).append(": патроны ").append(cur.animator.getAmmo()).append('/')
                        .append(cur.animator.getCapacity()).append(", состояние ").append(cur.animator.getState())
                        .append(", затвор назад: ").append(cur.animator.isBoltBack()).append(", выстрелов ")
                        .append(cur.animator.getShotsFired()).append(", обвесы:");
                for (Attachment a : cur.spec.layout.attachments()) {
                    if (cur.attachments.has(a.id)) {
                        sb.append(' ').append(a.id);
                    }
                }
                say(sender, sb.toString());
                break;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    private void need(String[] args, int count, ICommandSender sender) throws WrongUsageException {
        if (args.length < count) {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    private static void say(ICommandSender sender, String text) {
        sender.sendMessage(new TextComponentString(text));
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("draw", "holster", "attach", "detach", "clear", "laser",
                    "reload", "inspect", "ammo", "fire", "frame", "info"));
        }
        if (args.length == 2 && ("attach".equals(args[0]) || "detach".equals(args[0]))) {
            WeaponHandler.Instance cur = WeaponHandler.drawn();
            List<String> ids = new java.util.ArrayList<>();
            if (cur != null) {
                for (Attachment a : cur.spec.layout.attachments()) {
                    ids.add(a.id);
                }
            }
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return Collections.emptyList();
    }
}
