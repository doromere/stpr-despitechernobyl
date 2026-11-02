package ru.despitechernobyl.mc.radiation;

import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import java.util.List;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import ru.despitechernobyl.core.radiation.HazardLevels;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.init.ModBlocks;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Админская диагностика радиации (подкоманды /dc rad ...):
 *   /dc rad                        показать дозу и уровень
 *   /dc rad cure <число>           снизить дозу
 *   /dc rad set <число>            задать дозу (для проверки)
 *   /dc rad zone add <радиус> <уровень 1..5> [chem|psi|therm]   поставить маркер зоны на вашем месте; chem: токсичная зона (химия), psi: пси-поле, therm: горячая зона (жар)
 *   /dc rad zone list              список загруженных маркеров
 *   /dc rad zone remove            удалить маркер, на который смотрите
 *   /dc rad zone set <радиус> <уровень>   изменить маркер, на который смотрите
 */
public final class RadiationCommands {

    private RadiationCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        RadiationState state = PlayerRadiation.of(player);
        if (state == null) {
            throw new CommandException("Данные радиации игрока не найдены");
        }
        String sub = args.length >= 2 ? args[1] : "status";
        switch (sub) {
            case "status":
                status(player, state);
                return;
            case "cure":
                need(args, 3);
                say(player, "Снижено на " + String.format("%.2f", state.cure(number(args[2]))));
                status(player, state);
                return;
            case "set":
                need(args, 3);
                state.setDose(number(args[2]));
                status(player, state);
                return;
            case "zone":
                zone(player, args);
                return;
            default:
                throw new WrongUsageException("/dc rad [status | cure <число> | set <число> | zone add <радиус> <уровень 1-5> [chem|psi|therm] | zone list | zone remove <номер>]");
        }
    }

    /** Вид зоны из команды: chem (химия), psi (пси-излучение), therm (жар), всё остальное радиация. */
    private static HazardType hazardArg(String word) {
        return "chem".equals(word) ? HazardType.CHEMICAL : "psi".equals(word) ? HazardType.PSIONIC : "therm".equals(word) ? HazardType.THERMAL : HazardType.RADIATION;
    }

    private static void zone(EntityPlayerMP player, String[] args) throws CommandException {
        need(args, 3);
        World world = player.world;
        switch (args[2]) {
            case "add": {
                need(args, 5); // шестой аргумент chem делает токсичную зону (химия), psi: пси-зону, therm: горячую зону (жар)
                int radius = (int) number(args[3]);
                int level = (int) number(args[4]);
                if (radius < TileEntityRadiationZone.MIN_RADIUS || radius > TileEntityRadiationZone.MAX_RADIUS
                        || level < HazardLevels.MIN_LEVEL || level > HazardLevels.MAX_LEVEL) {
                    throw new CommandException("Радиус от " + TileEntityRadiationZone.MIN_RADIUS + " до " + TileEntityRadiationZone.MAX_RADIUS
                            + ", уровень от 1 до 5");
                }
                BlockPos pos = player.getPosition();
                if (!world.isAirBlock(pos)) {
                    pos = pos.up();
                }
                if (!world.isAirBlock(pos)) {
                    throw new CommandException("Здесь нет свободного места для маркера");
                }
                world.setBlockState(pos, ModBlocks.RADIATION_ZONE.getDefaultState());
                TileEntity tile = world.getTileEntity(pos);
                if (tile instanceof TileEntityRadiationZone) {
                    ((TileEntityRadiationZone) tile).configure(radius, level, args.length >= 6 ? hazardArg(args[5]) : HazardType.RADIATION);
                }
                say(player, "Маркер зоны поставлен: " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ", радиус " + radius + ", уровень " + level
                        + ". В творческом режиме его сферу видно, правый клик по маркеру открывает настройку.");
                return;
            }
            case "list": {
                List<TileEntityRadiationZone> all = RadiationZoneRegistry.zonesIn(world);
                if (all.isEmpty()) {
                    say(player, "Зон нет (среди загруженных)");
                }
                for (TileEntityRadiationZone z : all) {
                    say(player, String.format("  (%d, %d, %d) %s, радиус %d, уровень %d", z.getPos().getX(), z.getPos().getY(), z.getPos().getZ(),
                            z.getHazard() == HazardType.CHEMICAL ? "химия" : z.getHazard() == HazardType.PSIONIC ? "пси" : z.getHazard() == HazardType.THERMAL ? "жар" : "радиация", z.getRadius(), z.getLevel()));
                }
                return;
            }
            case "remove": {
                TileEntityRadiationZone z = markerNear(player);
                BlockPos pos = z.getPos();
                world.setBlockToAir(pos);
                say(player, "Маркер удалён: " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
                return;
            }
            case "set": {
                need(args, 5);
                TileEntityRadiationZone z = markerNear(player);
                z.configure((int) number(args[3]), (int) number(args[4]), args.length >= 6 ? hazardArg(args[5]) : z.getHazard());
                say(player, "Маркер обновлён: радиус " + z.getRadius() + ", уровень " + z.getLevel());
                return;
            }
            default:
                throw new WrongUsageException("/dc rad zone add <радиус> <уровень 1-5> | list | remove | set <радиус> <уровень>");
        }
    }

    /** Маркер, на который вы смотрите (до 8 блоков), а если такого нет, ближайший в радиусе 6 блоков. */
    private static TileEntityRadiationZone markerNear(EntityPlayerMP player) throws CommandException {
        RayTraceResult hit = player.rayTrace(8.0D, 1.0F);
        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
            TileEntity tile = player.world.getTileEntity(hit.getBlockPos());
            if (tile instanceof TileEntityRadiationZone) {
                return (TileEntityRadiationZone) tile;
            }
        }
        TileEntityRadiationZone best = null;
        double bestDistance = 36.0;
        for (TileEntityRadiationZone z : RadiationZoneRegistry.zonesIn(player.world)) {
            double d = player.getDistanceSq(z.getPos());
            if (d < bestDistance) {
                bestDistance = d;
                best = z;
            }
        }
        if (best == null) {
            throw new CommandException("Подойдите к маркеру зоны или посмотрите на него");
        }
        return best;
    }

    private static void status(EntityPlayerMP player, RadiationState state) {
        RadiationSync.send(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double rating = inv == null ? 0.0 : inv.protectionRating(HazardType.RADIATION);
        double perSecond = RadiationZones.dosePerSecondAt(player.world, player.posX, player.posY, player.posZ, PlayerRadiation.SETTINGS, rating);
        say(player, String.format("Доза %.2f из %.0f, уровень болезни %s. Здесь: уровень зоны %d, защита %.0f, набор %.2f ед/с",
                state.getDose(), PlayerRadiation.SETTINGS.getMaxDose(), state.getLevel(),
                RadiationZones.strongestLevelAt(player.world, player.posX, player.posY, player.posZ), rating, perSecond));
    }

    private static void need(String[] args, int n) throws CommandException {
        if (args.length < n) {
            throw new WrongUsageException("Не хватает аргументов");
        }
    }

    private static double number(String s) throws CommandException {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            throw new CommandException("Не число: " + s);
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
