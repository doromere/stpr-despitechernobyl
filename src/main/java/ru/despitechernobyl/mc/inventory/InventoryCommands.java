package ru.despitechernobyl.mc.inventory;

import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ArmorWear;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;

/**
 * Временная диагностика инвентаря-сетки, пока нет экрана (подкоманды /dc inv ...):
 *   /dc inv                          показать содержимое, вес, перегруз
 *   /dc inv give <предмет> [число] [состояние%]   положить в сетку (имя без модуля = despitechernobyl:)
 *   /dc inv condition x y <проценты> выставить состояние предмета в клетке (только для брони и оружия)
 *   /dc inv wear <урон>              износить надетую броню, как от удара на столько единиц здоровья
 *   /dc inv move x1 y1 x2 y2         перенести стопку (как будет делать мышь)
 *   /dc inv equip x y <слот> [номер] надеть предмет из клетки
 *   /dc inv unequip <слот> [номер]   снять в сетку
 *   /dc inv clear                    очистить
 * Те же проверки сервера, что и для запросов с клиента.
 */
public final class InventoryCommands {

    private InventoryCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null) {
            throw new CommandException("Инвентарь игрока не найден");
        }
        String sub = args.length >= 2 ? args[1] : "list";
        switch (sub) {
            case "list":
                list(player, inv);
                return;
            case "give":
                give(player, inv, args);
                break;
            case "condition":
                need(args, 5);
                say(player, inv.getGrid().setCondition(num(args[2]), num(args[3]), num(args[4]))
                        ? "Состояние выставлено" : "Нет предмета с износом в этой клетке");
                break;
            case "wear":
                need(args, 3);
                say(player, ArmorWear.apply(inv.getLoadout(), num(args[2]), GameplayConfig.wear.percentPerDamage)
                        ? "Броня изношена" : "Нечего изнашивать (нет брони, она уже сломана или износ выключен)");
                break;
            case "move":
                need(args, 6);
                apply(player, inv, InventoryAction.move(num(args[2]), num(args[3]), num(args[4]), num(args[5])));
                break;
            case "equip":
                need(args, 5);
                apply(player, inv, InventoryAction.equip(num(args[2]), num(args[3]), slot(args[4]), args.length > 5 ? num(args[5]) : 0));
                break;
            case "unequip":
                need(args, 3);
                apply(player, inv, InventoryAction.unequip(slot(args[2]), args.length > 3 ? num(args[3]) : 0));
                break;
            case "clear":
                PlayerInventoryHolder.holder(player).setInventory(new PlayerInventory());
                say(player, "Инвентарь очищен");
                break;
            default:
                throw new WrongUsageException("/dc inv [list | give <предмет> [число] [состояние] | condition x y % | wear <урон> | move x1 y1 x2 y2 | equip x y <слот> [номер] | unequip <слот> [номер] | clear]");
        }
        ModNetwork.syncInventory(player);
        list(player, PlayerInventoryHolder.of(player));
    }

    private static void give(EntityPlayerMP player, PlayerInventory inv, String[] args) throws CommandException {
        need(args, 3);
        String name = args[2].contains(":") ? args[2] : Reference.MOD_ID + ":" + args[2];
        Item item = Item.REGISTRY.getObject(new ResourceLocation(name));
        if (item == null) {
            throw new CommandException("Нет такого предмета: " + name);
        }
        int count = args.length > 3 ? num(args[3]) : 1;
        ItemSpec spec = ModItemCatalog.get().get(item.getRegistryName().toString());
        int left = inv.getGrid().add(spec, count, args.length > 4 ? num(args[4]) : Condition.MAX);
        say(player, left == 0 ? "Добавлено: " + count : "Добавлено: " + (count - left) + ", не поместилось: " + left);
    }

    private static void apply(EntityPlayerMP player, PlayerInventory inv, InventoryAction action) {
        say(player, inv.apply(action) ? "Готово" : "Отказ сервера: действие невозможно");
    }

    private static void list(EntityPlayerMP player, PlayerInventory inv) {
        say(player, "--- Сетка " + inv.getGrid().getWidth() + "x" + inv.getGrid().getHeight()
                + ", свободно клеток: " + inv.getGrid().freeCells());
        for (PlacedItem p : inv.getGrid().items()) {
            ItemState st = p.getState();
            say(player, "  [" + p.getX() + "," + p.getY() + "] " + p.getSpec().getId() + " x" + p.getCount()
                    + " (" + p.getWidth() + "x" + p.getHeight() + ")"
                    + (p.getSpec().hasCondition() ? " состояние " + Math.round(p.getCondition()) + "%" : "")
                    + (st.isStudied() ? " изучен " + Math.round(st.getEfficiency()) + "%" : ""));
        }
        for (SlotKind kind : SlotKind.values()) {
            for (int i = 0; i < inv.getLoadout().slotCount(kind); i++) {
                ItemSpec spec = inv.getLoadout().get(kind, i);
                if (spec != null) {
                    ItemState st = inv.getLoadout().getState(kind, i);
                    say(player, "  надето " + kind + "#" + i + ": " + spec.getId()
                            + (spec.hasCondition() ? " состояние " + Math.round(inv.getLoadout().getCondition(kind, i)) + "%" : "")
                            + (st.isStudied() ? " изучен " + Math.round(st.getEfficiency()) + "%" : ""));
                }
            }
        }
        Encumbrance e = inv.encumbrance();
        say(player, String.format("Вес %.2f из %.1f, состояние %s, скорость x%.2f",
                inv.totalWeight(), inv.carryProfile().getCapacity(), e.getLevel(), e.getSpeedMultiplier()));
    }

    private static void need(String[] args, int n) throws CommandException {
        if (args.length < n) {
            throw new WrongUsageException("Не хватает аргументов");
        }
    }

    private static int num(String s) throws CommandException {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new CommandException("Не число: " + s);
        }
    }

    private static SlotKind slot(String s) throws CommandException {
        try {
            return SlotKind.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CommandException("Нет такого слота: " + s + " (DETECTOR, NIGHT_VISION, KNIFE, PRIMARY_WEAPON, SIDEARM, ARMOR, BACKPACK, GRENADE, DEVICE)");
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
