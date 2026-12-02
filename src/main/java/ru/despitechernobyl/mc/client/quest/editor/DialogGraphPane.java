package ru.despitechernobyl.mc.client.quest.editor;

import java.util.List;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.quest.DialogHighlight;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Вкладка 1 визуального редактора: граф узлов диалога, живые стрелки переходов,
 * подсветка доступных для игрока веток, редактор условий и моральных развязок.
 */
public final class DialogGraphPane {

    private enum SubTab {
        NODE,
        CHOICE,
        COND,
        EFFECT
    }

    private static final String[] SERVICE_ACTIONS = {
            "", "open_trade", "open_buyback", "open_repair", "open_research", "medic_heal", "close"
    };

    private static final int LIST_X0 = 56, LIST_X1 = 314, LIST_Y0 = 176, LIST_Y1 = 986, LIST_ROW = 46;
    private static final int[] BTN_ADD_DLG = {56, 132, 180, 166};
    private static final int[] BTN_DEL_DLG = {188, 132, 314, 166};

    private static final int GX0 = 326, GX1 = 1346, GY0 = 176, GY1 = 986;
    private static final int[] BTN_ADD_NODE = {326, 132, 434, 166};
    private static final int[] BTN_AUTO_LAY = {442, 132, 608, 166};
    private static final int[] BTN_RESET_VIEW = {616, 132, 742, 166};

    private static final int IX0 = 1358, IX1 = 1864, IY0 = 176, IY1 = 986;
    private static final int[] STAB_NODE = {1358, 132, 1480, 166};
    private static final int[] STAB_CHOICE = {1486, 132, 1608, 166};
    private static final int[] STAB_COND = {1614, 132, 1736, 166};
    private static final int[] STAB_EFF = {1742, 132, 1864, 166};

    private String selectedDialogId = "";
    private String selectedNodeId = "root";
    private int selectedChoiceIdx = 0;
    private SubTab subTab = SubTab.NODE;
    private int listScroll = 0;
    private double panX = -20.0, panY = -20.0, zoom = 0.85;

    private String dragNodeId = null;
    private boolean panning = false;
    private double lastDragDx, lastDragDy;

    public void selectDialog(QuestDraftModel draft, String dialogId) {
        this.selectedDialogId = dialogId == null ? "" : dialogId;
        QuestDraftModel.DraftDialog d = draft.findDialog(this.selectedDialogId);
        this.selectedNodeId = d != null ? d.rootNodeId : "";
        this.selectedChoiceIdx = 0;
        ensureValid(draft);
    }

    public void selectNode(QuestDraftModel.DraftDialog d, String nodeId) {
        this.selectedNodeId = nodeId == null ? "" : nodeId;
        if (d != null) {
            QuestDraftModel.DraftNode n = d.findNode(this.selectedNodeId);
            this.selectedChoiceIdx = (n != null && !n.choices.isEmpty()) ? 0 : -1;
        }
    }

    private QuestDraftModel.DraftDialog ensureValid(QuestDraftModel draft) {
        QuestDraftModel.DraftDialog d = draft.findDialog(selectedDialogId);
        if (d == null && !draft.dialogs.isEmpty()) {
            d = draft.dialogs.get(0);
            selectedDialogId = d.id;
        }
        if (d != null) {
            QuestDraftModel.DraftNode n = d.findNode(selectedNodeId);
            if (n == null && !d.nodes.isEmpty()) {
                n = d.findNode(d.rootNodeId);
                if (n == null) n = d.nodes.get(0);
                selectedNodeId = n.id;
            }
            if (n != null) {
                if (n.choices.isEmpty()) {
                    selectedChoiceIdx = -1;
                } else if (selectedChoiceIdx < 0 || selectedChoiceIdx >= n.choices.size()) {
                    selectedChoiceIdx = 0;
                }
            }
        }
        return d;
    }

    private int nodeHeight(QuestDraftModel.DraftNode n) {
        return 76 + Math.max(1, n.choices.size()) * 24;
    }

    public void draw(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        QuestDraftModel.DraftDialog d = ensureValid(draft);

        gui.btn(BTN_ADD_DLG, "+ Диалог", gui.hit(dmx, dmy, BTN_ADD_DLG));
        gui.btn(BTN_DEL_DLG, "- Удалить", !draft.dialogs.isEmpty() && gui.hit(dmx, dmy, BTN_DEL_DLG));
        drawDialogList(gui, draft, dmx, dmy);

        gui.btn(BTN_ADD_NODE, "+ Узел", d != null && gui.hit(dmx, dmy, BTN_ADD_NODE));
        gui.btn(BTN_AUTO_LAY, "Авто-раскладка", d != null && gui.hit(dmx, dmy, BTN_AUTO_LAY));
        gui.btn(BTN_RESET_VIEW, "Сброс вида", gui.hit(dmx, dmy, BTN_RESET_VIEW));
        gui.textMid("Зел: доступно · Жёлт: сюжет · Сер: скрыто | " + Math.round(zoom * 100.0) + "%",
                754, 149, 11.5F, 0xFF8A909B, 0.0F, false, 586);

        drawGraphCanvas(gui, draft, d);

        drawSubTab(gui, STAB_NODE, "Узел", subTab == SubTab.NODE, dmx, dmy);
        drawSubTab(gui, STAB_CHOICE, "Ответ", subTab == SubTab.CHOICE, dmx, dmy);
        drawSubTab(gui, STAB_COND, "Условия", subTab == SubTab.COND, dmx, dmy);
        drawSubTab(gui, STAB_EFF, "Развязка", subTab == SubTab.EFFECT, dmx, dmy);
        drawInspector(gui, draft, d, dmx, dmy);
    }

    private void drawSubTab(GuiQuestEditor gui, int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = gui.hit(dmx, dmy, r);
        gui.box(r[0], r[1], r[2], r[3], active ? 0xFFE8B84A : (hov ? 0xFF282C34 : 0xFF1F2229),
                active ? 0xFFE8B84A : 0xFF343842);
        gui.textCenter(label, (r[0] + r[2]) / 2.0F, r[1] + 10, 12.0F, active ? 0xFF111111 : 0xFFEAEAEA, 0.1F, true, r[2] - r[0] - 6);
    }

    private void drawDialogList(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        gui.box(LIST_X0, LIST_Y0, LIST_X1, LIST_Y1, 0xFF131418, 0xFF2B2E36);
        int visible = (LIST_Y1 - LIST_Y0) / LIST_ROW;
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, draft.dialogs.size() - visible)));

        gui.scissor(LIST_X0 + 2, LIST_Y0 + 2, LIST_X1 - 2, LIST_Y1 - 2);
        for (int i = listScroll; i < Math.min(draft.dialogs.size(), listScroll + visible); i++) {
            QuestDraftModel.DraftDialog dd = draft.dialogs.get(i);
            int y0 = LIST_Y0 + 4 + (i - listScroll) * LIST_ROW;
            boolean sel = dd.id.equals(selectedDialogId);
            boolean hov = dmx >= LIST_X0 + 4 && dmx < LIST_X1 - 4 && dmy >= y0 && dmy < y0 + LIST_ROW - 4;
            gui.box(LIST_X0 + 4, y0, LIST_X1 - 4, y0 + LIST_ROW - 4, sel ? 0xFF2B303A : (hov ? 0xFF23262E : 0xFF1B1D22),
                    sel ? 0xFFE8B84A : 0xFF2E323B);
            gui.textMid(dd.id, LIST_X0 + 12, y0 + 14, 12.5F, sel ? 0xFFE8B84A : 0xFFEAEAEA, 0.0F, true, 232);
            gui.textMid("Узлов: " + dd.nodes.size() + " · старт: " + dd.rootNodeId, LIST_X0 + 12, y0 + 30, 10.5F, 0xFF7D838E, 0.0F, false, 232);
        }
        gui.endScissor();
    }

    private void drawGraphCanvas(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d) {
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

        if (d == null) {
            gui.textCenter("Нажмите [+ Диалог] слева, чтобы создать дерево", (GX0 + GX1) / 2.0F, (GY0 + GY1) / 2.0F - 10, 15.0F, 0xFF7D838E, 0.0F, false, 600);
            gui.endScissor();
            return;
        }

        QuestCatalog catalog = draft.toCatalog();
        PlayerQuestData pData = ClientQuestState.getData();
        PlayerInventory inv = ClientInventoryState.get();
        MoneyBalance bal = new MoneyBalance(ClientBalanceState.getBalance());
        long nowSec = System.currentTimeMillis() / 1000L;
        boolean night = gui.player() != null && ((gui.player().world.getWorldTime() % 24000L) >= 13000L);

        // 1. Сначала рисуем все провода-связи под карточками
        for (QuestDraftModel.DraftNode n : d.nodes) {
            int nx0 = sx(n.uiX), ny0 = sy(n.uiY), nw = sw(264);
            for (int ci = 0; ci < n.choices.size(); ci++) {
                QuestDraftModel.DraftChoice ch = n.choices.get(ci);
                boolean avail = QuestEngine.evaluateCondition(ch.toCore().getCondition(), "", pData, inv, bal, catalog, night, nowSec);
                int wireColor = wireColor(ch, avail);
                int portX = nx0 + nw;
                int portY = ny0 + sh(68 + ci * 24 + 10);

                String targetId = ch.effNextNodeId.isEmpty() ? d.rootNodeId : ch.effNextNodeId;
                if ("close".equals(targetId) || "close".equals(ch.effServiceAction)) {
                    gui.lineSeg(portX, portY, portX + sw(26), portY, 1.8F, wireColor);
                    gui.textMid("[X]", portX + sw(30), portY, 10.5F * zf(), 0xFF8A909B, 0.0F, true, 40);
                    continue;
                }
                QuestDraftModel.DraftNode target = d.findNode(targetId);
                if (target == null) {
                    continue;
                }
                if (target == n) {
                    int loopY = ny0 - sh(18);
                    gui.lineSeg(portX, portY, portX + sw(16), portY, 1.5F, wireColor);
                    gui.lineSeg(portX + sw(16), portY, portX + sw(16), loopY, 1.5F, wireColor);
                    gui.lineSeg(portX + sw(16), loopY, nx0 + sw(20), loopY, 1.5F, wireColor);
                    gui.lineSeg(nx0 + sw(20), loopY, nx0 + sw(20), ny0, 1.5F, wireColor);
                    continue;
                }
                int tx = sx(target.uiX);
                int ty = sy(target.uiY) + sh(15);
                int midX = (portX + tx) / 2 + (ci - n.choices.size() / 2) * 8;
                if (tx < portX + 20) {
                    int dropY = (ny0 < ty ? Math.max(ny0 + sh(nodeHeight(n)), ty) : Math.min(ny0, ty)) + sh(18);
                    gui.lineSeg(portX, portY, portX + sw(18), portY, 1.8F, wireColor);
                    gui.lineSeg(portX + sw(18), portY, portX + sw(18), dropY, 1.8F, wireColor);
                    gui.lineSeg(portX + sw(18), dropY, tx - sw(18), dropY, 1.8F, wireColor);
                    gui.lineSeg(tx - sw(18), dropY, tx - sw(18), ty, 1.8F, wireColor);
                    gui.lineSeg(tx - sw(18), ty, tx, ty, 1.8F, wireColor);
                } else {
                    gui.lineSeg(portX, portY, midX, portY, 1.8F, wireColor);
                    gui.lineSeg(midX, portY, midX, ty, 1.8F, wireColor);
                    gui.lineSeg(midX, ty, tx, ty, 1.8F, wireColor);
                }
                gui.lineSeg(tx - 6, ty - 4, tx, ty, 1.8F, wireColor);
                gui.lineSeg(tx - 6, ty + 4, tx, ty, 1.8F, wireColor);
            }
        }

        // 2. Карточки узлов
        for (QuestDraftModel.DraftNode n : d.nodes) {
            int cx = sx(n.uiX), cy = sy(n.uiY), cw = sw(264), ch = sh(nodeHeight(n));
            boolean isRoot = n.id.equals(d.rootNodeId);
            boolean isSel = n.id.equals(selectedNodeId);
            int border = isSel ? 0xFFE8B84A : (isRoot ? 0xFF7AD3FF : 0xFF3E4450);

            gui.box(cx, cy, cx + cw, cy + ch, 0xFF191C22, border);
            gui.rect(cx, cy, cx + cw, cy + Math.max(16, sh(28)), isRoot ? 0xFF1F2B38 : 0xFF232730);
            String hdr = (isRoot ? "[START] " : "") + n.id;
            gui.textMid(hdr, cx + 8, cy + sh(14), 11.5F * zf(), isRoot ? 0xFF7AD3FF : 0xFFFFFFFF, 0.0F, true, cw - 60);
            if (n.showServiceButtons) {
                gui.textMidRight("[Услуги]", cx + cw - 6, cy + sh(14), 9.5F * zf(), 0xFF8A909B, 0.0F, false, 54);
            }

            String snip = n.text.replace('\n', ' ');
            gui.text(snip.isEmpty() ? "(пустая реплика)" : snip, cx + 8, cy + sh(36), 10.5F * zf(), 0xFFB0B6C0, 0.0F, false, cw - 16);

            if (n.choices.isEmpty()) {
                gui.text("(нет ответов)", cx + 8, cy + sh(68), 10.0F * zf(), 0xFF606670, 0.0F, false, cw - 16);
            } else {
                for (int ci = 0; ci < n.choices.size(); ci++) {
                    QuestDraftModel.DraftChoice chObj = n.choices.get(ci);
                    int ry0 = cy + sh(68 + ci * 24);
                    int ry1 = ry0 + sh(20);
                    boolean selChoice = isSel && ci == selectedChoiceIdx;
                    boolean avail = QuestEngine.evaluateCondition(chObj.toCore().getCondition(), "", pData, inv, bal, catalog, night, nowSec);
                    int col = wireColor(chObj, avail);
                    gui.box(cx + 6, ry0, cx + cw - 6, ry1, selChoice ? 0xFF2B303A : 0xFF13151A, selChoice ? 0xFFE8B84A : 0xFF2A2E38);
                    gui.rect(cx + 8, ry0 + 3, cx + 11, ry1 - 3, avail ? 0xFF7FB77E : 0xFF555962);
                    String qBadge = !chObj.effCompleteQuest.isEmpty() ? ("Сдача:" + chObj.effCompleteQuest)
                            : !chObj.effStartQuest.isEmpty() ? ("Старт:" + chObj.effStartQuest)
                            : !chObj.effSetFlags.isEmpty() ? ("+" + chObj.effSetFlags.get(0)) : "";
                    float badgeW = qBadge.isEmpty() ? 0.0F : 72.0F;
                    gui.textMid(chObj.text.isEmpty() ? chObj.id : chObj.text, cx + 16, (ry0 + ry1) / 2.0F,
                            10.0F * zf(), col, 0.0F, selChoice, Math.max(40, cw - 24 - badgeW));
                    if (!qBadge.isEmpty()) {
                        gui.textMidRight(qBadge, cx + cw - 10, (ry0 + ry1) / 2.0F, 9.0F * zf(), 0xFFE8B84A, 0.0F, false, 70);
                    }
                }
            }
        }
        gui.endScissor();
    }

    private int wireColor(QuestDraftModel.DraftChoice ch, boolean avail) {
        if (!avail) {
            return 0xFF525763;
        }
        if (ch.highlight == DialogHighlight.MAIN_QUEST || !ch.effCompleteQuest.isEmpty() && ch.highlight != DialogHighlight.SIDE_QUEST) {
            return 0xFFE8B84A;
        }
        if (ch.highlight == DialogHighlight.SIDE_QUEST || !ch.effStartQuest.isEmpty()) {
            return 0xFF7AD3FF;
        }
        return 0xFF7FB77E;
    }

    private void drawInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dmx, double dmy) {
        gui.box(IX0, IY0, IX1, IY1, 0xFF15171C, 0xFF2B2E36);
        if (d == null) {
            gui.textCenter("Нет выбранного диалога", (IX0 + IX1) / 2.0F, IY0 + 80, 14.0F, 0xFF8A909B, 0.0F, false, 300);
            return;
        }
        QuestDraftModel.DraftNode n = d.findNode(selectedNodeId);
        if (n == null) {
            return;
        }
        QuestDraftModel.DraftChoice c = (selectedChoiceIdx >= 0 && selectedChoiceIdx < n.choices.size()) ? n.choices.get(selectedChoiceIdx) : null;
        if (subTab == SubTab.NODE) {
            drawInspectorNode(gui, d, n, dmx, dmy);
        } else if (subTab == SubTab.CHOICE) {
            drawInspectorChoice(gui, d, n, c, dmx, dmy);
        } else if (subTab == SubTab.COND) {
            drawInspectorCond(gui, draft, n, c, dmx, dmy);
        } else {
            drawInspectorEff(gui, draft, d, n, c, dmx, dmy);
        }
    }

    private void drawInspectorNode(GuiQuestEditor gui, QuestDraftModel.DraftDialog d, QuestDraftModel.DraftNode n, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        gui.drawField(new int[] {x0, 204, x0 + 230, 236}, "d_id", "ID дерева диалога", d.id, gui.isFocused("d_id"));
        gui.btn(new int[] {x0 + 240, 204, x1, 236}, n.id.equals(d.rootNodeId) ? "Стартовый узел" : "Сделать стартом",
                gui.hit(dmx, dmy, new int[] {x0 + 240, 204, x1, 236}));

        gui.drawField(new int[] {x0, 260, x0 + 230, 292}, "n_id", "ID текущего узла", n.id, gui.isFocused("n_id"));
        gui.btn(new int[] {x0 + 240, 260, x1, 292}, "Услуги NPC: " + (n.showServiceButtons ? "ВКЛ" : "ВЫКЛ"),
                gui.hit(dmx, dmy, new int[] {x0 + 240, 260, x1, 292}));

        gui.drawMultiField(new int[] {x0, 318, x1, 496}, "Реплика NPC", n.text, gui.isFocused("n_text"));

        gui.btn(new int[] {x0, 514, x0 + 240, 548}, "+ Добавить вариант ответа", gui.hit(dmx, dmy, new int[] {x0, 514, x0 + 240, 548}));
        gui.btn(new int[] {x0 + 250, 514, x1, 548}, "Удалить этот узел", d.nodes.size() > 1 && gui.hit(dmx, dmy, new int[] {x0 + 250, 514, x1, 548}));

        gui.text("Вариантов ответа в узле: " + n.choices.size() + " (нажмите на вариант на схеме или вкладку [Ответ])",
                x0, 568, 11.5F, 0xFF8A909B, 0.0F, false, 470);
    }

    private void drawInspectorChoice(GuiQuestEditor gui, QuestDraftModel.DraftDialog d, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (!drawChoiceHeader(gui, n, c, x0, x1, dmx, dmy)) {
            return;
        }
        gui.drawField(new int[] {x0, 240, x0 + 180, 272}, "c_id", "ID выбора", c.id, gui.isFocused("c_id"));
        gui.drawField(new int[] {x0 + 190, 240, x1, 272}, "c_tag", "Тег справа (необяз.)", c.tag, gui.isFocused("c_tag"));
        gui.drawMultiField(new int[] {x0, 298, x1, 408}, "Текст ответа игрока", c.text, gui.isFocused("c_text"));

        String hlStr = c.highlight == DialogHighlight.MAIN_QUEST ? "Подсветка: СЮЖЕТ (жёлтый)"
                : (c.highlight == DialogHighlight.SIDE_QUEST ? "Подсветка: ЗАДАНИЕ (белый)" : "Подсветка: АВТО / ОБЫЧНЫЙ");
        gui.btn(new int[] {x0, 424, x1, 456}, hlStr, gui.hit(dmx, dmy, new int[] {x0, 424, x1, 456}));

        gui.drawField(new int[] {x0, 482, x1 - 180, 514}, "c_next", "Переход к узлу (nextNodeId)", c.effNextNodeId, gui.isFocused("c_next"));
        gui.btn(new int[] {x1 - 172, 482, x1 - 88, 514}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 172, 482, x1 - 88, 514}));
        gui.btn(new int[] {x1 - 82, 482, x1, 514}, "+ Узел", gui.hit(dmx, dmy, new int[] {x1 - 82, 482, x1, 514}));

        String actLabel = c.effServiceAction.isEmpty() ? "нет" : c.effServiceAction;
        gui.btn(new int[] {x0, 532, x1, 566}, "Действие услуги NPC: " + actLabel, gui.hit(dmx, dmy, new int[] {x0, 532, x1, 566}));

        gui.btn(new int[] {x0, 582, x0 + 230, 614}, "Поднять ответ вверх", selectedChoiceIdx > 0 && gui.hit(dmx, dmy, new int[] {x0, 582, x0 + 230, 614}));
        gui.btn(new int[] {x0 + 240, 582, x1, 614}, "Связать с квестом -> [Развязка]", gui.hit(dmx, dmy, new int[] {x0 + 240, 582, x1, 614}));
    }

    private void drawInspectorCond(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (!drawChoiceHeader(gui, n, c, x0, x1, dmx, dmy)) {
            return;
        }
        boolean avail = QuestEngine.evaluateCondition(c.toCore().getCondition(), "",
                ClientQuestState.getData(), ClientInventoryState.get(),
                new MoneyBalance(ClientBalanceState.getBalance()), draft.toCatalog(),
                gui.player() != null && ((gui.player().world.getWorldTime() % 24000L) >= 13000L),
                System.currentTimeMillis() / 1000L);
        gui.text(avail ? "Для вас сейчас: ДОСТУПНО" : "Для вас сейчас: СКРЫТО УСЛОВИЕМ",
                x0, 226, 12.0F, avail ? 0xFF7FB77E : 0xFFE5645A, 0.0F, true, 470);

        gui.drawField(new int[] {x0, 260, x1 - 92, 290}, "cc_start", "Можно начать квест", c.condCanStartQuest, gui.isFocused("cc_start"));
        gui.btn(new int[] {x1 - 84, 260, x1, 290}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 260, x1, 290}));

        gui.drawField(new int[] {x0, 314, x1 - 92, 344}, "cc_turn", "Готов сдать квест", c.condReadyTurnInQuest, gui.isFocused("cc_turn"));
        gui.btn(new int[] {x1 - 84, 314, x1, 344}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 314, x1, 344}));

        gui.drawField(new int[] {x0, 368, x1 - 92, 398}, "cc_talk", "Ждёт разговора (TALK_NPC)", c.condTalkStepQuest, gui.isFocused("cc_talk"));
        gui.btn(new int[] {x1 - 84, 368, x1, 398}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 368, x1, 398}));

        gui.drawField(new int[] {x0, 422, x1 - 92, 452}, "cc_reqf", "Нужны флаги (через ,)", QuestDraftModel.joinCsv(c.condRequiredFlags), gui.isFocused("cc_reqf"));
        gui.btn(new int[] {x1 - 84, 422, x1, 452}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 422, x1, 452}));

        gui.drawField(new int[] {x0, 476, x1 - 92, 506}, "cc_forbf", "Запрещены флаги (через ,)", QuestDraftModel.joinCsv(c.condForbiddenFlags), gui.isFocused("cc_forbf"));
        gui.btn(new int[] {x1 - 84, 476, x1, 506}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 476, x1, 506}));

        gui.drawField(new int[] {x0, 530, x1 - 92, 560}, "cc_reqq", "Пройдены квесты (через ,)", QuestDraftModel.joinCsv(c.condRequiredCompleted), gui.isFocused("cc_reqq"));
        gui.btn(new int[] {x1 - 84, 530, x1, 560}, "+ Квест", gui.hit(dmx, dmy, new int[] {x1 - 84, 530, x1, 560}));

        gui.drawField(new int[] {x0, 584, x1 - 92, 614}, "cc_item", "Есть предмет (ID)", c.condHasItemId, gui.isFocused("cc_item"));
        gui.btn(new int[] {x1 - 84, 584, x1, 614}, "Предм.", gui.hit(dmx, dmy, new int[] {x1 - 84, 584, x1, 614}));

        gui.text("Кол-во предмета: " + c.condHasItemCount, x0, 626, 12.0F, 0xFFEAEAEA, 0.0F, false, 180);
        gui.btn(new int[] {x0 + 180, 622, x0 + 220, 650}, "-", gui.hit(dmx, dmy, new int[] {x0 + 180, 622, x0 + 220, 650}));
        gui.btn(new int[] {x0 + 226, 622, x0 + 266, 650}, "+", gui.hit(dmx, dmy, new int[] {x0 + 226, 622, x0 + 266, 650}));
        String stCond = c.condHasItemStudied == null ? "Изуч: любой" : (c.condHasItemStudied ? "Изучен: ДА" : "Изучен: НЕТ");
        gui.btn(new int[] {x0 + 276, 622, x1, 650}, stCond, gui.hit(dmx, dmy, new int[] {x0 + 276, 622, x1, 650}));

        gui.text("Мин. рублей: " + c.condMinMoney, x0, 668, 12.0F, 0xFFE8B84A, 0.0F, false, 200);
        gui.btn(new int[] {x0 + 200, 662, x0 + 264, 690}, "-500", gui.hit(dmx, dmy, new int[] {x0 + 200, 662, x0 + 264, 690}));
        gui.btn(new int[] {x0 + 270, 662, x0 + 334, 690}, "-100", gui.hit(dmx, dmy, new int[] {x0 + 270, 662, x0 + 334, 690}));
        gui.btn(new int[] {x0 + 340, 662, x0 + 404, 690}, "+100", gui.hit(dmx, dmy, new int[] {x0 + 340, 662, x0 + 404, 690}));
        gui.btn(new int[] {x0 + 410, 662, x1, 690}, "+500", gui.hit(dmx, dmy, new int[] {x0 + 410, 662, x1, 690}));
    }

    private void drawInspectorEff(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (!drawChoiceHeader(gui, n, c, x0, x1, dmx, dmy)) {
            return;
        }
        gui.drawField(new int[] {x0, 248, x1 - 170, 278}, "ef_start", "Выдать квест", c.effStartQuest, gui.isFocused("ef_start"));
        gui.btn(new int[] {x1 - 162, 248, x1 - 80, 278}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 162, 248, x1 - 80, 278}));
        gui.btn(new int[] {x1 - 74, 248, x1, 278}, "Квест ->", !c.effStartQuest.isEmpty() && gui.hit(dmx, dmy, new int[] {x1 - 74, 248, x1, 278}));

        gui.drawField(new int[] {x0, 304, x1 - 170, 334}, "ef_comp", "Сдать квест", c.effCompleteQuest, gui.isFocused("ef_comp"));
        gui.btn(new int[] {x1 - 162, 304, x1 - 80, 334}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 162, 304, x1 - 80, 334}));
        gui.btn(new int[] {x1 - 74, 304, x1, 334}, "Квест ->", !c.effCompleteQuest.isEmpty() && gui.hit(dmx, dmy, new int[] {x1 - 74, 304, x1, 334}));

        gui.drawField(new int[] {x0, 360, x1 - 92, 390}, "ef_talk", "Засчитать шаг TALK_NPC", c.effAdvanceTalkQuest, gui.isFocused("ef_talk"));
        gui.btn(new int[] {x1 - 84, 360, x1, 390}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 360, x1, 390}));

        gui.drawField(new int[] {x0, 416, x1 - 92, 446}, "ef_setf", "Поставить флаги (моральный выбор)", QuestDraftModel.joinCsv(c.effSetFlags), gui.isFocused("ef_setf"));
        gui.btn(new int[] {x1 - 84, 416, x1, 446}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 416, x1, 446}));

        gui.drawField(new int[] {x0, 472, x1 - 92, 502}, "ef_clrf", "Снять флаги (через ,)", QuestDraftModel.joinCsv(c.effClearFlags), gui.isFocused("ef_clrf"));
        gui.btn(new int[] {x1 - 84, 472, x1, 502}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 472, x1, 502}));

        gui.drawField(new int[] {x0, 528, x1 - 92, 558}, "ef_gitem", "Выдать предмет игроку", c.effGiveItemId, gui.isFocused("ef_gitem"));
        gui.btn(new int[] {x1 - 84, 528, x1, 558}, "Предм.", gui.hit(dmx, dmy, new int[] {x1 - 84, 528, x1, 558}));
        gui.text("Кол-во выдаваемого: " + Math.max(0, c.effGiveItemCount), x0, 570, 11.5F, 0xFFEAEAEA, 0.0F, false, 200);
        gui.btn(new int[] {x0 + 210, 566, x0 + 254, 594}, "-", gui.hit(dmx, dmy, new int[] {x0 + 210, 566, x0 + 254, 594}));
        gui.btn(new int[] {x0 + 260, 566, x0 + 304, 594}, "+", gui.hit(dmx, dmy, new int[] {x0 + 260, 566, x0 + 304, 594}));

        gui.drawField(new int[] {x0, 620, x1 - 92, 650}, "ef_titem", "Забрать предмет у игрока", c.effTakeItemId, gui.isFocused("ef_titem"));
        gui.btn(new int[] {x1 - 84, 620, x1, 650}, "Предм.", gui.hit(dmx, dmy, new int[] {x1 - 84, 620, x1, 650}));
        gui.text("Кол-во забираемого: " + Math.max(0, c.effTakeItemCount), x0, 662, 11.5F, 0xFFEAEAEA, 0.0F, false, 200);
        gui.btn(new int[] {x0 + 210, 658, x0 + 254, 686}, "-", gui.hit(dmx, dmy, new int[] {x0 + 210, 658, x0 + 254, 686}));
        gui.btn(new int[] {x0 + 260, 658, x0 + 304, 686}, "+", gui.hit(dmx, dmy, new int[] {x0 + 260, 658, x0 + 304, 686}));

        gui.text("Дать руб: " + c.effGiveMoney + " | Забрать руб: " + c.effTakeMoney, x0, 704, 12.0F, 0xFFE8B84A, 0.0F, false, 470);
        gui.btn(new int[] {x0, 728, x0 + 112, 756}, "Дать -100", gui.hit(dmx, dmy, new int[] {x0, 728, x0 + 112, 756}));
        gui.btn(new int[] {x0 + 118, 728, x0 + 230, 756}, "Дать +100", gui.hit(dmx, dmy, new int[] {x0 + 118, 728, x0 + 230, 756}));
        gui.btn(new int[] {x0 + 244, 728, x0 + 356, 756}, "Вз. -100", gui.hit(dmx, dmy, new int[] {x0 + 244, 728, x0 + 356, 756}));
        gui.btn(new int[] {x0 + 362, 728, x1, 756}, "Вз. +100", gui.hit(dmx, dmy, new int[] {x0 + 362, 728, x1, 756}));
    }

    private boolean drawChoiceHeader(GuiQuestEditor gui, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, int x0, int x1, double dmx, double dmy) {
        if (c == null) {
            gui.btn(new int[] {x0, 210, x1, 246}, "+ Добавить вариант ответа в этот узел", gui.hit(dmx, dmy, new int[] {x0, 210, x1, 246}));
            return false;
        }
        gui.text("Ответ " + (selectedChoiceIdx + 1) + " / " + n.choices.size() + " (" + n.id + ")", x0, 192, 13.0F, 0xFFE8B84A, 0.0F, true, 200);
        gui.btn(new int[] {x0 + 204, 186, x0 + 246, 214}, "<", gui.hit(dmx, dmy, new int[] {x0 + 204, 186, x0 + 246, 214}));
        gui.btn(new int[] {x0 + 252, 186, x0 + 294, 214}, ">", gui.hit(dmx, dmy, new int[] {x0 + 252, 186, x0 + 294, 214}));
        gui.btn(new int[] {x0 + 302, 186, x0 + 388, 214}, "+ Ответ", gui.hit(dmx, dmy, new int[] {x0 + 302, 186, x0 + 388, 214}));
        gui.btn(new int[] {x0 + 394, 186, x1, 214}, "Удал.", gui.hit(dmx, dmy, new int[] {x0 + 394, 186, x1, 214}));
        return true;
    }

    public void mouseClicked(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftDialog d = ensureValid(draft);

        if (btn == 1 || btn == 2) {
            if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
                panning = true; lastDragDx = dx; lastDragDy = dy;
            }
            return;
        }
        if (btn != 0) return;

        if (gui.hit(dx, dy, BTN_ADD_DLG)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            QuestDraftModel.DraftDialog nd = new QuestDraftModel.DraftDialog();
            nd.id = draft.uniqueDialogId("dialog_new");
            nd.rootNodeId = "root";
            QuestDraftModel.DraftNode root = new QuestDraftModel.DraftNode();
            root.id = "root";
            root.text = "Привет, сталкер.";
            root.uiX = 80;
            root.uiY = 180;
            nd.nodes.add(root);
            draft.dialogs.add(nd);
            draft.dirty = true;
            selectDialog(draft, nd.id);
            return;
        }
        if (gui.hit(dx, dy, BTN_DEL_DLG) && d != null) {
            UiSounds.play(ModSounds.ITEM_DROP);
            draft.dialogs.remove(d);
            draft.dirty = true;
            selectedDialogId = draft.dialogs.isEmpty() ? "" : draft.dialogs.get(0).id;
            ensureValid(draft);
            return;
        }
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int idx = listScroll + (int) ((dy - LIST_Y0 - 4) / LIST_ROW);
            if (idx >= 0 && idx < draft.dialogs.size()) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                selectDialog(draft, draft.dialogs.get(idx).id);
            }
            return;
        }

        if (d != null && gui.hit(dx, dy, BTN_ADD_NODE)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            String nid = uniqueNodeId(d, "node");
            QuestDraftModel.DraftNode nn = new QuestDraftModel.DraftNode();
            nn.id = nid;
            nn.text = "Новая реплика.";
            nn.showServiceButtons = false;
            nn.uiX = (int) (panX + 260);
            nn.uiY = (int) (panY + 180);
            d.nodes.add(nn);
            selectedNodeId = nid;
            selectedChoiceIdx = -1;
            subTab = SubTab.NODE;
            draft.dirty = true;
            return;
        }
        if (d != null && gui.hit(dx, dy, BTN_AUTO_LAY)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            d.autoArrange();
            draft.dirty = true;
            panX = -20.0; panY = -20.0;
            return;
        }
        if (gui.hit(dx, dy, BTN_RESET_VIEW)) {
            panX = -20.0; panY = -20.0; zoom = 0.85;
            return;
        }

        if (gui.hit(dx, dy, STAB_NODE)) { subTab = SubTab.NODE; return; }
        if (gui.hit(dx, dy, STAB_CHOICE)) { subTab = SubTab.CHOICE; return; }
        if (gui.hit(dx, dy, STAB_COND)) { subTab = SubTab.COND; return; }
        if (gui.hit(dx, dy, STAB_EFF)) { subTab = SubTab.EFFECT; return; }

        if (d != null && dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            for (int i = d.nodes.size() - 1; i >= 0; i--) {
                QuestDraftModel.DraftNode n = d.nodes.get(i);
                int cx = sx(n.uiX), cy = sy(n.uiY), cw = sw(264), ch = sh(nodeHeight(n));
                if (dx >= cx && dx < cx + cw && dy >= cy && dy < cy + ch) {
                    selectedNodeId = n.id;
                    boolean hitChoice = false;
                    for (int ci = 0; ci < n.choices.size(); ci++) {
                        int ry0 = cy + sh(68 + ci * 24);
                        int ry1 = ry0 + sh(20);
                        if (dy >= ry0 && dy < ry1) {
                            selectedChoiceIdx = ci;
                            if (subTab == SubTab.NODE) subTab = SubTab.CHOICE;
                            hitChoice = true;
                            break;
                        }
                    }
                    if (!hitChoice && subTab != SubTab.NODE && n.choices.isEmpty()) {
                        subTab = SubTab.NODE;
                    }
                    dragNodeId = n.id;
                    lastDragDx = dx; lastDragDy = dy;
                    return;
                }
            }
            panning = true; lastDragDx = dx; lastDragDy = dy;
            return;
        }

        if (d != null && dx >= IX0 && dx < IX1 && dy >= IY0 && dy < IY1) {
            clickInspector(gui, draft, d, dx, dy);
        }
    }

    private void clickInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dx, double dy) {
        QuestDraftModel.DraftNode n = d.findNode(selectedNodeId);
        if (n == null) return;
        QuestDraftModel.DraftChoice c = (selectedChoiceIdx >= 0 && selectedChoiceIdx < n.choices.size()) ? n.choices.get(selectedChoiceIdx) : null;
        int x0 = IX0 + 16, x1 = IX1 - 16;

        if (subTab == SubTab.NODE) {
            if (gui.hit(dx, dy, new int[] {x0, 204, x0 + 230, 236})) {
                gui.focusField("d_id", () -> d.id, v -> { d.id = v.trim(); selectedDialogId = d.id; }, false, 48); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 204, x1, 236})) {
                d.rootNodeId = n.id; draft.dirty = true; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 260, x0 + 230, 292})) {
                gui.focusField("n_id", () -> n.id, v -> renameNodeId(d, n, v), false, 40); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 260, x1, 292})) {
                n.showServiceButtons = !n.showServiceButtons; draft.dirty = true; return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 318, x1, 496})) {
                gui.focusField("n_text", () -> n.text, v -> n.text = v, true, 600); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 514, x0 + 240, 548})) {
                addNewChoice(n); draft.dirty = true; subTab = SubTab.CHOICE; return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 250, 514, x1, 548}) && d.nodes.size() > 1) {
                d.nodes.remove(n);
                selectedNodeId = d.nodes.get(0).id;
                if (d.rootNodeId.equals(n.id)) d.rootNodeId = selectedNodeId;
                draft.dirty = true;
            }
            return;
        }

        if (c == null) {
            if (gui.hit(dx, dy, new int[] {x0, 210, x1, 246})) { addNewChoice(n); draft.dirty = true; }
            return;
        }
        // Шапка выбора
        if (gui.hit(dx, dy, new int[] {x0 + 204, 186, x0 + 246, 214})) {
            selectedChoiceIdx = (selectedChoiceIdx - 1 + n.choices.size()) % n.choices.size(); return;
        }
        if (gui.hit(dx, dy, new int[] {x0 + 252, 186, x0 + 294, 214})) {
            selectedChoiceIdx = (selectedChoiceIdx + 1) % n.choices.size(); return;
        }
        if (gui.hit(dx, dy, new int[] {x0 + 302, 186, x0 + 388, 214})) {
            addNewChoice(n); draft.dirty = true; return;
        }
        if (gui.hit(dx, dy, new int[] {x0 + 394, 186, x1, 214})) {
            n.choices.remove(selectedChoiceIdx);
            selectedChoiceIdx = n.choices.isEmpty() ? -1 : Math.max(0, selectedChoiceIdx - 1);
            draft.dirty = true; return;
        }

        if (subTab == SubTab.CHOICE) {
            if (gui.hit(dx, dy, new int[] {x0, 240, x0 + 180, 272})) { gui.focusField("c_id", () -> c.id, v -> c.id = v, false, 40); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 190, 240, x1, 272})) { gui.focusField("c_tag", () -> c.tag, v -> c.tag = v, false, 36); return; }
            if (gui.hit(dx, dy, new int[] {x0, 298, x1, 408})) { gui.focusField("c_text", () -> c.text, v -> c.text = v, true, 220); return; }
            if (gui.hit(dx, dy, new int[] {x0, 424, x1, 456})) {
                DialogHighlight[] vals = DialogHighlight.values();
                c.highlight = vals[(c.highlight.ordinal() + 1) % vals.length];
                draft.dirty = true; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 482, x1 - 180, 514})) { gui.focusField("c_next", () -> c.effNextNodeId, v -> c.effNextNodeId = v, false, 48); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 172, 482, x1 - 88, 514})) {
                gui.pickers.open(EditorPickers.Mode.NODE, "Куда ведёт этот ответ", d, id -> { c.effNextNodeId = id; draft.dirty = true; });
                return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 82, 482, x1, 514})) {
                String nid = uniqueNodeId(d, "node");
                QuestDraftModel.DraftNode nn = new QuestDraftModel.DraftNode();
                nn.id = nid; nn.text = "Продолжение разговора."; nn.showServiceButtons = false;
                nn.uiX = n.uiX + 320; nn.uiY = n.uiY + selectedChoiceIdx * 70;
                d.nodes.add(nn);
                c.effNextNodeId = nid;
                selectedNodeId = nid; selectedChoiceIdx = -1; subTab = SubTab.NODE;
                draft.dirty = true; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 532, x1, 566})) {
                int idx = 0;
                for (int i = 0; i < SERVICE_ACTIONS.length; i++) {
                    if (SERVICE_ACTIONS[i].equals(c.effServiceAction)) { idx = (i + 1) % SERVICE_ACTIONS.length; break; }
                }
                c.effServiceAction = SERVICE_ACTIONS[idx]; draft.dirty = true; return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 582, x0 + 230, 614}) && selectedChoiceIdx > 0) {
                QuestDraftModel.DraftChoice prev = n.choices.get(selectedChoiceIdx - 1);
                n.choices.set(selectedChoiceIdx - 1, c);
                n.choices.set(selectedChoiceIdx, prev);
                selectedChoiceIdx--; draft.dirty = true; return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 582, x1, 614})) {
                subTab = SubTab.EFFECT;
            }
        } else if (subTab == SubTab.COND) {
            if (gui.hit(dx, dy, new int[] {x0, 260, x1 - 92, 290})) { gui.focusField("cc_start", () -> c.condCanStartQuest, v -> c.condCanStartQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 260, x1, 290})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест для старта", null, id -> { c.condCanStartQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 314, x1 - 92, 344})) { gui.focusField("cc_turn", () -> c.condReadyTurnInQuest, v -> c.condReadyTurnInQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 314, x1, 344})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест готовый к сдаче", null, id -> { c.condReadyTurnInQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 368, x1 - 92, 398})) { gui.focusField("cc_talk", () -> c.condTalkStepQuest, v -> c.condTalkStepQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 368, x1, 398})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест с целью TALK_NPC", null, id -> { c.condTalkStepQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 422, x1 - 92, 452})) { gui.focusField("cc_reqf", () -> QuestDraftModel.joinCsv(c.condRequiredFlags), v -> c.condRequiredFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 422, x1, 452})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Обязательный флаг", null, f -> { if (!f.isEmpty() && !c.condRequiredFlags.contains(f)) { c.condRequiredFlags.add(f); draft.dirty = true; } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 476, x1 - 92, 506})) { gui.focusField("cc_forbf", () -> QuestDraftModel.joinCsv(c.condForbiddenFlags), v -> c.condForbiddenFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 476, x1, 506})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Запрещённый флаг", null, f -> { if (!f.isEmpty() && !c.condForbiddenFlags.contains(f)) { c.condForbiddenFlags.add(f); draft.dirty = true; } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 530, x1 - 92, 560})) { gui.focusField("cc_reqq", () -> QuestDraftModel.joinCsv(c.condRequiredCompleted), v -> c.condRequiredCompleted = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 530, x1, 560})) { gui.pickers.open(EditorPickers.Mode.QUEST_APPEND, "Пройденный квест", null, id -> { if (!id.isEmpty() && !c.condRequiredCompleted.contains(id)) { c.condRequiredCompleted.add(id); draft.dirty = true; } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 584, x1 - 92, 614})) { gui.focusField("cc_item", () -> c.condHasItemId, v -> c.condHasItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 584, x1, 614})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Предмет в инвентаре", null, id -> { c.condHasItemId = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 180, 622, x0 + 220, 650})) { c.condHasItemCount = Math.max(1, c.condHasItemCount - 1); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 226, 622, x0 + 266, 650})) { c.condHasItemCount++; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 276, 622, x1, 650})) { c.condHasItemStudied = c.condHasItemStudied == null ? Boolean.TRUE : (c.condHasItemStudied ? Boolean.FALSE : null); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 200, 662, x0 + 264, 690})) { c.condMinMoney = Math.max(0L, c.condMinMoney - 500L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 270, 662, x0 + 334, 690})) { c.condMinMoney = Math.max(0L, c.condMinMoney - 100L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 340, 662, x0 + 404, 690})) { c.condMinMoney += 100L; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 410, 662, x1, 690})) { c.condMinMoney += 500L; draft.dirty = true; return; }
        } else {
            if (gui.hit(dx, dy, new int[] {x0, 248, x1 - 170, 278})) { gui.focusField("ef_start", () -> c.effStartQuest, v -> c.effStartQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 162, 248, x1 - 80, 278})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Выдать квест", null, id -> { c.effStartQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 74, 248, x1, 278}) && !c.effStartQuest.isEmpty()) { gui.openQuestFromDialog(c.effStartQuest); return; }
            if (gui.hit(dx, dy, new int[] {x0, 304, x1 - 170, 334})) { gui.focusField("ef_comp", () -> c.effCompleteQuest, v -> c.effCompleteQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 162, 304, x1 - 80, 334})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Сдать квест", null, id -> { c.effCompleteQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 74, 304, x1, 334}) && !c.effCompleteQuest.isEmpty()) { gui.openQuestFromDialog(c.effCompleteQuest); return; }
            if (gui.hit(dx, dy, new int[] {x0, 360, x1 - 92, 390})) { gui.focusField("ef_talk", () -> c.effAdvanceTalkQuest, v -> c.effAdvanceTalkQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 360, x1, 390})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Засчитать TALK_NPC", null, id -> { c.effAdvanceTalkQuest = id; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 416, x1 - 92, 446})) { gui.focusField("ef_setf", () -> QuestDraftModel.joinCsv(c.effSetFlags), v -> c.effSetFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 416, x1, 446})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Поставить флаг", null, f -> { if (!f.isEmpty() && !c.effSetFlags.contains(f)) { c.effSetFlags.add(f); draft.dirty = true; } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 472, x1 - 92, 502})) { gui.focusField("ef_clrf", () -> QuestDraftModel.joinCsv(c.effClearFlags), v -> c.effClearFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 472, x1, 502})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Снять флаг", null, f -> { if (!f.isEmpty() && !c.effClearFlags.contains(f)) { c.effClearFlags.add(f); draft.dirty = true; } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 528, x1 - 92, 558})) { gui.focusField("ef_gitem", () -> c.effGiveItemId, v -> c.effGiveItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 528, x1, 558})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Выдать предмет", null, id -> { c.effGiveItemId = id; if (c.effGiveItemCount <= 0 && !id.isEmpty()) c.effGiveItemCount = 1; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 210, 566, x0 + 254, 594})) { c.effGiveItemCount = Math.max(0, c.effGiveItemCount - 1); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 260, 566, x0 + 304, 594})) { c.effGiveItemCount++; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0, 620, x1 - 92, 650})) { gui.focusField("ef_titem", () -> c.effTakeItemId, v -> c.effTakeItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 620, x1, 650})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Забрать предмет", null, id -> { c.effTakeItemId = id; if (c.effTakeItemCount <= 0 && !id.isEmpty()) c.effTakeItemCount = 1; draft.dirty = true; }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 210, 658, x0 + 254, 686})) { c.effTakeItemCount = Math.max(0, c.effTakeItemCount - 1); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 260, 658, x0 + 304, 686})) { c.effTakeItemCount++; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0, 728, x0 + 112, 756})) { c.effGiveMoney = Math.max(0L, c.effGiveMoney - 100L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 118, 728, x0 + 230, 756})) { c.effGiveMoney += 100L; draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 244, 728, x0 + 356, 756})) { c.effTakeMoney = Math.max(0L, c.effTakeMoney - 100L); draft.dirty = true; return; }
            if (gui.hit(dx, dy, new int[] {x0 + 362, 728, x1, 756})) { c.effTakeMoney += 100L; draft.dirty = true; }
        }
    }

    private void addNewChoice(QuestDraftModel.DraftNode n) {
        QuestDraftModel.DraftChoice nc = new QuestDraftModel.DraftChoice();
        nc.id = "c_" + System.currentTimeMillis() % 10000L + "_" + n.choices.size();
        nc.text = "Новый ответ";
        nc.tag = "";
        nc.highlight = DialogHighlight.NONE;
        nc.effNextNodeId = "root";
        n.choices.add(nc);
        selectedChoiceIdx = n.choices.size() - 1;
    }

    private String uniqueNodeId(QuestDraftModel.DraftDialog d, String prefix) {
        int i = 1;
        while (d.findNode(prefix + "_" + i) != null) i++;
        return prefix + "_" + i;
    }

    private void renameNodeId(QuestDraftModel.DraftDialog d, QuestDraftModel.DraftNode n, String nextId) {
        String clean = nextId == null ? "" : nextId.trim();
        if (clean.isEmpty() || clean.equals(n.id)) {
            n.id = clean;
            return;
        }
        String old = n.id;
        n.id = clean;
        selectedNodeId = clean;
        if (old.equals(d.rootNodeId)) {
            d.rootNodeId = clean;
        }
        for (QuestDraftModel.DraftNode other : d.nodes) {
            for (QuestDraftModel.DraftChoice c : other.choices) {
                if (old.equals(c.effNextNodeId)) {
                    c.effNextNodeId = clean;
                }
            }
        }
    }

    public void mouseDrag(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftDialog d = ensureValid(draft);
        if (panning) {
            panX -= (dx - lastDragDx) / zoom;
            panY -= (dy - lastDragDy) / zoom;
            lastDragDx = dx; lastDragDy = dy;
            return;
        }
        if (btn == 0 && d != null && dragNodeId != null) {
            QuestDraftModel.DraftNode n = d.findNode(dragNodeId);
            if (n != null) {
                n.uiX += (int) Math.round((dx - lastDragDx) / zoom);
                n.uiY += (int) Math.round((dy - lastDragDy) / zoom);
                lastDragDx = dx; lastDragDy = dy;
                draft.dirty = true;
            }
        }
    }

    public void mouseReleased() {
        dragNodeId = null;
        panning = false;
    }

    public void mouseWheel(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, boolean up) {
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int vis = (LIST_Y1 - LIST_Y0) / LIST_ROW;
            listScroll = Math.max(0, Math.min(Math.max(0, draft.dialogs.size() - vis), listScroll + (up ? -1 : 1)));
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

    private int sx(double wx) { return GX0 + (int) Math.round((wx - panX) * zoom); }
    private int sy(double wy) { return GY0 + (int) Math.round((wy - panY) * zoom); }
    private int sw(double w) { return Math.max(1, (int) Math.round(w * zoom)); }
    private int sh(double h) { return Math.max(1, (int) Math.round(h * zoom)); }
    private float zf() { return (float) Math.max(0.55, Math.min(1.25, zoom)); }
}
