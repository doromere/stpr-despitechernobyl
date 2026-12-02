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
}
