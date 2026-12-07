package ru.despitechernobyl.core.quest;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/** Тесты условных стартовых реплик диалога (DialogEntryRule), приоритета правил и фильтра времени суток. */
public class DialogEntryRulesTest {

    private static ItemCatalog items() {
        ItemSpec can = new ItemSpec("despitechernobyl:jerrycan", 2, 2, 1, 3.0, false, null);
        ItemSpec bandage = new ItemSpec("despitechernobyl:bandage", 1, 1, 5, 0.1, true, null);
        return new ItemCatalog(Arrays.asList(can, bandage));
    }

    private static PlayerInventory newPack() {
        return new PlayerInventory(new InventoryGrid(8, 6, true), new EquipmentLoadout(), EncumbranceSettings.defaults());
    }

    private static InventoryGrid newStash() {
        return StashDefaults.createGrid(StashDefaults.GRID_ROWS, StashDefaults.DEFAULT_MAX_WEIGHT);
    }

    @Test
    public void fullFetchQuestLifecycleRoutesThroughEntryRules() {
        ItemCatalog itemCat = items();
        QuestDefinition q = new QuestDefinition.Builder("fetch_can")
                .title("Принести бидон")
                .addStage(new QuestStage(0, "Найти бидон", "Принеси бидон",
                        Collections.singletonList(new QuestObjective.Builder(ObjectiveType.COLLECT_ITEM)
                                .description("Бидон")
                                .targetId("despitechernobyl:jerrycan")
                                .requiredCount(1)
                                .consume(true)
                                .build()),
                        QuestConstraints.NONE))
                .rewards(new QuestRewards(500L, Collections.<QuestRewards.RewardItem>emptyList(),
                        Collections.<String>emptyList(), Collections.<String>emptyList()))
                .build();

        Map<String, DialogNode> nodes = new LinkedHashMap<>();
        nodes.put("root", new DialogNode("root", "Привет, принесёшь бидон?", true, Collections.singletonList(
                new DialogChoice("take", "Принесу.", "", DialogHighlight.NONE,
                        new DialogCondition.Builder().canStartQuestId("fetch_can").build(),
                        new DialogEffect.Builder().startQuestId("fetch_can").nextNodeId("accepted").build())
        )));
        nodes.put("accepted", new DialogNode("accepted", "Хорошо, жду.", false, Collections.singletonList(
                new DialogChoice("ok", "Ок.", "", DialogHighlight.NONE, DialogCondition.ALWAYS,
                        new DialogEffect.Builder().nextNodeId("close").build())
        )));
        nodes.put("progress", new DialogNode("progress", "Ну что, нашёл бидон?", true, Collections.singletonList(
                new DialogChoice("still", "Ищу.", "", DialogHighlight.NONE, DialogCondition.ALWAYS,
                        new DialogEffect.Builder().nextNodeId("close").build())
        )));
        nodes.put("turnin", new DialogNode("turnin", "Принёс бидон?", true, Collections.singletonList(
                new DialogChoice("give", "Да, вот он.", "", DialogHighlight.NONE,
                        new DialogCondition.Builder().readyTurnInQuestId("fetch_can").build(),
                        new DialogEffect.Builder().completeQuestId("fetch_can").nextNodeId("thanks").build())
        )));
        nodes.put("thanks", new DialogNode("thanks", "Спасибо, выручил!", false, Collections.singletonList(
                new DialogChoice("bye", "Бывай.", "", DialogHighlight.NONE, DialogCondition.ALWAYS,
                        new DialogEffect.Builder().nextNodeId("close").build())
        )));
        nodes.put("after", new DialogNode("after", "Спасибо ещё раз за бидон.", true, Collections.<DialogChoice>emptyList()));

        List<DialogEntryRule> rules = Arrays.asList(
                new DialogEntryRule("turnin", new DialogCondition.Builder().readyTurnInQuestId("fetch_can").build(), "Сдача"),
                new DialogEntryRule("progress", new DialogCondition.Builder().activeStage("fetch_can", null).build(), "В процессе"),
                new DialogEntryRule("after", new DialogCondition.Builder().requiredCompletedQuests(Collections.singletonList("fetch_can")).build(), "Завершён")
        );
        DialogTree tree = new DialogTree("can_dlg", "root", nodes, rules);
        QuestCatalog catalog = new QuestCatalog(Collections.singletonList(q), Collections.singletonList(tree));

        PlayerQuestData data = new PlayerQuestData();
        PlayerInventory inv = newPack();
        InventoryGrid stash = newStash();
        MoneyBalance bal = new MoneyBalance(0L);

        // 1. До квеста -> root
        DialogView v1 = QuestEngine.buildDialogView(tree, "", "fallback", "npc1", data, inv, bal, catalog, false, 100L);
        assertEquals("root", v1.getNodeId());

        // Берём квест -> переходит в accepted
        QuestEngine.ChoiceOutcome takeOut = QuestEngine.selectChoice(tree, "root", "take", "npc1", data, inv, stash, bal, catalog, itemCat, false, 100L);
        assertTrue(takeOut.isApplied());
        assertEquals("accepted", takeOut.getNextNodeId());

        // 2. В процессе без предмета -> progress
        DialogView v2 = QuestEngine.buildDialogView(tree, "", "fallback", "npc1", data, inv, bal, catalog, false, 105L);
        assertEquals("progress", v2.getNodeId());

        // 3. Подобрали бидон -> правило #1 (turnin) побеждает над #2 (progress)
        inv.getGrid().add(itemCat.get("despitechernobyl:jerrycan"), 1, ItemState.NEW);
        DialogView v3 = QuestEngine.buildDialogView(tree, "", "fallback", "npc1", data, inv, bal, catalog, false, 110L);
        assertEquals("turnin", v3.getNodeId());

        // Сдаём -> переходит в thanks и закрывается по кнопке bye
        QuestEngine.ChoiceOutcome giveOut = QuestEngine.selectChoice(tree, "turnin", "give", "npc1", data, inv, stash, bal, catalog, itemCat, false, 115L);
        assertTrue(giveOut.isApplied());
        assertEquals("thanks", giveOut.getNextNodeId());
        assertEquals(500L, bal.getBalance());
        assertEquals(0, inv.getGrid().totalCount("despitechernobyl:jerrycan"));

        // 4. Повторный разговор после завершения -> after
        DialogView v4 = QuestEngine.buildDialogView(tree, "", "fallback", "npc1", data, inv, bal, catalog, false, 120L);
        assertEquals("after", v4.getNodeId());
    }

    @Test
    public void emptyNextNodeIdReEvaluatesEntryRulesAfterEffect() {
        ItemCatalog itemCat = items();
        Map<String, DialogNode> nodes = new LinkedHashMap<>();
        nodes.put("root", new DialogNode("root", "Привет.", true, Collections.singletonList(
                new DialogChoice("mark", "Я свой.", "", DialogHighlight.NONE, DialogCondition.ALWAYS,
                        new DialogEffect.Builder().setFlags(Collections.singletonList("trusted")).nextNodeId("").build())
        )));
        nodes.put("trusted_node", new DialogNode("trusted_node", "Рад видеть, брат!", true, Collections.<DialogChoice>emptyList()));

        DialogTree tree = new DialogTree("flag_dlg", "root", nodes, Collections.singletonList(
                new DialogEntryRule("trusted_node",
                        new DialogCondition.Builder().requiredFlags(Collections.singletonList("trusted")).build(),
                        "Свой")
        ));
        QuestCatalog catalog = new QuestCatalog(Collections.<QuestDefinition>emptyList(), Collections.singletonList(tree));

        PlayerQuestData data = new PlayerQuestData();
        PlayerInventory inv = newPack();
        InventoryGrid stash = newStash();
        MoneyBalance bal = new MoneyBalance(0L);

        QuestEngine.ChoiceOutcome out = QuestEngine.selectChoice(tree, "root", "mark", "npc1", data, inv, stash, bal, catalog, itemCat, false, 100L);
        assertTrue(out.isApplied());
        assertEquals("trusted_node", out.getNextNodeId());
    }

    @Test
    public void timeOfDayFilterAndMissingTargetFallback() {
        Map<String, DialogNode> nodes = new LinkedHashMap<>();
        nodes.put("root", new DialogNode("root", "Обычное приветствие.", true, Arrays.asList(
                new DialogChoice("day_c", "Днём", "", DialogHighlight.NONE,
                        new DialogCondition.Builder().timeOfDay(TimeOfDayFilter.DAY_ONLY).build(), DialogEffect.NONE),
                new DialogChoice("night_c", "Ночью", "", DialogHighlight.NONE,
                        new DialogCondition.Builder().timeOfDay(TimeOfDayFilter.NIGHT_ONLY).build(), DialogEffect.NONE)
        )));
        nodes.put("night_entry", new DialogNode("night_entry", "Тише, ночь на дворе.", true, Collections.<DialogChoice>emptyList()));

        DialogTree tree = new DialogTree("time_dlg", "root", nodes, Arrays.asList(
                // Несуществующий узел должен безопасно пропускаться
                new DialogEntryRule("missing_node", DialogCondition.ALWAYS, "Битое правило"),
                new DialogEntryRule("night_entry",
                        new DialogCondition.Builder().timeOfDay(TimeOfDayFilter.NIGHT_ONLY).build(), "Ночной вход")
        ));
        QuestCatalog catalog = new QuestCatalog(Collections.<QuestDefinition>emptyList(), Collections.singletonList(tree));
        PlayerQuestData data = new PlayerQuestData();
        PlayerInventory inv = newPack();
        MoneyBalance bal = new MoneyBalance(0L);

        // Днём -> root, виден только day_c
        DialogView dayView = QuestEngine.buildDialogView(tree, "", "fb", "npc1", data, inv, bal, catalog, false, 100L);
        assertEquals("root", dayView.getNodeId());
        assertEquals(1, dayView.getChoices().size());
        assertEquals("day_c", dayView.getChoices().get(0).getChoiceId());

        // Ночью -> night_entry
        DialogView nightView = QuestEngine.buildDialogView(tree, "", "fb", "npc1", data, inv, bal, catalog, true, 100L);
        assertEquals("night_entry", nightView.getNodeId());

        // Но при явном открытии root ночью виден только night_c
        DialogView explicitRootNight = QuestEngine.buildDialogView(tree, "root", "fb", "npc1", data, inv, bal, catalog, true, 100L);
        assertEquals(1, explicitRootNight.getChoices().size());
        assertEquals("night_c", explicitRootNight.getChoices().get(0).getChoiceId());
    }

    @Test
    public void schematicLayoutPlacesEntryNodesInFirstColumnAndCollectsFlags() {
        Map<String, DialogNode> nodes = new LinkedHashMap<>();
        nodes.put("root", new DialogNode("root", "Start", true, Collections.<DialogChoice>emptyList()));
        nodes.put("entry_a", new DialogNode("entry_a", "Entry A", true, Collections.singletonList(
                new DialogChoice("c1", "Next", "", DialogHighlight.NONE, DialogCondition.ALWAYS,
                        new DialogEffect.Builder().nextNodeId("child_a").build())
        )));
        nodes.put("child_a", new DialogNode("child_a", "Child A", false, Collections.<DialogChoice>emptyList()));

        DialogTree tree = new DialogTree("lay_dlg", "root", nodes, Collections.singletonList(
                new DialogEntryRule("entry_a",
                        new DialogCondition.Builder().requiredFlags(Collections.singletonList("entry_flag_1")).build(),
                        "A")
        ));
        Map<String, int[]> pos = QuestSchematicLayout.autoLayoutDialog(tree);
        assertEquals(pos.get("root")[0], pos.get("entry_a")[0]);
        assertTrue(pos.get("child_a")[0] > pos.get("entry_a")[0]);

        QuestCatalog catalog = new QuestCatalog(Collections.<QuestDefinition>emptyList(), Collections.singletonList(tree));
        assertTrue(QuestSchematicLayout.collectAllKnownFlags(catalog).contains("entry_flag_1"));
    }
}
