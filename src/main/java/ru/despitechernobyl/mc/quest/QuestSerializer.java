package ru.despitechernobyl.mc.quest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.DialogChoice;
import ru.despitechernobyl.core.quest.DialogChoiceView;
import ru.despitechernobyl.core.quest.DialogCondition;
import ru.despitechernobyl.core.quest.DialogEffect;
import ru.despitechernobyl.core.quest.DialogHighlight;
import ru.despitechernobyl.core.quest.DialogNode;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.DialogView;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestCategory;
import ru.despitechernobyl.core.quest.QuestConstraints;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestRewards;
import ru.despitechernobyl.core.quest.QuestStage;

/**
 * Разбор quests.json в {@link QuestCatalog} и сетевая сериализация {@link DialogView}.
 */
public final class QuestSerializer {

    private QuestSerializer() {
    }

    public static QuestCatalog fromJson(JsonObject root) {
        List<QuestDefinition> quests = new ArrayList<>();
        if (root.has("quests") && root.get("quests").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("quests")) {
                if (el.isJsonObject()) {
                    QuestDefinition q = parseQuest(el.getAsJsonObject());
                    if (q != null && !q.getId().isEmpty()) {
                        quests.add(q);
                    }
                }
            }
        }
        List<DialogTree> dialogs = new ArrayList<>();
        if (root.has("dialogs") && root.get("dialogs").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("dialogs")) {
                if (el.isJsonObject()) {
                    DialogTree d = parseDialog(el.getAsJsonObject());
                    if (d != null && !d.getId().isEmpty()) {
                        dialogs.add(d);
                    }
                }
            }
        }
        return new QuestCatalog(quests, dialogs);
    }

    private static QuestDefinition parseQuest(JsonObject o) {
        String id = str(o, "id", "");
        QuestDefinition.Builder b = new QuestDefinition.Builder(id)
                .title(str(o, "title", id))
                .description(str(o, "description", ""))
                .category(QuestCategory.fromId(str(o, "category", "side")))
                .repeatable(bool(o, "repeatable", false))
                .cooldownSeconds(num(o, "cooldownSeconds", 0))
                .giverName(str(o, "giverName", ""))
                .autoComplete(bool(o, "autoComplete", false))
                .requiredCompletedQuests(strList(o, "requiredCompletedQuests"))
                .requiredFlags(strList(o, "requiredFlags"))
                .forbiddenFlags(strList(o, "forbiddenFlags"))
                .constraints(parseConstraints(obj(o, "constraints")))
                .rewards(parseRewards(obj(o, "rewards")));
        if (o.has("stages") && o.get("stages").isJsonArray()) {
            int idx = 0;
            for (JsonElement se : o.getAsJsonArray("stages")) {
                if (se.isJsonObject()) {
                    b.addStage(parseStage(idx++, se.getAsJsonObject()));
                }
            }
        }
        return b.build();
    }

    private static QuestStage parseStage(int index, JsonObject o) {
        List<QuestObjective> objs = new ArrayList<>();
        if (o.has("objectives") && o.get("objectives").isJsonArray()) {
            int oi = 0;
            for (JsonElement oe : o.getAsJsonArray("objectives")) {
                if (oe.isJsonObject()) {
                    objs.add(parseObjective(oi++, oe.getAsJsonObject()));
                }
            }
        }
        return new QuestStage(index, str(o, "title", ""), str(o, "description", ""),
                objs, parseConstraints(obj(o, "constraints")),
                num(o, "uiX", 0), num(o, "uiY", 0));
    }

    private static QuestObjective parseObjective(int index, JsonObject o) {
        QuestObjective.Builder b = new QuestObjective.Builder(ObjectiveType.fromId(str(o, "type", "collect_item")))
                .id(str(o, "id", "obj_" + index))
                .description(str(o, "description", ""))
                .targetId(str(o, "targetId", ""))
                .requiredCount(num(o, "count", num(o, "requiredSeconds", 1)))
                .consume(bool(o, "consume", true))
                .hidden(bool(o, "hidden", false))
                .requiredItemId(str(o, "requiredItemId", ""))
                .requireBolt(bool(o, "requireBolt", false));
        if (o.has("requireStudied") && !o.get("requireStudied").isJsonNull()) {
            b.requireStudied(Boolean.valueOf(o.get("requireStudied").getAsBoolean()));
        }
        JsonObject a = obj(o, "area");
        if (a != null) {
            b.area(new AreaPoint(
                    num(a, "dimension", 0),
                    dbl(a, "x", 0.0),
                    dbl(a, "y", 64.0),
                    dbl(a, "z", 0.0),
                    dbl(a, "radius", 6.0)
            ));
        }
        return b.build();
    }

    private static QuestConstraints parseConstraints(JsonObject o) {
        if (o == null) {
            return QuestConstraints.NONE;
        }
        return new QuestConstraints(
                num(o, "timeLimitSeconds", 0),
                bool(o, "beforeEmissionWave", false),
                bool(o, "nightOnly", false),
                bool(o, "noDeath", false)
        );
    }

    private static QuestRewards parseRewards(JsonObject o) {
        if (o == null) {
            return QuestRewards.EMPTY;
        }
        List<QuestRewards.RewardItem> items = new ArrayList<>();
        if (o.has("items") && o.get("items").isJsonArray()) {
            for (JsonElement ie : o.getAsJsonArray("items")) {
                if (!ie.isJsonObject()) {
                    continue;
                }
                JsonObject io = ie.getAsJsonObject();
                String itemId = str(io, "itemId", "");
                if (itemId.isEmpty()) {
                    continue;
                }
                Boolean studied = io.has("studied") && !io.get("studied").isJsonNull()
                        ? Boolean.valueOf(io.get("studied").getAsBoolean())
                        : null;
                float eff = io.has("efficiency") ? io.get("efficiency").getAsFloat() : 50.0F;
                items.add(new QuestRewards.RewardItem(itemId, num(io, "count", 1), studied, eff));
            }
        }
        long money = o.has("money") ? o.get("money").getAsLong() : 0L;
        return new QuestRewards(money, items, strList(o, "setFlags"), strList(o, "clearFlags"));
    }

    private static DialogTree parseDialog(JsonObject o) {
        String id = str(o, "id", "");
        String rootId = str(o, "rootNodeId", "root");
        Map<String, DialogNode> nodes = new LinkedHashMap<>();
        if (o.has("nodes")) {
            JsonElement ne = o.get("nodes");
            if (ne.isJsonArray()) {
                for (JsonElement item : ne.getAsJsonArray()) {
                    if (item.isJsonObject()) {
                        DialogNode n = parseNode(null, item.getAsJsonObject());
                        if (!n.getId().isEmpty()) {
                            nodes.put(n.getId(), n);
                        }
                    }
                }
            } else if (ne.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : ne.getAsJsonObject().entrySet()) {
                    if (entry.getValue().isJsonObject()) {
                        DialogNode n = parseNode(entry.getKey(), entry.getValue().getAsJsonObject());
                        nodes.put(n.getId(), n);
                    }
                }
            }
        }
        return new DialogTree(id, rootId, nodes);
    }

    private static DialogNode parseNode(String mapKey, JsonObject o) {
        String id = str(o, "id", mapKey == null ? "" : mapKey);
        boolean showServices = !o.has("showServiceButtons") || o.get("showServiceButtons").getAsBoolean();
        List<DialogChoice> choices = new ArrayList<>();
        if (o.has("choices") && o.get("choices").isJsonArray()) {
            int ci = 0;
            for (JsonElement ce : o.getAsJsonArray("choices")) {
                if (ce.isJsonObject()) {
                    choices.add(parseChoice(ci++, ce.getAsJsonObject()));
                }
            }
        }
        return new DialogNode(id, str(o, "text", ""), showServices, choices,
                num(o, "uiX", 0), num(o, "uiY", 0));
    }

    private static DialogChoice parseChoice(int index, JsonObject o) {
        String id = str(o, "id", "c_" + index);
        String text = str(o, "text", "");
        String tag = str(o, "tag", "");
        DialogHighlight hl = DialogHighlight.fromId(str(o, "highlight", ""));
        DialogCondition cond = parseCondition(obj(o, "condition"));
        DialogEffect eff = parseEffect(obj(o, "effect"));
        return new DialogChoice(id, text, tag, hl, cond, eff);
    }

    private static DialogCondition parseCondition(JsonObject o) {
        if (o == null) {
            return DialogCondition.ALWAYS;
        }
        DialogCondition.Builder b = new DialogCondition.Builder()
                .requiredFlags(strList(o, "requiredFlags"))
                .forbiddenFlags(strList(o, "forbiddenFlags"))
                .requiredCompletedQuests(strList(o, "requiredCompletedQuests"))
                .notCompletedQuests(strList(o, "notCompletedQuests"))
                .requiredActiveQuests(strList(o, "requiredActiveQuests"))
                .notActiveQuests(strList(o, "notActiveQuests"))
                .canStartQuestId(str(o, "canStartQuestId", ""))
                .readyTurnInQuestId(str(o, "readyTurnInQuestId", ""))
                .talkStepQuestId(str(o, "talkStepQuestId", ""))
                .minMoney(o.has("minMoney") ? o.get("minMoney").getAsLong() : 0L);
        if (o.has("activeQuestId")) {
            Integer stageIdx = o.has("activeStageIndex") && !o.get("activeStageIndex").isJsonNull()
                    ? Integer.valueOf(o.get("activeStageIndex").getAsInt())
                    : null;
            b.activeStage(str(o, "activeQuestId", ""), stageIdx);
        }
        if (o.has("hasItemId")) {
            Boolean studied = o.has("hasItemStudied") && !o.get("hasItemStudied").isJsonNull()
                    ? Boolean.valueOf(o.get("hasItemStudied").getAsBoolean())
                    : null;
            b.hasItem(str(o, "hasItemId", ""), num(o, "hasItemCount", 1), studied);
        }
        return b.build();
    }

    private static DialogEffect parseEffect(JsonObject o) {
        if (o == null) {
            return DialogEffect.NONE;
        }
        DialogEffect.Builder b = new DialogEffect.Builder()
                .setFlags(strList(o, "setFlags"))
                .clearFlags(strList(o, "clearFlags"))
                .startQuestId(str(o, "startQuestId", ""))
                .completeQuestId(str(o, "completeQuestId", ""))
                .advanceTalkQuestId(str(o, "advanceTalkQuestId", ""))
                .giveMoney(o.has("giveMoney") ? o.get("giveMoney").getAsLong() : 0L)
                .takeMoney(o.has("takeMoney") ? o.get("takeMoney").getAsLong() : 0L)
                .serviceAction(str(o, "serviceAction", ""))
                .nextNodeId(str(o, "nextNodeId", ""));
        if (o.has("takeItemId")) {
            Boolean studied = o.has("takeItemStudied") && !o.get("takeItemStudied").isJsonNull()
                    ? Boolean.valueOf(o.get("takeItemStudied").getAsBoolean())
                    : null;
            b.takeItem(str(o, "takeItemId", ""), num(o, "takeItemCount", 1), studied);
        }
        if (o.has("giveItemId")) {
            b.giveItem(str(o, "giveItemId", ""), num(o, "giveItemCount", 1));
        }
        return b.build();
    }

    public static void writeDialogView(ByteBuf buf, DialogView view) {
        buf.writeBoolean(view != null);
        if (view == null) {
            return;
        }
        ByteBufUtils.writeUTF8String(buf, view.getNodeId());
        ByteBufUtils.writeUTF8String(buf, view.getNpcText());
        buf.writeBoolean(view.isShowServiceButtons());
        List<DialogChoiceView> list = view.getChoices();
        buf.writeShort(list.size());
        for (DialogChoiceView c : list) {
            ByteBufUtils.writeUTF8String(buf, c.getChoiceId());
            ByteBufUtils.writeUTF8String(buf, c.getText());
            ByteBufUtils.writeUTF8String(buf, c.getTag());
            buf.writeByte(c.getHighlight().getCode());
        }
    }

    public static DialogView readDialogView(ByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        String nodeId = ByteBufUtils.readUTF8String(buf);
        String text = ByteBufUtils.readUTF8String(buf);
        boolean showServices = buf.readBoolean();
        int n = buf.readUnsignedShort();
        List<DialogChoiceView> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new DialogChoiceView(
                    ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf),
                    DialogHighlight.fromCode(buf.readUnsignedByte())
            ));
        }
        return new DialogView(nodeId, text, showServices, list);
    }

    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static QuestCatalog fromJsonString(String json) {
        if (json == null || json.trim().isEmpty()) {
            return QuestCatalog.EMPTY;
        }
        return fromJson(new JsonParser().parse(json).getAsJsonObject());
    }

    public static String toJsonString(QuestCatalog catalog) {
        return PRETTY_GSON.toJson(toJson(catalog));
    }

    public static JsonObject toJson(QuestCatalog catalog) {
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "Квесты и ветвящиеся диалоги NPC Despite Chernobyl. Можно править вручную или в визуальном редакторе (/dc quest editor).");
        JsonArray questsArr = new JsonArray();
        JsonArray dialogsArr = new JsonArray();
        if (catalog != null) {
            for (QuestDefinition q : catalog.allQuests()) {
                questsArr.add(serializeQuest(q));
            }
            for (DialogTree d : catalog.allDialogs()) {
                dialogsArr.add(serializeDialog(d));
            }
        }
        root.add("quests", questsArr);
        root.add("dialogs", dialogsArr);
        return root;
    }

    private static JsonObject serializeQuest(QuestDefinition q) {
        JsonObject o = new JsonObject();
        o.addProperty("id", q.getId());
        o.addProperty("title", q.getTitle());
        if (!q.getDescription().isEmpty()) o.addProperty("description", q.getDescription());
        o.addProperty("category", q.getCategory().getId());
        o.addProperty("repeatable", q.isRepeatable());
        if (q.getCooldownSeconds() > 0) o.addProperty("cooldownSeconds", q.getCooldownSeconds());
        if (!q.getGiverName().isEmpty()) o.addProperty("giverName", q.getGiverName());
        if (q.isAutoComplete()) o.addProperty("autoComplete", true);
        addStrArray(o, "requiredCompletedQuests", q.getRequiredCompletedQuests());
        addStrArray(o, "requiredFlags", q.getRequiredFlags());
        addStrArray(o, "forbiddenFlags", q.getForbiddenFlags());
        if (!q.getConstraints().isEmpty()) {
            o.add("constraints", serializeConstraints(q.getConstraints()));
        }
        JsonArray stagesArr = new JsonArray();
        for (QuestStage st : q.getStages()) {
            JsonObject so = new JsonObject();
            so.addProperty("title", st.getTitle());
            if (!st.getDescription().isEmpty()) so.addProperty("description", st.getDescription());
            if (st.hasExplicitUiPos()) {
                so.addProperty("uiX", st.getUiX());
                so.addProperty("uiY", st.getUiY());
            }
            if (!st.getConstraints().isEmpty()) {
                so.add("constraints", serializeConstraints(st.getConstraints()));
            }
            JsonArray objsArr = new JsonArray();
            for (QuestObjective obj : st.getObjectives()) {
                objsArr.add(serializeObjective(obj));
            }
            so.add("objectives", objsArr);
            stagesArr.add(so);
        }
        o.add("stages", stagesArr);
        o.add("rewards", serializeRewards(q.getRewards()));
        return o;
    }

    private static JsonObject serializeObjective(QuestObjective obj) {
        JsonObject o = new JsonObject();
        if (!obj.getId().isEmpty()) o.addProperty("id", obj.getId());
        o.addProperty("type", obj.getType().getId());
        if (!obj.getDescription().isEmpty()) o.addProperty("description", obj.getDescription());
        if (!obj.getTargetId().isEmpty()) o.addProperty("targetId", obj.getTargetId());
        if (obj.getType() == ObjectiveType.MEASURE_ANOMALY) {
            o.addProperty("requiredSeconds", obj.getRequiredCount());
        } else {
            o.addProperty("count", obj.getRequiredCount());
        }
        if (obj.getRequireStudied() != null) {
            o.addProperty("requireStudied", obj.getRequireStudied().booleanValue());
        }
        if (obj.getType() == ObjectiveType.COLLECT_ITEM) {
            o.addProperty("consume", obj.isConsume());
        }
        if (obj.isHidden()) o.addProperty("hidden", true);
        if (!obj.getRequiredItemId().isEmpty()) o.addProperty("requiredItemId", obj.getRequiredItemId());
        if (obj.isRequireBolt()) o.addProperty("requireBolt", true);
        if (obj.getArea() != null) {
            AreaPoint a = obj.getArea();
            JsonObject ao = new JsonObject();
            ao.addProperty("dimension", a.getDimension());
            ao.addProperty("x", a.getX());
            ao.addProperty("y", a.getY());
            ao.addProperty("z", a.getZ());
            ao.addProperty("radius", a.getRadius());
            o.add("area", ao);
        }
        return o;
    }

    private static JsonObject serializeConstraints(QuestConstraints c) {
        JsonObject o = new JsonObject();
        if (c.getTimeLimitSeconds() > 0) o.addProperty("timeLimitSeconds", c.getTimeLimitSeconds());
        if (c.isBeforeEmissionWave()) o.addProperty("beforeEmissionWave", true);
        if (c.isNightOnly()) o.addProperty("nightOnly", true);
        if (c.isNoDeath()) o.addProperty("noDeath", true);
        return o;
    }

    private static JsonObject serializeRewards(QuestRewards r) {
        JsonObject o = new JsonObject();
        o.addProperty("money", r.getMoney());
        JsonArray items = new JsonArray();
        for (QuestRewards.RewardItem ri : r.getItems()) {
            JsonObject io = new JsonObject();
            io.addProperty("itemId", ri.getItemId());
            io.addProperty("count", ri.getCount());
            if (ri.getStudied() != null) {
                io.addProperty("studied", ri.getStudied().booleanValue());
                io.addProperty("efficiency", ri.getEfficiency());
            }
            items.add(io);
        }
        o.add("items", items);
        addStrArray(o, "setFlags", r.getSetFlags());
        addStrArray(o, "clearFlags", r.getClearFlags());
        return o;
    }

    private static JsonObject serializeDialog(DialogTree d) {
        JsonObject o = new JsonObject();
        o.addProperty("id", d.getId());
        o.addProperty("rootNodeId", d.getRootNodeId());
        JsonArray nodes = new JsonArray();
        for (DialogNode n : d.getNodes().values()) {
            JsonObject no = new JsonObject();
            no.addProperty("id", n.getId());
            no.addProperty("text", n.getText());
            no.addProperty("showServiceButtons", n.isShowServiceButtons());
            if (n.hasExplicitUiPos()) {
                no.addProperty("uiX", n.getUiX());
                no.addProperty("uiY", n.getUiY());
            }
            JsonArray choices = new JsonArray();
            for (DialogChoice c : n.getChoices()) {
                choices.add(serializeChoice(c));
            }
            no.add("choices", choices);
            nodes.add(no);
        }
        o.add("nodes", nodes);
        return o;
    }

    private static JsonObject serializeChoice(DialogChoice c) {
        JsonObject o = new JsonObject();
        o.addProperty("id", c.getId());
        o.addProperty("text", c.getText());
        if (c.getHighlight() == DialogHighlight.MAIN_QUEST) {
            o.addProperty("highlight", "main");
        } else if (c.getHighlight() == DialogHighlight.SIDE_QUEST) {
            o.addProperty("highlight", "side");
        }
        if (!c.getTag().isEmpty()) o.addProperty("tag", c.getTag());
        JsonObject cond = serializeCondition(c.getCondition());
        if (cond.size() > 0) o.add("condition", cond);
        JsonObject eff = serializeEffect(c.getEffect());
        if (eff.size() > 0) o.add("effect", eff);
        return o;
    }

    private static JsonObject serializeCondition(DialogCondition c) {
        JsonObject o = new JsonObject();
        addStrArray(o, "requiredFlags", c.getRequiredFlags());
        addStrArray(o, "forbiddenFlags", c.getForbiddenFlags());
        addStrArray(o, "requiredCompletedQuests", c.getRequiredCompletedQuests());
        addStrArray(o, "notCompletedQuests", c.getNotCompletedQuests());
        addStrArray(o, "requiredActiveQuests", c.getRequiredActiveQuests());
        addStrArray(o, "notActiveQuests", c.getNotActiveQuests());
        if (!c.getCanStartQuestId().isEmpty()) o.addProperty("canStartQuestId", c.getCanStartQuestId());
        if (!c.getReadyTurnInQuestId().isEmpty()) o.addProperty("readyTurnInQuestId", c.getReadyTurnInQuestId());
        if (!c.getActiveQuestId().isEmpty()) {
            o.addProperty("activeQuestId", c.getActiveQuestId());
            if (c.getActiveStageIndex() != null) o.addProperty("activeStageIndex", c.getActiveStageIndex());
        }
        if (!c.getTalkStepQuestId().isEmpty()) o.addProperty("talkStepQuestId", c.getTalkStepQuestId());
        if (!c.getHasItemId().isEmpty()) {
            o.addProperty("hasItemId", c.getHasItemId());
            o.addProperty("hasItemCount", c.getHasItemCount());
            if (c.getHasItemStudied() != null) o.addProperty("hasItemStudied", c.getHasItemStudied());
        }
        if (c.getMinMoney() > 0L) o.addProperty("minMoney", c.getMinMoney());
        return o;
    }

    private static JsonObject serializeEffect(DialogEffect e) {
        JsonObject o = new JsonObject();
        addStrArray(o, "setFlags", e.getSetFlags());
        addStrArray(o, "clearFlags", e.getClearFlags());
        if (!e.getStartQuestId().isEmpty()) o.addProperty("startQuestId", e.getStartQuestId());
        if (!e.getCompleteQuestId().isEmpty()) o.addProperty("completeQuestId", e.getCompleteQuestId());
        if (!e.getAdvanceTalkQuestId().isEmpty()) o.addProperty("advanceTalkQuestId", e.getAdvanceTalkQuestId());
        if (!e.getTakeItemId().isEmpty()) {
            o.addProperty("takeItemId", e.getTakeItemId());
            o.addProperty("takeItemCount", Math.max(1, e.getTakeItemCount()));
            if (e.getTakeItemStudied() != null) o.addProperty("takeItemStudied", e.getTakeItemStudied());
        }
        if (!e.getGiveItemId().isEmpty()) {
            o.addProperty("giveItemId", e.getGiveItemId());
            o.addProperty("giveItemCount", Math.max(1, e.getGiveItemCount()));
        }
        if (e.getGiveMoney() > 0L) o.addProperty("giveMoney", e.getGiveMoney());
        if (e.getTakeMoney() > 0L) o.addProperty("takeMoney", e.getTakeMoney());
        if (!e.getServiceAction().isEmpty()) o.addProperty("serviceAction", e.getServiceAction());
        if (!e.getNextNodeId().isEmpty()) o.addProperty("nextNodeId", e.getNextNodeId());
        return o;
    }

    private static void addStrArray(JsonObject o, String key, List<String> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        JsonArray arr = new JsonArray();
        for (String s : list) {
            if (s != null && !s.trim().isEmpty()) {
                arr.add(s.trim());
            }
        }
        if (arr.size() > 0) {
            o.add(key, arr);
        }
    }

    public static void writeLargeUtf8(ByteBuf buf, String text) {
        byte[] bytes = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        if (bytes.length > 0) {
            buf.writeBytes(bytes);
        }
    }

    public static String readLargeUtf8(ByteBuf buf) {
        int len = Math.max(0, Math.min(8 * 1024 * 1024, buf.readInt()));
        if (len == 0) {
            return "";
        }
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }

    private static int num(JsonObject o, String key, int def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : def;
    }

    private static double dbl(JsonObject o, String key, double def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsDouble() : def;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : def;
    }

    private static JsonObject obj(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    private static List<String> strList(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            return Collections.emptyList();
        }
        JsonArray arr = o.getAsJsonArray(key);
        List<String> out = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            if (!el.isJsonNull()) {
                String v = el.getAsString().trim();
                if (!v.isEmpty()) {
                    out.add(v);
                }
            }
        }
        return out;
    }
}
