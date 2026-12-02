package ru.despitechernobyl.core.quest;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.EncumbranceSettings;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.StashDefaults;

import static org.junit.Assert.*;

public class QuestEngineTest {

    private static ItemCatalog sampleItems() {
        ItemSpec pribor = new ItemSpec("despitechernobyl:nestab_anom_pribor", 1, 1, 1, 2.0, true, null);
        ItemSpec crate = new ItemSpec("despitechernobyl:crate", 1, 1, 1, 200.0, false, null);
        ItemSpec art = new ItemSpec("despitechernobyl:spark", 1, 1, 1, 0.5, true, null);
        ItemSpec bandage = new ItemSpec("despitechernobyl:bandage", 1, 1, 5, 0.1, true, null);
        return new ItemCatalog(Arrays.asList(pribor, crate, art, bandage));
    }

    private static PlayerInventory newPack() {
        return new PlayerInventory(new InventoryGrid(8, 6, true), new EquipmentLoadout(), EncumbranceSettings.defaults());
    }

    private static InventoryGrid newStash() {
        return StashDefaults.createGrid(StashDefaults.GRID_ROWS, StashDefaults.DEFAULT_MAX_WEIGHT);
    }

    @Test
    public void moralBranchingAndTurnInFlow() {
        ItemCatalog items = sampleItems();
        QuestDefinition q = new QuestDefinition.Builder("story_probe")
                .title("Исследование выброса")
                .category(QuestCategory.MAIN)
                .addStage(new QuestStage(0, "Найти точку и замерить", "Используй прибор и проверь аномалию болтом",
                        Arrays.asList(new QuestObjective.Builder(ObjectiveType.MEASURE_ANOMALY)
                                .description("Замер на точке")
                                .requiredCount(5)
                                .area(new AreaPoint(0, 100.0, 64.0, 200.0, 6.0))
                                .requiredItemId("despitechernobyl:nestab_anom_pribor")
                                .requireBolt(true)
                                .build()),
                        QuestConstraints.NONE))
                .addStage(new QuestStage(1, "Вернуть данные", "Реши, кому отдать",
                        Arrays.asList(new QuestObjective.Builder(ObjectiveType.COLLECT_ITEM)
                                .description("Нестабильный прибор")
                                .targetId("despitechernobyl:nestab_anom_pribor")
                                .requiredCount(1)
                                .consume(true)
                                .build()),
                        QuestConstraints.NONE))
                .rewards(new QuestRewards(1500L, Arrays.asList(new QuestRewards.RewardItem("despitechernobyl:bandage", 2)),
                        Collections.<String>emptyList(), Collections.<String>emptyList()))
                .build();

        DialogNode sciRoot = new DialogNode("root", "Жду замеров.", true, Arrays.asList(
                new DialogChoice("take", "Взять задание", "", DialogHighlight.NONE,
                        new DialogCondition.Builder().canStartQuestId("story_probe").build(),
                        new DialogEffect.Builder().startQuestId("story_probe").nextNodeId("root").build()),
                new DialogChoice("give_sci", "Отдать прибор учёному", "[Сюжет · Учёный]", DialogHighlight.MAIN_QUEST,
                        new DialogCondition.Builder().readyTurnInQuestId("story_probe").build(),
                        new DialogEffect.Builder().completeQuestId("story_probe")
                                .setFlags(Collections.singletonList("sided_scientist"))
                                .nextNodeId("thanks").build())
        ));
        DialogTree tree = new DialogTree("sci_tree", "root", Collections.singletonMap("root", sciRoot));
        QuestCatalog catalog = new QuestCatalog(Collections.singletonList(q), Collections.singletonList(tree));

        PlayerQuestData data = new PlayerQuestData();
        PlayerInventory inv = newPack();
        InventoryGrid stash = newStash();
        MoneyBalance bal = new MoneyBalance(0L);

        DialogView v1 = QuestEngine.buildDialogView(tree, "root", "", "scientist", data, inv, bal, catalog, false, 100L);
        assertEquals(1, v1.getChoices().size());
        assertEquals("take", v1.getChoices().get(0).getChoiceId());
        assertEquals(DialogHighlight.MAIN_QUEST, v1.getChoices().get(0).getHighlight());

        QuestEngine.ChoiceOutcome startOut = QuestEngine.selectChoice(tree, "root", "take", "scientist",
                data, inv, stash, bal, catalog, items, false, 100L);
        assertTrue(startOut.isApplied());
        assertTrue(data.isActive("story_probe"));

        // Без прибора замер не двигается
        QuestEngine.onTick(data, inv, catalog, null, 0, 101.0, 64.0, 200.0, false, 5, 105L);
        assertEquals(0, data.getActive("story_probe").getCount(0));

        // Прибор с состоянием 12% всё равно годится — проверка состояния убрана по требованию автора
        inv.getGrid().add(items.get("despitechernobyl:nestab_anom_pribor"), 1, ItemState.of(12.0F));
        QuestEngine.onTick(data, inv, catalog, null, 0, 101.0, 64.0, 200.0, false, 5, 110L);
        assertEquals(5, data.getActive("story_probe").getCount(0));
        // Требуется болт, поэтому стадия 0 ещё не завершилась
        assertEquals(0, data.getActive("story_probe").getStageIndex());

        QuestEngine.onBoltTriggered(data, inv, catalog, null, 0, 102.0, 64.0, 201.0, false, 111L);
        assertEquals(1, data.getActive("story_probe").getStageIndex());

        // Сдача квеста учёному: прибор забирается, деньги и бинты выдаются, флаг ставится
        QuestEngine.ChoiceOutcome turnOut = QuestEngine.selectChoice(tree, "root", "give_sci", "scientist",
                data, inv, stash, bal, catalog, items, false, 120L);
        assertTrue(turnOut.isApplied());
        assertTrue(data.hasFlag("sided_scientist"));
        assertTrue(data.isCompleted("story_probe"));
        assertEquals(0, inv.getGrid().totalCount("despitechernobyl:nestab_anom_pribor"));
        assertEquals(2, inv.getGrid().totalCount("despitechernobyl:bandage"));
        assertEquals(1500L, bal.getBalance());
    }

    @Test
    public void rewardOverflowToOfficialStashAndRollbackWhenOverWeight() {
        ItemCatalog items = sampleItems();
        QuestDefinition q = new QuestDefinition.Builder("heavy_reward")
                .title("Тяжёлый груз")
                .addStage(new QuestStage(0, "Доложить", "",
                        Arrays.asList(new QuestObjective.Builder(ObjectiveType.COLLECT_ITEM)
                                .targetId("despitechernobyl:bandage").requiredCount(1).consume(true).build()),
                        QuestConstraints.NONE))
                .rewards(new QuestRewards(500L,
                        Arrays.asList(new QuestRewards.RewardItem("despitechernobyl:crate", 1)),
                        Collections.<String>emptyList(), Collections.<String>emptyList()))
                .build();

        PlayerInventory inv = new PlayerInventory(new InventoryGrid(1, 1, false), new EquipmentLoadout(), EncumbranceSettings.defaults());
        inv.getGrid().add(items.get("despitechernobyl:bandage"), 1, ItemState.NEW);
        // Займём единственную клетку ещё одним предметом? Оставим 1x1 бинт, но положим награду весом 200 кг —
        // подождите: после списания бинта клетка 1x1 станет пуста, поэтому добавим второй 1x1 или сделаем инвентарь 1x2 с камнем
        inv = new PlayerInventory(new InventoryGrid(2, 1, false), new EquipmentLoadout(), EncumbranceSettings.defaults());
        inv.getGrid().place(items.get("despitechernobyl:bandage"), 1, 0, 0, false, ItemState.NEW);
        inv.getGrid().place(items.get("despitechernobyl:crate"), 1, 1, 0, false, ItemState.NEW);
        // Для 2-й награды (crate 1x1) сделаем 2 шт в награду: 1 влезет в освободившуюся ячейку рюкзака, 2-й перельётся в схрон!
        QuestDefinition q2 = new QuestDefinition.Builder("heavy_reward_2")
                .title("Два ящика")
                .addStage(q.getStage(0))
                .rewards(new QuestRewards(500L,
                        Arrays.asList(new QuestRewards.RewardItem("despitechernobyl:crate", 2)),
                        Collections.<String>emptyList(), Collections.<String>emptyList()))
                .build();

        PlayerQuestData data = new PlayerQuestData();
        QuestEngine.startQuest(q2, data, 100L);
        InventoryGrid stash = newStash();
        MoneyBalance bal = new MoneyBalance(0L);

        // В схрон положим 2 ящика = 400 кг, останется 50 кг (< 200 кг!) -> оба ящика (один в пак + один в схрон -> 400+200=600 > 450)
        // Не поместится! Ожидаем полный откат (BLOCKED_NO_SPACE)
        stash.add(items.get("despitechernobyl:crate"), 2, ItemState.NEW);
        QuestEngine.TurnInResult blocked = QuestEngine.turnInQuest(q2, data, inv, stash, bal, items, false, 110L);
        assertEquals(QuestEngine.TurnInStatus.BLOCKED_NO_SPACE, blocked.getStatus());
        assertEquals(1, inv.getGrid().totalCount("despitechernobyl:bandage"));
        assertEquals(0L, bal.getBalance());
        assertTrue(data.isActive("heavy_reward_2"));

        // Убираем 1 ящик из схрона -> 200 кг занято, свободно 250 кг -> 1 ящик в пак, 1 ящик переливается в схрон!
        stash.remove(0, 0, 1);
        QuestEngine.TurnInResult overflow = QuestEngine.turnInQuest(q2, data, inv, stash, bal, items, false, 120L);
        assertEquals(QuestEngine.TurnInStatus.OK_STASH_OVERFLOW, overflow.getStatus());
        assertEquals(1, overflow.getStashOverflowStacks());
        assertEquals(0, inv.getGrid().totalCount("despitechernobyl:bandage"));
        assertEquals(2, inv.getGrid().totalCount("despitechernobyl:crate"));
        assertEquals(2, stash.totalCount("despitechernobyl:crate"));
        assertEquals(500L, bal.getBalance());
    }

    @Test
    public void constraintsAndCooldownAndCodecRoundTrip() {
        QuestDefinition q = new QuestDefinition.Builder("timed_night")
                .title("Ночной выход")
                .repeatable(true)
                .cooldownSeconds(60)
                .constraints(new QuestConstraints(10, true, true, true))
                .addStage(new QuestStage(0, "Ночь", "",
                        Arrays.asList(new QuestObjective.Builder(ObjectiveType.VISIT_AREA)
                                .area(new AreaPoint(0, 0, 64, 0, 4.0)).hidden(true).build()),
                        QuestConstraints.NONE))
                .build();
        QuestCatalog catalog = new QuestCatalog(Collections.singletonList(q), Collections.<DialogTree>emptyList());
        PlayerQuestData data = new PlayerQuestData();
        QuestEngine.startQuest(q, data, 1000L);

        // Днём (isNight = false) зона не засчитывается
        QuestEngine.onTick(data, newPack(), catalog, null, 0, 0, 64, 0, false, 1, 1001L);
        assertEquals(0, data.getActive("timed_night").getCount(0));

        // Вторая проверка — выброс срывает квест with beforeEmissionWave=true
        assertEquals(1, QuestEngine.onEmissionWaveStarted(data, catalog).size());
        assertFalse(data.isActive("timed_night"));

        // Проверка смерти with noDeath=true
        QuestEngine.startQuest(q, data, 2000L);
        assertEquals(1, QuestEngine.onPlayerDeath(data, catalog).size());
        assertFalse(data.isActive("timed_night"));

        // Проверка таймера
        QuestEngine.startQuest(q, data, 3000L);
        assertEquals(1, QuestEngine.onTick(data, newPack(), catalog, null, 0, 50, 64, 50, true, 1, 3010L).size());
        assertFalse(data.isActive("timed_night"));

        // Повторяемость + кулдаун + бинарный Codec
        data.markCompleted("timed_night", 4000L);
        assertFalse(QuestEngine.canStartQuest(q, data, 4059L));
        assertTrue(QuestEngine.canStartQuest(q, data, 4060L));

        QuestEngine.startQuest(q, data, 5000L);
        data.setFlag("story_choice_a");
        byte[] raw = QuestCodec.encode(data);
        PlayerQuestData decoded = QuestCodec.decode(raw);
        assertTrue(decoded.hasFlag("story_choice_a"));
        assertTrue(decoded.isActive("timed_night"));
        assertEquals("timed_night", decoded.getTrackedQuestId());
        assertEquals(4000L, decoded.completedTime("timed_night").longValue());
    }

    @Test
    public void studyCraftAndKillCountersAdvanceStage() {
        QuestDefinition q = new QuestDefinition.Builder("tasks")
                .title("Поручения")
                .addStage(new QuestStage(0, "Шаг 1", "",
                        Arrays.asList(
                                new QuestObjective.Builder(ObjectiveType.STUDY_ARTIFACT).requiredCount(1).build(),
                                new QuestObjective.Builder(ObjectiveType.CRAFT_ITEM).targetId("despitechernobyl:bandage").requiredCount(2).build(),
                                new QuestObjective.Builder(ObjectiveType.KILL_ENTITY).targetId("minecraft:zombie").requiredCount(1).build()
                        ),
                        QuestConstraints.NONE))
                .build();
        QuestCatalog catalog = new QuestCatalog(Collections.singletonList(q), Collections.<DialogTree>emptyList());
        PlayerQuestData data = new PlayerQuestData();
        PlayerInventory inv = newPack();
        QuestEngine.startQuest(q, data, 100L);

        QuestEngine.onArtifactStudied(data, inv, catalog, "despitechernobyl:spark", 101L);
        assertEquals(1, data.getActive("tasks").getCount(0));
        QuestEngine.onItemCrafted(data, inv, catalog, "despitechernobyl:bandage", 1, 102L);
        assertEquals(1, data.getActive("tasks").getCount(1));
        QuestEngine.onItemCrafted(data, inv, catalog, "despitechernobyl:bandage", 1, 103L);
        assertEquals(2, data.getActive("tasks").getCount(1));
        java.util.List<QuestNotification> notes = QuestEngine.onEntityKilled(data, inv, catalog, "minecraft:zombie", 104L);
        assertEquals(1, data.getActive("tasks").getCount(2));
        assertEquals(1, notes.size());
        assertEquals(QuestNotification.Kind.READY_TO_TURN_IN, notes.get(0).getKind());
    }
}
