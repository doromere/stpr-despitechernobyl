package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCategory;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Вкладка 2 визуального редактора: граф квестов, стадий, целей, ограничений, координат и наград.
 */
public final class QuestGraphPane {

    private enum SubTab {
        QUEST,
        STAGE,
        REWARDS
    }

    private static final int LIST_X0 = 56, LIST_X1 = 314, LIST_Y0 = 176, LIST_Y1 = 986, LIST_ROW = 46;
    private static final int[] BTN_ADD_QUEST = {56, 132, 180, 166};
    private static final int[] BTN_DEL_QUEST = {188, 132, 314, 166};

    private static final int GX0 = 326, GX1 = 1346, GY0 = 176, GY1 = 986;
    private static final int[] BTN_ADD_STAGE = {326, 132, 438, 166};
    private static final int[] BTN_OPEN_DLG = {446, 132, 594, 166};
    private static final int[] BTN_RESET_VIEW = {602, 132, 728, 166};

    private static final int IX0 = 1358, IX1 = 1864, IY0 = 176, IY1 = 986;
    private static final int[] STAB_QUEST = {1358, 132, 1522, 166};
    private static final int[] STAB_STAGE = {1528, 132, 1692, 166};
    private static final int[] STAB_REW = {1698, 132, 1864, 166};

    private String selectedQuestId = "";
    private int selectedStageIdx = 0;
    private int selectedObjIdx = 0;
    private SubTab subTab = SubTab.QUEST;
    private int listScroll = 0;
    private double panX = -20.0, panY = -20.0, zoom = 0.9;

    private int dragStageIdx = -1;
    private boolean panning = false;
    private double lastDragDx, lastDragDy;

    public String getSelectedQuestId() {
        return selectedQuestId;
    }

    public void selectQuest(QuestDraftModel draft, String id) {
        this.selectedQuestId = id == null ? "" : id;
        this.selectedStageIdx = 0;
        this.selectedObjIdx = 0;
        ensureValid(draft);
    }

    private QuestDraftModel.DraftQuest ensureValid(QuestDraftModel draft) {
        QuestDraftModel.DraftQuest q = draft.findQuest(selectedQuestId);
        if (q == null && !draft.quests.isEmpty()) {
            q = draft.quests.get(0);
            selectedQuestId = q.id;
        }
        if (q != null) {
            if (selectedStageIdx < 0 || selectedStageIdx >= q.stages.size()) {
                selectedStageIdx = Math.max(0, q.stages.size() - 1);
            }
            if (!q.stages.isEmpty()) {
                QuestDraftModel.DraftStage st = q.stages.get(selectedStageIdx);
                if (selectedObjIdx < 0 || selectedObjIdx >= st.objectives.size()) {
                    selectedObjIdx = st.objectives.isEmpty() ? -1 : 0;
                }
            }
        }
        return q;
    }

    private int stagePosX(QuestDraftModel.DraftStage st, int idx) {
        return (st.uiX == 0 && st.uiY == 0) ? (330 + idx * 300) : st.uiX;
    }

    private int stagePosY(QuestDraftModel.DraftStage st) {
        return (st.uiX == 0 && st.uiY == 0) ? 100 : st.uiY;
    }

    private int stageHeight(QuestDraftModel.DraftStage st) {
        return 72 + Math.max(1, st.objectives.size()) * 32;
    }

    public void draw(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        QuestDraftModel.DraftQuest q = ensureValid(draft);

        gui.btn(BTN_ADD_QUEST, "+ Квест", gui.hit(dmx, dmy, BTN_ADD_QUEST));
        gui.btn(BTN_DEL_QUEST, "- Удалить", !draft.quests.isEmpty() && gui.hit(dmx, dmy, BTN_DEL_QUEST));
        drawQuestList(gui, draft, dmx, dmy);

        gui.btn(BTN_ADD_STAGE, "+ Этап", q != null && gui.hit(dmx, dmy, BTN_ADD_STAGE));
        gui.btn(BTN_OPEN_DLG, "К диалогам", q != null && gui.hit(dmx, dmy, BTN_OPEN_DLG));
        gui.btn(BTN_RESET_VIEW, "Сброс вида", gui.hit(dmx, dmy, BTN_RESET_VIEW));
        gui.textMid("Масштаб: " + Math.round(zoom * 100.0) + "%", 744, 149, 12.0F, 0xFF8A909B, 0.0F, false, 300);

        drawGraphCanvas(gui, q, dmx, dmy);

        drawSubTab(gui, STAB_QUEST, "Квест", subTab == SubTab.QUEST, dmx, dmy);
        drawSubTab(gui, STAB_STAGE, "Этап и цели", subTab == SubTab.STAGE, dmx, dmy);
        drawSubTab(gui, STAB_REW, "Награда", subTab == SubTab.REWARDS, dmx, dmy);
        drawInspector(gui, draft, q, dmx, dmy);
    }

    private void drawSubTab(GuiQuestEditor gui, int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = gui.hit(dmx, dmy, r);
        gui.box(r[0], r[1], r[2], r[3], active ? 0xFFE8B84A : (hov ? 0xFF282C34 : 0xFF1F2229),
                active ? 0xFFE8B84A : 0xFF343842);
        gui.textCenter(label, (r[0] + r[2]) / 2.0F, r[1] + 10, 12.5F, active ? 0xFF111111 : 0xFFEAEAEA, 0.1F, true, r[2] - r[0] - 8);
    }

    private void drawQuestList(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        gui.box(LIST_X0, LIST_Y0, LIST_X1, LIST_Y1, 0xFF131418, 0xFF2B2E36);
        int visible = (LIST_Y1 - LIST_Y0) / LIST_ROW;
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, draft.quests.size() - visible)));
        PlayerQuestData pData = ClientQuestState.getData();

        gui.scissor(LIST_X0 + 2, LIST_Y0 + 2, LIST_X1 - 2, LIST_Y1 - 2);
        for (int i = listScroll; i < Math.min(draft.quests.size(), listScroll + visible); i++) {
            QuestDraftModel.DraftQuest dq = draft.quests.get(i);
            int y0 = LIST_Y0 + 4 + (i - listScroll) * LIST_ROW;
            boolean sel = dq.id.equals(selectedQuestId);
            boolean hov = dmx >= LIST_X0 + 4 && dmx < LIST_X1 - 4 && dmy >= y0 && dmy < y0 + LIST_ROW - 4;
            int catColor = dq.category == QuestCategory.MAIN ? 0xFFE8B84A : 0xFFEAEAEA;
            gui.box(LIST_X0 + 4, y0, LIST_X1 - 4, y0 + LIST_ROW - 4, sel ? 0xFF2B303A : (hov ? 0xFF23262E : 0xFF1B1D22),
                    sel ? catColor : 0xFF2E323B);
            gui.rect(LIST_X0 + 4, y0 + 2, LIST_X0 + 7, y0 + LIST_ROW - 6, catColor);
            String mark = pData.isActive(dq.id) ? "* " : (pData.isCompleted(dq.id) ? "[+] " : "");
            gui.textMid(mark + dq.title, LIST_X0 + 14, y0 + 14, 12.5F, catColor, 0.0F, true, 224);
            gui.textMid(dq.id + " · эт." + dq.stages.size(), LIST_X0 + 14, y0 + 30, 10.5F, 0xFF7D838E, 0.0F, false, 224);
        }
        gui.endScissor();
    }

    private void drawGraphCanvas(GuiQuestEditor gui, QuestDraftModel.DraftQuest q, double dmx, double dmy) {
        gui.box(GX0, GY0, GX1, GY1, 0xFF0E1013, 0xFF2B2E36);
        gui.scissor(GX0 + 2, GY0 + 2, GX1 - 2, GY1 - 2);

        double step = 64.0 * zoom;
        if (step >= 16.0) {
            double startX = GX0 + ((-panX * zoom) % step);
            double startY = GY0 + ((-panY * zoom) % step);
            for (double x = startX; x < GX1; x += step) {
                gui.rect((int) x, GY0, (int) x + 1, GY1, 0xFF15181E);
            }
            for (double y = startY; y < GY1; y += step) {
                gui.rect(GX0, (int) y, GX1, (int) y + 1, 0xFF15181E);
            }
        }

        if (q == null) {
            gui.textCenter("Нажмите [+ Квест] слева, чтобы создать задание", (GX0 + GX1) / 2.0F, (GY0 + GY1) / 2.0F - 10, 15.0F, 0xFF7D838E, 0.0F, false, 600);
            gui.endScissor();
            return;
        }

        // Карточка условий выдачи (слева в схеме)
        int openX = sx(40), openY = sy(120), openW = sw(230), openH = sh(240);
        int catCol = q.category == QuestCategory.MAIN ? 0xFFE8B84A : 0xFFEAEAEA;
        gui.box(openX, openY, openX + openW, openY + openH, 0xFF181A20, catCol);
        gui.rect(openX, openY, openX + openW, openY + Math.max(16, sh(28)), 0xFF242830);
        gui.textMid("Открытие квеста", openX + 8, openY + sh(14), 12.0F * zf(), catCol, 0.0F, true, openW - 16);
        int oy = openY + sh(38);
        gui.text("Тип: " + q.category.getLabel(), openX + 8, oy, 11.0F * zf(), 0xFFEAEAEA, 0.0F, false, openW - 16);
        oy += sh(18);
        gui.text("Повтор: " + (q.repeatable ? (q.cooldownSeconds + "с") : "нет"), openX + 8, oy, 11.0F * zf(), 0xFF9EA4B0, 0.0F, false, openW - 16);
        oy += sh(18);
        if (!q.requiredCompleted.isEmpty()) {
            gui.text("Нужен квест: " + QuestDraftModel.joinCsv(q.requiredCompleted), openX + 8, oy, 10.5F * zf(), 0xFF7FB77E, 0.0F, false, openW - 16);
            oy += sh(18);
        }
        if (!q.requiredFlags.isEmpty()) {
            gui.text("Нужны флаги: " + QuestDraftModel.joinCsv(q.requiredFlags), openX + 8, oy, 10.5F * zf(), 0xFF7FB77E, 0.0F, false, openW - 16);
            oy += sh(18);
        }
        if (!q.forbiddenFlags.isEmpty()) {
            gui.text("Запр. флаги: " + QuestDraftModel.joinCsv(q.forbiddenFlags), openX + 8, oy, 10.5F * zf(), 0xFFE5645A, 0.0F, false, openW - 16);
        }

        PlayerQuestData pData = ClientQuestState.getData();
        QuestProgress activeProg = pData.getActive(q.id);
        QuestDefinition builtDef = q.toCore();

        // Стрелка от открытия к первому этапу
        int prevOutX = openX + openW;
        int prevOutY = openY + openH / 2;

        for (int i = 0; i < q.stages.size(); i++) {
            QuestDraftModel.DraftStage st = q.stages.get(i);
            int wx = stagePosX(st, i);
            int wy = stagePosY(st);
            int wh = stageHeight(st);
            int cx = sx(wx), cy = sy(wy), cw = sw(260), ch = sh(wh);

            drawArrow(gui, prevOutX, prevOutY, cx, cy + ch / 2, 0xFF7AD3FF);
            prevOutX = cx + cw;
            prevOutY = cy + ch / 2;

            boolean isSel = i == selectedStageIdx;
            boolean isActiveStage = activeProg != null && activeProg.getStageIndex() == i;
            int border = isActiveStage ? 0xFF7FB77E : (isSel ? 0xFFE8B84A : 0xFF3E4450);
            gui.box(cx, cy, cx + cw, cy + ch, 0xFF191C22, border);
            gui.rect(cx, cy, cx + cw, cy + Math.max(16, sh(28)), isActiveStage ? 0xFF203324 : 0xFF232730);
            String title = "Этап " + i + ": " + (st.title.isEmpty() ? "без названия" : st.title);
            gui.textMid(title, cx + 8, cy + sh(14), 11.5F * zf(), isActiveStage ? 0xFF8CE08A : 0xFFFFFFFF, 0.0F, true, cw - 16);

            String cHint = "";
            if (st.nightOnly || q.nightOnly) cHint += "Ночь ";
            if (st.beforeEmissionWave || q.beforeEmissionWave) cHint += "ДоВыброса ";
            if (st.noDeath || q.noDeath) cHint += "БезСмерти ";
            if (st.timeLimitSeconds > 0 || q.timeLimitSeconds > 0) cHint += Math.max(st.timeLimitSeconds, q.timeLimitSeconds) + "с";
            if (!cHint.isEmpty()) {
                gui.text(cHint.trim(), cx + 8, cy + sh(34), 10.0F * zf(), 0xFFE5645A, 0.0F, false, cw - 16);
            } else {
                gui.text(st.description.isEmpty() ? "Без описания" : st.description, cx + 8, cy + sh(34), 10.0F * zf(), 0xFF8A909B, 0.0F, false, cw - 16);
            }

            int oy0 = cy + sh(56);
            for (int oi = 0; oi < st.objectives.size(); oi++) {
                QuestDraftModel.DraftObjective obj = st.objectives.get(oi);
                int ry0 = oy0 + oi * sh(32);
                int ry1 = ry0 + sh(28);
                boolean selObj = isSel && oi == selectedObjIdx;
                boolean doneObj = isActiveStage && oi < builtDef.getStage(i).getObjectives().size()
                        && QuestEngine.isObjectiveSatisfied(builtDef.getStage(i).getObjectives().get(oi), activeProg, oi, ClientInventoryState.get());
                gui.box(cx + 6, ry0, cx + cw - 6, ry1, selObj ? 0xFF2B303A : 0xFF14161B,
                        doneObj ? 0xFF7FB77E : (selObj ? 0xFFE8B84A : 0xFF2C313B));
                String oText = obj.type.name() + " · " + (obj.description.isEmpty() ? obj.targetId : obj.description);
                gui.textMid(oText, cx + 12, (ry0 + ry1) / 2.0F, 10.5F * zf(), doneObj ? 0xFF7FB77E : 0xFFEAEAEA, 0.0F, false, cw - 24);
            }
        }

        // Карточка наград и развязки
        int rwX = sx(330 + Math.max(1, q.stages.size()) * 300), rwY = sy(120), rwW = sw(240), rwH = sh(240);
        drawArrow(gui, prevOutX, prevOutY, rwX, rwY + rwH / 2, 0xFFE8B84A);
        gui.box(rwX, rwY, rwX + rwW, rwY + rwH, 0xFF181A20, 0xFFE8B84A);
        gui.rect(rwX, rwY, rwX + rwW, rwY + Math.max(16, sh(28)), 0xFF2C2618);
        gui.textMid("Награда и флаги", rwX + 8, rwY + sh(14), 12.0F * zf(), 0xFFE8B84A, 0.0F, true, rwW - 16);
        int rvy = rwY + sh(40);
        gui.text("Деньги: " + q.rewardMoney + " руб.", rwX + 8, rvy, 11.0F * zf(), 0xFFE8B84A, 0.0F, false, rwW - 16);
        rvy += sh(18);
        gui.text("Предметов: " + q.rewardItems.size(), rwX + 8, rvy, 11.0F * zf(), 0xFFEAEAEA, 0.0F, false, rwW - 16);
        rvy += sh(18);
        if (!q.rewardSetFlags.isEmpty()) {
            gui.text("+Флаги: " + QuestDraftModel.joinCsv(q.rewardSetFlags), rwX + 8, rvy, 10.5F * zf(), 0xFF7FB77E, 0.0F, false, rwW - 16);
        }

        gui.endScissor();
    }

    private void drawArrow(GuiQuestEditor gui, int x0, int y0, int x1, int y1, int color) {
        int midX = (x0 + x1) / 2;
        gui.lineSeg(x0, y0, midX, y0, 2.0F, color);
        gui.lineSeg(midX, y0, midX, y1, 2.0F, color);
        gui.lineSeg(midX, y1, x1, y1, 2.0F, color);
        gui.lineSeg(x1 - 7, y1 - 5, x1, y1, 2.0F, color);
        gui.lineSeg(x1 - 7, y1 + 5, x1, y1, 2.0F, color);
    }

    private void drawInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftQuest q, double dmx, double dmy) {
        gui.box(IX0, IY0, IX1, IY1, 0xFF15171C, 0xFF2B2E36);
        if (q == null) {
            gui.textCenter("Нет выбранного квеста", (IX0 + IX1) / 2.0F, IY0 + 80, 14.0F, 0xFF8A909B, 0.0F, false, 300);
            return;
        }
        if (subTab == SubTab.QUEST) {
            drawInspectorQuest(gui, draft, q, dmx, dmy);
        } else if (subTab == SubTab.STAGE) {
            drawInspectorStage(gui, draft, q, dmx, dmy);
        } else {
            drawInspectorRewards(gui, draft, q, dmx, dmy);
        }
    }

    private void drawInspectorQuest(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftQuest q, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        gui.drawField(new int[] {x0, 204, x0 + 230, 236}, "q_id", "ID квеста", q.id, gui.isFocused("q_id"));
        gui.btn(new int[] {x0 + 240, 204, x1, 236}, "Тип: " + q.category.getLabel(), gui.hit(dmx, dmy, new int[] {x0 + 240, 204, x1, 236}));

        gui.drawField(new int[] {x0, 260, x1, 292}, "q_title", "Название", q.title, gui.isFocused("q_title"));
        gui.drawMultiField(new int[] {x0, 316, x1, 412}, "Описание для журнала", q.description, gui.isFocused("q_desc"));
        gui.drawField(new int[] {x0, 436, x0 + 230, 468}, "q_giver", "Источник / NPC", q.giverName, gui.isFocused("q_giver"));
        gui.btn(new int[] {x0 + 240, 436, x1, 468}, q.repeatable ? ("Повтор: " + q.cooldownSeconds + "с") : "Одноразовый",
                gui.hit(dmx, dmy, new int[] {x0 + 240, 436, x1, 468}));

        if (q.repeatable) {
            gui.btn(new int[] {x0, 476, x0 + 110, 504}, "КД -60с", gui.hit(dmx, dmy, new int[] {x0, 476, x0 + 110, 504}));
            gui.btn(new int[] {x0 + 118, 476, x0 + 230, 504}, "КД +60с", gui.hit(dmx, dmy, new int[] {x0 + 118, 476, x0 + 230, 504}));
        }
        gui.btn(new int[] {x0 + 240, 476, x1, 504}, "Автосдача: " + (q.autoComplete ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0 + 240, 476, x1, 504}));

        gui.text("Глобальные ограничения квеста:", x0, 520, 11.5F, 0xFF8A909B, 0.0F, false, 400);
        gui.btn(new int[] {x0, 540, x0 + 150, 570}, "До выброса: " + (q.beforeEmissionWave ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0, 540, x0 + 150, 570}));
        gui.btn(new int[] {x0 + 158, 540, x0 + 308, 570}, "Ночью: " + (q.nightOnly ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0 + 158, 540, x0 + 308, 570}));
        gui.btn(new int[] {x0 + 316, 540, x1, 570}, "Без смерти: " + (q.noDeath ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0 + 316, 540, x1, 570}));

        gui.text("Таймер (сек): " + q.timeLimitSeconds, x0, 586, 12.0F, 0xFFEAEAEA, 0.0F, false, 200);
        gui.btn(new int[] {x0 + 200, 580, x0 + 264, 608}, "-60", gui.hit(dmx, dmy, new int[] {x0 + 200, 580, x0 + 264, 608}));
        gui.btn(new int[] {x0 + 272, 580, x0 + 336, 608}, "+60", gui.hit(dmx, dmy, new int[] {x0 + 272, 580, x0 + 336, 608}));
        gui.btn(new int[] {x0 + 344, 580, x1, 608}, "Сброс 0", gui.hit(dmx, dmy, new int[] {x0 + 344, 580, x1, 608}));

        gui.drawField(new int[] {x0, 636, x1 - 92, 668}, "q_req_q", "Нужные завершённые квесты (через ,)",
                QuestDraftModel.joinCsv(q.requiredCompleted), gui.isFocused("q_req_q"));
        gui.btn(new int[] {x1 - 84, 636, x1, 668}, "+ Квест", gui.hit(dmx, dmy, new int[] {x1 - 84, 636, x1, 668}));

        gui.drawField(new int[] {x0, 694, x1 - 92, 726}, "q_req_f", "Нужные флаги (через ,)",
                QuestDraftModel.joinCsv(q.requiredFlags), gui.isFocused("q_req_f"));
        gui.btn(new int[] {x1 - 84, 694, x1, 726}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 694, x1, 726}));

        gui.drawField(new int[] {x0, 752, x1 - 92, 784}, "q_forb_f", "Запрещённые флаги (развязки)",
                QuestDraftModel.joinCsv(q.forbiddenFlags), gui.isFocused("q_forb_f"));
        gui.btn(new int[] {x1 - 84, 752, x1, 784}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 752, x1, 784}));
    }

    private void drawInspectorStage(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftQuest q, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (q.stages.isEmpty()) {
            gui.btn(new int[] {x0, 210, x1, 246}, "+ Добавить первый этап", gui.hit(dmx, dmy, new int[] {x0, 210, x1, 246}));
            return;
        }
        QuestDraftModel.DraftStage st = q.stages.get(selectedStageIdx);
        gui.text("Этап " + selectedStageIdx + " из " + q.stages.size(), x0, 192, 13.5F, 0xFFE8B84A, 0.0F, true, 220);
        gui.btn(new int[] {x0 + 230, 186, x0 + 278, 214}, "<", gui.hit(dmx, dmy, new int[] {x0 + 230, 186, x0 + 278, 214}));
        gui.btn(new int[] {x0 + 284, 186, x0 + 332, 214}, ">", gui.hit(dmx, dmy, new int[] {x0 + 284, 186, x0 + 332, 214}));
        gui.btn(new int[] {x0 + 340, 186, x1, 214}, "Уд. этап", q.stages.size() > 1 && gui.hit(dmx, dmy, new int[] {x0 + 340, 186, x1, 214}));

        gui.drawField(new int[] {x0, 240, x1, 272}, "s_title", "Заголовок этапа", st.title, gui.isFocused("s_title"));
        gui.drawMultiField(new int[] {x0, 296, x1, 366}, "Пояснение этапа", st.description, gui.isFocused("s_desc"));

        gui.btn(new int[] {x0, 376, x0 + 150, 404}, "До выброса: " + (st.beforeEmissionWave ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0, 376, x0 + 150, 404}));
        gui.btn(new int[] {x0 + 158, 376, x0 + 308, 404}, "Ночь: " + (st.nightOnly ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0 + 158, 376, x0 + 308, 404}));
        gui.btn(new int[] {x0 + 316, 376, x1, 404}, "Без см.: " + (st.noDeath ? "ДА" : "НЕТ"),
                gui.hit(dmx, dmy, new int[] {x0 + 316, 376, x1, 404}));

        gui.text("Цели этапа (" + st.objectives.size() + "):", x0, 418, 12.5F, 0xFFFFFFFF, 0.0F, true, 200);
        gui.btn(new int[] {x0 + 200, 414, x0 + 244, 440}, "<", gui.hit(dmx, dmy, new int[] {x0 + 200, 414, x0 + 244, 440}));
        gui.btn(new int[] {x0 + 250, 414, x0 + 294, 440}, ">", gui.hit(dmx, dmy, new int[] {x0 + 250, 414, x0 + 294, 440}));
        gui.btn(new int[] {x0 + 302, 414, x0 + 390, 440}, "+ Цель", gui.hit(dmx, dmy, new int[] {x0 + 302, 414, x0 + 390, 440}));
        gui.btn(new int[] {x0 + 396, 414, x1, 440}, "- Удал.", !st.objectives.isEmpty() && gui.hit(dmx, dmy, new int[] {x0 + 396, 414, x1, 440}));

        if (st.objectives.isEmpty() || selectedObjIdx < 0 || selectedObjIdx >= st.objectives.size()) {
            return;
        }
        QuestDraftModel.DraftObjective o = st.objectives.get(selectedObjIdx);
        gui.btn(new int[] {x0, 452, x0 + 280, 484}, "Тип: " + o.type.getId(), gui.hit(dmx, dmy, new int[] {x0, 452, x0 + 280, 484}));
        String cntLabel = (o.type == ObjectiveType.MEASURE_ANOMALY ? "Сек: " : "Кол: ") + o.requiredCount;
        gui.text(cntLabel, x0 + 290, 460, 12.0F, 0xFFE8B84A, 0.0F, true, 100);
        gui.btn(new int[] {x0 + 392, 452, x0 + 432, 484}, "-", gui.hit(dmx, dmy, new int[] {x0 + 392, 452, x0 + 432, 484}));
        gui.btn(new int[] {x0 + 438, 452, x1, 484}, "+", gui.hit(dmx, dmy, new int[] {x0 + 438, 452, x1, 484}));

        gui.drawField(new int[] {x0, 508, x1, 540}, "o_desc", "Описание цели (или примета для hidden)", o.description, gui.isFocused("o_desc"));
        gui.drawField(new int[] {x0, 566, x1 - 92, 598}, "o_target", "ID цели (предмет / NPC / сущность / *)", o.targetId, gui.isFocused("o_target"));
        gui.btn(new int[] {x1 - 84, 566, x1, 598}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 566, x1, 598}));

        if (o.type == ObjectiveType.COLLECT_ITEM) {
            gui.btn(new int[] {x0, 616, x0 + 230, 648}, "Забрать при сдаче: " + (o.consume ? "ДА" : "НЕТ"),
                    gui.hit(dmx, dmy, new int[] {x0, 616, x0 + 230, 648}));
            String stMode = o.requireStudied == null ? "Изуч: любой" : (o.requireStudied ? "Изучен: ДА" : "Изучен: НЕТ");
            gui.btn(new int[] {x0 + 240, 616, x1, 648}, stMode, gui.hit(dmx, dmy, new int[] {x0 + 240, 616, x1, 648}));
            gui.text("(Проверка состояния % отключена)", x0, 662, 11.0F, 0xFF7D838E, 0.0F, false, 400);
        } else if (o.type == ObjectiveType.VISIT_AREA || o.type == ObjectiveType.MEASURE_ANOMALY) {
            AreaPoint a = o.area;
            String coord = a == null ? "Точка не задана"
                    : String.format(java.util.Locale.US, "dim=%d (%.1f, %.1f, %.1f) R=%.1f", a.getDimension(), a.getX(), a.getY(), a.getZ(), a.getRadius());
            gui.text(coord, x0, 614, 12.0F, 0xFF7AD3FF, 0.0F, true, 460);
            gui.btn(new int[] {x0, 636, x0 + 250, 668}, "Взять мою позицию", gui.hit(dmx, dmy, new int[] {x0, 636, x0 + 250, 668}));
            gui.btn(new int[] {x0 + 258, 636, x0 + 310, 668}, "R-1", gui.hit(dmx, dmy, new int[] {x0 + 258, 636, x0 + 310, 668}));
            gui.btn(new int[] {x0 + 316, 636, x0 + 368, 668}, "R+1", gui.hit(dmx, dmy, new int[] {x0 + 316, 636, x0 + 368, 668}));
            gui.btn(new int[] {x0 + 374, 636, x1, 668}, o.hidden ? "Скрыта" : "Видна", gui.hit(dmx, dmy, new int[] {x0 + 374, 636, x1, 668}));

            if (o.type == ObjectiveType.MEASURE_ANOMALY) {
                gui.drawField(new int[] {x0, 694, x1 - 92, 726}, "o_req_item", "Нужный прибор (необязательно)", o.requiredItemId, gui.isFocused("o_req_item"));
                gui.btn(new int[] {x1 - 84, 694, x1, 726}, "Прибор", gui.hit(dmx, dmy, new int[] {x1 - 84, 694, x1, 726}));
                gui.btn(new int[] {x0, 738, x1, 770}, "Требовать бросок болта (B): " + (o.requireBolt ? "ДА" : "НЕТ"),
                        gui.hit(dmx, dmy, new int[] {x0, 738, x1, 770}));
            }
        }
    }

    private void drawInspectorRewards(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftQuest q, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        gui.text("Денежная награда: " + q.rewardMoney + " руб.", x0, 198, 14.0F, 0xFFE8B84A, 0.0F, true, 400);
        gui.btn(new int[] {x0, 224, x0 + 110, 256}, "-500", gui.hit(dmx, dmy, new int[] {x0, 224, x0 + 110, 256}));
        gui.btn(new int[] {x0 + 118, 224, x0 + 228, 256}, "-100", gui.hit(dmx, dmy, new int[] {x0 + 118, 224, x0 + 228, 256}));
        gui.btn(new int[] {x0 + 236, 224, x0 + 346, 256}, "+100", gui.hit(dmx, dmy, new int[] {x0 + 236, 224, x0 + 346, 256}));
        gui.btn(new int[] {x0 + 354, 224, x1, 256}, "+500", gui.hit(dmx, dmy, new int[] {x0 + 354, 224, x1, 256}));

        gui.text("Предметы в награду (при нехватке места -> в схрон):", x0, 276, 12.0F, 0xFFFFFFFF, 0.0F, true, 360);
        gui.btn(new int[] {x0 + 370, 270, x1, 298}, "+ Предмет", gui.hit(dmx, dmy, new int[] {x0 + 370, 270, x1, 298}));

        int ry = 308;
        for (int i = 0; i < Math.min(7, q.rewardItems.size()); i++) {
            QuestDraftModel.DraftRewardItem ri = q.rewardItems.get(i);
            int y0 = ry + i * 44;
            gui.box(x0, y0, x1, y0 + 38, 0xFF1D2026, 0xFF2F343D);
            ItemSpec spec = ModItemCatalog.get().get(ri.itemId);
            String title = spec == null ? ri.itemId : itemTitle(gui, spec);
            if (spec != null) gui.itemIcon(spec, ri.count, x0 + 4, y0 + 4, 30, 30);
            gui.textMid(title + " x" + ri.count, x0 + 42, y0 + 19, 12.5F, 0xFFEAEAEA, 0.0F, false, 260);
            gui.btn(new int[] {x1 - 160, y0 + 4, x1 - 122, y0 + 34}, "-", gui.hit(dmx, dmy, new int[] {x1 - 160, y0 + 4, x1 - 122, y0 + 34}));
            gui.btn(new int[] {x1 - 116, y0 + 4, x1 - 78, y0 + 34}, "+", gui.hit(dmx, dmy, new int[] {x1 - 116, y0 + 4, x1 - 78, y0 + 34}));
            gui.btn(new int[] {x1 - 72, y0 + 4, x1 - 4, y0 + 34}, "Удал.", gui.hit(dmx, dmy, new int[] {x1 - 72, y0 + 4, x1 - 4, y0 + 34}));
        }

        gui.drawField(new int[] {x0, 646, x1 - 92, 678}, "q_rew_sf", "Поставить флаги после сдачи (через ,)",
                QuestDraftModel.joinCsv(q.rewardSetFlags), gui.isFocused("q_rew_sf"));
        gui.btn(new int[] {x1 - 84, 646, x1, 678}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 646, x1, 678}));

        gui.drawField(new int[] {x0, 704, x1 - 92, 736}, "q_rew_cf", "Снять флаги после сдачи (через ,)",
                QuestDraftModel.joinCsv(q.rewardClearFlags), gui.isFocused("q_rew_cf"));
        gui.btn(new int[] {x1 - 84, 704, x1, 736}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 704, x1, 736}));
    }

    public void mouseClicked(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftQuest q = ensureValid(draft);

        if (btn == 1 || btn == 2) {
            if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
                panning = true;
                lastDragDx = dx;
                lastDragDy = dy;
            }
            return;
        }
        if (btn != 0) {
            return;
        }

        if (gui.hit(dx, dy, BTN_ADD_QUEST)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            QuestDraftModel.DraftQuest nq = new QuestDraftModel.DraftQuest();
            nq.id = draft.uniqueQuestId("quest_new");
            nq.title = "Новое задание";
            nq.giverName = "Проводник";
            QuestDraftModel.DraftStage st = new QuestDraftModel.DraftStage();
            st.title = "Этап 1";
            st.objectives.add(new QuestDraftModel.DraftObjective());
            nq.stages.add(st);
            draft.quests.add(nq);
            draft.dirty = true;
            selectQuest(draft, nq.id);
            return;
        }
        if (gui.hit(dx, dy, BTN_DEL_QUEST) && q != null) {
            UiSounds.play(ModSounds.ITEM_DROP);
            draft.quests.remove(q);
            draft.dirty = true;
            selectedQuestId = draft.quests.isEmpty() ? "" : draft.quests.get(0).id;
            return;
        }
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int idx = listScroll + (int) ((dy - LIST_Y0 - 4) / LIST_ROW);
            if (idx >= 0 && idx < draft.quests.size()) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                selectQuest(draft, draft.quests.get(idx).id);
            }
            return;
        }

        if (q != null) {
            if (gui.hit(dx, dy, BTN_ADD_STAGE)) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                QuestDraftModel.DraftStage st = new QuestDraftModel.DraftStage();
                st.title = "Этап " + q.stages.size();
                st.objectives.add(new QuestDraftModel.DraftObjective());
                q.stages.add(st);
                selectedStageIdx = q.stages.size() - 1;
                selectedObjIdx = st.objectives.isEmpty() ? -1 : 0;
                subTab = SubTab.STAGE;
                draft.dirty = true;
                return;
            }
            if (gui.hit(dx, dy, BTN_OPEN_DLG)) {
                gui.openDialogForQuest(q.id);
                return;
            }
        }
        if (gui.hit(dx, dy, BTN_RESET_VIEW)) {
            panX = -20.0; panY = -20.0; zoom = 0.9;
            return;
        }

        if (gui.hit(dx, dy, STAB_QUEST)) { subTab = SubTab.QUEST; return; }
        if (gui.hit(dx, dy, STAB_STAGE)) { subTab = SubTab.STAGE; return; }
        if (gui.hit(dx, dy, STAB_REW)) { subTab = SubTab.REWARDS; return; }

        if (q != null && dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            for (int i = q.stages.size() - 1; i >= 0; i--) {
                QuestDraftModel.DraftStage st = q.stages.get(i);
                int cx = sx(stagePosX(st, i)), cy = sy(stagePosY(st)), cw = sw(260), ch = sh(stageHeight(st));
                if (dx >= cx && dx < cx + cw && dy >= cy && dy < cy + ch) {
                    selectedStageIdx = i;
                    int oy0 = cy + sh(56);
                    for (int oi = 0; oi < st.objectives.size(); oi++) {
                        int ry0 = oy0 + oi * sh(32);
                        if (dy >= ry0 && dy < ry0 + sh(28)) {
                            selectedObjIdx = oi;
                            break;
                        }
                    }
                    subTab = SubTab.STAGE;
                    dragStageIdx = i;
                    lastDragDx = dx;
                    lastDragDy = dy;
                    return;
                }
            }
            int rwX = sx(330 + Math.max(1, q.stages.size()) * 300), rwY = sy(120), rwW = sw(240), rwH = sh(240);
            if (dx >= rwX && dx < rwX + rwW && dy >= rwY && dy < rwY + rwH) {
                subTab = SubTab.REWARDS;
                return;
            }
            int openX = sx(40), openY = sy(120), openW = sw(230), openH = sh(240);
            if (dx >= openX && dx < openX + openW && dy >= openY && dy < openY + openH) {
                subTab = SubTab.QUEST;
                return;
            }
            panning = true;
            lastDragDx = dx;
            lastDragDy = dy;
            return;
        }

        if (q != null && dx >= IX0 && dx < IX1 && dy >= IY0 && dy < IY1) {
            clickInspector(gui, draft, q, dx, dy);
        }
    }

    private void clickInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftQuest q, double dx, double dy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (subTab == SubTab.QUEST) {
            if (gui.hit(dx, dy, new int[] {x0, 204, x0 + 230, 236})) {
                gui.focusField("q_id", () -> q.id, v -> renameQuestId(draft, q, v), false, 40); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 204, x1, 236})) {
                q.category = q.category == QuestCategory.MAIN ? QuestCategory.SIDE : QuestCategory.MAIN;
                draft.dirty = true; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 260, x1, 292})) {
                gui.focusField("q_title", () -> q.title, v -> q.title = v, false, 60); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 316, x1, 412})) {
                gui.focusField("q_desc", () -> q.description, v -> q.description = v, true, 400); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 436, x0 + 230, 468})) {
                gui.focusField("q_giver", () -> q.giverName, v -> q.giverName = v, false, 40); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 436, x1, 468})) {
                q.repeatable = !q.repeatable; draft.dirty = true; return;
            }
            if (q.repeatable) {
                if (gui.hit(dx, dy, new int[] {x0, 476, x0 + 110, 504})) { q.cooldownSeconds = Math.max(0, q.cooldownSeconds - 60); draft.dirty = true; return; }
                if (gui.hit(dx, dy, new int[] {x0 + 118, 476, x0 + 230, 504})) { q.cooldownSeconds += 60; draft.dirty = true; return; }
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 476, x1, 504})) { q.autoComplete = !q.autoComplete; draft.dirty = true; return; }

            if (gui.hit(dx, dy, new int[] {x0, 540, x0 + 150, 570})) { q.beforeEmissionWave = !q.beforeEmissionWave; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 158, 540, x0 + 308, 570})) { q.nightOnly = !q.nightOnly; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 316, 540, x1, 570})) { q.noDeath = !q.noDeath; draft.dirty = true; return; }

            if (gui.hit(dx, dy, new int[] {x0 + 200, 580, x0 + 264, 608})) { q.timeLimitSeconds = Math.max(0, q.timeLimitSeconds - 60); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 272, 580, x0 + 336, 608})) { q.timeLimitSeconds += 60; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 344, 580, x1, 608})) { q.timeLimitSeconds = 0; draft.dirty = true; return; }

            if (gui.hit(dx, dy, new int[] {x0, 636, x1 - 92, 668})) {
                gui.focusField("q_req_q", () -> QuestDraftModel.joinCsv(q.requiredCompleted), v -> q.requiredCompleted = QuestDraftModel.splitCsv(v), false, 200); return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 636, x1, 668})) {
                gui.pickers.open(EditorPickers.Mode.QUEST_APPEND, "Добавить обязательный квест", null, id -> {
                    if (!id.isEmpty() && !q.requiredCompleted.contains(id)) { q.requiredCompleted.add(id); draft.dirty = true; }
                });
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 694, x1 - 92, 726})) {
                gui.focusField("q_req_f", () -> QuestDraftModel.joinCsv(q.requiredFlags), v -> q.requiredFlags = QuestDraftModel.splitCsv(v), false, 200); return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 694, x1, 726})) {
                gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Добавить обязательный флаг", null, f -> {
                    if (!f.isEmpty() && !q.requiredFlags.contains(f)) { q.requiredFlags.add(f); draft.dirty = true; }
                });
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 752, x1 - 92, 784})) {
                gui.focusField("q_forb_f", () -> QuestDraftModel.joinCsv(q.forbiddenFlags), v -> q.forbiddenFlags = QuestDraftModel.splitCsv(v), false, 200); return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 752, x1, 784})) {
                gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Добавить запрещённый флаг", null, f -> {
                    if (!f.isEmpty() && !q.forbiddenFlags.contains(f)) { q.forbiddenFlags.add(f); draft.dirty = true; }
                });
                return;
            }
        } else if (subTab == SubTab.STAGE) {
            if (q.stages.isEmpty()) {
                if (gui.hit(dx, dy, new int[] {x0, 210, x1, 246})) {
                    QuestDraftModel.DraftStage st = new QuestDraftModel.DraftStage();
                    st.title = "Этап 0";
                    st.objectives.add(new QuestDraftModel.DraftObjective());
                    q.stages.add(st);
                    selectedStageIdx = 0; selectedObjIdx = 0; draft.dirty = true;
                }
                return;
            }
            QuestDraftModel.DraftStage st = q.stages.get(selectedStageIdx);
            if (gui.hit(dx, dy, new int[] {x0 + 230, 186, x0 + 278, 214})) {
                selectedStageIdx = (selectedStageIdx - 1 + q.stages.size()) % q.stages.size();
                selectedObjIdx = q.stages.get(selectedStageIdx).objectives.isEmpty() ? -1 : 0; return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 284, 186, x0 + 332, 214})) {
                selectedStageIdx = (selectedStageIdx + 1) % q.stages.size();
                selectedObjIdx = q.stages.get(selectedStageIdx).objectives.isEmpty() ? -1 : 0; return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 340, 186, x1, 214}) && q.stages.size() > 1) {
                q.stages.remove(selectedStageIdx);
                selectedStageIdx = Math.max(0, selectedStageIdx - 1);
                selectedObjIdx = q.stages.get(selectedStageIdx).objectives.isEmpty() ? -1 : 0;
                draft.dirty = true; return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 240, x1, 272})) { gui.focusField("s_title", () -> st.title, v -> st.title = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x0, 296, x1, 366})) { gui.focusField("s_desc", () -> st.description, v -> st.description = v, true, 300); return; }
            if (gui.hit(dx, dy, new int[] {x0, 376, x0 + 150, 404})) { st.beforeEmissionWave = !st.beforeEmissionWave; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 158, 376, x0 + 308, 404})) { st.nightOnly = !st.nightOnly; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 316, 376, x1, 404})) { st.noDeath = !st.noDeath; draft.dirty = true; return; }

            if (gui.hit(dx, dy, new int[] {x0 + 200, 414, x0 + 244, 440}) && !st.objectives.isEmpty()) {
                selectedObjIdx = (selectedObjIdx - 1 + st.objectives.size()) % st.objectives.size(); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 250, 414, x0 + 294, 440}) && !st.objectives.isEmpty()) {
                selectedObjIdx = (selectedObjIdx + 1) % st.objectives.size(); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 302, 414, x0 + 390, 440})) {
                QuestDraftModel.DraftObjective no = new QuestDraftModel.DraftObjective();
                no.id = "obj_" + st.objectives.size();
                st.objectives.add(no);
                selectedObjIdx = st.objectives.size() - 1;
                draft.dirty = true; return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 396, 414, x1, 440}) && !st.objectives.isEmpty() && selectedObjIdx >= 0) {
                st.objectives.remove(selectedObjIdx);
                selectedObjIdx = st.objectives.isEmpty() ? -1 : Math.max(0, selectedObjIdx - 1);
                draft.dirty = true; return;
            }

            if (selectedObjIdx >= 0 && selectedObjIdx < st.objectives.size()) {
                QuestDraftModel.DraftObjective o = st.objectives.get(selectedObjIdx);
                if (gui.hit(dx, dy, new int[] {x0, 452, x0 + 280, 484})) {
                    ObjectiveType[] types = ObjectiveType.values();
                    o.type = types[(o.type.ordinal() + 1) % types.length];
                    draft.dirty = true; UiSounds.play(ModSounds.ITEM_MOVE); return;
                }
                if (gui.hit(dx, dy, new int[] {x0 + 392, 452, x0 + 432, 484})) { o.requiredCount = Math.max(1, o.requiredCount - 1); draft.dirty = true; return; }
                if (gui.hit(dx, dy, new int[] {x0 + 438, 452, x1, 484})) { o.requiredCount++; draft.dirty = true; return; }
                if (gui.hit(dx, dy, new int[] {x0, 508, x1, 540})) { gui.focusField("o_desc", () -> o.description, v -> o.description = v, false, 120); return; }
                if (gui.hit(dx, dy, new int[] {x0, 566, x1 - 92, 598})) { gui.focusField("o_target", () -> o.targetId, v -> o.targetId = v, false, 80); return; }
                if (gui.hit(dx, dy, new int[] {x1 - 84, 566, x1, 598})) {
                    EditorPickers.Mode pm = o.type == ObjectiveType.TALK_NPC ? EditorPickers.Mode.NPC_TARGET
                            : (o.type == ObjectiveType.KILL_ENTITY ? EditorPickers.Mode.ENTITY_TARGET : EditorPickers.Mode.ITEM);
                    gui.pickers.open(pm, "Выбрать цель (" + o.type.getId() + ")", null, id -> { o.targetId = id; draft.dirty = true; });
                    return;
                }
                if (o.type == ObjectiveType.COLLECT_ITEM) {
                    if (gui.hit(dx, dy, new int[] {x0, 616, x0 + 230, 648})) { o.consume = !o.consume; draft.dirty = true; return; }
                    if (gui.hit(dx, dy, new int[] {x0 + 240, 616, x1, 648})) {
                        o.requireStudied = o.requireStudied == null ? Boolean.TRUE : (o.requireStudied ? Boolean.FALSE : null);
                        draft.dirty = true; return;
                    }
                } else if (o.type == ObjectiveType.VISIT_AREA || o.type == ObjectiveType.MEASURE_ANOMALY) {
                    if (gui.hit(dx, dy, new int[] {x0, 636, x0 + 250, 668})) {
                        EntityPlayer p = gui.player();
                        if (p != null) {
                            double r = o.area != null ? o.area.getRadius() : 8.0;
                            o.area = new AreaPoint(p.dimension,
                                    Math.round(p.posX * 10.0) / 10.0,
                                    Math.round(p.posY * 10.0) / 10.0,
                                    Math.round(p.posZ * 10.0) / 10.0, r);
                            draft.dirty = true;
                            gui.showToast("Координаты цели взяты с вашей позиции");
                        }
                        return;
                    }
                    if (gui.hit(dx, dy, new int[] {x0 + 258, 636, x0 + 310, 668}) && o.area != null) {
                        o.area = new AreaPoint(o.area.getDimension(), o.area.getX(), o.area.getY(), o.area.getZ(), Math.max(1.0, o.area.getRadius() - 1.0));
                        draft.dirty = true; return;
                    }
                    if (gui.hit(dx, dy, new int[] {x0 + 316, 636, x0 + 368, 668}) && o.area != null) {
                        o.area = new AreaPoint(o.area.getDimension(), o.area.getX(), o.area.getY(), o.area.getZ(), o.area.getRadius() + 1.0);
                        draft.dirty = true; return;
                    }
                    if (gui.hit(dx, dy, new int[] {x0 + 374, 636, x1, 668})) { o.hidden = !o.hidden; draft.dirty = true; return; }
                    if (o.type == ObjectiveType.MEASURE_ANOMALY) {
                        if (gui.hit(dx, dy, new int[] {x0, 694, x1 - 92, 726})) { gui.focusField("o_req_item", () -> o.requiredItemId, v -> o.requiredItemId = v, false, 80); return; }
                        if (gui.hit(dx, dy, new int[] {x1 - 84, 694, x1, 726})) {
                            gui.pickers.open(EditorPickers.Mode.ITEM, "Выбрать требуемый прибор", null, id -> { o.requiredItemId = id; draft.dirty = true; });
                            return;
                        }
                        if (gui.hit(dx, dy, new int[] {x0, 738, x1, 770})) { o.requireBolt = !o.requireBolt; draft.dirty = true; return; }
                    }
                }
            }
        } else { // REWARDS
            if (gui.hit(dx, dy, new int[] {x0, 224, x0 + 110, 256})) { q.rewardMoney = Math.max(0L, q.rewardMoney - 500L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 118, 224, x0 + 228, 256})) { q.rewardMoney = Math.max(0L, q.rewardMoney - 100L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 236, 224, x0 + 346, 256})) { q.rewardMoney += 100L; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 354, 224, x1, 256})) { q.rewardMoney += 500L; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 370, 270, x1, 298})) {
                gui.pickers.open(EditorPickers.Mode.ITEM, "Добавить предмет в награду", null, id -> {
                    if (!id.isEmpty()) {
                        QuestDraftModel.DraftRewardItem ri = new QuestDraftModel.DraftRewardItem();
                        ri.itemId = id; ri.count = 1;
                        q.rewardItems.add(ri);
                        draft.dirty = true;
                    }
                });
                return;
            }
            int ry = 308;
            for (int i = 0; i < Math.min(7, q.rewardItems.size()); i++) {
                int y0 = ry + i * 44;
                QuestDraftModel.DraftRewardItem ri = q.rewardItems.get(i);
                if (gui.hit(dx, dy, new int[] {x1 - 160, y0 + 4, x1 - 122, y0 + 34})) { ri.count = Math.max(1, ri.count - 1); draft.dirty = true; return; }
                if (gui.hit(dx, dy, new int[] {x1 - 116, y0 + 4, x1 - 78, y0 + 34})) { ri.count++; draft.dirty = true; return; }
                if (gui.hit(dx, dy, new int[] {x1 - 72, y0 + 4, x1 - 4, y0 + 34})) { q.rewardItems.remove(i); draft.dirty = true; return; }
            }
            if (gui.hit(dx, dy, new int[] {x0, 646, x1 - 92, 678})) {
                gui.focusField("q_rew_sf", () -> QuestDraftModel.joinCsv(q.rewardSetFlags), v -> { q.rewardSetFlags.clear(); q.rewardSetFlags.addAll(QuestDraftModel.splitCsv(v)); }, false, 200);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 646, x1, 678})) {
                gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Добавить флаг после сдачи", null, f -> {
                    if (!f.isEmpty() && !q.rewardSetFlags.contains(f)) { q.rewardSetFlags.add(f); draft.dirty = true; }
                });
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 704, x1 - 92, 736})) {
                gui.focusField("q_rew_cf", () -> QuestDraftModel.joinCsv(q.rewardClearFlags), v -> { q.rewardClearFlags.clear(); q.rewardClearFlags.addAll(QuestDraftModel.splitCsv(v)); }, false, 200);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 704, x1, 736})) {
                gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Убрать флаг после сдачи", null, f -> {
                    if (!f.isEmpty() && !q.rewardClearFlags.contains(f)) { q.rewardClearFlags.add(f); draft.dirty = true; }
                });
            }
        }
    }

    private void renameQuestId(QuestDraftModel draft, QuestDraftModel.DraftQuest q, String nextId) {
        String clean = nextId == null ? "" : nextId.trim();
        if (clean.isEmpty() || clean.equals(q.id)) {
            q.id = clean;
            return;
        }
        String old = q.id;
        q.id = clean;
        selectedQuestId = clean;
        for (QuestDraftModel.DraftDialog d : draft.dialogs) {
            for (QuestDraftModel.DraftNode n : d.nodes) {
                for (QuestDraftModel.DraftChoice c : n.choices) {
                    if (old.equals(c.condCanStartQuest)) c.condCanStartQuest = clean;
                    if (old.equals(c.condReadyTurnInQuest)) c.condReadyTurnInQuest = clean;
                    if (old.equals(c.condActiveQuest)) c.condActiveQuest = clean;
                    if (old.equals(c.condTalkStepQuest)) c.condTalkStepQuest = clean;
                    if (old.equals(c.effStartQuest)) c.effStartQuest = clean;
                    if (old.equals(c.effCompleteQuest)) c.effCompleteQuest = clean;
                    if (old.equals(c.effAdvanceTalkQuest)) c.effAdvanceTalkQuest = clean;
                    replaceListId(c.condRequiredCompleted, old, clean);
                    replaceListId(c.condNotCompleted, old, clean);
                    replaceListId(c.condRequiredActive, old, clean);
                    replaceListId(c.condNotActive, old, clean);
                }
            }
        }
        for (QuestDraftModel.DraftQuest other : draft.quests) {
            replaceListId(other.requiredCompleted, old, clean);
        }
    }

    private static void replaceListId(List<String> list, String oldId, String newId) {
        for (int i = 0; i < list.size(); i++) {
            if (oldId.equals(list.get(i))) {
                list.set(i, newId);
            }
        }
    }

    public void mouseDrag(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftQuest q = ensureValid(draft);
        if (panning) {
            panX -= (dx - lastDragDx) / zoom;
            panY -= (dy - lastDragDy) / zoom;
            lastDragDx = dx; lastDragDy = dy;
            return;
        }
        if (btn == 0 && q != null && dragStageIdx >= 0 && dragStageIdx < q.stages.size()) {
            QuestDraftModel.DraftStage st = q.stages.get(dragStageIdx);
            if (st.uiX == 0 && st.uiY == 0) {
                st.uiX = stagePosX(st, dragStageIdx);
                st.uiY = stagePosY(st);
            }
            st.uiX += (int) Math.round((dx - lastDragDx) / zoom);
            st.uiY += (int) Math.round((dy - lastDragDy) / zoom);
            lastDragDx = dx; lastDragDy = dy;
            draft.dirty = true;
        }
    }

    public void mouseReleased() {
        dragStageIdx = -1;
        panning = false;
    }

    public void mouseWheel(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, boolean up) {
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int vis = (LIST_Y1 - LIST_Y0) / LIST_ROW;
            listScroll = Math.max(0, Math.min(Math.max(0, draft.quests.size() - vis), listScroll + (up ? -1 : 1)));
            return;
        }
        if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            double wxBefore = (dx - GX0) / zoom + panX;
            double wyBefore = (dy - GY0) / zoom + panY;
            zoom = Math.max(0.45, Math.min(1.5, zoom * (up ? 1.12 : 0.89)));
            panX = wxBefore - (dx - GX0) / zoom;
            panY = wyBefore - (dy - GY0) / zoom;
        }
    }

    private String itemTitle(GuiQuestEditor gui, ItemSpec spec) {
        String ru = ItemNames.lookup(spec.getId(), gui.language());
        return ru != null && !ru.isEmpty() ? ru : spec.getId();
    }

    private int sx(double wx) { return GX0 + (int) Math.round((wx - panX) * zoom); }
    private int sy(double wy) { return GY0 + (int) Math.round((wy - panY) * zoom); }
    private int sw(double w) { return Math.max(1, (int) Math.round(w * zoom)); }
    private int sh(double h) { return Math.max(1, (int) Math.round(h * zoom)); }
    private float zf() { return (float) Math.max(0.55, Math.min(1.25, zoom)); }
}
