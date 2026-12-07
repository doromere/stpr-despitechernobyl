package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.DialogChoice;
import ru.despitechernobyl.core.quest.DialogCondition;
import ru.despitechernobyl.core.quest.DialogEffect;
import ru.despitechernobyl.core.quest.DialogEntryRule;
import ru.despitechernobyl.core.quest.DialogHighlight;
import ru.despitechernobyl.core.quest.DialogNode;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestCategory;
import ru.despitechernobyl.core.quest.QuestConstraints;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestRewards;
import ru.despitechernobyl.core.quest.QuestSchematicLayout;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.core.quest.TimeOfDayFilter;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.core.scene.SceneMode;
import ru.despitechernobyl.core.scene.SceneShot;
import ru.despitechernobyl.core.scene.SceneShotType;

/**
 * Изменяемый черновик всего каталога квестов и диалогов в визуальном редакторе.
 * Конвертируется в чистый {@link QuestCatalog} при сохранении, экспорте или проверке условий.
 */
public final class QuestDraftModel {

    public static final class DraftChoice {
        public String id;
        public String text;
        public String tag;
        public DialogHighlight highlight;
        public List<String> condRequiredFlags = new ArrayList<>();
        public List<String> condForbiddenFlags = new ArrayList<>();
        public List<String> condRequiredCompleted = new ArrayList<>();
        public List<String> condNotCompleted = new ArrayList<>();
        public List<String> condRequiredActive = new ArrayList<>();
        public List<String> condNotActive = new ArrayList<>();
        public String condCanStartQuest = "";
        public String condReadyTurnInQuest = "";
        public String condActiveQuest = "";
        public Integer condActiveStage = null;
        public String condTalkStepQuest = "";
        public String condHasItemId = "";
        public int condHasItemCount = 1;
        public Boolean condHasItemStudied = null;
        public long condMinMoney = 0L;
        public TimeOfDayFilter condTimeOfDay = TimeOfDayFilter.ANY;

        public List<String> effSetFlags = new ArrayList<>();
        public List<String> effClearFlags = new ArrayList<>();
        public String effStartQuest = "";
        public String effCompleteQuest = "";
        public String effAdvanceTalkQuest = "";
        public String effTakeItemId = "";
        public int effTakeItemCount = 0;
        public Boolean effTakeItemStudied = null;
        public String effGiveItemId = "";
        public int effGiveItemCount = 0;
        public long effGiveMoney = 0L;
        public long effTakeMoney = 0L;
        public String effServiceAction = "";
        public String effNextNodeId = "";
        public String effPlaySceneId = "";

        public static DraftChoice from(DialogChoice c) {
            DraftChoice out = new DraftChoice();
            out.id = c.getId();
            out.text = c.getText();
            out.tag = c.getTag();
            out.highlight = c.getHighlight();
            DialogCondition dc = c.getCondition();
            out.condRequiredFlags.addAll(dc.getRequiredFlags());
            out.condForbiddenFlags.addAll(dc.getForbiddenFlags());
            out.condRequiredCompleted.addAll(dc.getRequiredCompletedQuests());
            out.condNotCompleted.addAll(dc.getNotCompletedQuests());
            out.condRequiredActive.addAll(dc.getRequiredActiveQuests());
            out.condNotActive.addAll(dc.getNotActiveQuests());
            out.condCanStartQuest = dc.getCanStartQuestId();
            out.condReadyTurnInQuest = dc.getReadyTurnInQuestId();
            out.condActiveQuest = dc.getActiveQuestId();
            out.condActiveStage = dc.getActiveStageIndex();
            out.condTalkStepQuest = dc.getTalkStepQuestId();
            out.condHasItemId = dc.getHasItemId();
            out.condHasItemCount = dc.getHasItemCount();
            out.condHasItemStudied = dc.getHasItemStudied();
            out.condMinMoney = dc.getMinMoney();
            out.condTimeOfDay = dc.getTimeOfDay();

            DialogEffect de = c.getEffect();
            out.effSetFlags.addAll(de.getSetFlags());
            out.effClearFlags.addAll(de.getClearFlags());
            out.effStartQuest = de.getStartQuestId();
            out.effCompleteQuest = de.getCompleteQuestId();
            out.effAdvanceTalkQuest = de.getAdvanceTalkQuestId();
            out.effTakeItemId = de.getTakeItemId();
            out.effTakeItemCount = de.getTakeItemCount();
            out.effTakeItemStudied = de.getTakeItemStudied();
            out.effGiveItemId = de.getGiveItemId();
            out.effGiveItemCount = de.getGiveItemCount();
            out.effGiveMoney = de.getGiveMoney();
            out.effTakeMoney = de.getTakeMoney();
            out.effServiceAction = de.getServiceAction();
            out.effNextNodeId = de.getNextNodeId();
            out.effPlaySceneId = de.getPlaySceneId();
            return out;
        }

        public DialogChoice toCore() {
            DialogCondition.Builder cb = new DialogCondition.Builder()
                    .requiredFlags(condRequiredFlags)
                    .forbiddenFlags(condForbiddenFlags)
                    .requiredCompletedQuests(condRequiredCompleted)
                    .notCompletedQuests(condNotCompleted)
                    .requiredActiveQuests(condRequiredActive)
                    .notActiveQuests(condNotActive)
                    .canStartQuestId(condCanStartQuest)
                    .readyTurnInQuestId(condReadyTurnInQuest)
                    .activeStage(condActiveQuest, condActiveStage)
                    .talkStepQuestId(condTalkStepQuest)
                    .hasItem(condHasItemId, condHasItemCount, condHasItemStudied)
                    .minMoney(condMinMoney)
                    .timeOfDay(condTimeOfDay);
            DialogEffect.Builder eb = new DialogEffect.Builder()
                    .setFlags(effSetFlags)
                    .clearFlags(effClearFlags)
                    .startQuestId(effStartQuest)
                    .completeQuestId(effCompleteQuest)
                    .advanceTalkQuestId(effAdvanceTalkQuest)
                    .takeItem(effTakeItemId, effTakeItemCount, effTakeItemStudied)
                    .giveItem(effGiveItemId, effGiveItemCount)
                    .giveMoney(effGiveMoney)
                    .takeMoney(effTakeMoney)
                    .serviceAction(effServiceAction)
                    .nextNodeId(effNextNodeId)
                    .playSceneId(effPlaySceneId);
            return new DialogChoice(id, text, tag, highlight, cb.build(), eb.build());
        }
    }

    public static final class DraftNode {
        public String id;
        public String text;
        public boolean showServiceButtons = true;
        public int uiX;
        public int uiY;
        public final List<DraftChoice> choices = new ArrayList<>();

        public static DraftNode from(DialogNode n) {
            DraftNode out = new DraftNode();
            out.id = n.getId();
            out.text = n.getText();
            out.showServiceButtons = n.isShowServiceButtons();
            out.uiX = n.getUiX();
            out.uiY = n.getUiY();
            for (DialogChoice c : n.getChoices()) {
                out.choices.add(DraftChoice.from(c));
            }
            return out;
        }

        public DialogNode toCore() {
            List<DialogChoice> built = new ArrayList<>(choices.size());
            for (DraftChoice c : choices) {
                built.add(c.toCore());
            }
            return new DialogNode(id, text, showServiceButtons, built, uiX, uiY);
        }
    }

    public static final class DraftEntryRule {
        public String targetNodeId = "";
        public String label = "";
        public List<String> condRequiredFlags = new ArrayList<>();
        public List<String> condForbiddenFlags = new ArrayList<>();
        public List<String> condRequiredCompleted = new ArrayList<>();
        public List<String> condNotCompleted = new ArrayList<>();
        public List<String> condRequiredActive = new ArrayList<>();
        public List<String> condNotActive = new ArrayList<>();
        public String condCanStartQuest = "";
        public String condReadyTurnInQuest = "";
        public String condActiveQuest = "";
        public Integer condActiveStage = null;
        public String condTalkStepQuest = "";
        public String condHasItemId = "";
        public int condHasItemCount = 1;
        public Boolean condHasItemStudied = null;
        public long condMinMoney = 0L;
        public TimeOfDayFilter condTimeOfDay = TimeOfDayFilter.ANY;

        public static DraftEntryRule from(DialogEntryRule r) {
            DraftEntryRule out = new DraftEntryRule();
            out.targetNodeId = r.getTargetNodeId();
            out.label = r.getLabel();
            DialogCondition dc = r.getCondition();
            out.condRequiredFlags.addAll(dc.getRequiredFlags());
            out.condForbiddenFlags.addAll(dc.getForbiddenFlags());
            out.condRequiredCompleted.addAll(dc.getRequiredCompletedQuests());
            out.condNotCompleted.addAll(dc.getNotCompletedQuests());
            out.condRequiredActive.addAll(dc.getRequiredActiveQuests());
            out.condNotActive.addAll(dc.getNotActiveQuests());
            out.condCanStartQuest = dc.getCanStartQuestId();
            out.condReadyTurnInQuest = dc.getReadyTurnInQuestId();
            out.condActiveQuest = dc.getActiveQuestId();
            out.condActiveStage = dc.getActiveStageIndex();
            out.condTalkStepQuest = dc.getTalkStepQuestId();
            out.condHasItemId = dc.getHasItemId();
            out.condHasItemCount = dc.getHasItemCount();
            out.condHasItemStudied = dc.getHasItemStudied();
            out.condMinMoney = dc.getMinMoney();
            out.condTimeOfDay = dc.getTimeOfDay();
            return out;
        }

        public DialogEntryRule toCore() {
            DialogCondition cond = new DialogCondition.Builder()
                    .requiredFlags(condRequiredFlags)
                    .forbiddenFlags(condForbiddenFlags)
                    .requiredCompletedQuests(condRequiredCompleted)
                    .notCompletedQuests(condNotCompleted)
                    .requiredActiveQuests(condRequiredActive)
                    .notActiveQuests(condNotActive)
                    .canStartQuestId(condCanStartQuest)
                    .readyTurnInQuestId(condReadyTurnInQuest)
                    .activeStage(condActiveQuest, condActiveStage)
                    .talkStepQuestId(condTalkStepQuest)
                    .hasItem(condHasItemId, condHasItemCount, condHasItemStudied)
                    .minMoney(condMinMoney)
                    .timeOfDay(condTimeOfDay)
                    .build();
            return new DialogEntryRule(targetNodeId, cond, label);
        }
    }

    public static final class DraftDialog {
        public String id;
        public String rootNodeId = "root";
        public final List<DraftNode> nodes = new ArrayList<>();
        public final List<DraftEntryRule> entryRules = new ArrayList<>();

        public DraftNode findNode(String id) {
            for (DraftNode n : nodes) {
                if (n.id.equals(id)) {
                    return n;
                }
            }
            return null;
        }

        public void applyAutoLayoutIfUnset() {
            boolean allZero = true;
            for (DraftNode n : nodes) {
                if (n.uiX != 0 || n.uiY != 0) {
                    allZero = false;
                    break;
                }
            }
            if (!allZero || nodes.isEmpty()) {
                return;
            }
            autoArrange();
        }

        public void autoArrange() {
            Map<String, int[]> pos = QuestSchematicLayout.autoLayoutDialog(toCore());
            for (DraftNode n : nodes) {
                int[] xy = pos.get(n.id);
                if (xy != null) {
                    n.uiX = xy[0];
                    n.uiY = xy[1];
                }
            }
        }

        public static DraftDialog from(DialogTree t) {
            DraftDialog out = new DraftDialog();
            out.id = t.getId();
            out.rootNodeId = t.getRootNodeId();
            for (DialogNode n : t.getNodes().values()) {
                out.nodes.add(DraftNode.from(n));
            }
            for (DialogEntryRule r : t.getEntryRules()) {
                out.entryRules.add(DraftEntryRule.from(r));
            }
            out.applyAutoLayoutIfUnset();
            return out;
        }

        public DialogTree toCore() {
            Map<String, DialogNode> map = new LinkedHashMap<>();
            for (DraftNode n : nodes) {
                if (n.id != null && !n.id.trim().isEmpty()) {
                    map.put(n.id.trim(), n.toCore());
                }
            }
            List<DialogEntryRule> rules = new ArrayList<>(entryRules.size());
            for (DraftEntryRule r : entryRules) {
                if (r.targetNodeId != null && !r.targetNodeId.trim().isEmpty()) {
                    rules.add(r.toCore());
                }
            }
            return new DialogTree(id, rootNodeId, map, rules);
        }
    }

    public static final class DraftObjective {
        public String id = "obj_0";
        public ObjectiveType type = ObjectiveType.COLLECT_ITEM;
        public String description = "";
        public String targetId = "";
        public int requiredCount = 1;
        public Boolean requireStudied = null;
        public boolean consume = true;
        public AreaPoint area = null;
        public boolean hidden = false;
        public String requiredItemId = "";
        public boolean requireBolt = false;

        public static DraftObjective from(QuestObjective o) {
            DraftObjective out = new DraftObjective();
            out.id = o.getId();
            out.type = o.getType();
            out.description = o.getDescription();
            out.targetId = o.getTargetId();
            out.requiredCount = o.getRequiredCount();
            out.requireStudied = o.getRequireStudied();
            out.consume = o.isConsume();
            out.area = o.getArea();
            out.hidden = o.isHidden();
            out.requiredItemId = o.getRequiredItemId();
            out.requireBolt = o.isRequireBolt();
            return out;
        }

        public QuestObjective toCore() {
            return new QuestObjective.Builder(type)
                    .id(id)
                    .description(description)
                    .targetId(targetId)
                    .requiredCount(requiredCount)
                    .requireStudied(requireStudied)
                    .consume(consume)
                    .area(area)
                    .hidden(hidden)
                    .requiredItemId(requiredItemId)
                    .requireBolt(requireBolt)
                    .build();
        }
    }

    public static final class DraftStage {
        public String title = "";
        public String description = "";
        public int timeLimitSeconds = 0;
        public boolean beforeEmissionWave = false;
        public boolean nightOnly = false;
        public boolean noDeath = false;
        public String onStartSceneId = "";
        public int uiX = 0;
        public int uiY = 0;
        public final List<DraftObjective> objectives = new ArrayList<>();

        public static DraftStage from(QuestStage s) {
            DraftStage out = new DraftStage();
            out.title = s.getTitle();
            out.description = s.getDescription();
            out.timeLimitSeconds = s.getConstraints().getTimeLimitSeconds();
            out.beforeEmissionWave = s.getConstraints().isBeforeEmissionWave();
            out.nightOnly = s.getConstraints().isNightOnly();
            out.noDeath = s.getConstraints().isNoDeath();
            out.onStartSceneId = s.getOnStartSceneId();
            out.uiX = s.getUiX();
            out.uiY = s.getUiY();
            for (QuestObjective o : s.getObjectives()) {
                out.objectives.add(DraftObjective.from(o));
            }
            return out;
        }

        public QuestStage toCore(int index) {
            List<QuestObjective> objs = new ArrayList<>(objectives.size());
            for (DraftObjective d : objectives) {
                objs.add(d.toCore());
            }
            return new QuestStage(index, title, description, objs,
                    new QuestConstraints(timeLimitSeconds, beforeEmissionWave, nightOnly, noDeath),
                    onStartSceneId, uiX, uiY);
        }
    }

    public static final class DraftRewardItem {
        public String itemId = "despitechernobyl:bandage";
        public int count = 1;
        public Boolean studied = null;
        public float efficiency = 50.0F;
    }

    public static final class DraftQuest {
        public String id;
        public String title = "";
        public String description = "";
        public QuestCategory category = QuestCategory.SIDE;
        public boolean repeatable = false;
        public int cooldownSeconds = 0;
        public String giverName = "";
        public boolean autoComplete = false;
        public List<String> requiredCompleted = new ArrayList<>();
        public List<String> requiredFlags = new ArrayList<>();
        public List<String> forbiddenFlags = new ArrayList<>();
        public int timeLimitSeconds = 0;
        public boolean beforeEmissionWave = false;
        public boolean nightOnly = false;
        public boolean noDeath = false;
        public final List<DraftStage> stages = new ArrayList<>();
        public long rewardMoney = 0L;
        public final List<DraftRewardItem> rewardItems = new ArrayList<>();
        public final List<String> rewardSetFlags = new ArrayList<>();
        public final List<String> rewardClearFlags = new ArrayList<>();

        public static DraftQuest from(QuestDefinition q) {
            DraftQuest out = new DraftQuest();
            out.id = q.getId();
            out.title = q.getTitle();
            out.description = q.getDescription();
            out.category = q.getCategory();
            out.repeatable = q.isRepeatable();
            out.cooldownSeconds = q.getCooldownSeconds();
            out.giverName = q.getGiverName();
            out.autoComplete = q.isAutoComplete();
            out.requiredCompleted.addAll(q.getRequiredCompletedQuests());
            out.requiredFlags.addAll(q.getRequiredFlags());
            out.forbiddenFlags.addAll(q.getForbiddenFlags());
            out.timeLimitSeconds = q.getConstraints().getTimeLimitSeconds();
            out.beforeEmissionWave = q.getConstraints().isBeforeEmissionWave();
            out.nightOnly = q.getConstraints().isNightOnly();
            out.noDeath = q.getConstraints().isNoDeath();
            for (QuestStage st : q.getStages()) {
                out.stages.add(DraftStage.from(st));
            }
            QuestRewards r = q.getRewards();
            out.rewardMoney = r.getMoney();
            out.rewardSetFlags.addAll(r.getSetFlags());
            out.rewardClearFlags.addAll(r.getClearFlags());
            for (QuestRewards.RewardItem ri : r.getItems()) {
                DraftRewardItem dr = new DraftRewardItem();
                dr.itemId = ri.getItemId();
                dr.count = ri.getCount();
                dr.studied = ri.getStudied();
                dr.efficiency = ri.getEfficiency();
                out.rewardItems.add(dr);
            }
            return out;
        }

        public QuestDefinition toCore() {
            List<QuestStage> builtStages = new ArrayList<>(stages.size());
            for (int i = 0; i < stages.size(); i++) {
                builtStages.add(stages.get(i).toCore(i));
            }
            List<QuestRewards.RewardItem> builtItems = new ArrayList<>(rewardItems.size());
            for (DraftRewardItem dr : rewardItems) {
                if (dr.itemId != null && !dr.itemId.trim().isEmpty()) {
                    builtItems.add(new QuestRewards.RewardItem(dr.itemId, dr.count, dr.studied, dr.efficiency));
                }
            }
            return new QuestDefinition.Builder(id)
                    .title(title)
                    .description(description)
                    .category(category)
                    .repeatable(repeatable)
                    .cooldownSeconds(cooldownSeconds)
                    .giverName(giverName)
                    .autoComplete(autoComplete)
                    .requiredCompletedQuests(requiredCompleted)
                    .requiredFlags(requiredFlags)
                    .forbiddenFlags(forbiddenFlags)
                    .constraints(new QuestConstraints(timeLimitSeconds, beforeEmissionWave, nightOnly, noDeath))
                    .stages(builtStages)
                    .rewards(new QuestRewards(rewardMoney, builtItems, rewardSetFlags, rewardClearFlags))
                    .build();
        }
    }

    public static final class DraftShot {
        public SceneShotType type = SceneShotType.LOOK_AT_POINT;
        public double durationSeconds = SceneShot.DEFAULT_DURATION;
        public double camX;
        public double camY = 64.0;
        public double camZ;
        public float camYaw;
        public float camPitch;
        public double targetX;
        public double targetY = 64.0;
        public double targetZ;
        public String targetNpcId = "";
        public float fov = SceneShot.DEFAULT_FOV;
        public String speaker = "";
        public String subtitle = "";
        public String soundId = "";

        public static DraftShot from(SceneShot s) {
            DraftShot out = new DraftShot();
            out.type = s.getType();
            out.durationSeconds = s.getDurationSeconds();
            out.camX = s.getCamX();
            out.camY = s.getCamY();
            out.camZ = s.getCamZ();
            out.camYaw = s.getCamYaw();
            out.camPitch = s.getCamPitch();
            out.targetX = s.getTargetX();
            out.targetY = s.getTargetY();
            out.targetZ = s.getTargetZ();
            out.targetNpcId = s.getTargetNpcId();
            out.fov = s.getFov();
            out.speaker = s.getSpeaker();
            out.subtitle = s.getSubtitle();
            out.soundId = s.getSoundId();
            return out;
        }

        public DraftShot copy() {
            return from(toCore());
        }

        public SceneShot toCore() {
            return new SceneShot.Builder()
                    .type(type)
                    .durationSeconds(durationSeconds)
                    .camera(camX, camY, camZ, camYaw, camPitch)
                    .target(targetX, targetY, targetZ)
                    .targetNpcId(targetNpcId)
                    .fov(fov)
                    .speaker(speaker)
                    .subtitle(subtitle)
                    .soundId(soundId)
                    .build();
        }
    }

    public static final class DraftScene {
        public String id = "";
        public String title = "";
        public SceneMode mode = SceneMode.IN_DIALOG;
        public boolean letterbox = true;
        public float fadeInSeconds = SceneDefinition.DEFAULT_FADE_SECONDS;
        public float fadeOutSeconds = SceneDefinition.DEFAULT_FADE_SECONDS;
        public float returnBlendSeconds = SceneDefinition.DEFAULT_RETURN_SECONDS;
        public final List<DraftShot> shots = new ArrayList<>();

        public static DraftScene from(SceneDefinition s) {
            DraftScene out = new DraftScene();
            out.id = s.getId();
            out.title = s.getTitle();
            out.mode = s.getMode();
            out.letterbox = s.isLetterbox();
            out.fadeInSeconds = s.getFadeInSeconds();
            out.fadeOutSeconds = s.getFadeOutSeconds();
            out.returnBlendSeconds = s.getReturnBlendSeconds();
            for (SceneShot sh : s.getShots()) {
                out.shots.add(DraftShot.from(sh));
            }
            return out;
        }

        public SceneDefinition toCore() {
            SceneDefinition.Builder b = new SceneDefinition.Builder(id)
                    .title(title)
                    .mode(mode)
                    .letterbox(letterbox)
                    .fadeInSeconds(fadeInSeconds)
                    .fadeOutSeconds(fadeOutSeconds)
                    .returnBlendSeconds(returnBlendSeconds);
            for (DraftShot sh : shots) {
                b.addShot(sh.toCore());
            }
            return b.build();
        }

        public double totalDuration() {
            double sum = 0.0;
            for (DraftShot s : shots) {
                sum += s.durationSeconds;
            }
            if (mode == SceneMode.IN_DIALOG && !shots.isEmpty()) {
                sum += returnBlendSeconds;
            }
            return sum;
        }
    }

    public final List<DraftDialog> dialogs = new ArrayList<>();
    public final List<DraftQuest> quests = new ArrayList<>();
    public final List<DraftScene> scenes = new ArrayList<>();
    public boolean dirty = false;
    private int revision = 1;
    private int cachedRevision = -1;
    private QuestCatalog cachedCatalog;

    public void touch() {
        dirty = true;
        revision++;
    }

    public int getRevision() {
        return revision;
    }

    public QuestCatalog cachedCatalog() {
        if (cachedCatalog == null || cachedRevision != revision) {
            cachedCatalog = toCatalog();
            cachedRevision = revision;
        }
        return cachedCatalog;
    }

    public static QuestDraftModel from(QuestCatalog catalog) {
        QuestDraftModel m = new QuestDraftModel();
        if (catalog != null) {
            for (QuestDefinition q : catalog.allQuests()) {
                m.quests.add(DraftQuest.from(q));
            }
            for (DialogTree d : catalog.allDialogs()) {
                m.dialogs.add(DraftDialog.from(d));
            }
            for (SceneDefinition s : catalog.allScenes()) {
                m.scenes.add(DraftScene.from(s));
            }
        }
        return m;
    }

    public QuestCatalog toCatalog() {
        List<QuestDefinition> qList = new ArrayList<>(quests.size());
        for (DraftQuest dq : quests) {
            if (dq.id != null && !dq.id.trim().isEmpty()) {
                qList.add(dq.toCore());
            }
        }
        List<DialogTree> dList = new ArrayList<>(dialogs.size());
        for (DraftDialog dd : dialogs) {
            if (dd.id != null && !dd.id.trim().isEmpty()) {
                dList.add(dd.toCore());
            }
        }
        List<SceneDefinition> sList = new ArrayList<>(scenes.size());
        for (DraftScene ds : scenes) {
            if (ds.id != null && !ds.id.trim().isEmpty()) {
                sList.add(ds.toCore());
            }
        }
        return new QuestCatalog(qList, dList, sList);
    }

    public DraftScene findScene(String id) {
        for (DraftScene s : scenes) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    public String uniqueSceneId(String base) {
        int n = 1;
        while (true) {
            String candidate = n == 1 ? base : base + "_" + n;
            if (findScene(candidate) == null) {
                return candidate;
            }
            n++;
        }
    }

    public DraftDialog duplicateDialog(DraftDialog src) {
        if (src == null) {
            return null;
        }
        DraftDialog copy = DraftDialog.from(src.toCore());
        copy.id = uniqueDialogId(src.id + "_copy");
        dialogs.add(copy);
        touch();
        return copy;
    }

    public DraftNode duplicateNode(DraftDialog d, DraftNode src) {
        if (d == null || src == null) {
            return null;
        }
        DraftNode copy = DraftNode.from(src.toCore());
        int n = 1;
        while (d.findNode(src.id + "_copy_" + n) != null) {
            n++;
        }
        copy.id = src.id + "_copy_" + n;
        copy.uiX = src.uiX + 48;
        copy.uiY = src.uiY + 48;
        d.nodes.add(copy);
        touch();
        return copy;
    }

    public DraftDialog findDialog(String id) {
        for (DraftDialog d : dialogs) {
            if (d.id.equals(id)) {
                return d;
            }
        }
        return null;
    }

    public DraftQuest findQuest(String id) {
        for (DraftQuest q : quests) {
            if (q.id.equals(id)) {
                return q;
            }
        }
        return null;
    }

    public String uniqueDialogId(String base) {
        int n = 1;
        while (true) {
            String candidate = n == 1 ? base : base + "_" + n;
            if (findDialog(candidate) == null) {
                return candidate;
            }
            n++;
        }
    }

    public String uniqueQuestId(String base) {
        int n = 1;
        while (true) {
            String candidate = n == 1 ? base : base + "_" + n;
            if (findQuest(candidate) == null) {
                return candidate;
            }
            n++;
        }
    }

    public static String joinCsv(List<String> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        return String.join(", ", list);
    }

    public static List<String> splitCsv(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return out;
        }
        for (String part : raw.split(",")) {
            String t = part.trim();
            if (!t.isEmpty() && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }
}
