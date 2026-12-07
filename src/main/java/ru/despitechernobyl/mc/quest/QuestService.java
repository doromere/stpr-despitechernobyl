package ru.despitechernobyl.mc.quest;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestNotification;
import ru.despitechernobyl.core.ui.NotificationKind;
import ru.despitechernobyl.mc.economy.BalanceSync;
import ru.despitechernobyl.mc.economy.PlayerBalance;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuestAction;
import ru.despitechernobyl.mc.network.PacketQuestCatalogSync;
import ru.despitechernobyl.mc.network.PacketQuestEditorAction;
import ru.despitechernobyl.mc.network.PacketQuestSync;
import ru.despitechernobyl.mc.notify.Notifier;
import ru.despitechernobyl.mc.stash.PlayerStashHolder;

/**
 * Серверный оркестратор квестов: синхронизация, уведомления, обработка диалогов и триггеры прогресса.
 */
public final class QuestService {

    private QuestService() {
    }

    public static long nowEpochSec() {
        return System.currentTimeMillis() / 1000L;
    }

    public static boolean isNight(World world) {
        if (world == null) {
            return false;
        }
        long tod = world.getWorldTime() % 24000L;
        if (tod < 0L) {
            tod += 24000L;
        }
        return tod >= 13000L && tod <= 23000L;
    }

    public static Map<String, AreaPoint> overrides(World world) {
        return world == null ? Collections.<String, AreaPoint>emptyMap() : QuestWorldData.get(world).getPointOverrides();
    }

    public static void syncToClient(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null) {
            return;
        }
        ModNetwork.CHANNEL.sendTo(new PacketQuestSync(data, overrides(player.world)), player);
    }

    public static void syncAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            syncToClient(p);
        }
    }

    public static void installWorldCatalog(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        QuestWorldData data = QuestWorldData.get(world);
        if (data.hasCustomCatalog()) {
            try {
                QuestCatalog.install(QuestSerializer.fromJsonString(data.getCustomCatalogJson()));
                return;
            } catch (Exception ignored) {
                // Фоллбэк к quests.json при повреждённом JSON
            }
        }
        ModQuestCatalog.install();
    }

    public static void syncCatalogToClient(EntityPlayerMP player, boolean openEditor, String initialTargetId) {
        if (player == null) {
            return;
        }
        String json = QuestSerializer.toJsonString(QuestCatalog.current());
        ModNetwork.CHANNEL.sendTo(new PacketQuestCatalogSync(json, openEditor, initialTargetId), player);
    }

    public static void syncCatalogToAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        String json = QuestSerializer.toJsonString(QuestCatalog.current());
        ModNetwork.CHANNEL.sendToAll(new PacketQuestCatalogSync(json, false, ""));
        syncAll(server);
    }

    public static void openEditorFor(EntityPlayerMP player, String initialTargetId) {
        if (player == null || !player.canUseCommand(2, "")) {
            return;
        }
        syncToClient(player);
        syncCatalogToClient(player, true, initialTargetId == null ? "" : initialTargetId);
    }

    public static File exportWorldCatalog(MinecraftServer server) throws java.io.IOException {
        File dir = server == null ? null : server.getDataDirectory();
        return ModQuestCatalog.exportCatalog(dir, QuestCatalog.current());
    }

    public static void handleEditorAction(EntityPlayerMP player, int action, String payload) {
        if (player == null || !player.canUseCommand(2, "")) {
            return;
        }
        switch (action) {
            case PacketQuestEditorAction.SAVE_WORLD:
            case PacketQuestEditorAction.EXPORT_JSON: {
                try {
                    QuestCatalog parsed = QuestSerializer.fromJsonString(payload);
                    String canonical = QuestSerializer.toJsonString(parsed);
                    QuestWorldData.get(player.world).setCustomCatalogJson(canonical);
                    QuestCatalog.install(parsed);
                    syncCatalogToAll(player.getServer());
                    if (action == PacketQuestEditorAction.EXPORT_JSON) {
                        File out = exportWorldCatalog(player.getServer());
                        String pathMsg = out.getPath();
                        Notifier.send(player, NotificationKind.INFO, 6, "quest:editor",
                                "=Экспортировано в файл", "=" + pathMsg);
                        player.sendMessage(new TextComponentString("Каталог квестов экспортирован в " + pathMsg));
                    } else {
                        Notifier.send(player, NotificationKind.INFO, 4, "quest:editor",
                                "=Сохранено в мире", "=Квестов: " + parsed.allQuests().size()
                                        + ", диалогов: " + parsed.allDialogs().size());
                    }
                } catch (Exception e) {
                    Notifier.send(player, NotificationKind.WARNING, 6, "quest:editor",
                            "=Ошибка сохранения", "=" + String.valueOf(e.getMessage()));
                }
                return;
            }
            case PacketQuestEditorAction.RESET_WORLD: {
                QuestWorldData.get(player.world).setCustomCatalogJson("");
                ModQuestCatalog.reload();
                syncCatalogToAll(player.getServer());
                syncCatalogToClient(player, true, "");
                Notifier.send(player, NotificationKind.INFO, 5, "quest:editor",
                        "=Сброшено к quests.json", "=Изменения мира очищены");
                return;
            }
            case PacketQuestEditorAction.TEST_RESET_SELF: {
                PlayerQuestData data = PlayerQuestHolder.of(player);
                if (data != null) {
                    data.clearAll();
                    syncToClient(player);
                    Notifier.send(player, NotificationKind.INFO, 4, "quest:editor",
                            "=Тест: прогресс сброшен", "=Все квесты и флаги обнулены");
                }
                return;
            }
            case PacketQuestEditorAction.TEST_START_QUEST: {
                PlayerQuestData data = PlayerQuestHolder.of(player);
                QuestDefinition def = QuestCatalog.current().quest(payload);
                if (data != null && def != null) {
                    QuestEngine.startQuest(def, data, nowEpochSec());
                    syncToClient(player);
                    Notifier.send(player, NotificationKind.INFO, 4, "quest:editor",
                            "=Тест: квест запущен", "=" + def.getTitle());
                }
                return;
            }
            default:
                break;
        }
    }

    public static DialogView buildDialogView(EntityPlayerMP player, TraderProfile profile, String nodeId) {
        if (profile == null || !profile.hasDialog()) {
            return null;
        }
        DialogTree tree = QuestCatalog.current().dialog(profile.getDialogId());
        if (tree == null) {
            return null;
        }
        PlayerQuestData data = PlayerQuestHolder.of(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        MoneyBalance bal = PlayerBalance.of(player);
        return QuestEngine.buildDialogView(tree, nodeId, profile.getGreeting(), profile.getId(),
                data, inv, bal, QuestCatalog.current(), isNight(player.world), nowEpochSec());
    }

    public static QuestEngine.ChoiceOutcome handleDialogChoice(EntityPlayerMP player, TraderProfile profile,
                                                             String nodeId, String choiceId) {
        if (profile == null || !profile.hasDialog()) {
            return new QuestEngine.ChoiceOutcome(false, "", "", "Диалог недоступен", true, null);
        }
        DialogTree tree = QuestCatalog.current().dialog(profile.getDialogId());
        if (tree == null) {
            return new QuestEngine.ChoiceOutcome(false, "", "", "Дерево диалога не найдено", true, null);
        }
        PlayerQuestData data = PlayerQuestHolder.of(player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        InventoryGrid stash = PlayerStashHolder.of(player);
        MoneyBalance bal = PlayerBalance.of(player);
        QuestEngine.ChoiceOutcome out = QuestEngine.selectChoice(
                tree, nodeId, choiceId, profile.getId(),
                data, inv, stash, bal, QuestCatalog.current(), ModItemCatalog.get(),
                isNight(player.world), nowEpochSec()
        );
        if (out.isApplied()) {
            ModNetwork.syncInventory(player);
            BalanceSync.send(player);
            syncToClient(player);
            sendNotifications(player, out.getNotifications());
        }
        return out;
    }

    public static void handleClientAction(EntityPlayerMP player, int action, String questId) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || questId == null || questId.isEmpty()) {
            return;
        }
        if (action == PacketQuestAction.TRACK) {
            data.setTrackedQuestId(questId);
            syncToClient(player);
        } else if (action == PacketQuestAction.ABANDON) {
            QuestDefinition def = QuestCatalog.current().quest(questId);
            if (data.removeActive(questId) != null) {
                data.ensureValidTracked(QuestCatalog.current());
                syncToClient(player);
                if (def != null) {
                    sendNotifications(player, Collections.singletonList(new QuestNotification(
                            QuestNotification.Kind.FAILED, def.getId(), def.getTitle(),
                            def.getCategory(), "Вы отказались от задания", false
                    )));
                }
            }
        }
    }

    public static void onSecondTick(EntityPlayerMP player) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        List<QuestNotification> notes = QuestEngine.onTick(
                data, inv, QuestCatalog.current(), overrides(player.world),
                player.dimension, player.posX, player.posY, player.posZ,
                isNight(player.world), 1, nowEpochSec()
        );
        if (!notes.isEmpty() || hasActiveAreaOrTimer(data)) {
            syncToClient(player);
        }
        sendNotifications(player, notes);
    }

    private static boolean hasActiveAreaOrTimer(PlayerQuestData data) {
        QuestCatalog catalog = QuestCatalog.current();
        for (ru.despitechernobyl.core.quest.QuestProgress p : data.getActive().values()) {
            if (p.getStageDeadlineEpochSec() > 0L) {
                return true;
            }
            QuestDefinition def = catalog.quest(p.getQuestId());
            if (def == null) {
                continue;
            }
            ru.despitechernobyl.core.quest.QuestStage st = def.getStage(p.getStageIndex());
            if (st == null) {
                continue;
            }
            for (ru.despitechernobyl.core.quest.QuestObjective o : st.getObjectives()) {
                if (o.getType() == ru.despitechernobyl.core.quest.ObjectiveType.MEASURE_ANOMALY) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void onBoltAt(EntityPlayerMP player, double x, double y, double z) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        List<QuestNotification> notes = QuestEngine.onBoltTriggered(
                data, PlayerInventoryHolder.of(player), QuestCatalog.current(), overrides(player.world),
                player.dimension, x, y, z, isNight(player.world), nowEpochSec()
        );
        if (!notes.isEmpty()) {
            syncToClient(player);
            sendNotifications(player, notes);
        }
    }

    public static void onArtifactStudied(EntityPlayerMP player, String artifactId) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        List<QuestNotification> notes = QuestEngine.onArtifactStudied(
                data, PlayerInventoryHolder.of(player), QuestCatalog.current(), artifactId, nowEpochSec()
        );
        if (!notes.isEmpty()) {
            syncToClient(player);
            sendNotifications(player, notes);
        }
    }

    public static void onItemCrafted(EntityPlayerMP player, String itemId, int count) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        List<QuestNotification> notes = QuestEngine.onItemCrafted(
                data, PlayerInventoryHolder.of(player), QuestCatalog.current(), itemId, count, nowEpochSec()
        );
        if (!notes.isEmpty()) {
            syncToClient(player);
            sendNotifications(player, notes);
        }
    }

    public static void onEntityKilled(EntityPlayerMP player, String entityId) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        List<QuestNotification> notes = QuestEngine.onEntityKilled(
                data, PlayerInventoryHolder.of(player), QuestCatalog.current(), entityId, nowEpochSec()
        );
        if (!notes.isEmpty()) {
            syncToClient(player);
            sendNotifications(player, notes);
        }
    }

    public static void onEmissionWaveStarted(MinecraftServer server) {
        if (server == null) {
            return;
        }
        QuestCatalog catalog = QuestCatalog.current();
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            PlayerQuestData data = PlayerQuestHolder.of(p);
            if (data == null || data.getActive().isEmpty()) {
                continue;
            }
            List<QuestNotification> notes = QuestEngine.onEmissionWaveStarted(data, catalog);
            if (!notes.isEmpty()) {
                syncToClient(p);
                sendNotifications(p, notes);
            }
        }
    }

    public static void onPlayerDeath(EntityPlayerMP player) {
        PlayerQuestData data = PlayerQuestHolder.of(player);
        if (data == null || data.getActive().isEmpty()) {
            return;
        }
        List<QuestNotification> notes = QuestEngine.onPlayerDeath(data, QuestCatalog.current());
        if (!notes.isEmpty()) {
            syncToClient(player);
            sendNotifications(player, notes);
        }
    }

    public static void sendNotifications(EntityPlayerMP player, List<QuestNotification> notes) {
        if (player == null || notes == null || notes.isEmpty()) {
            return;
        }
        for (QuestNotification n : notes) {
            NotificationKind kind = n.getKind() == QuestNotification.Kind.FAILED
                    ? NotificationKind.WARNING
                    : NotificationKind.INFO;
            String titleKey;
            switch (n.getKind()) {
                case STARTED: titleKey = "ui.despitechernobyl.quest.notify.started"; break;
                case STAGE_ADVANCED: titleKey = "ui.despitechernobyl.quest.notify.stage"; break;
                case READY_TO_TURN_IN: titleKey = "ui.despitechernobyl.quest.notify.ready"; break;
                case COMPLETED: titleKey = "ui.despitechernobyl.quest.notify.completed"; break;
                case FAILED: titleKey = "ui.despitechernobyl.quest.notify.failed"; break;
                default: titleKey = "ui.despitechernobyl.quest.notify.updated"; break;
            }
            String body = n.getDetail().isEmpty()
                    ? n.getQuestTitle()
                    : n.getQuestTitle() + " · " + n.getDetail();
            Notifier.send(player, kind, 7, "quest:" + n.getQuestId(), titleKey, "=" + body);
            // Триггер скриптовой сцены при старте квеста или переходе на новый этап
            if (n.getKind() == QuestNotification.Kind.STARTED || n.getKind() == QuestNotification.Kind.STAGE_ADVANCED) {
                PlayerQuestData qd = PlayerQuestHolder.of(player);
                QuestDefinition def = QuestCatalog.current().quest(n.getQuestId());
                ru.despitechernobyl.core.quest.QuestProgress prog = qd == null ? null : qd.getActive(n.getQuestId());
                if (def != null && prog != null) {
                    ru.despitechernobyl.core.quest.QuestStage st = def.getStage(prog.getStageIndex());
                    if (st != null && !st.getOnStartSceneId().isEmpty()) {
                        ru.despitechernobyl.mc.scene.SceneServerService.startScene(player, st.getOnStartSceneId(), -1, "");
                    }
                }
            }
        }
    }
}
