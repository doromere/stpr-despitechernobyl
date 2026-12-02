package ru.despitechernobyl.mc.quest;

import java.util.Collection;
import java.util.Collections;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.core.quest.QuestStage;

/**
 * Админские подкоманды /dc quest ...:
 *   /dc quest editor [id]
 *   /dc quest list
 *   /dc quest reload
 *   /dc quest export
 *   /dc quest resetcatalog
 *   /dc quest assign <dialogId>
 *   /dc quest setpoint <questId> <stageIdx> <objIdx> [radius]
 *   /dc quest clearpoint <questId> <stageIdx> <objIdx>
 *   /dc quest start <questId>
 *   /dc quest complete <questId>
 *   /dc quest reset <questId | all>
 *   /dc quest info
 */
public final class QuestCommands {

    private static final String USAGE = "/dc quest [editor [id] | list | reload | export | resetcatalog | assign <dialogId> | setpoint <questId> <stageIdx> <objIdx> [r] | clearpoint <questId> <stageIdx> <objIdx> | start <questId> | complete <questId> | reset <questId|all> | info]";

    private QuestCommands() {
    }

    public static void execute(EntityPlayerMP player, String[] args) throws CommandException {
        String sub = args.length >= 2 ? args[1] : "list";
        QuestCatalog catalog = QuestCatalog.current();
        switch (sub) {
            case "editor": {
                String targetId = args.length >= 3 ? args[2] : "";
                QuestService.openEditorFor(player, targetId);
                return;
            }
            case "export": {
                try {
                    java.io.File out = QuestService.exportWorldCatalog(player.getServer());
                    say(player, "Экспортировано в файл: " + out.getPath());
                } catch (Exception e) {
                    throw new CommandException("Ошибка экспорта: " + e.getMessage());
                }
                return;
            }
            case "resetcatalog": {
                QuestWorldData.get(player.world).setCustomCatalogJson("");
                QuestCatalog base = ModQuestCatalog.reload();
                QuestService.syncCatalogToAll(player.getServer());
                say(player, "Переопределение мира сброшено. Загружено из quests.json: квестов "
                        + base.allQuests().size() + ", диалогов " + base.allDialogs().size());
                return;
            }
            case "list": {
                Collection<QuestDefinition> quests = catalog.allQuests();
                say(player, "Квесты в quests.json (" + quests.size() + "):");
                for (QuestDefinition q : quests) {
                    say(player, "  " + q.getId() + " [" + q.getCategory().getLabel() + "] — " + q.getTitle()
                            + (q.isRepeatable() ? " (повтор " + q.getCooldownSeconds() + "с)" : ""));
                }
                say(player, "Диалоги (" + catalog.allDialogs().size() + "):");
                for (DialogTree d : catalog.allDialogs()) {
                    say(player, "  " + d.getId() + " (узлов: " + d.getNodes().size() + ")");
                }
                return;
            }
            case "reload": {
                QuestWorldData.get(player.world).setCustomCatalogJson("");
                QuestCatalog reloaded = ModQuestCatalog.reload();
                QuestService.syncCatalogToAll(player.getServer());
                say(player, "quests.json перезагружен: квестов " + reloaded.allQuests().size()
                        + ", диалогов " + reloaded.allDialogs().size());
                return;
            }
            case "assign": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                String dialogId = "-".equals(args[2]) || "none".equalsIgnoreCase(args[2]) ? "" : args[2];
                if (!dialogId.isEmpty() && catalog.dialog(dialogId) == null) {
                    throw new CommandException("Диалог не найден в quests.json: " + dialogId);
                }
                Entity npc = ru.despitechernobyl.mc.npc.NpcCommands.assignDialogToLookedAtNpc(player, dialogId);
                say(player, dialogId.isEmpty()
                        ? "Диалог снят с NPC " + npc.getName()
                        : "NPC " + npc.getName() + " привязан диалог " + dialogId);
                return;
            }
            case "setpoint": {
                if (args.length < 5) {
                    throw new WrongUsageException(USAGE);
                }
                String qId = args[2];
                int stageIdx = parseInt(args[3], 0);
                int objIdx = parseInt(args[4], 0);
                double radius = args.length >= 6 ? parseDouble(args[5], 8.0) : 8.0;
                QuestDefinition def = catalog.quest(qId);
                if (def == null || def.getStage(stageIdx) == null || objIdx < 0 || objIdx >= def.getStage(stageIdx).getObjectives().size()) {
                    throw new CommandException("Не найден квест/стадия/цель: " + qId + " [" + stageIdx + ":" + objIdx + "]");
                }
                AreaPoint pt = new AreaPoint(player.dimension,
                        Math.round(player.posX * 10.0) / 10.0,
                        Math.round(player.posY * 10.0) / 10.0,
                        Math.round(player.posZ * 10.0) / 10.0,
                        Math.max(1.0, radius));
                QuestWorldData.get(player.world).setPoint(qId, stageIdx, objIdx, pt);
                QuestService.syncAll(player.getServer());
                say(player, String.format(java.util.Locale.US,
                        "Точка %s [%d:%d] установлена: dim=%d (%.1f, %.1f, %.1f) R=%.1f",
                        qId, stageIdx, objIdx, pt.getDimension(), pt.getX(), pt.getY(), pt.getZ(), pt.getRadius()));
                return;
            }
            case "clearpoint": {
                if (args.length < 5) {
                    throw new WrongUsageException(USAGE);
                }
                String qId = args[2];
                int stageIdx = parseInt(args[3], 0);
                int objIdx = parseInt(args[4], 0);
                QuestWorldData.get(player.world).setPoint(qId, stageIdx, objIdx, null);
                QuestService.syncAll(player.getServer());
                say(player, "Переопределение точки снято: " + qId + " [" + stageIdx + ":" + objIdx + "]");
                return;
            }
            case "start": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                String qId = args[2];
                QuestDefinition def = catalog.quest(qId);
                if (def == null) {
                    throw new CommandException("Квест не найден: " + qId);
                }
                PlayerQuestData data = PlayerQuestHolder.of(player);
                if (data == null) {
                    return;
                }
                QuestEngine.startQuest(def, data, QuestService.nowEpochSec());
                QuestService.syncToClient(player);
                say(player, "Квест запущен: " + def.getTitle());
                return;
            }
            case "complete": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                String qId = args[2];
                QuestDefinition def = catalog.quest(qId);
                if (def == null) {
                    throw new CommandException("Квест не найден: " + qId);
                }
                PlayerQuestData data = PlayerQuestHolder.of(player);
                if (data == null) {
                    return;
                }
                data.removeActive(qId);
                data.markCompleted(qId, QuestService.nowEpochSec());
                data.ensureValidTracked(catalog);
                QuestService.syncToClient(player);
                say(player, "Квест отмечен выполненным: " + def.getTitle());
                return;
            }
            case "reset": {
                if (args.length < 3) {
                    throw new WrongUsageException(USAGE);
                }
                PlayerQuestData data = PlayerQuestHolder.of(player);
                if (data == null) {
                    return;
                }
                if ("all".equalsIgnoreCase(args[2])) {
                    data.clearAll();
                    QuestService.syncToClient(player);
                    say(player, "Весь прогресс квестов и флаги сброшены");
                    return;
                }
                String qId = args[2];
                data.removeActive(qId);
                data.removeCompleted(qId);
                data.ensureValidTracked(catalog);
                QuestService.syncToClient(player);
                say(player, "Прогресс по квесту сброшен: " + qId);
                return;
            }
            case "info": {
                PlayerQuestData data = PlayerQuestHolder.of(player);
                if (data == null) {
                    return;
                }
                say(player, "Активных: " + data.getActive().size()
                        + ", выполнено: " + data.getCompletedAtEpochSec().size()
                        + ", трекинг: " + (data.getTrackedQuestId().isEmpty() ? "нет" : data.getTrackedQuestId()));
                for (QuestProgress p : data.getActive().values()) {
                    QuestDefinition def = catalog.quest(p.getQuestId());
                    String title = def != null ? def.getTitle() : p.getQuestId();
                    QuestStage st = def != null ? def.getStage(p.getStageIndex()) : null;
                    StringBuilder sb = new StringBuilder();
                    sb.append("  * ").append(p.getQuestId()).append(" [").append(title).append("] ст.").append(p.getStageIndex());
                    if (st != null) {
                        for (int i = 0; i < st.getObjectives().size(); i++) {
                            QuestObjective o = st.getObjectives().get(i);
                            if (o.getType() == ObjectiveType.MEASURE_ANOMALY && o.isRequireBolt()) {
                                sb.append(" (").append(p.getCount(i)).append("/").append(o.getRequiredCount())
                                        .append(", болт=").append(p.getFlag(i)).append(")");
                            }
                        }
                    }
                    say(player, sb.toString());
                }
                say(player, "Флаги: " + (data.getFlags().isEmpty() ? "нет" : String.join(", ", data.getFlags())));
                return;
            }
            default:
                throw new WrongUsageException(USAGE);
        }
    }

    private static int parseInt(String raw, int min) throws CommandException {
        try {
            return Math.max(min, Integer.parseInt(raw));
        } catch (NumberFormatException e) {
            throw new CommandException("Неверное число: " + raw);
        }
    }

    private static double parseDouble(String raw, double def) {
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static void say(EntityPlayerMP player, String text) {
        player.sendMessage(new TextComponentString(text));
    }
}
