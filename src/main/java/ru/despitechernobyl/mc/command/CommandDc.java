package ru.despitechernobyl.mc.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.mc.inventory.InventoryCommands;
import ru.despitechernobyl.mc.radiation.RadiationCommands;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Админская команда /dc (нужны права оператора).
 *
 *   /dc info              показать, сколько осталось до обновления контейнера, на который смотрите
 *   /dc refill            обновить лут контейнера, на который смотрите
 *   /dc refill <радиус>   обновить лут всех контейнеров в радиусе (1..64 блоков)
 *   /dc inv ...           проверка инвентаря-сетки без экрана (см. InventoryCommands)
 *   /dc rad ...           радиация: доза, зоны заражения (см. RadiationCommands)
 *   /dc tox ...           отравление химией: доза (см. ToxicCommands)
 *   /dc psi ...           пси-излучение: доза (см. PsiCommands)
 *   /dc therm ...         термическое заражение (перегрев): доза (см. ThermalCommands)
 *   /dc emission ...      выброс: включить, запустить, остановить, узнать фазу (см. EmissionCommands)
 *   /dc notify ...        окно сообщений: показать примеры уведомлений (см. NotifyCommands)
 *   /dc artifact ...      артефакты: список, сборка в контейнере, раздача по аномалиям (см. ArtifactCommands)
 *   /dc money ...         баланс рублей: посмотреть, выдать, списать, задать (см. MoneyCommands)
 *   /dc npc ...           торговцы Custom NPCs: профили, привязка, редактор (см. NpcCommands)
 */
public class CommandDc extends CommandBase {

    private static final int MAX_RADIUS = 64;
    private static final double REACH = 8.0D;

    @Override
    public String getName() {
        return "dc";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.despitechernobyl.dc.usage";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            CommandDcHelp.sendHelp(sender, null);
            return;
        }
        if ("help".equalsIgnoreCase(args[0]) || "?".equals(args[0])) {
            CommandDcHelp.sendHelp(sender, args.length >= 2 ? args[1] : null);
            return;
        }
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        switch (args[0]) {
            case "info":
                info(player);
                break;
            case "refill":
                refill(player, args);
                break;
            case "inv":
                InventoryCommands.execute(player, args);
                break;
            case "rad":
                RadiationCommands.execute(player, args);
                break;
            case "tox":
                ru.despitechernobyl.mc.toxic.ToxicCommands.execute(player, args);
                break;
            case "psi":
                ru.despitechernobyl.mc.psi.PsiCommands.execute(player, args);
                break;
            case "therm":
                ru.despitechernobyl.mc.thermal.ThermalCommands.execute(player, args);
                break;
            case "emission":
                ru.despitechernobyl.mc.emission.EmissionCommands.execute(player, args);
                break;
            case "notify":
                ru.despitechernobyl.mc.notify.NotifyCommands.execute(player, args);
                break;
            case "artifact":
                ru.despitechernobyl.mc.artifact.ArtifactCommands.execute(player, args);
                break;
            case "money":
                ru.despitechernobyl.mc.economy.MoneyCommands.execute(server, sender, player, args);
                break;
            case "npc":
                ru.despitechernobyl.mc.npc.NpcCommands.execute(player, args);
                break;
            case "quest":
                ru.despitechernobyl.mc.quest.QuestCommands.execute(player, args);
                break;
            case "scene":
                ru.despitechernobyl.mc.scene.SceneCommands.execute(player, args);
                break;
            case "bleed":
                ru.despitechernobyl.mc.bleeding.BleedingCommands.execute(player, args);
                break;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    private void info(EntityPlayerMP player) throws CommandException {
        TileEntityLootContainer container = lookedAtContainer(player);
        long seconds = container.getTicksUntilRefill() / 20L;
        player.sendMessage(new TextComponentTranslation("commands.despitechernobyl.info",
                container.getContainerType().getName(), seconds));
    }

    private void refill(EntityPlayerMP player, String[] args) throws CommandException {
        if (args.length >= 2) {
            int radius = parseInt(args[1], 1, MAX_RADIUS);
            int count = refillInRadius(player.world, player.getPosition(), radius);
            player.sendMessage(new TextComponentTranslation("commands.despitechernobyl.refill.radius", count, radius));
        } else {
            TileEntityLootContainer container = lookedAtContainer(player);
            container.forceRefill();
            player.sendMessage(new TextComponentTranslation("commands.despitechernobyl.refill.one",
                    container.getContainerType().getName()));
        }
    }

    private int refillInRadius(World world, BlockPos center, int radius) {
        int count = 0;
        // Копия списка: forceRefill() вызывает markDirty(), и мы не хотим менять список во время обхода.
        for (TileEntity tile : new java.util.ArrayList<>(world.loadedTileEntityList)) {
            if (tile instanceof TileEntityLootContainer && tile.getPos().distanceSq(center) <= (double) radius * radius) {
                ((TileEntityLootContainer) tile).forceRefill();
                count++;
            }
        }
        return count;
    }

    /** Находит контейнер, на который игрок смотрит (до 8 блоков). Если такого нет, бросает понятную ошибку. */
    private TileEntityLootContainer lookedAtContainer(EntityPlayerMP player) throws CommandException {
        RayTraceResult hit = player.rayTrace(REACH, 1.0F);
        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
            TileEntity tile = player.world.getTileEntity(hit.getBlockPos());
            if (tile instanceof TileEntityLootContainer) {
                return (TileEntityLootContainer) tile;
            }
        }
        throw new CommandException("commands.despitechernobyl.no_container");
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("help", "info", "refill", "inv", "rad", "tox", "psi", "therm", "bleed", "emission", "notify", "artifact", "money", "npc", "quest", "scene"));
        }
        if (args.length >= 2 && "bleed".equalsIgnoreCase(args[0])) {
            return ru.despitechernobyl.mc.bleeding.BleedingCommands.tabComplete(args);
        }
        if (args.length == 2 && "help".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, Arrays.asList("npc", "player", "zone", "world"));
        }
        return Collections.emptyList();
    }
}
