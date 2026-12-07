package ru.despitechernobyl.mc.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogChoice;
import ru.despitechernobyl.core.quest.DialogNode;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestRewards;
import ru.despitechernobyl.core.quest.QuestSchematicLayout;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.npc.TraderSerializer;

import static org.junit.Assert.*;

public class ModQuestCatalogTest {

    @Test
    public void questsJsonHasValidItemsAndDialogLinks() throws Exception {
        QuestCatalog quests = ModQuestCatalog.load();
        ItemCatalog items = ModItemCatalog.get();
        assertTrue("Expected starter quests", quests.allQuests().size() >= 5);
        assertTrue("Expected starter dialogs", quests.allDialogs().size() >= 4);

        for (QuestDefinition q : quests.allQuests()) {
            assertFalse("Quest must have stages: " + q.getId(), q.getStages().isEmpty());
            for (QuestStage s : q.getStages()) {
                for (QuestObjective o : s.getObjectives()) {
                    if ((o.getType() == ObjectiveType.COLLECT_ITEM || o.getType() == ObjectiveType.CRAFT_ITEM)
                            && !o.getTargetId().isEmpty() && !"*".equals(o.getTargetId())) {
                        assertNotNull("Unknown objective itemId in " + q.getId() + ": " + o.getTargetId(), items.get(o.getTargetId()));
                    }
                    if (!o.getRequiredItemId().isEmpty()) {
                        assertNotNull("Unknown requiredItemId in " + q.getId() + ": " + o.getRequiredItemId(), items.get(o.getRequiredItemId()));
                    }
                }
            }
            for (QuestRewards.RewardItem ri : q.getRewards().getItems()) {
                assertNotNull("Unknown reward itemId in " + q.getId() + ": " + ri.getItemId(), items.get(ri.getItemId()));
            }
        }

        for (DialogTree d : quests.allDialogs()) {
            assertNotNull("Dialog missing root node: " + d.getId(), d.getNode(d.getRootNodeId()));
            for (DialogNode n : d.getNodes().values()) {
                for (DialogChoice c : n.getChoices()) {
                    String next = c.getEffect().getNextNodeId();
                    if (!next.isEmpty() && !"close".equals(next)) {
                        assertNotNull("Unknown nextNodeId '" + next + "' in dialog " + d.getId(), d.getNodes().get(next));
                    }
                    if (!c.getEffect().getGiveItemId().isEmpty()) {
                        assertNotNull("Unknown giveItemId in dialog " + d.getId(), items.get(c.getEffect().getGiveItemId()));
                    }
                    if (!c.getEffect().getTakeItemId().isEmpty()) {
                        assertNotNull("Unknown takeItemId in dialog " + d.getId(), items.get(c.getEffect().getTakeItemId()));
                    }
                    if (!c.getEffect().getStartQuestId().isEmpty()) {
                        assertNotNull("Unknown startQuestId in dialog " + d.getId(), quests.quest(c.getEffect().getStartQuestId()));
                    }
                    if (!c.getEffect().getCompleteQuestId().isEmpty()) {
                        assertNotNull("Unknown completeQuestId in dialog " + d.getId(), quests.quest(c.getEffect().getCompleteQuestId()));
                    }
                }
            }
        }

        // Проверяем все dialogId в traders.json
        try (InputStream in = ModQuestCatalogTest.class.getResourceAsStream("/assets/despitechernobyl/traders.json")) {
            assertNotNull(in);
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            boolean sawQuestGiver = false;
            for (JsonElement el : root.getAsJsonArray("traders")) {
                TraderProfile p = TraderSerializer.fromJson(el.getAsJsonObject());
                if (p.getRole() == NpcRole.QUEST_GIVER) {
                    sawQuestGiver = true;
                }
                if (p.hasDialog()) {
                    assertNotNull("Unknown dialogId on trader " + p.getId() + ": " + p.getDialogId(),
                            quests.dialog(p.getDialogId()));
                }
            }
            assertTrue("Expected stalker_guide quest_giver in traders.json", sawQuestGiver);
        }
    }

    @Test
    public void traderDialogIdRoundTripsThroughNbtAndByteBuf() {
        TraderProfile orig = new TraderProfile.Builder("guide")
                .role(NpcRole.QUEST_GIVER)
                .displayName("Проводник")
                .roleLabel("Сталкер")
                .dialogId("dialog_guide")
                .build();
        NBTTagCompound tag = TraderSerializer.toNbt(orig);
        TraderProfile fromNbt = TraderSerializer.fromNbt(tag);
        assertEquals(NpcRole.QUEST_GIVER, fromNbt.getRole());
        assertEquals("dialog_guide", fromNbt.getDialogId());

        ByteBuf buf = Unpooled.buffer();
        TraderSerializer.writeBuf(buf, fromNbt);
        TraderProfile fromBuf = TraderSerializer.readBuf(buf);
        assertEquals(NpcRole.QUEST_GIVER, fromBuf.getRole());
        assertEquals("dialog_guide", fromBuf.getDialogId());
    }

    @Test
    public void questCatalogJsonExportAndSchematicLayoutWork() {
        QuestCatalog orig = ModQuestCatalog.load();
        String json = QuestSerializer.toJsonString(orig);
        QuestCatalog reloaded = QuestSerializer.fromJsonString(json);

        assertEquals(orig.allQuests().size(), reloaded.allQuests().size());
        assertEquals(orig.allDialogs().size(), reloaded.allDialogs().size());
        assertNotNull(reloaded.quest("story_anomaly_trace"));
        assertNotNull(reloaded.dialog("dialog_guide"));

        DialogTree guide = reloaded.dialog("dialog_guide");
        java.util.Map<String, int[]> layout = QuestSchematicLayout.autoLayoutDialog(guide);
        assertEquals(guide.getNodes().size(), layout.size());
        assertTrue(layout.get("story_accepted")[0] > layout.get("story_brief")[0]);

        java.util.List<String> flags = QuestSchematicLayout.collectAllKnownFlags(reloaded);
        assertTrue(flags.contains("sided_scientist"));
        assertTrue(flags.contains("sided_fence"));
        assertTrue(flags.contains("guide_heard_choice"));
    }

    @Test
    public void scriptedScenesAndLinksRoundTripThroughJson() {
        ru.despitechernobyl.core.scene.SceneShot shot = new ru.despitechernobyl.core.scene.SceneShot.Builder()
                .type(ru.despitechernobyl.core.scene.SceneShotType.LOOK_AT_NPC)
                .durationSeconds(3.2)
                .camera(1.5, 65.0, -2.5, 45.0F, 5.0F)
                .target(10.0, 64.0, 20.0)
                .targetNpcId("stalker_mechanic")
                .fov(52.0F)
                .speaker("Проводник")
                .subtitle("А вон там стоит наш механик.")
                .soundId("despitechernobyl:ui_open")
                .build();
        ru.despitechernobyl.core.scene.SceneDefinition scene = new ru.despitechernobyl.core.scene.SceneDefinition.Builder("camp_tour")
                .title("Обзор лагеря")
                .mode(ru.despitechernobyl.core.scene.SceneMode.IN_DIALOG)
                .letterbox(false)
                .fadeInSeconds(0.4F)
                .fadeOutSeconds(0.6F)
                .returnBlendSeconds(1.1F)
                .addShot(shot)
                .build();

        QuestStage st = new QuestStage(0, "Осмотр", "Посмотри на базу",
                java.util.Collections.emptyList(), ru.despitechernobyl.core.quest.QuestConstraints.NONE, "camp_tour", 10, 20);
        QuestDefinition q = new QuestDefinition.Builder("q_tour")
                .title("Тур")
                .stages(java.util.Collections.singletonList(st))
                .build();
        DialogChoice ch = new DialogChoice("c1", "Покажи базу", "", ru.despitechernobyl.core.quest.DialogHighlight.NONE,
                new ru.despitechernobyl.core.quest.DialogCondition.Builder().build(),
                new ru.despitechernobyl.core.quest.DialogEffect.Builder().playSceneId("camp_tour").nextNodeId("root").build());
        DialogNode root = new DialogNode("root", "Привет!", true, java.util.Collections.singletonList(ch), 0, 0);
        DialogTree dlg = new DialogTree("d_tour", "root", java.util.Collections.singletonMap("root", root));

        QuestCatalog catalog = new QuestCatalog(
                java.util.Collections.singletonList(q),
                java.util.Collections.singletonList(dlg),
                java.util.Collections.singletonList(scene));

        String json = QuestSerializer.toJsonString(catalog);
        QuestCatalog loaded = QuestSerializer.fromJsonString(json);

        assertEquals(1, loaded.allScenes().size());
        ru.despitechernobyl.core.scene.SceneDefinition ls = loaded.scene("camp_tour");
        assertNotNull(ls);
        assertEquals("Обзор лагеря", ls.getTitle());
        assertEquals(ru.despitechernobyl.core.scene.SceneMode.IN_DIALOG, ls.getMode());
        assertFalse(ls.isLetterbox());
        assertEquals(0.4F, ls.getFadeInSeconds(), 0.001F);
        assertEquals(0.6F, ls.getFadeOutSeconds(), 0.001F);
        assertEquals(1.1F, ls.getReturnBlendSeconds(), 0.001F);
        assertEquals(1, ls.getShots().size());
        assertEquals("stalker_mechanic", ls.getShots().get(0).getTargetNpcId());
        assertEquals(52.0F, ls.getShots().get(0).getFov(), 0.001F);
        assertEquals("despitechernobyl:ui_open", ls.getShots().get(0).getSoundId());
        assertEquals("camp_tour", loaded.quest("q_tour").getStage(0).getOnStartSceneId());
        assertEquals("camp_tour", loaded.dialog("d_tour").getNode("root").getChoices().get(0).getEffect().getPlaySceneId());
    }

    @Test
    public void dialogEntryRulesAndTimeOfDayRoundTripThroughJson() {
        java.util.Map<String, DialogNode> nodes = new java.util.LinkedHashMap<>();
        nodes.put("root", new DialogNode("root", "Привет.", true, java.util.Collections.<DialogChoice>emptyList()));
        nodes.put("night_hi", new DialogNode("night_hi", "Тихо ночью.", true, java.util.Collections.<DialogChoice>emptyList()));
        ru.despitechernobyl.core.quest.DialogEntryRule r1 = new ru.despitechernobyl.core.quest.DialogEntryRule(
                "night_hi",
                new ru.despitechernobyl.core.quest.DialogCondition.Builder()
                        .timeOfDay(ru.despitechernobyl.core.quest.TimeOfDayFilter.NIGHT_ONLY)
                        .requiredFlags(java.util.Collections.singletonList("night_watch"))
                        .build(),
                "Ночное приветствие");
        DialogTree dlg = new DialogTree("d_entry", "root", nodes, java.util.Collections.singletonList(r1));
        QuestCatalog cat = new QuestCatalog(java.util.Collections.<QuestDefinition>emptyList(), java.util.Collections.singletonList(dlg));

        String json = QuestSerializer.toJsonString(cat);
        QuestCatalog loaded = QuestSerializer.fromJsonString(json);
        DialogTree ld = loaded.dialog("d_entry");
        assertNotNull(ld);
        assertEquals(1, ld.getEntryRules().size());
        assertEquals("night_hi", ld.getEntryRules().get(0).getTargetNodeId());
        assertEquals("Ночное приветствие", ld.getEntryRules().get(0).getLabel());
        assertEquals(ru.despitechernobyl.core.quest.TimeOfDayFilter.NIGHT_ONLY, ld.getEntryRules().get(0).getCondition().getTimeOfDay());
        assertEquals(java.util.Collections.singletonList("night_watch"), ld.getEntryRules().get(0).getCondition().getRequiredFlags());
    }
}
