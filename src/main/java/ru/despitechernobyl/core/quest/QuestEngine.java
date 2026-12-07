package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemCatalog;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;

/**
 * Чистое ядро логики квестов и ветвящихся диалогов (без Minecraft/GL).
 * Управляет проверкой условий, прогрессом целей, провалами по ограничениям и атомарной выдачей наград (включая перелив в схрон).
 */
public final class QuestEngine {

    public enum TurnInStatus {
        OK_PACK,
        OK_STASH_OVERFLOW,
        NOT_ACTIVE,
        NOT_READY,
        NIGHT_REQUIRED,
        MISSING_ITEMS,
        BLOCKED_NO_SPACE
    }

    public static final class TurnInResult {
        private final TurnInStatus status;
        private final int stashOverflowStacks;

        public TurnInResult(TurnInStatus status, int stashOverflowStacks) {
            this.status = status;
            this.stashOverflowStacks = stashOverflowStacks;
        }

        public TurnInStatus getStatus() {
            return status;
        }

        public int getStashOverflowStacks() {
            return stashOverflowStacks;
        }

        public boolean isOk() {
            return status == TurnInStatus.OK_PACK || status == TurnInStatus.OK_STASH_OVERFLOW;
        }
    }

    public static final class ChoiceOutcome {
        private final boolean applied;
        private final String nextNodeId;
        private final String serviceAction;
        private final String playSceneId;
        private final String notice;
        private final boolean noticeError;
        private final List<QuestNotification> notifications;

        public ChoiceOutcome(boolean applied, String nextNodeId, String serviceAction,
                             String notice, boolean noticeError, List<QuestNotification> notifications) {
            this(applied, nextNodeId, serviceAction, "", notice, noticeError, notifications);
        }

        public ChoiceOutcome(boolean applied, String nextNodeId, String serviceAction, String playSceneId,
                             String notice, boolean noticeError, List<QuestNotification> notifications) {
            this.applied = applied;
            this.nextNodeId = nextNodeId == null ? "" : nextNodeId;
            this.serviceAction = serviceAction == null ? "" : serviceAction;
            this.playSceneId = playSceneId == null ? "" : playSceneId;
            this.notice = notice == null ? "" : notice;
            this.noticeError = noticeError;
            this.notifications = notifications == null
                    ? Collections.<QuestNotification>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(notifications));
        }

        public boolean isApplied() {
            return applied;
        }

        public String getNextNodeId() {
            return nextNodeId;
        }

        public String getServiceAction() {
            return serviceAction;
        }

        public String getPlaySceneId() {
            return playSceneId;
        }

        public String getNotice() {
            return notice;
        }

        public boolean isNoticeError() {
            return noticeError;
        }

        public List<QuestNotification> getNotifications() {
            return notifications;
        }
    }

    private QuestEngine() {
    }

    public static boolean canStartQuest(QuestDefinition def, PlayerQuestData data, long nowEpochSec) {
        if (def == null || data == null || def.getStages().isEmpty()) {
            return false;
        }
        if (data.isActive(def.getId())) {
            return false;
        }
        if (data.isCompleted(def.getId())) {
            if (!def.isRepeatable()) {
                return false;
            }
            if (data.cooldownRemainingSec(def, nowEpochSec) > 0L) {
                return false;
            }
        }
        for (String reqQ : def.getRequiredCompletedQuests()) {
            if (!data.isCompleted(reqQ)) {
                return false;
            }
        }
        for (String reqF : def.getRequiredFlags()) {
            if (!data.hasFlag(reqF)) {
                return false;
            }
        }
        for (String forbF : def.getForbiddenFlags()) {
            if (data.hasFlag(forbF)) {
                return false;
            }
        }
        return true;
    }

    public static QuestProgress startQuest(QuestDefinition def, PlayerQuestData data, long nowEpochSec) {
        if (def == null || data == null || def.getStages().isEmpty()) {
            return null;
        }
        QuestStage stage = def.getStage(0);
        long deadline = computeDeadline(def.effectiveConstraints(0), nowEpochSec);
        QuestProgress prog = new QuestProgress(def.getId(), 0, stage.getObjectives().size(), nowEpochSec, deadline);
        data.putActive(prog);
        if (data.getTrackedQuestId().isEmpty() || def.getCategory() == QuestCategory.MAIN) {
            data.setTrackedQuestId(def.getId());
        }
        return prog;
    }

    private static long computeDeadline(QuestConstraints c, long nowEpochSec) {
        return c != null && c.getTimeLimitSeconds() > 0 ? nowEpochSec + c.getTimeLimitSeconds() : 0L;
    }

    /**
     * Подсчёт подходящих предметов в сетке игрока. Состояние/износ (%) не проверяется.
     */
    public static int countMatchingItems(PlayerInventory inv, String itemId, Boolean requireStudied) {
        if (inv == null || itemId == null || itemId.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (PlacedItem item : inv.getGrid().items()) {
            if (!item.getSpec().getId().equals(itemId)) {
                continue;
            }
            if (requireStudied != null && item.getState().isStudied() != requireStudied.booleanValue()) {
                continue;
            }
            total += item.getCount();
        }
        return total;
    }

    public static boolean hasItemInPackOrLoadout(PlayerInventory inv, String itemId) {
        if (inv == null || itemId == null || itemId.isEmpty()) {
            return true;
        }
        if (inv.getGrid().totalCount(itemId) > 0) {
            return true;
        }
        EquipmentLoadout loadout = inv.getLoadout();
        for (SlotKind kind : SlotKind.values()) {
            if (kind == SlotKind.ARTIFACT_CONTAINER) {
                continue;
            }
            int n = loadout.slotCount(kind);
            for (int i = 0; i < n; i++) {
                ItemSpec spec = loadout.get(kind, i);
                if (spec != null && spec.getId().equals(itemId)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean consumeFromGrid(InventoryGrid grid, String itemId, int needed, Boolean requireStudied) {
        if (needed <= 0) {
            return true;
        }
        int remaining = needed;
        List<PlacedItem> snapshot = new ArrayList<>(grid.items());
        for (PlacedItem item : snapshot) {
            if (remaining <= 0) {
                break;
            }
            if (!item.getSpec().getId().equals(itemId)) {
                continue;
            }
            if (requireStudied != null && item.getState().isStudied() != requireStudied.booleanValue()) {
                continue;
            }
            int take = Math.min(remaining, item.getCount());
            grid.remove(item.getX(), item.getY(), take);
            remaining -= take;
        }
        return remaining == 0;
    }

    public static boolean isObjectiveSatisfied(QuestObjective obj, QuestProgress prog, int objIdx, PlayerInventory inv) {
        if (obj == null) {
            return true;
        }
        if (obj.getType() == ObjectiveType.COLLECT_ITEM) {
            return countMatchingItems(inv, obj.getTargetId(), obj.getRequireStudied()) >= obj.getRequiredCount();
        }
        int cur = prog == null ? 0 : prog.getCount(objIdx);
        if (cur < obj.getRequiredCount()) {
            return false;
        }
        if (obj.getType() == ObjectiveType.MEASURE_ANOMALY && obj.isRequireBolt()) {
            return prog != null && prog.getFlag(objIdx);
        }
        return true;
    }

    public static int objectiveCurrentCount(QuestObjective obj, QuestProgress prog, int objIdx, PlayerInventory inv) {
        if (obj == null) {
            return 0;
        }
        if (obj.getType() == ObjectiveType.COLLECT_ITEM) {
            return Math.min(obj.getRequiredCount(), countMatchingItems(inv, obj.getTargetId(), obj.getRequireStudied()));
        }
        return Math.min(obj.getRequiredCount(), prog == null ? 0 : prog.getCount(objIdx));
    }

    public static boolean isStageReady(QuestDefinition def, QuestProgress prog, PlayerInventory inv) {
        if (def == null || prog == null) {
            return false;
        }
        QuestStage stage = def.getStage(prog.getStageIndex());
        if (stage == null) {
            return false;
        }
        List<QuestObjective> objs = stage.getObjectives();
        for (int i = 0; i < objs.size(); i++) {
            if (!isObjectiveSatisfied(objs.get(i), prog, i, inv)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isReadyToTurnIn(QuestDefinition def, PlayerQuestData data, PlayerInventory inv, boolean isNight) {
        if (def == null || data == null) {
            return false;
        }
        QuestProgress prog = data.getActive(def.getId());
        if (prog == null || def.getStages().isEmpty()) {
            return false;
        }
        if (prog.getStageIndex() != def.getStages().size() - 1) {
            return false;
        }
        QuestConstraints c = def.effectiveConstraints(prog.getStageIndex());
        if (c.isNightOnly() && !isNight) {
            return false;
        }
        return isStageReady(def, prog, inv);
    }

    public static AreaPoint resolveArea(String questId, int stageIndex, int objIndex,
                                        QuestObjective obj, Map<String, AreaPoint> overrides) {
        if (overrides != null) {
            AreaPoint ov = overrides.get(AreaPoint.pointKey(questId, stageIndex, objIndex));
            if (ov != null) {
                return ov;
            }
        }
        return obj == null ? null : obj.getArea();
    }

    /**
     * Атомарно завершает квест: забирает требуемые предметы, пытается выдать награду в рюкзак,
     * при нехватке места переливает остаток в официальный схрон (лимит 450 кг).
     * Если даже схрон не вмещает награду — ничего не меняется и возвращается BLOCKED_NO_SPACE.
     */
    public static TurnInResult turnInQuest(QuestDefinition def, PlayerQuestData data, PlayerInventory inv,
                                           InventoryGrid officialStash, MoneyBalance balance,
                                           ItemCatalog itemCatalog, boolean isNight, long nowEpochSec) {
        if (def == null || data == null) {
            return new TurnInResult(TurnInStatus.NOT_ACTIVE, 0);
        }
        QuestProgress prog = data.getActive(def.getId());
        if (prog == null) {
            return new TurnInResult(TurnInStatus.NOT_ACTIVE, 0);
        }
        if (prog.getStageIndex() != def.getStages().size() - 1 || !isStageReady(def, prog, inv)) {
            return new TurnInResult(TurnInStatus.NOT_READY, 0);
        }
        QuestConstraints c = def.effectiveConstraints(prog.getStageIndex());
        if (c.isNightOnly() && !isNight) {
            return new TurnInResult(TurnInStatus.NIGHT_REQUIRED, 0);
        }

        InventoryGrid packCopy = inv != null ? inv.getGrid().copy() : null;
        InventoryGrid stashCopy = officialStash != null ? officialStash.copy() : null;

        QuestStage lastStage = def.getStage(prog.getStageIndex());
        if (lastStage != null) {
            for (QuestObjective obj : lastStage.getObjectives()) {
                if (obj.getType() == ObjectiveType.COLLECT_ITEM && obj.isConsume()) {
                    if (packCopy == null || !consumeFromGrid(packCopy, obj.getTargetId(), obj.getRequiredCount(), obj.getRequireStudied())) {
                        return new TurnInResult(TurnInStatus.MISSING_ITEMS, 0);
                    }
                }
            }
        }

        int overflowCount = 0;
        QuestRewards rewards = def.getRewards();
        if (itemCatalog != null && !rewards.getItems().isEmpty()) {
            for (QuestRewards.RewardItem ri : rewards.getItems()) {
                ItemSpec spec = itemCatalog.get(ri.getItemId());
                if (spec == null) {
                    continue;
                }
                ItemState st = ItemState.NEW.normalizedFor(spec);
                if (spec.isArtifact() && Boolean.TRUE.equals(ri.getStudied())) {
                    st = st.withStudied(ri.getEfficiency());
                }
                int left = packCopy != null ? packCopy.add(spec, ri.getCount(), st) : ri.getCount();
                if (left > 0) {
                    if (stashCopy == null) {
                        return new TurnInResult(TurnInStatus.BLOCKED_NO_SPACE, 0);
                    }
                    int stashLeft = stashCopy.add(spec, left, st);
                    if (stashLeft > 0) {
                        return new TurnInResult(TurnInStatus.BLOCKED_NO_SPACE, 0);
                    }
                    overflowCount += left;
                }
            }
        }

        if (inv != null && packCopy != null) {
            inv.getGrid().replaceAllFrom(packCopy);
        }
        if (officialStash != null && stashCopy != null && overflowCount > 0) {
            officialStash.replaceAllFrom(stashCopy);
        }
        if (balance != null && rewards.getMoney() > 0L) {
            balance.add(rewards.getMoney());
        }
        for (String f : rewards.getSetFlags()) {
            data.setFlag(f);
        }
        for (String f : rewards.getClearFlags()) {
            data.clearFlag(f);
        }
        data.removeActive(def.getId());
        data.markCompleted(def.getId(), nowEpochSec);
        data.ensureValidTracked(QuestCatalog.current());
        return new TurnInResult(
                overflowCount > 0 ? TurnInStatus.OK_STASH_OVERFLOW : TurnInStatus.OK_PACK,
                overflowCount
        );
    }

    public static boolean evaluateCondition(DialogCondition c, String npcProfileId,
                                            PlayerQuestData data, PlayerInventory inv,
                                            MoneyBalance balance, QuestCatalog catalog,
                                            boolean isNight, long nowEpochSec) {
        if (c == null) {
            return true;
        }
        if (data == null) {
            return false;
        }
        for (String f : c.getRequiredFlags()) {
            if (!data.hasFlag(f)) {
                return false;
            }
        }
        for (String f : c.getForbiddenFlags()) {
            if (data.hasFlag(f)) {
                return false;
            }
        }
        for (String q : c.getRequiredCompletedQuests()) {
            if (!data.isCompleted(q)) {
                return false;
            }
        }
        for (String q : c.getNotCompletedQuests()) {
            if (data.isCompleted(q)) {
                return false;
            }
        }
        for (String q : c.getRequiredActiveQuests()) {
            if (!data.isActive(q)) {
                return false;
            }
        }
        for (String q : c.getNotActiveQuests()) {
            if (data.isActive(q)) {
                return false;
            }
        }
        if (!c.getCanStartQuestId().isEmpty()) {
            QuestDefinition q = catalog == null ? null : catalog.quest(c.getCanStartQuestId());
            if (!canStartQuest(q, data, nowEpochSec)) {
                return false;
            }
        }
        if (!c.getReadyTurnInQuestId().isEmpty()) {
            QuestDefinition q = catalog == null ? null : catalog.quest(c.getReadyTurnInQuestId());
            if (!isReadyToTurnIn(q, data, inv, isNight)) {
                return false;
            }
        }
        if (!c.getActiveQuestId().isEmpty()) {
            QuestProgress prog = data.getActive(c.getActiveQuestId());
            if (prog == null) {
                return false;
            }
            if (c.getActiveStageIndex() != null && prog.getStageIndex() != c.getActiveStageIndex().intValue()) {
                return false;
            }
        }
        if (!c.getTalkStepQuestId().isEmpty()) {
            QuestDefinition q = catalog == null ? null : catalog.quest(c.getTalkStepQuestId());
            QuestProgress prog = data.getActive(c.getTalkStepQuestId());
            if (q == null || prog == null) {
                return false;
            }
            QuestStage st = q.getStage(prog.getStageIndex());
            if (st == null || findMatchingTalkIndex(st, prog, npcProfileId) < 0) {
                return false;
            }
        }
        if (!c.getHasItemId().isEmpty()) {
            if (countMatchingItems(inv, c.getHasItemId(), c.getHasItemStudied()) < c.getHasItemCount()) {
                return false;
            }
        }
        if (c.getMinMoney() > 0L) {
            if (balance == null || balance.getBalance() < c.getMinMoney()) {
                return false;
            }
        }
        if (!c.getTimeOfDay().matches(isNight)) {
            return false;
        }
        return true;
    }

    /**
     * Выбирает стартовый узел диалога по списку условных правил входа (сверху вниз).
     * Если ни одно правило не совпало или его целевой узел отсутствует — возвращает {@link DialogTree#getRootNodeId()}.
     */
    public static String resolveEntryNodeId(DialogTree tree, String npcProfileId,
                                            PlayerQuestData data, PlayerInventory inv,
                                            MoneyBalance balance, QuestCatalog catalog,
                                            boolean isNight, long nowEpochSec) {
        if (tree == null) {
            return "";
        }
        for (DialogEntryRule rule : tree.getEntryRules()) {
            if (rule == null || rule.getTargetNodeId().isEmpty()) {
                continue;
            }
            if (!tree.getNodes().containsKey(rule.getTargetNodeId())) {
                continue;
            }
            if (evaluateCondition(rule.getCondition(), npcProfileId, data, inv, balance, catalog, isNight, nowEpochSec)) {
                return rule.getTargetNodeId();
            }
        }
        return tree.getRootNodeId();
    }

    private static int findMatchingTalkIndex(QuestStage stage, QuestProgress prog, String npcProfileId) {
        List<QuestObjective> objs = stage.getObjectives();
        for (int i = 0; i < objs.size(); i++) {
            QuestObjective obj = objs.get(i);
            if (obj.getType() != ObjectiveType.TALK_NPC) {
                continue;
            }
            if (prog.getCount(i) >= obj.getRequiredCount()) {
                continue;
            }
            String target = obj.getTargetId();
            if (target.isEmpty() || "*".equals(target) || target.equals(npcProfileId)) {
                return i;
            }
        }
        return -1;
    }

    public static DialogView buildDialogView(DialogTree tree, String nodeId, String fallbackGreeting,
                                             String npcProfileId, PlayerQuestData data,
                                             PlayerInventory inv, MoneyBalance balance,
                                             QuestCatalog catalog, boolean isNight, long nowEpochSec) {
        if (tree == null) {
            return new DialogView("", fallbackGreeting, true, Collections.<DialogChoiceView>emptyList());
        }
        String resolvedId = (nodeId == null || nodeId.trim().isEmpty())
                ? resolveEntryNodeId(tree, npcProfileId, data, inv, balance, catalog, isNight, nowEpochSec)
                : nodeId;
        DialogNode node = tree.getNode(resolvedId);
        if (node == null) {
            return new DialogView("", fallbackGreeting, true, Collections.<DialogChoiceView>emptyList());
        }
        String text = node.getText().isEmpty() ? fallbackGreeting : node.getText();
        List<DialogChoiceView> visible = new ArrayList<>();
        for (DialogChoice ch : node.getChoices()) {
            if (!evaluateCondition(ch.getCondition(), npcProfileId, data, inv, balance, catalog, isNight, nowEpochSec)) {
                continue;
            }
            DialogHighlight hl = resolveHighlight(ch, catalog);
            String tag = resolveTag(ch, hl, catalog);
            visible.add(new DialogChoiceView(ch.getId(), ch.getText(), tag, hl));
        }
        return new DialogView(node.getId(), text, node.isShowServiceButtons(), visible);
    }

    private static DialogHighlight resolveHighlight(DialogChoice ch, QuestCatalog catalog) {
        if (ch.getHighlight() != DialogHighlight.NONE) {
            return ch.getHighlight();
        }
        if (catalog == null) {
            return DialogHighlight.NONE;
        }
        DialogEffect e = ch.getEffect();
        String qId = !e.getCompleteQuestId().isEmpty() ? e.getCompleteQuestId()
                : !e.getStartQuestId().isEmpty() ? e.getStartQuestId()
                : !e.getAdvanceTalkQuestId().isEmpty() ? e.getAdvanceTalkQuestId() : "";
        if (!qId.isEmpty()) {
            QuestDefinition def = catalog.quest(qId);
            if (def != null) {
                return DialogHighlight.fromCategory(def.getCategory());
            }
        }
        return DialogHighlight.NONE;
    }

    private static String resolveTag(DialogChoice ch, DialogHighlight hl, QuestCatalog catalog) {
        if (!ch.getTag().isEmpty()) {
            return ch.getTag();
        }
        DialogEffect e = ch.getEffect();
        if (!e.getCompleteQuestId().isEmpty()) {
            return "[Сдать]";
        }
        if (!e.getStartQuestId().isEmpty()) {
            return hl == DialogHighlight.MAIN_QUEST ? "[Сюжет]" : "[Задание]";
        }
        if (!e.getAdvanceTalkQuestId().isEmpty()) {
            return hl == DialogHighlight.MAIN_QUEST ? "[Сюжет]" : "[Разговор]";
        }
        return "";
    }

    public static ChoiceOutcome selectChoice(DialogTree tree, String nodeId, String choiceId, String npcProfileId,
                                             PlayerQuestData data, PlayerInventory inv, InventoryGrid officialStash,
                                             MoneyBalance balance, QuestCatalog catalog, ItemCatalog itemCatalog,
                                             boolean isNight, long nowEpochSec) {
        if (tree == null) {
            return new ChoiceOutcome(false, "", "", "Диалог не найден", true, null);
        }
        DialogNode node = tree.getNode(nodeId);
        if (node == null) {
            return new ChoiceOutcome(false, "", "", "Реплика не найдена", true, null);
        }
        DialogChoice chosen = null;
        for (DialogChoice ch : node.getChoices()) {
            if (ch.getId().equals(choiceId)) {
                chosen = ch;
                break;
            }
        }
        if (chosen == null || !evaluateCondition(chosen.getCondition(), npcProfileId, data, inv, balance, catalog, isNight, nowEpochSec)) {
            return new ChoiceOutcome(false, node.getId(), "", "Этот ответ сейчас недоступен", true, null);
        }

        DialogEffect e = chosen.getEffect();
        List<QuestNotification> notes = new ArrayList<>();
        StringBuilder noticeBuf = new StringBuilder();

        // 1. Проверка и списание денег / предметов, требуемых самим эффектом (до сдачи квеста)
        if (e.getTakeMoney() > 0L && (balance == null || balance.getBalance() < e.getTakeMoney())) {
            return new ChoiceOutcome(false, node.getId(), "", "Недостаточно средств", true, null);
        }
        if (!e.getTakeItemId().isEmpty() && e.getTakeItemCount() > 0) {
            if (countMatchingItems(inv, e.getTakeItemId(), e.getTakeItemStudied()) < e.getTakeItemCount()) {
                return new ChoiceOutcome(false, node.getId(), "", "Не хватает нужного предмета", true, null);
            }
        }

        // 2. Сдача квеста с проверкой рюкзака и схрона до любых изменений флагов/денег эффекта
        if (!e.getCompleteQuestId().isEmpty()) {
            QuestDefinition def = catalog == null ? null : catalog.quest(e.getCompleteQuestId());
            TurnInResult res = turnInQuest(def, data, inv, officialStash, balance, itemCatalog, isNight, nowEpochSec);
            if (!res.isOk()) {
                String err;
                switch (res.getStatus()) {
                    case BLOCKED_NO_SPACE:
                        err = "Не хватает места даже в официальном схроне (лимит 450 кг) — освободите место";
                        break;
                    case NIGHT_REQUIRED:
                        err = "Это задание можно завершить только ночью";
                        break;
                    case MISSING_ITEMS:
                        err = "Не хватает нужных предметов для сдачи";
                        break;
                    default:
                        err = "Условия задания ещё не выполнены";
                        break;
                }
                return new ChoiceOutcome(false, node.getId(), "", err, true, null);
            }
            if (def != null) {
                String msg = "Задание выполнено: " + def.getTitle();
                if (res.getStatus() == TurnInStatus.OK_STASH_OVERFLOW) {
                    msg += " (часть награды отправлена в схрон)";
                }
                appendNotice(noticeBuf, msg);
                notes.add(new QuestNotification(
                        QuestNotification.Kind.COMPLETED, def.getId(), def.getTitle(),
                        def.getCategory(), msg, res.getStatus() == TurnInStatus.OK_STASH_OVERFLOW
                ));
            }
        }

        if (e.getTakeMoney() > 0L && balance != null) {
            balance.spend(e.getTakeMoney());
        }
        if (!e.getTakeItemId().isEmpty() && e.getTakeItemCount() > 0 && inv != null) {
            consumeFromGrid(inv.getGrid(), e.getTakeItemId(), e.getTakeItemCount(), e.getTakeItemStudied());
        }
        if (e.getGiveMoney() > 0L && balance != null) {
            balance.add(e.getGiveMoney());
        }
        if (!e.getGiveItemId().isEmpty() && e.getGiveItemCount() > 0 && itemCatalog != null) {
            ItemSpec spec = itemCatalog.get(e.getGiveItemId());
            if (spec != null) {
                ItemState st = ItemState.NEW.normalizedFor(spec);
                int left = inv != null ? inv.getGrid().add(spec, e.getGiveItemCount(), st) : e.getGiveItemCount();
                if (left > 0 && officialStash != null) {
                    officialStash.add(spec, left, st);
                }
            }
        }
        for (String f : e.getSetFlags()) {
            data.setFlag(f);
        }
        for (String f : e.getClearFlags()) {
            data.clearFlag(f);
        }

        // 3. Продвижение TALK_NPC-цели
        if (!e.getAdvanceTalkQuestId().isEmpty() && catalog != null) {
            QuestDefinition q = catalog.quest(e.getAdvanceTalkQuestId());
            QuestProgress prog = data.getActive(e.getAdvanceTalkQuestId());
            if (q != null && prog != null) {
                QuestStage st = q.getStage(prog.getStageIndex());
                if (st != null) {
                    int idx = findMatchingTalkIndex(st, prog, npcProfileId);
                    if (idx >= 0) {
                        prog.setCount(idx, st.getObjectives().get(idx).getRequiredCount());
                        checkStageAdvance(q, prog, data, inv, notes, nowEpochSec);
                    }
                }
            }
        }

        // 4. Выдача нового квеста
        if (!e.getStartQuestId().isEmpty() && catalog != null) {
            QuestDefinition q = catalog.quest(e.getStartQuestId());
            if (canStartQuest(q, data, nowEpochSec)) {
                startQuest(q, data, nowEpochSec);
                appendNotice(noticeBuf, "Новое задание: " + q.getTitle());
                notes.add(new QuestNotification(
                        QuestNotification.Kind.STARTED, q.getId(), q.getTitle(),
                        q.getCategory(), q.getStage(0).getTitle(), false
                ));
            }
        }

        String next = e.getNextNodeId().isEmpty()
                ? resolveEntryNodeId(tree, npcProfileId, data, inv, balance, catalog, isNight, nowEpochSec)
                : e.getNextNodeId();
        return new ChoiceOutcome(true, next, e.getServiceAction(), e.getPlaySceneId(), noticeBuf.toString(), false, notes);
    }

    private static void appendNotice(StringBuilder sb, String part) {
        if (part == null || part.isEmpty()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(" · ");
        }
        sb.append(part);
    }

    /**
     * Тик квестов (раз в секунду на сервере): проверяет таймеры, посещение зон и замеры аномалий.
     */
    public static List<QuestNotification> onTick(PlayerQuestData data, PlayerInventory inv, QuestCatalog catalog,
                                                 Map<String, AreaPoint> overrides, int dimension,
                                                 double x, double y, double z, boolean isNight,
                                                 int dtSeconds, long nowEpochSec) {
        List<QuestNotification> notes = new ArrayList<>();
        if (data == null || catalog == null || dtSeconds <= 0) {
            return notes;
        }
        List<String> ids = new ArrayList<>(data.getActive().keySet());
        for (String qId : ids) {
            QuestDefinition def = catalog.quest(qId);
            QuestProgress prog = data.getActive(qId);
            if (def == null || prog == null) {
                continue;
            }
            if (prog.getStageDeadlineEpochSec() > 0L && nowEpochSec >= prog.getStageDeadlineEpochSec()) {
                failQuest(def, data, "Время на выполнение вышло", notes);
                continue;
            }
            QuestStage stage = def.getStage(prog.getStageIndex());
            if (stage == null) {
                continue;
            }
            prog.ensureSize(stage.getObjectives().size());
            QuestConstraints c = def.effectiveConstraints(prog.getStageIndex());
            if (c.isNightOnly() && !isNight) {
                continue;
            }
            boolean changed = false;
            List<QuestObjective> objs = stage.getObjectives();
            for (int i = 0; i < objs.size(); i++) {
                QuestObjective obj = objs.get(i);
                if (obj.getType() == ObjectiveType.VISIT_AREA) {
                    if (prog.getCount(i) >= obj.getRequiredCount()) {
                        continue;
                    }
                    AreaPoint area = resolveArea(def.getId(), prog.getStageIndex(), i, obj, overrides);
                    if (area != null && area.contains(dimension, x, y, z)) {
                        prog.setCount(i, obj.getRequiredCount());
                        changed = true;
                        notes.add(new QuestNotification(
                                QuestNotification.Kind.OBJECTIVE_UPDATED, def.getId(), def.getTitle(),
                                def.getCategory(), obj.getDescription(), false
                        ));
                    }
                } else if (obj.getType() == ObjectiveType.MEASURE_ANOMALY) {
                    boolean needTime = prog.getCount(i) < obj.getRequiredCount();
                    if (!needTime) {
                        continue;
                    }
                    AreaPoint area = resolveArea(def.getId(), prog.getStageIndex(), i, obj, overrides);
                    if (area == null || !area.contains(dimension, x, y, z)) {
                        continue;
                    }
                    if (!hasItemInPackOrLoadout(inv, obj.getRequiredItemId())) {
                        continue;
                    }
                    prog.incrementCount(i, dtSeconds, obj.getRequiredCount());
                    changed = true;
                    if (isObjectiveSatisfied(obj, prog, i, inv)) {
                        notes.add(new QuestNotification(
                                QuestNotification.Kind.OBJECTIVE_UPDATED, def.getId(), def.getTitle(),
                                def.getCategory(), "Замер завершён: " + obj.getDescription(), false
                        ));
                    }
                }
            }
            if (changed) {
                checkStageAdvance(def, prog, data, inv, notes, nowEpochSec);
            }
        }
        return notes;
    }

    /** Брошенный болт попал/сработал в точке (x, y, z): засчитывается в целях MEASURE_ANOMALY с requireBolt=true. */
    public static List<QuestNotification> onBoltTriggered(PlayerQuestData data, PlayerInventory inv, QuestCatalog catalog,
                                                          Map<String, AreaPoint> overrides, int dimension,
                                                          double x, double y, double z, boolean isNight, long nowEpochSec) {
        List<QuestNotification> notes = new ArrayList<>();
        if (data == null || catalog == null) {
            return notes;
        }
        List<String> ids = new ArrayList<>(data.getActive().keySet());
        for (String qId : ids) {
            QuestDefinition def = catalog.quest(qId);
            QuestProgress prog = data.getActive(qId);
            if (def == null || prog == null) {
                continue;
            }
            QuestStage stage = def.getStage(prog.getStageIndex());
            if (stage == null) {
                continue;
            }
            QuestConstraints c = def.effectiveConstraints(prog.getStageIndex());
            if (c.isNightOnly() && !isNight) {
                continue;
            }
            boolean changed = false;
            List<QuestObjective> objs = stage.getObjectives();
            for (int i = 0; i < objs.size(); i++) {
                QuestObjective obj = objs.get(i);
                if (obj.getType() != ObjectiveType.MEASURE_ANOMALY || !obj.isRequireBolt() || prog.getFlag(i)) {
                    continue;
                }
                AreaPoint area = resolveArea(def.getId(), prog.getStageIndex(), i, obj, overrides);
                if (area != null && area.contains(dimension, x, y, z)) {
                    prog.setFlag(i, true);
                    changed = true;
                    notes.add(new QuestNotification(
                            QuestNotification.Kind.OBJECTIVE_UPDATED, def.getId(), def.getTitle(),
                            def.getCategory(), "Аномалия проверена болтом", false
                    ));
                }
            }
            if (changed) {
                checkStageAdvance(def, prog, data, inv, notes, nowEpochSec);
            }
        }
        return notes;
    }

    public static List<QuestNotification> onArtifactStudied(PlayerQuestData data, PlayerInventory inv, QuestCatalog catalog,
                                                            String artifactId, long nowEpochSec) {
        return incrementCounterObjectives(data, inv, catalog, ObjectiveType.STUDY_ARTIFACT, artifactId, 1, nowEpochSec);
    }

    public static List<QuestNotification> onItemCrafted(PlayerQuestData data, PlayerInventory inv, QuestCatalog catalog,
                                                        String itemId, int count, long nowEpochSec) {
        return incrementCounterObjectives(data, inv, catalog, ObjectiveType.CRAFT_ITEM, itemId, Math.max(1, count), nowEpochSec);
    }

    public static List<QuestNotification> onEntityKilled(PlayerQuestData data, PlayerInventory inv, QuestCatalog catalog,
                                                         String entityId, long nowEpochSec) {
        return incrementCounterObjectives(data, inv, catalog, ObjectiveType.KILL_ENTITY, entityId, 1, nowEpochSec);
    }

    private static List<QuestNotification> incrementCounterObjectives(PlayerQuestData data, PlayerInventory inv,
                                                                      QuestCatalog catalog, ObjectiveType type,
                                                                      String targetId, int amount, long nowEpochSec) {
        List<QuestNotification> notes = new ArrayList<>();
        if (data == null || catalog == null || amount <= 0) {
            return notes;
        }
        String normTarget = targetId == null ? "" : targetId.trim();
        List<String> ids = new ArrayList<>(data.getActive().keySet());
        for (String qId : ids) {
            QuestDefinition def = catalog.quest(qId);
            QuestProgress prog = data.getActive(qId);
            if (def == null || prog == null) {
                continue;
            }
            QuestStage stage = def.getStage(prog.getStageIndex());
            if (stage == null) {
                continue;
            }
            boolean changed = false;
            List<QuestObjective> objs = stage.getObjectives();
            for (int i = 0; i < objs.size(); i++) {
                QuestObjective obj = objs.get(i);
                if (obj.getType() != type || prog.getCount(i) >= obj.getRequiredCount()) {
                    continue;
                }
                String want = obj.getTargetId();
                if (want.isEmpty() || "*".equals(want) || want.equals(normTarget)) {
                    prog.incrementCount(i, amount, obj.getRequiredCount());
                    changed = true;
                }
            }
            if (changed) {
                checkStageAdvance(def, prog, data, inv, notes, nowEpochSec);
            }
        }
        return notes;
    }

    public static List<QuestNotification> onEmissionWaveStarted(PlayerQuestData data, QuestCatalog catalog) {
        List<QuestNotification> notes = new ArrayList<>();
        if (data == null || catalog == null) {
            return notes;
        }
        List<String> ids = new ArrayList<>(data.getActive().keySet());
        for (String qId : ids) {
            QuestDefinition def = catalog.quest(qId);
            QuestProgress prog = data.getActive(qId);
            if (def != null && prog != null && def.effectiveConstraints(prog.getStageIndex()).isBeforeEmissionWave()) {
                failQuest(def, data, "Начался выброс", notes);
            }
        }
        return notes;
    }

    public static List<QuestNotification> onPlayerDeath(PlayerQuestData data, QuestCatalog catalog) {
        List<QuestNotification> notes = new ArrayList<>();
        if (data == null || catalog == null) {
            return notes;
        }
        List<String> ids = new ArrayList<>(data.getActive().keySet());
        for (String qId : ids) {
            QuestDefinition def = catalog.quest(qId);
            QuestProgress prog = data.getActive(qId);
            if (def != null && prog != null && def.effectiveConstraints(prog.getStageIndex()).isNoDeath()) {
                failQuest(def, data, "Игрок погиб", notes);
            }
        }
        return notes;
    }

    private static void checkStageAdvance(QuestDefinition def, QuestProgress prog, PlayerQuestData data,
                                          PlayerInventory inv, List<QuestNotification> notes, long nowEpochSec) {
        if (!isStageReady(def, prog, inv)) {
            return;
        }
        int nextStage = prog.getStageIndex() + 1;
        if (nextStage < def.getStages().size()) {
            QuestStage st = def.getStage(nextStage);
            long deadline = computeDeadline(def.effectiveConstraints(nextStage), nowEpochSec);
            prog.setStageIndex(nextStage, st.getObjectives().size(), deadline);
            notes.add(new QuestNotification(
                    QuestNotification.Kind.STAGE_ADVANCED, def.getId(), def.getTitle(),
                    def.getCategory(), st.getTitle(), false
            ));
        } else {
            notes.add(new QuestNotification(
                    QuestNotification.Kind.READY_TO_TURN_IN, def.getId(), def.getTitle(),
                    def.getCategory(), "Вернитесь к NPC за наградой", false
            ));
        }
    }

    private static void failQuest(QuestDefinition def, PlayerQuestData data, String reason, List<QuestNotification> notes) {
        data.removeActive(def.getId());
        data.ensureValidTracked(QuestCatalog.current());
        notes.add(new QuestNotification(
                QuestNotification.Kind.FAILED, def.getId(), def.getTitle(),
                def.getCategory(), reason, false
        ));
    }
}
