package ru.despitechernobyl.mc.npc;

import java.util.Collection;
import java.util.List;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;

/**
 * Админское управление профилями торговцев у Custom NPCs (/dc npc ...):
 *   /dc npc list                список шаблонов из traders.json
 *   /dc npc assign <профиль>    привязать шаблон к NPC, на которого смотрите
 *   /dc npc edit                открыть в игре окно настройки NPC, на которого смотрите
 *   /dc npc restock             пополнить склад NPC, на которого смотрите
 *   /dc npc clear               убрать профиль торговли у NPC, на которого смотрите
 */
public final class NpcCommands {

    private static final String USAGE = "/dc npc [list | spawn [имя] | assign <профиль> | edit | tradeedit | restock | clear]";
    private static final double REACH = 8.0;

    private NpcCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        String sub = args.length >= 2 ? args[1] : "list";
        switch (sub) {
            case "list": {
                Collection<TraderProfile> all = TraderCatalog.current().all();
                if (all.isEmpty()) {
                    say(player, "В traders.json нет профилей");
                    return;
                }
                say(player, "Профили NPC (traders.json):");
                for (TraderProfile p : all) {
                    String details;
                    if (p.isBuyer()) {
                        details = p.getRoleLabel() + ", скупка: " + p.getBuybackOffers().size();
                    } else if (p.isTechnician()) {
                        details = p.getRoleLabel() + ", ремонт " + p.getRepair().getPricePerPercent()
                                + " руб./%, товаров: " + p.getOffers().size();
                    } else if (p.isScientist()) {
                        details = p.getRoleLabel() + ", изучение ×" + p.getResearch().getPriceMultiplier();
                    } else {
                        details = p.getRoleLabel() + ", товаров: " + p.getOffers().size();
                    }
                    say(player, "  " + p.getId() + " — " + p.getDisplayName() + " (" + details + ")");
                }
                return;
            }
            case "assign": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                String id = args[2];
                if (TraderCatalog.current().get(id) == null) {
                    throw new CommandException("Профиль не найден в traders.json: " + id);
                }
                Entity npc = lookedAtNpc(player);
                NpcTraderWorldData.get(player.world).assignProfile(npc.getUniqueID(), id, player.world.getTotalWorldTime());
                say(player, "NPC " + npc.getName() + " назначен профиль " + id);
                return;
            }
            case "spawn": {
                StringBuilder nameBuf = new StringBuilder();
                for (int i = 2; i < args.length; i++) {
                    if (i > 2) {
                        nameBuf.append(' ');
                    }
                    nameBuf.append(args[i]);
                }
                String npcName = nameBuf.length() == 0 ? "Сталкер" : nameBuf.toString();
                Vec3d look = player.getLookVec();
                double sx = player.posX + look.x * 2.0;
                double sy = player.posY;
                double sz = player.posZ + look.z * 2.0;
                float yaw = (player.rotationYaw + 180.0F) % 360.0F;
                Entity spawned = CustomNpcReflect.spawnHumanNpc(player.world, sx, sy, sz, yaw, npcName);
                if (spawned == null) {
                    throw new CommandException("Не удалось создать NPC: убедитесь, что мод Custom NPCs установлен");
                }
                say(player, "Создан NPC: " + npcName);
                NpcStudioService.openStudio(player, spawned);
                return;
            }
            case "edit": {
                Entity npc = lookedAtNpc(player);
                NpcStudioService.openStudio(player, npc);
                return;
            }
            case "tradeedit": {
                Entity npc = lookedAtNpc(player);
                NpcTradeService.openAdmin(player, npc);
                return;
            }
            case "restock": {
                Entity npc = lookedAtNpc(player);
                NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
                NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
                if (entry == null || entry.resolveProfile() == null) {
                    throw new CommandException("У этого NPC не задан профиль торговли");
                }
                entry.getStock().forceRestock(entry.resolveProfile(), player.world.getTotalWorldTime(), data.getEmissionCount());
                data.markDirty();
                say(player, "Остатки NPC " + npc.getName() + " обновлены");
                return;
            }
            case "clear": {
                Entity npc = lookedAtNpc(player);
                boolean removed = NpcTraderWorldData.get(player.world).removeEntry(npc.getUniqueID());
                say(player, removed ? "Профиль торговли снят с NPC " + npc.getName() : "У этого NPC не было профиля");
                return;
            }
            default:
                throw new WrongUsageException(USAGE);
        }
    }

    public static Entity assignDialogToLookedAtNpc(EntityPlayerMP player, String dialogId) throws CommandException {
        Entity npc = lookedAtNpc(player);
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = data.getEntry(npc.getUniqueID());
        TraderProfile current = entry == null ? null : entry.resolveProfile();
        TraderProfile base = current != null ? current : new TraderProfile.Builder("custom")
                .role(NpcRole.QUEST_GIVER)
                .displayName(npc.getName())
                .roleLabel(NpcRole.QUEST_GIVER.getDefaultLabel())
                .greeting("Слушаю, сталкер.")
                .build();
        TraderProfile updated = base.toBuilder().dialogId(dialogId).build();
        data.setCustomProfile(npc.getUniqueID(), updated, player.world.getTotalWorldTime(), false);
        return npc;
    }

    private static Entity lookedAtNpc(EntityPlayerMP player) throws CommandException {
        Vec3d start = player.getPositionEyes(1.0F);
        Vec3d look = player.getLook(1.0F);
        Vec3d end = start.addVector(look.x * REACH, look.y * REACH, look.z * REACH);
        AxisAlignedBB box = player.getEntityBoundingBox().expand(look.x * REACH, look.y * REACH, look.z * REACH).grow(1.0);
        List<Entity> list = player.world.getEntitiesInAABBexcluding(player, box, NpcTradeService::isCustomNpcEntity);
        Entity best = null;
        double bestDist = REACH * REACH;
        for (Entity e : list) {
            AxisAlignedBB eb = e.getEntityBoundingBox().grow(0.3);
            if (eb.calculateIntercept(start, end) != null) {
                double d = start.squareDistanceTo(e.getPositionVector());
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        if (best == null) {
            throw new CommandException("Посмотрите на NPC из Custom NPCs (до 8 блоков)");
        }
        return best;
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
