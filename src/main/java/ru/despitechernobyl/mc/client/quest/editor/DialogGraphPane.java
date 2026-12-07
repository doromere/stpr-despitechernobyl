package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.quest.DialogHighlight;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.TimeOfDayFilter;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Вкладка 1 визуального редактора: граф узлов диалога, живые стрелки переходов,
 * подсветка доступных для игрока веток, плавная камера, контекстное меню по ПКМ,
 * редактор условий, моральных развязок и привязки скриптовых сцен.
 */
public final class DialogGraphPane {

    private enum SubTab {
        NODE,
        CHOICE,
        COND,
        EFFECT,
        ENTRY
    }

    private static final String[] SERVICE_ACTIONS = {
            "", "open_trade", "open_buyback", "open_repair", "open_research", "medic_heal", "close"
    };

    private static final int LIST_X0 = 56, LIST_X1 = 314, LIST_Y0 = 176, LIST_Y1 = 986, LIST_ROW = 50;
    private static final int[] BTN_ADD_DLG = {56, 132, 180, 166};
    private static final int[] BTN_DEL_DLG = {188, 132, 314, 166};

    private static final int GX0 = 326, GX1 = 1346, GY0 = 176, GY1 = 986;
    private static final int[] BTN_ADD_NODE = {326, 132, 434, 166};
    private static final int[] BTN_AUTO_LAY = {442, 132, 608, 166};
    private static final int[] BTN_RESET_VIEW = {616, 132, 742, 166};

    private static final int IX0 = 1358, IX1 = 1864, IY0 = 176, IY1 = 986;
    private static final int[] STAB_NODE   = {1358, 132, 1456, 166};
    private static final int[] STAB_CHOICE = {1460, 132, 1558, 166};
    private static final int[] STAB_COND   = {1562, 132, 1660, 166};
    private static final int[] STAB_EFF    = {1664, 132, 1762, 166};
    private static final int[] STAB_ENTRY  = {1766, 132, 1864, 166};

    private static final int ENTRY_LIST_Y0 = 224, ENTRY_LIST_Y1 = 348, ENTRY_LIST_ROW = 30;

    private String selectedDialogId = "";
    private String selectedNodeId = "root";
    private int selectedChoiceIdx = 0;
    private int selectedEntryIdx = 0;
    private SubTab subTab = SubTab.NODE;
    private final SmoothScroll listScroll = new SmoothScroll();
    private final SmoothScroll entryScroll = new SmoothScroll();

    private double panX = -20.0, panY = -20.0, zoom = 0.85;
    private double targetPanX = -20.0, targetPanY = -20.0, targetZoom = 0.85;
    private long lastFrameNanos = 0L;

    private String dragNodeId = null;
    private double dragStartMouseX, dragStartMouseY;
    private int dragStartNodeX, dragStartNodeY;
    private boolean dragNodeMoved = false;

    private boolean panning = false;
    private int panButton = -1;
    private double lastDragDx, lastDragDy;

    // Разделение ПКМ-клик (контекстное меню) и ПКМ-перетаскивание (панорама)
    private boolean rightDownOnGraph = false;
    private double rightStartX, rightStartY;
    private boolean rightMoved = false;
    private final List<int[]> closeBadges = new ArrayList<>();

    // Кеш доступности веток и правил входа (устраняет лаг пересборки каталога на каждый кадр)
    private final Map<String, Boolean> cachedAvail = new HashMap<>();
    private final List<Boolean> cachedEntryMatches = new ArrayList<>();
    private int cachedActiveEntryIdx = -1;
    private String cachedResolvedEntryNodeId = "";
    private int cachedRev = -1;
    private long cachedAtMs = 0L;
    private String cachedDlgId = "";

    public void selectDialog(QuestDraftModel draft, String dialogId) {
        this.selectedDialogId = dialogId == null ? "" : dialogId;
        QuestDraftModel.DraftDialog d = draft.findDialog(this.selectedDialogId);
        this.selectedNodeId = d != null ? d.rootNodeId : "";
        this.selectedChoiceIdx = 0;
        this.selectedEntryIdx = 0;
        this.entryScroll.jumpTo(0, 0);
        this.cachedRev = -1;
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
                if (n == null) {
                    n = d.nodes.get(0);
                }
                selectedNodeId = n.id;
            }
            if (n != null) {
                if (n.choices.isEmpty()) {
                    selectedChoiceIdx = -1;
                } else if (selectedChoiceIdx < 0 || selectedChoiceIdx >= n.choices.size()) {
                    selectedChoiceIdx = 0;
                }
            }
            if (d.entryRules.isEmpty()) {
                selectedEntryIdx = -1;
            } else if (selectedEntryIdx < 0 || selectedEntryIdx >= d.entryRules.size()) {
                selectedEntryIdx = 0;
            }
        }
        return d;
    }

    private void tickCamera() {
        long now = System.nanoTime();
        double dt = lastFrameNanos == 0L ? 0.0 : Math.min(0.1, (now - lastFrameNanos) / 1.0e9);
        lastFrameNanos = now;
        if (dt <= 0.0) {
            return;
        }
        double k = 1.0 - Math.exp(-18.0 * dt);
        panX = lerpSnap(panX, targetPanX, k, 0.05);
        panY = lerpSnap(panY, targetPanY, k, 0.05);
        zoom = lerpSnap(zoom, targetZoom, k, 0.001);
    }

    private static double lerpSnap(double cur, double dst, double k, double eps) {
        double d = dst - cur;
        if (Math.abs(d) < eps) {
            return dst;
        }
        return cur + d * k;
    }

    private void refreshAvailabilityCache(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d) {
        if (d == null) {
            cachedAvail.clear();
            cachedEntryMatches.clear();
            cachedActiveEntryIdx = -1;
            cachedResolvedEntryNodeId = "";
            cachedDlgId = "";
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (cachedRev == draft.getRevision() && d.id.equals(cachedDlgId) && (nowMs - cachedAtMs) < 1000L) {
            return;
        }
        cachedAvail.clear();
        cachedEntryMatches.clear();
        cachedActiveEntryIdx = -1;
        QuestCatalog catalog = draft.cachedCatalog();
        PlayerQuestData pData = ClientQuestState.getData();
        PlayerInventory inv = ClientInventoryState.get();
        MoneyBalance bal = new MoneyBalance(ClientBalanceState.getBalance());
        long nowSec = nowMs / 1000L;
        boolean night = gui.player() != null && ((gui.player().world.getWorldTime() % 24000L) >= 13000L);

        for (int ri = 0; ri < d.entryRules.size(); ri++) {
            QuestDraftModel.DraftEntryRule rule = d.entryRules.get(ri);
            boolean exists = !rule.targetNodeId.isEmpty() && d.findNode(rule.targetNodeId) != null;
            boolean ok = exists && QuestEngine.evaluateCondition(rule.toCore().getCondition(), "", pData, inv, bal, catalog, night, nowSec);
            cachedEntryMatches.add(ok);
            if (ok && cachedActiveEntryIdx < 0) {
                cachedActiveEntryIdx = ri;
            }
        }
        DialogTree builtTree = catalog.dialog(d.id);
        cachedResolvedEntryNodeId = builtTree != null
                ? QuestEngine.resolveEntryNodeId(builtTree, "", pData, inv, bal, catalog, night, nowSec)
                : d.rootNodeId;

        for (QuestDraftModel.DraftNode n : d.nodes) {
            for (int ci = 0; ci < n.choices.size(); ci++) {
                QuestDraftModel.DraftChoice ch = n.choices.get(ci);
                boolean avail = QuestEngine.evaluateCondition(ch.toCore().getCondition(), "", pData, inv, bal, catalog, night, nowSec);
                cachedAvail.put(availKey(n.id, ci), avail);
            }
        }
        cachedRev = draft.getRevision();
        cachedDlgId = d.id;
        cachedAtMs = nowMs;
    }

    private boolean isChoiceAvailable(String nodeId, int choiceIdx) {
        Boolean v = cachedAvail.get(availKey(nodeId, choiceIdx));
        return v == null || v;
    }

    private static String availKey(String nodeId, int ci) {
        return nodeId + ":" + ci;
    }

    private int nodeHeight(QuestDraftModel.DraftNode n) {
        return 76 + Math.max(1, n.choices.size()) * 24;
    }

    public void draw(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        QuestDraftModel.DraftDialog d = ensureValid(draft);
        updateLiveDrag(gui, draft, d, dmx, dmy);
        tickCamera();
        refreshAvailabilityCache(gui, draft, d);

        gui.btn(BTN_ADD_DLG, "+ Диалог", gui.hit(dmx, dmy, BTN_ADD_DLG));
        gui.btn(BTN_DEL_DLG, "- Удалить", !draft.dialogs.isEmpty() && gui.hit(dmx, dmy, BTN_DEL_DLG));
        drawDialogList(gui, draft, dmx, dmy);

        gui.btn(BTN_ADD_NODE, "+ Узел", d != null && gui.hit(dmx, dmy, BTN_ADD_NODE));
        gui.btn(BTN_AUTO_LAY, "Авто-раскладка", d != null && gui.hit(dmx, dmy, BTN_AUTO_LAY));
        gui.btn(BTN_RESET_VIEW, "Сброс вида", gui.hit(dmx, dmy, BTN_RESET_VIEW));
        gui.textMid("Зел: доступно · Жёлт: сюжет · [ВХОД #N]: автостарт (" + (d == null ? 0 : d.entryRules.size()) + ")  |  " + Math.round(zoom * 100.0) + "%",
                754, 149, 11.5F, 0xFF8A909B, 0.0F, false, 586);

        drawGraphCanvas(gui, d, dmx, dmy);

        drawSubTab(gui, STAB_NODE, "Узел", subTab == SubTab.NODE, dmx, dmy);
        drawSubTab(gui, STAB_CHOICE, "Ответ", subTab == SubTab.CHOICE, dmx, dmy);
        drawSubTab(gui, STAB_COND, "Условия", subTab == SubTab.COND, dmx, dmy);
        drawSubTab(gui, STAB_EFF, "Развязка", subTab == SubTab.EFFECT, dmx, dmy);
        drawSubTab(gui, STAB_ENTRY, d != null && !d.entryRules.isEmpty() ? ("Входы (" + d.entryRules.size() + ")") : "Входы",
                subTab == SubTab.ENTRY, dmx, dmy);
        drawInspector(gui, draft, d, dmx, dmy);
    }

    private void drawSubTab(GuiQuestEditor gui, int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = gui.hit(dmx, dmy, r);
        gui.box(r[0], r[1], r[2], r[3], active ? 0xFFFFFFFF : (hov ? 0xFF282C34 : 0xFF1F2229),
                active ? 0xFFFFFFFF : 0xFF343842);
        gui.textCenter(label, (r[0] + r[2]) / 2.0F, r[1] + 10, 12.0F, active ? 0xFF111111 : 0xFFEAEAEA, 0.1F, true, r[2] - r[0] - 6);
    }

    private void drawDialogList(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        gui.box(LIST_X0, LIST_Y0, LIST_X1, LIST_Y1, 0xFF131418, 0xFF2B2E36);
        int visible = (LIST_Y1 - LIST_Y0 - 8) / LIST_ROW;
        int maxScroll = Math.max(0, draft.dialogs.size() - visible);
        listScroll.tick(maxScroll);
        int scrollPx = listScroll.pixels(LIST_ROW);

        gui.scissor(LIST_X0 + 2, LIST_Y0 + 2, LIST_X1 - 2, LIST_Y1 - 2);
        for (int i = 0; i < draft.dialogs.size(); i++) {
            int y0 = LIST_Y0 + 4 + i * LIST_ROW - scrollPx;
            int y1 = y0 + LIST_ROW - 4;
            if (y1 < LIST_Y0 || y0 > LIST_Y1) {
                continue;
            }
            QuestDraftModel.DraftDialog dd = draft.dialogs.get(i);
            boolean sel = dd.id.equals(selectedDialogId);
            boolean hov = dmx >= LIST_X0 + 4 && dmx < LIST_X1 - 4 && dmy >= y0 && dmy < y1 && dmy >= LIST_Y0 && dmy < LIST_Y1;
            gui.box(LIST_X0 + 4, y0, LIST_X1 - 4, y1, sel ? 0xFF282C36 : (hov ? 0xFF22252D : 0xFF1A1C21),
                    sel ? 0xFFFFFFFF : 0xFF2C3039);
            if (sel) {
                gui.rect(LIST_X0 + 4, y0 + 2, LIST_X0 + 7, y1 - 2, 0xFFFFFFFF);
            }
            gui.textMid(dd.id, LIST_X0 + 14, y0 + 15, 12.5F, sel ? 0xFFFFFFFF : 0xFFE2E4E9, 0.0F, sel, 232);
            gui.textMid("Узлов: " + dd.nodes.size() + " · старт: " + dd.rootNodeId, LIST_X0 + 14, y0 + 33, 10.5F, 0xFF7D838E, 0.0F, false, 232);
        }
        gui.endScissor();
    }

    private void drawGraphCanvas(GuiQuestEditor gui, QuestDraftModel.DraftDialog d, double dmx, double dmy) {
        gui.box(GX0, GY0, GX1, GY1, 0xFF0E1014, 0xFF2B2E36);
        gui.scissor(GX0 + 2, GY0 + 2, GX1 - 2, GY1 - 2);

        gui.drawGridBatch(GX0, GY0, GX1, GY1, panX, panY, zoom, 0xFF171A21);

        if (d == null) {
            gui.textCenter("Нажмите [+ Диалог] слева, чтобы создать дерево", (GX0 + GX1) / 2.0F, (GY0 + GY1) / 2.0F - 10, 15.0F, 0xFF7D838E, 0.0F, false, 600);
            gui.endScissor();
            return;
        }

        // 1. Провода: сначала второстепенные (приглушённые), потом провода выбранного узла (яркие) — одним батчем OpenGL
        closeBadges.clear();
        gui.beginWires();
        drawWiresPass(gui, d, false);
        drawWiresPass(gui, d, true);
        gui.endWires();
        for (int[] badge : closeBadges) {
            gui.textMid("[X]", badge[0], badge[1], 10.5F * zf(), 0xFF8A909B, 0.0F, true, 40);
        }

        // 2. Карточки узлов (с отсечением невидимых за экраном)
        for (QuestDraftModel.DraftNode n : d.nodes) {
            int cx = sx(n.uiX), cy = sy(n.uiY), cw = sw(264), ch = sh(nodeHeight(n));
            if (cx + cw < GX0 - 40 || cx > GX1 + 40 || cy + ch < GY0 - 40 || cy > GY1 + 40) {
                continue;
            }
            boolean isRoot = n.id.equals(d.rootNodeId);
            int entryIdx = firstEntryRuleIndexFor(d, n.id);
            boolean isLiveEntry = n.id.equals(cachedResolvedEntryNodeId);
            boolean isSel = n.id.equals(selectedNodeId);
            boolean isHov = dmx >= cx && dmx < cx + cw && dmy >= cy && dmy < cy + ch && dmx >= GX0 && dmx < GX1 && dmy >= GY0 && dmy < GY1;

            int border = isSel ? 0xFFFFFFFF
                    : (isLiveEntry ? 0xFF7FB77E
                    : (entryIdx >= 0 ? 0xFFE8B84A
                    : (isHov ? 0xFF6A7385 : (isRoot ? 0xFF7AD3FF : 0xFF363C47))));
            int fill = isSel ? 0xFF1D2129 : 0xFF171A20;
            gui.box(cx, cy, cx + cw, cy + ch, fill, border);
            int hdrH = Math.max(16, sh(28));
            int hdrFill = isSel ? 0xFF2B313D
                    : (isLiveEntry ? 0xFF1E3024
                    : (entryIdx >= 0 ? 0xFF2E281B
                    : (isRoot ? 0xFF1E2B38 : 0xFF21252E)));
            gui.rect(cx + 1, cy + 1, cx + cw - 1, cy + hdrH, hdrFill);
            if (isSel) {
                gui.rect(cx, cy, cx + cw, cy + 2, 0xFFFFFFFF);
            }

            String prefix = entryIdx >= 0 ? ("[ВХОД #" + (entryIdx + 1) + "] ") : (isRoot ? "[START] " : "");
            int hdrCol = isLiveEntry ? 0xFF8CE08A
                    : (entryIdx >= 0 ? 0xFFE8B84A
                    : (isRoot ? 0xFF7AD3FF : 0xFFFFFFFF));
            gui.textMid(prefix + n.id, cx + 8, cy + sh(14), 11.5F * zf(), hdrCol, 0.0F, true, cw - 62);
            if (n.showServiceButtons) {
                gui.textMidRight("[Услуги]", cx + cw - 6, cy + sh(14), 9.5F * zf(), 0xFF8A909B, 0.0F, false, 54);
            }

            String snip = n.text.replace('\n', ' ');
            gui.text(snip.isEmpty() ? "(пустая реплика)" : snip, cx + 8, cy + sh(36), 10.5F * zf(), 0xFFB0B6C0, 0.0F, false, cw - 16);

            if (n.choices.isEmpty()) {
                gui.text("(нет ответов · ПКМ для добавления)", cx + 8, cy + sh(68), 9.5F * zf(), 0xFF606670, 0.0F, false, cw - 16);
            } else {
                for (int ci = 0; ci < n.choices.size(); ci++) {
                    QuestDraftModel.DraftChoice chObj = n.choices.get(ci);
                    int ry0 = cy + sh(68 + ci * 24);
                    int ry1 = ry0 + sh(20);
                    boolean selChoice = isSel && ci == selectedChoiceIdx;
                    boolean avail = isChoiceAvailable(n.id, ci);
                    int col = wireColor(chObj, avail);
                    gui.box(cx + 6, ry0, cx + cw - 6, ry1,
                            selChoice ? 0xFF2E3440 : 0xFF13151A,
                            selChoice ? 0xFFFFFFFF : 0xFF282C36);
                    gui.rect(cx + 8, ry0 + 3, cx + 11, ry1 - 3, avail ? 0xFF7FB77E : 0xFF555962);

                    String qBadge = buildChoiceBadge(chObj);
                    float badgeW = qBadge.isEmpty() ? 0.0F : 76.0F;
                    gui.textMid(chObj.text.isEmpty() ? chObj.id : chObj.text, cx + 16, (ry0 + ry1) / 2.0F,
                            10.0F * zf(), selChoice ? 0xFFFFFFFF : col, 0.0F, selChoice, Math.max(40, cw - 24 - badgeW));
                    if (!qBadge.isEmpty()) {
                        int badgeCol = !chObj.effPlaySceneId.isEmpty() ? 0xFF7AD3FF : 0xFFE8B84A;
                        gui.textMidRight(qBadge, cx + cw - 10, (ry0 + ry1) / 2.0F, 9.0F * zf(), badgeCol, 0.0F, false, 74);
                    }
                }
            }
        }
        gui.endScissor();
    }

    private void drawWiresPass(GuiQuestEditor gui, QuestDraftModel.DraftDialog d, boolean selectedOnly) {
        for (QuestDraftModel.DraftNode n : d.nodes) {
            boolean nodeSel = n.id.equals(selectedNodeId);
            if (selectedOnly != nodeSel) {
                continue;
            }
            int nx0 = sx(n.uiX), ny0 = sy(n.uiY), nw = sw(264);
            for (int ci = 0; ci < n.choices.size(); ci++) {
                QuestDraftModel.DraftChoice ch = n.choices.get(ci);
                boolean avail = isChoiceAvailable(n.id, ci);
                boolean exactChoice = nodeSel && ci == selectedChoiceIdx;
                int baseColor = wireColor(ch, avail);
                int wireColor = exactChoice ? 0xFFFFFFFF : (nodeSel ? baseColor : dimColor(baseColor));
                float thick = exactChoice ? 2.5F : (nodeSel ? 2.0F : 1.3F);

                int portX = nx0 + nw;
                int portY = ny0 + sh(68 + ci * 24 + 10);

                String targetId = ch.effNextNodeId.isEmpty() ? d.rootNodeId : ch.effNextNodeId;
                if ("close".equals(targetId) || "close".equals(ch.effServiceAction)) {
                    gui.lineSeg(portX, portY, portX + sw(26), portY, thick, wireColor);
                    closeBadges.add(new int[] {portX + sw(30), portY});
                    continue;
                }
                QuestDraftModel.DraftNode target = d.findNode(targetId);
                if (target == null) {
                    continue;
                }
                if (target == n) {
                    int loopY = ny0 - sh(18);
                    gui.lineSeg(portX, portY, portX + sw(16), portY, thick, wireColor);
                    gui.lineSeg(portX + sw(16), portY, portX + sw(16), loopY, thick, wireColor);
                    gui.lineSeg(portX + sw(16), loopY, nx0 + sw(20), loopY, thick, wireColor);
                    gui.lineSeg(nx0 + sw(20), loopY, nx0 + sw(20), ny0, thick, wireColor);
                    continue;
                }
                int tx = sx(target.uiX);
                int ty = sy(target.uiY) + sh(15);
                int midX = (portX + tx) / 2 + (ci - n.choices.size() / 2) * 8;
                if (tx < portX + 20) {
                    int dropY = (ny0 < ty ? Math.max(ny0 + sh(nodeHeight(n)), ty) : Math.min(ny0, ty)) + sh(18);
                    gui.lineSeg(portX, portY, portX + sw(18), portY, thick, wireColor);
                    gui.lineSeg(portX + sw(18), portY, portX + sw(18), dropY, thick, wireColor);
                    gui.lineSeg(portX + sw(18), dropY, tx - sw(18), dropY, thick, wireColor);
                    gui.lineSeg(tx - sw(18), dropY, tx - sw(18), ty, thick, wireColor);
                    gui.lineSeg(tx - sw(18), ty, tx, ty, thick, wireColor);
                } else {
                    gui.lineSeg(portX, portY, midX, portY, thick, wireColor);
                    gui.lineSeg(midX, portY, midX, ty, thick, wireColor);
                    gui.lineSeg(midX, ty, tx, ty, thick, wireColor);
                }
                gui.lineSeg(tx - 6, ty - 4, tx, ty, thick, wireColor);
                gui.lineSeg(tx - 6, ty + 4, tx, ty, thick, wireColor);
            }
        }
    }

    private static String buildChoiceBadge(QuestDraftModel.DraftChoice chObj) {
        if (!chObj.effPlaySceneId.isEmpty()) {
            return "Сцена:" + chObj.effPlaySceneId;
        }
        if (!chObj.effCompleteQuest.isEmpty()) {
            return "Сдача:" + chObj.effCompleteQuest;
        }
        if (!chObj.effStartQuest.isEmpty()) {
            return "Старт:" + chObj.effStartQuest;
        }
        if (!chObj.effSetFlags.isEmpty()) {
            return "+" + chObj.effSetFlags.get(0);
        }
        return "";
    }

    private static int dimColor(int argb) {
        int r = ((argb >> 16) & 0xFF) * 65 / 100;
        int g = ((argb >> 8) & 0xFF) * 65 / 100;
        int b = (argb & 0xFF) * 65 / 100;
        return 0xAA000000 | (r << 16) | (g << 8) | b;
    }

    private int wireColor(QuestDraftModel.DraftChoice ch, boolean avail) {
        if (!avail) {
            return 0xFF525763;
        }
        if (ch.highlight == DialogHighlight.MAIN_QUEST || (!ch.effCompleteQuest.isEmpty() && ch.highlight != DialogHighlight.SIDE_QUEST)) {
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
        if (subTab == SubTab.ENTRY) {
            drawInspectorEntry(gui, draft, d, dmx, dmy);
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

    private int firstEntryRuleIndexFor(QuestDraftModel.DraftDialog d, String nodeId) {
        if (d == null || nodeId == null) {
            return -1;
        }
        for (int i = 0; i < d.entryRules.size(); i++) {
            if (nodeId.equals(d.entryRules.get(i).targetNodeId)) {
                return i;
            }
        }
        return -1;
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

        gui.text("Вариантов ответа: " + n.choices.size() + " · ПКМ по узлу на схеме для быстрых действий",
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

        gui.drawField(new int[] {x0, 482, x1 - 180, 514}, "c_next", "Переход (пусто = пересчёт входа, close = выход)", c.effNextNodeId, gui.isFocused("c_next"));
        gui.btn(new int[] {x1 - 172, 482, x1 - 88, 514}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 172, 482, x1 - 88, 514}));
        gui.btn(new int[] {x1 - 82, 482, x1, 514}, "+ Узел", gui.hit(dmx, dmy, new int[] {x1 - 82, 482, x1, 514}));

        String actLabel = c.effServiceAction.isEmpty() ? "нет" : c.effServiceAction;
        gui.btn(new int[] {x0, 532, x1, 566}, "Действие услуги NPC: " + actLabel, gui.hit(dmx, dmy, new int[] {x0, 532, x1, 566}));

        gui.btn(new int[] {x0, 582, x0 + 230, 614}, "Поднять ответ вверх", selectedChoiceIdx > 0 && gui.hit(dmx, dmy, new int[] {x0, 582, x0 + 230, 614}));
        gui.btn(new int[] {x0 + 240, 582, x1, 614}, "Квесты и сцена -> [Развязка]", gui.hit(dmx, dmy, new int[] {x0 + 240, 582, x1, 614}));
    }

    private void drawInspectorCond(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (!drawChoiceHeader(gui, n, c, x0, x1, dmx, dmy)) {
            return;
        }
        boolean avail = isChoiceAvailable(n.id, selectedChoiceIdx);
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

        gui.btn(new int[] {x0, 704, x1, 734}, "Время суток: " + c.condTimeOfDay.getLabel(),
                gui.hit(dmx, dmy, new int[] {x0, 704, x1, 734}));
    }

    private void drawInspectorEntry(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dmx, double dmy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        boolean hasSel = selectedEntryIdx >= 0 && selectedEntryIdx < d.entryRules.size();

        // Верхняя панель действий с правилами входа
        gui.btn(new int[] {x0, 186, x0 + 104, 216}, "+ Правило", gui.hit(dmx, dmy, new int[] {x0, 186, x0 + 104, 216}));
        gui.btn(new int[] {x0 + 110, 186, x0 + 278, 216}, "Шаблон квеста", gui.hit(dmx, dmy, new int[] {x0 + 110, 186, x0 + 278, 216}));
        gui.btn(new int[] {x0 + 284, 186, x0 + 324, 216}, "\u2191", hasSel && selectedEntryIdx > 0 && gui.hit(dmx, dmy, new int[] {x0 + 284, 186, x0 + 324, 216}));
        gui.btn(new int[] {x0 + 330, 186, x0 + 370, 216}, "\u2193", hasSel && selectedEntryIdx + 1 < d.entryRules.size() && gui.hit(dmx, dmy, new int[] {x0 + 330, 186, x0 + 370, 216}));
        gui.btn(new int[] {x0 + 376, 186, x1, 216}, "Удал.", hasSel && gui.hit(dmx, dmy, new int[] {x0 + 376, 186, x1, 216}));

        // Список правил сверху вниз (побеждает первое совпавшее)
        gui.box(x0, ENTRY_LIST_Y0, x1, ENTRY_LIST_Y1, 0xFF111317, 0xFF2B2E36);
        int visible = (ENTRY_LIST_Y1 - ENTRY_LIST_Y0 - 4) / ENTRY_LIST_ROW;
        int maxScroll = Math.max(0, d.entryRules.size() - visible);
        entryScroll.tick(maxScroll);
        int scrollPx = entryScroll.pixels(ENTRY_LIST_ROW);

        if (d.entryRules.isEmpty()) {
            gui.textCenter("Правил входа нет — всегда открывается [START] " + d.rootNodeId,
                    (x0 + x1) * 0.5F, ENTRY_LIST_Y0 + 36, 11.5F, 0xFF8A909B, 0.0F, false, x1 - x0 - 16);
            gui.textCenter("Нажмите «+ Правило» или «Шаблон квеста» выше",
                    (x0 + x1) * 0.5F, ENTRY_LIST_Y0 + 60, 11.0F, 0xFF6B717D, 0.0F, false, x1 - x0 - 16);
        } else {
            gui.scissor(x0 + 2, ENTRY_LIST_Y0 + 2, x1 - 2, ENTRY_LIST_Y1 - 2);
            for (int i = 0; i < d.entryRules.size(); i++) {
                int y0 = ENTRY_LIST_Y0 + 2 + i * ENTRY_LIST_ROW - scrollPx;
                int y1 = y0 + ENTRY_LIST_ROW - 3;
                if (y1 < ENTRY_LIST_Y0 || y0 > ENTRY_LIST_Y1) {
                    continue;
                }
                QuestDraftModel.DraftEntryRule rule = d.entryRules.get(i);
                boolean sel = i == selectedEntryIdx;
                boolean matched = i < cachedEntryMatches.size() && cachedEntryMatches.get(i);
                boolean winner = i == cachedActiveEntryIdx;
                boolean hov = dmx >= x0 + 3 && dmx < x1 - 3 && dmy >= y0 && dmy < y1 && dmy >= ENTRY_LIST_Y0 && dmy < ENTRY_LIST_Y1;
                gui.box(x0 + 3, y0, x1 - 3, y1, sel ? 0xFF282D38 : (hov ? 0xFF1E222B : 0xFF171A20),
                        sel ? 0xFFFFFFFF : (winner ? 0xFF7FB77E : 0xFF2B2F39));
                int barCol = winner ? 0xFF7FB77E : (matched ? 0xFFE8B84A : 0xFF4A4F5A);
                gui.rect(x0 + 4, y0 + 2, x0 + 7, y1 - 2, barCol);
                String summary = "#" + (i + 1) + " -> " + (rule.targetNodeId.isEmpty() ? "(не выбран)" : rule.targetNodeId);
                if (!rule.label.isEmpty()) {
                    summary += " · " + rule.label;
                }
                gui.textMid(summary, x0 + 14, (y0 + y1) * 0.5F, 11.0F,
                        sel ? 0xFFFFFFFF : (winner ? 0xFF8CE08A : 0xFFD8DCE2), 0.0F, sel || winner, x1 - x0 - 24);
            }
            gui.endScissor();
        }

        String liveStatus = cachedActiveEntryIdx >= 0
                ? ("Сейчас откроется: [ВХОД #" + (cachedActiveEntryIdx + 1) + "] -> " + cachedResolvedEntryNodeId)
                : ("Сейчас откроется: [START] " + d.rootNodeId + " (по умолчанию)");
        gui.text(liveStatus, x0, 356, 11.5F, cachedActiveEntryIdx >= 0 ? 0xFF7FB77E : 0xFF7AD3FF, 0.0F, true, x1 - x0);

        if (!hasSel) {
            return;
        }
        QuestDraftModel.DraftEntryRule r = d.entryRules.get(selectedEntryIdx);

        gui.drawField(new int[] {x0, 392, x1 - 162, 420}, "er_node", "Целевой узел входа", r.targetNodeId, gui.isFocused("er_node"));
        gui.btn(new int[] {x1 - 156, 392, x1 - 78, 420}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 156, 392, x1 - 78, 420}));
        gui.btn(new int[] {x1 - 72, 392, x1, 420}, "К узлу", d.findNode(r.targetNodeId) != null && gui.hit(dmx, dmy, new int[] {x1 - 72, 392, x1, 420}));

        gui.drawField(new int[] {x0, 442, x1, 470}, "er_lbl", "Подпись правила (подсказка в списке)", r.label, gui.isFocused("er_lbl"));

        gui.drawField(new int[] {x0, 492, x1 - 92, 520}, "er_turn", "Готов сдать квест", r.condReadyTurnInQuest, gui.isFocused("er_turn"));
        gui.btn(new int[] {x1 - 84, 492, x1, 520}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 492, x1, 520}));

        gui.drawField(new int[] {x0, 542, x1 - 182, 570}, "er_act", "Квест активен (ID)", r.condActiveQuest, gui.isFocused("er_act"));
        String stLabel = r.condActiveStage == null ? "Этап: любой" : ("Этап: " + r.condActiveStage);
        gui.btn(new int[] {x1 - 176, 542, x1 - 90, 570}, stLabel, gui.hit(dmx, dmy, new int[] {x1 - 176, 542, x1 - 90, 570}));
        gui.btn(new int[] {x1 - 84, 542, x1, 570}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 542, x1, 570}));

        gui.drawField(new int[] {x0, 592, x1 - 92, 620}, "er_start", "Можно начать квест", r.condCanStartQuest, gui.isFocused("er_start"));
        gui.btn(new int[] {x1 - 84, 592, x1, 620}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 592, x1, 620}));

        gui.drawField(new int[] {x0, 642, x1 - 92, 670}, "er_done", "Пройдены квесты (через ,)", QuestDraftModel.joinCsv(r.condRequiredCompleted), gui.isFocused("er_done"));
        gui.btn(new int[] {x1 - 84, 642, x1, 670}, "+ Квест", gui.hit(dmx, dmy, new int[] {x1 - 84, 642, x1, 670}));

        gui.drawField(new int[] {x0, 692, x1 - 92, 720}, "er_talk", "Ждёт разговора (TALK_NPC)", r.condTalkStepQuest, gui.isFocused("er_talk"));
        gui.btn(new int[] {x1 - 84, 692, x1, 720}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 84, 692, x1, 720}));

        gui.drawField(new int[] {x0, 742, x1 - 92, 770}, "er_reqf", "Нужны флаги (через ,)", QuestDraftModel.joinCsv(r.condRequiredFlags), gui.isFocused("er_reqf"));
        gui.btn(new int[] {x1 - 84, 742, x1, 770}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 742, x1, 770}));

        gui.drawField(new int[] {x0, 792, x1 - 92, 820}, "er_forbf", "Запрещены флаги (через ,)", QuestDraftModel.joinCsv(r.condForbiddenFlags), gui.isFocused("er_forbf"));
        gui.btn(new int[] {x1 - 84, 792, x1, 820}, "+ Флаг", gui.hit(dmx, dmy, new int[] {x1 - 84, 792, x1, 820}));

        gui.drawField(new int[] {x0, 842, x1 - 92, 870}, "er_item", "Есть предмет (ID)", r.condHasItemId, gui.isFocused("er_item"));
        gui.btn(new int[] {x1 - 84, 842, x1, 870}, "Предм.", gui.hit(dmx, dmy, new int[] {x1 - 84, 842, x1, 870}));

        gui.text("Кол-во: " + r.condHasItemCount, x0, 886, 11.5F, 0xFFEAEAEA, 0.0F, false, 90);
        gui.btn(new int[] {x0 + 94, 880, x0 + 128, 908}, "-", gui.hit(dmx, dmy, new int[] {x0 + 94, 880, x0 + 128, 908}));
        gui.btn(new int[] {x0 + 132, 880, x0 + 166, 908}, "+", gui.hit(dmx, dmy, new int[] {x0 + 132, 880, x0 + 166, 908}));
        String stCond = r.condHasItemStudied == null ? "Изуч: любой" : (r.condHasItemStudied ? "Изуч: ДА" : "Изуч: НЕТ");
        gui.btn(new int[] {x0 + 172, 880, x0 + 314, 908}, stCond, gui.hit(dmx, dmy, new int[] {x0 + 172, 880, x0 + 314, 908}));
        gui.btn(new int[] {x0 + 320, 880, x1, 908}, r.condTimeOfDay.getLabel(), gui.hit(dmx, dmy, new int[] {x0 + 320, 880, x1, 908}));

        gui.text("Мин. \u20bd: " + r.condMinMoney, x0, 924, 11.5F, 0xFFE8B84A, 0.0F, false, 160);
        gui.btn(new int[] {x0 + 166, 918, x0 + 232, 946}, "-500", gui.hit(dmx, dmy, new int[] {x0 + 166, 918, x0 + 232, 946}));
        gui.btn(new int[] {x0 + 238, 918, x0 + 304, 946}, "-100", gui.hit(dmx, dmy, new int[] {x0 + 238, 918, x0 + 304, 946}));
        gui.btn(new int[] {x0 + 310, 918, x0 + 376, 946}, "+100", gui.hit(dmx, dmy, new int[] {x0 + 310, 918, x0 + 376, 946}));
        gui.btn(new int[] {x0 + 382, 918, x1, 946}, "+500", gui.hit(dmx, dmy, new int[] {x0 + 382, 918, x1, 946}));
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

        gui.drawField(new int[] {x0, 788, x1 - 170, 818}, "ef_scene", "Проиграть скриптовую сцену (playSceneId)", c.effPlaySceneId, gui.isFocused("ef_scene"));
        gui.btn(new int[] {x1 - 162, 788, x1 - 80, 818}, "Выбрать", gui.hit(dmx, dmy, new int[] {x1 - 162, 788, x1 - 80, 818}));
        gui.btn(new int[] {x1 - 74, 788, x1, 818}, "Сцена ->", !c.effPlaySceneId.isEmpty() && gui.hit(dmx, dmy, new int[] {x1 - 74, 788, x1, 818}));
    }

    private boolean drawChoiceHeader(GuiQuestEditor gui, QuestDraftModel.DraftNode n, QuestDraftModel.DraftChoice c, int x0, int x1, double dmx, double dmy) {
        if (c == null) {
            gui.btn(new int[] {x0, 210, x1, 246}, "+ Добавить вариант ответа в этот узел", gui.hit(dmx, dmy, new int[] {x0, 210, x1, 246}));
            return false;
        }
        gui.text("Ответ " + (selectedChoiceIdx + 1) + " / " + n.choices.size() + " (" + n.id + ")", x0, 192, 13.0F, 0xFFFFFFFF, 0.0F, true, 200);
        gui.btn(new int[] {x0 + 204, 186, x0 + 246, 214}, "<", gui.hit(dmx, dmy, new int[] {x0 + 204, 186, x0 + 246, 214}));
        gui.btn(new int[] {x0 + 252, 186, x0 + 294, 214}, ">", gui.hit(dmx, dmy, new int[] {x0 + 252, 186, x0 + 294, 214}));
        gui.btn(new int[] {x0 + 302, 186, x0 + 388, 214}, "+ Ответ", gui.hit(dmx, dmy, new int[] {x0 + 302, 186, x0 + 388, 214}));
        gui.btn(new int[] {x0 + 394, 186, x1, 214}, "Удал.", gui.hit(dmx, dmy, new int[] {x0 + 394, 186, x1, 214}));
        return true;
    }

    public void mouseClicked(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftDialog d = ensureValid(draft);

        // ПКМ по списку диалогов — сразу открывает контекстное меню
        if (btn == 1 && dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int idx = hitDialogListIndex(draft, dy);
            if (idx >= 0 && idx < draft.dialogs.size()) {
                QuestDraftModel.DraftDialog target = draft.dialogs.get(idx);
                selectDialog(draft, target.id);
                gui.contextMenu.show(dx, dy, "Диалог: " + target.id, Arrays.asList(
                        new EditorContextMenu.Item("Дублировать диалог", false, true, () -> {
                            QuestDraftModel.DraftDialog copy = draft.duplicateDialog(target);
                            if (copy != null) {
                                selectDialog(draft, copy.id);
                                gui.showToast("Создана копия: " + copy.id);
                            }
                        }),
                        new EditorContextMenu.Item("Авто-раскладка графа", false, true, () -> {
                            target.autoArrange();
                            draft.touch();
                            resetViewSmooth();
                        }),
                        new EditorContextMenu.Item("Удалить диалог", true, true, () -> {
                            draft.dialogs.remove(target);
                            draft.touch();
                            selectedDialogId = draft.dialogs.isEmpty() ? "" : draft.dialogs.get(0).id;
                            ensureValid(draft);
                        })
                ));
            }
            return;
        }

        if (btn == 1 || btn == 2) {
            if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
                panning = true;
                panButton = btn;
                lastDragDx = dx;
                lastDragDy = dy;
                if (btn == 1) {
                    rightDownOnGraph = true;
                    rightStartX = dx;
                    rightStartY = dy;
                    rightMoved = false;
                }
            }
            return;
        }
        if (btn != 0) {
            return;
        }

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
            draft.touch();
            selectDialog(draft, nd.id);
            return;
        }
        if (gui.hit(dx, dy, BTN_DEL_DLG) && d != null) {
            UiSounds.play(ModSounds.ITEM_DROP);
            draft.dialogs.remove(d);
            draft.touch();
            selectedDialogId = draft.dialogs.isEmpty() ? "" : draft.dialogs.get(0).id;
            ensureValid(draft);
            return;
        }
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int idx = hitDialogListIndex(draft, dy);
            if (idx >= 0 && idx < draft.dialogs.size()) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                selectDialog(draft, draft.dialogs.get(idx).id);
            }
            return;
        }

        if (d != null && gui.hit(dx, dy, BTN_ADD_NODE)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            createNodeAt(draft, d, (int) (targetPanX + 260), (int) (targetPanY + 180));
            return;
        }
        if (d != null && gui.hit(dx, dy, BTN_AUTO_LAY)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            d.autoArrange();
            draft.touch();
            targetPanX = -20.0;
            targetPanY = -20.0;
            return;
        }
        if (gui.hit(dx, dy, BTN_RESET_VIEW)) {
            resetViewSmooth();
            return;
        }

        if (gui.hit(dx, dy, STAB_NODE)) { subTab = SubTab.NODE; return; }
        if (gui.hit(dx, dy, STAB_CHOICE)) { subTab = SubTab.CHOICE; return; }
        if (gui.hit(dx, dy, STAB_COND)) { subTab = SubTab.COND; return; }
        if (gui.hit(dx, dy, STAB_EFF)) { subTab = SubTab.EFFECT; return; }
        if (gui.hit(dx, dy, STAB_ENTRY)) { subTab = SubTab.ENTRY; return; }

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
                            if (subTab == SubTab.NODE) {
                                subTab = SubTab.CHOICE;
                            }
                            hitChoice = true;
                            break;
                        }
                    }
                    if (!hitChoice && subTab != SubTab.NODE && n.choices.isEmpty()) {
                        subTab = SubTab.NODE;
                    }
                    dragNodeId = n.id;
                    dragStartMouseX = dx;
                    dragStartMouseY = dy;
                    dragStartNodeX = n.uiX;
                    dragStartNodeY = n.uiY;
                    dragNodeMoved = false;
                    lastDragDx = dx;
                    lastDragDy = dy;
                    return;
                }
            }
            panning = true;
            panButton = 0;
            lastDragDx = dx;
            lastDragDy = dy;
            return;
        }

        if (d != null && dx >= IX0 && dx < IX1 && dy >= IY0 && dy < IY1) {
            clickInspector(gui, draft, d, dx, dy);
        }
    }

    private int hitDialogListIndex(QuestDraftModel draft, double dy) {
        int scrollPx = listScroll.pixels(LIST_ROW);
        int rel = (int) Math.floor((dy - (LIST_Y0 + 4) + scrollPx) / LIST_ROW);
        return (rel >= 0 && rel < draft.dialogs.size()) ? rel : -1;
    }

    private void createNodeAt(QuestDraftModel draft, QuestDraftModel.DraftDialog d, int wx, int wy) {
        String nid = uniqueNodeId(d, "node");
        QuestDraftModel.DraftNode nn = new QuestDraftModel.DraftNode();
        nn.id = nid;
        nn.text = "Новая реплика.";
        nn.showServiceButtons = false;
        nn.uiX = wx;
        nn.uiY = wy;
        d.nodes.add(nn);
        selectedNodeId = nid;
        selectedChoiceIdx = -1;
        subTab = SubTab.NODE;
        draft.touch();
    }

    private void resetViewSmooth() {
        targetPanX = -20.0;
        targetPanY = -20.0;
        targetZoom = 0.85;
    }

    private void openGraphContextMenu(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dx, double dy) {
        if (d == null) {
            return;
        }
        // Проверяем попадание в карточку узла / ответ
        for (int i = d.nodes.size() - 1; i >= 0; i--) {
            QuestDraftModel.DraftNode n = d.nodes.get(i);
            int cx = sx(n.uiX), cy = sy(n.uiY), cw = sw(264), ch = sh(nodeHeight(n));
            if (dx >= cx && dx < cx + cw && dy >= cy && dy < cy + ch) {
                selectedNodeId = n.id;
                for (int ci = 0; ci < n.choices.size(); ci++) {
                    int ry0 = cy + sh(68 + ci * 24);
                    int ry1 = ry0 + sh(20);
                    if (dy >= ry0 && dy < ry1) {
                        final int choiceIdx = ci;
                        final QuestDraftModel.DraftChoice chObj = n.choices.get(choiceIdx);
                        selectedChoiceIdx = choiceIdx;
                        gui.contextMenu.show(dx, dy, "Ответ #" + (choiceIdx + 1) + " (" + n.id + ")", Arrays.asList(
                                new EditorContextMenu.Item("Редактировать текст ответа", false, true, () -> subTab = SubTab.CHOICE),
                                new EditorContextMenu.Item("Настроить условия показа", false, true, () -> subTab = SubTab.COND),
                                new EditorContextMenu.Item("Развязка, квесты и сцена", false, true, () -> subTab = SubTab.EFFECT),
                                new EditorContextMenu.Item("Дублировать ответ", false, true, () -> {
                                    QuestDraftModel.DraftChoice copy = QuestDraftModel.DraftChoice.from(chObj.toCore());
                                    copy.id = chObj.id + "_copy";
                                    n.choices.add(choiceIdx + 1, copy);
                                    selectedChoiceIdx = choiceIdx + 1;
                                    draft.touch();
                                }),
                                new EditorContextMenu.Item("Поднять выше", false, choiceIdx > 0, () -> {
                                    QuestDraftModel.DraftChoice prev = n.choices.get(choiceIdx - 1);
                                    n.choices.set(choiceIdx - 1, chObj);
                                    n.choices.set(choiceIdx, prev);
                                    selectedChoiceIdx = choiceIdx - 1;
                                    draft.touch();
                                }),
                                new EditorContextMenu.Item("Удалить ответ", true, true, () -> {
                                    n.choices.remove(choiceIdx);
                                    selectedChoiceIdx = n.choices.isEmpty() ? -1 : Math.max(0, choiceIdx - 1);
                                    draft.touch();
                                })
                        ));
                        return;
                    }
                }
                // Попали в сам узел (не в строку ответа)
                boolean isRoot = n.id.equals(d.rootNodeId);
                gui.contextMenu.show(dx, dy, "Узел: " + n.id, Arrays.asList(
                        new EditorContextMenu.Item("Редактировать реплику", false, true, () -> subTab = SubTab.NODE),
                        new EditorContextMenu.Item("+ Добавить вариант ответа", false, true, () -> {
                            addNewChoice(n);
                            subTab = SubTab.CHOICE;
                            draft.touch();
                        }),
                        new EditorContextMenu.Item("Сделать стартовым [START]", false, !isRoot, () -> {
                            d.rootNodeId = n.id;
                            draft.touch();
                            gui.showToast("Стартовый узел: " + n.id);
                        }),
                        new EditorContextMenu.Item("+ Добавить как правило входа [ВХОД]", false, true, () -> {
                            QuestDraftModel.DraftEntryRule rule = new QuestDraftModel.DraftEntryRule();
                            rule.targetNodeId = n.id;
                            rule.label = "Вход -> " + n.id;
                            d.entryRules.add(rule);
                            selectedEntryIdx = d.entryRules.size() - 1;
                            subTab = SubTab.ENTRY;
                            draft.touch();
                            gui.showToast("Добавлено правило входа #" + d.entryRules.size() + " -> " + n.id);
                        }),
                        new EditorContextMenu.Item("Дублировать узел", false, true, () -> {
                            QuestDraftModel.DraftNode copy = draft.duplicateNode(d, n);
                            if (copy != null) {
                                selectedNodeId = copy.id;
                                selectedChoiceIdx = copy.choices.isEmpty() ? -1 : 0;
                            }
                        }),
                        new EditorContextMenu.Item("Удалить узел", true, d.nodes.size() > 1, () -> {
                            d.nodes.remove(n);
                            selectedNodeId = d.nodes.get(0).id;
                            if (d.rootNodeId.equals(n.id)) {
                                d.rootNodeId = selectedNodeId;
                            }
                            draft.touch();
                        })
                ));
                return;
            }
        }

        // Пустой участок холста
        final int wx = (int) Math.round((dx - GX0) / zoom + panX);
        final int wy = (int) Math.round((dy - GY0) / zoom + panY);
        gui.contextMenu.show(dx, dy, "Схема: " + d.id, Arrays.asList(
                new EditorContextMenu.Item("+ Создать узел здесь", false, true, () -> createNodeAt(draft, d, wx, wy)),
                new EditorContextMenu.Item("Авто-раскладка графа", false, true, () -> {
                    d.autoArrange();
                    draft.touch();
                    resetViewSmooth();
                }),
                new EditorContextMenu.Item("Сбросить масштаб и камеру", false, true, this::resetViewSmooth)
        ));
    }

    private void clickInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dx, double dy) {
        int x0 = IX0 + 16, x1 = IX1 - 16;
        if (subTab == SubTab.ENTRY) {
            clickInspectorEntry(gui, draft, d, x0, x1, dx, dy);
            return;
        }
        QuestDraftModel.DraftNode n = d.findNode(selectedNodeId);
        if (n == null) {
            return;
        }
        QuestDraftModel.DraftChoice c = (selectedChoiceIdx >= 0 && selectedChoiceIdx < n.choices.size()) ? n.choices.get(selectedChoiceIdx) : null;

        if (subTab == SubTab.NODE) {
            if (gui.hit(dx, dy, new int[] {x0, 204, x0 + 230, 236})) {
                gui.focusField("d_id", () -> d.id, v -> { d.id = v.trim(); selectedDialogId = d.id; }, false, 48);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 204, x1, 236})) {
                d.rootNodeId = n.id; draft.touch(); UiSounds.play(ModSounds.ITEM_MOVE);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 260, x0 + 230, 292})) {
                gui.focusField("n_id", () -> n.id, v -> renameNodeId(d, n, v), false, 40);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 260, x1, 292})) {
                n.showServiceButtons = !n.showServiceButtons; draft.touch();
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 318, x1, 496})) {
                gui.focusField("n_text", () -> n.text, v -> n.text = v, true, 600);
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 514, x0 + 240, 548})) {
                addNewChoice(n); draft.touch(); subTab = SubTab.CHOICE;
                return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 250, 514, x1, 548}) && d.nodes.size() > 1) {
                d.nodes.remove(n);
                selectedNodeId = d.nodes.get(0).id;
                if (d.rootNodeId.equals(n.id)) {
                    d.rootNodeId = selectedNodeId;
                }
                draft.touch();
            }
            return;
        }

        if (c == null) {
            if (gui.hit(dx, dy, new int[] {x0, 210, x1, 246})) {
                addNewChoice(n); draft.touch();
            }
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
            addNewChoice(n); draft.touch(); return;
        }
        if (gui.hit(dx, dy, new int[] {x0 + 394, 186, x1, 214})) {
            n.choices.remove(selectedChoiceIdx);
            selectedChoiceIdx = n.choices.isEmpty() ? -1 : Math.max(0, selectedChoiceIdx - 1);
            draft.touch(); return;
        }

        if (subTab == SubTab.CHOICE) {
            if (gui.hit(dx, dy, new int[] {x0, 240, x0 + 180, 272})) { gui.focusField("c_id", () -> c.id, v -> c.id = v, false, 40); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 190, 240, x1, 272})) { gui.focusField("c_tag", () -> c.tag, v -> c.tag = v, false, 36); return; }
            if (gui.hit(dx, dy, new int[] {x0, 298, x1, 408})) { gui.focusField("c_text", () -> c.text, v -> c.text = v, true, 220); return; }
            if (gui.hit(dx, dy, new int[] {x0, 424, x1, 456})) {
                DialogHighlight[] vals = DialogHighlight.values();
                c.highlight = vals[(c.highlight.ordinal() + 1) % vals.length];
                draft.touch(); UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 482, x1 - 180, 514})) { gui.focusField("c_next", () -> c.effNextNodeId, v -> c.effNextNodeId = v, false, 48); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 172, 482, x1 - 88, 514})) {
                gui.pickers.open(EditorPickers.Mode.NODE, "Куда ведёт этот ответ", d, id -> { c.effNextNodeId = id; draft.touch(); });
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
                draft.touch(); UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 532, x1, 566})) {
                int idx = 0;
                for (int i = 0; i < SERVICE_ACTIONS.length; i++) {
                    if (SERVICE_ACTIONS[i].equals(c.effServiceAction)) { idx = (i + 1) % SERVICE_ACTIONS.length; break; }
                }
                c.effServiceAction = SERVICE_ACTIONS[idx]; draft.touch(); return;
            }
            if (gui.hit(dx, dy, new int[] {x0, 582, x0 + 230, 614}) && selectedChoiceIdx > 0) {
                QuestDraftModel.DraftChoice prev = n.choices.get(selectedChoiceIdx - 1);
                n.choices.set(selectedChoiceIdx - 1, c);
                n.choices.set(selectedChoiceIdx, prev);
                selectedChoiceIdx--; draft.touch(); return;
            }
            if (gui.hit(dx, dy, new int[] {x0 + 240, 582, x1, 614})) {
                subTab = SubTab.EFFECT;
            }
        } else if (subTab == SubTab.COND) {
            if (gui.hit(dx, dy, new int[] {x0, 260, x1 - 92, 290})) { gui.focusField("cc_start", () -> c.condCanStartQuest, v -> c.condCanStartQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 260, x1, 290})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест для старта", null, id -> { c.condCanStartQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 314, x1 - 92, 344})) { gui.focusField("cc_turn", () -> c.condReadyTurnInQuest, v -> c.condReadyTurnInQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 314, x1, 344})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест готовый к сдаче", null, id -> { c.condReadyTurnInQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 368, x1 - 92, 398})) { gui.focusField("cc_talk", () -> c.condTalkStepQuest, v -> c.condTalkStepQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 368, x1, 398})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест с целью TALK_NPC", null, id -> { c.condTalkStepQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 422, x1 - 92, 452})) { gui.focusField("cc_reqf", () -> QuestDraftModel.joinCsv(c.condRequiredFlags), v -> c.condRequiredFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 422, x1, 452})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Обязательный флаг", null, f -> { if (!f.isEmpty() && !c.condRequiredFlags.contains(f)) { c.condRequiredFlags.add(f); draft.touch(); } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 476, x1 - 92, 506})) { gui.focusField("cc_forbf", () -> QuestDraftModel.joinCsv(c.condForbiddenFlags), v -> c.condForbiddenFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 476, x1, 506})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Запрещённый флаг", null, f -> { if (!f.isEmpty() && !c.condForbiddenFlags.contains(f)) { c.condForbiddenFlags.add(f); draft.touch(); } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 530, x1 - 92, 560})) { gui.focusField("cc_reqq", () -> QuestDraftModel.joinCsv(c.condRequiredCompleted), v -> c.condRequiredCompleted = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 530, x1, 560})) { gui.pickers.open(EditorPickers.Mode.QUEST_APPEND, "Пройденный квест", null, id -> { if (!id.isEmpty() && !c.condRequiredCompleted.contains(id)) { c.condRequiredCompleted.add(id); draft.touch(); } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 584, x1 - 92, 614})) { gui.focusField("cc_item", () -> c.condHasItemId, v -> c.condHasItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 584, x1, 614})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Предмет в инвентаре", null, id -> { c.condHasItemId = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 180, 622, x0 + 220, 650})) { c.condHasItemCount = Math.max(1, c.condHasItemCount - 1); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 226, 622, x0 + 266, 650})) { c.condHasItemCount++; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 276, 622, x1, 650})) { c.condHasItemStudied = c.condHasItemStudied == null ? Boolean.TRUE : (c.condHasItemStudied ? Boolean.FALSE : null); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 200, 662, x0 + 264, 690})) { c.condMinMoney = Math.max(0L, c.condMinMoney - 500L); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 270, 662, x0 + 334, 690})) { c.condMinMoney = Math.max(0L, c.condMinMoney - 100L); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 340, 662, x0 + 404, 690})) { c.condMinMoney += 100L; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 410, 662, x1, 690})) { c.condMinMoney += 500L; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0, 704, x1, 734})) { c.condTimeOfDay = c.condTimeOfDay.next(); draft.touch(); UiSounds.play(ModSounds.ITEM_MOVE); return; }
        } else {
            if (gui.hit(dx, dy, new int[] {x0, 248, x1 - 170, 278})) { gui.focusField("ef_start", () -> c.effStartQuest, v -> c.effStartQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 162, 248, x1 - 80, 278})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Выдать квест", null, id -> { c.effStartQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 74, 248, x1, 278}) && !c.effStartQuest.isEmpty()) { gui.openQuestFromDialog(c.effStartQuest); return; }
            if (gui.hit(dx, dy, new int[] {x0, 304, x1 - 170, 334})) { gui.focusField("ef_comp", () -> c.effCompleteQuest, v -> c.effCompleteQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 162, 304, x1 - 80, 334})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Сдать квест", null, id -> { c.effCompleteQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 74, 304, x1, 334}) && !c.effCompleteQuest.isEmpty()) { gui.openQuestFromDialog(c.effCompleteQuest); return; }
            if (gui.hit(dx, dy, new int[] {x0, 360, x1 - 92, 390})) { gui.focusField("ef_talk", () -> c.effAdvanceTalkQuest, v -> c.effAdvanceTalkQuest = v, false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 360, x1, 390})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Засчитать TALK_NPC", null, id -> { c.effAdvanceTalkQuest = id; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 416, x1 - 92, 446})) { gui.focusField("ef_setf", () -> QuestDraftModel.joinCsv(c.effSetFlags), v -> c.effSetFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 416, x1, 446})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Поставить флаг", null, f -> { if (!f.isEmpty() && !c.effSetFlags.contains(f)) { c.effSetFlags.add(f); draft.touch(); } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 472, x1 - 92, 502})) { gui.focusField("ef_clrf", () -> QuestDraftModel.joinCsv(c.effClearFlags), v -> c.effClearFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 472, x1, 502})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Снять флаг", null, f -> { if (!f.isEmpty() && !c.effClearFlags.contains(f)) { c.effClearFlags.add(f); draft.touch(); } }); return; }
            if (gui.hit(dx, dy, new int[] {x0, 528, x1 - 92, 558})) { gui.focusField("ef_gitem", () -> c.effGiveItemId, v -> c.effGiveItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 528, x1, 558})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Выдать предмет", null, id -> { c.effGiveItemId = id; if (c.effGiveItemCount <= 0 && !id.isEmpty()) c.effGiveItemCount = 1; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 210, 566, x0 + 254, 594})) { c.effGiveItemCount = Math.max(0, c.effGiveItemCount - 1); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 260, 566, x0 + 304, 594})) { c.effGiveItemCount++; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0, 620, x1 - 92, 650})) { gui.focusField("ef_titem", () -> c.effTakeItemId, v -> c.effTakeItemId = v, false, 80); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 84, 620, x1, 650})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Забрать предмет", null, id -> { c.effTakeItemId = id; if (c.effTakeItemCount <= 0 && !id.isEmpty()) c.effTakeItemCount = 1; draft.touch(); }); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 210, 658, x0 + 254, 686})) { c.effTakeItemCount = Math.max(0, c.effTakeItemCount - 1); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 260, 658, x0 + 304, 686})) { c.effTakeItemCount++; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0, 728, x0 + 112, 756})) { c.effGiveMoney = Math.max(0L, c.effGiveMoney - 100L); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 118, 728, x0 + 230, 756})) { c.effGiveMoney += 100L; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 244, 728, x0 + 356, 756})) { c.effTakeMoney = Math.max(0L, c.effTakeMoney - 100L); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0 + 362, 728, x1, 756})) { c.effTakeMoney += 100L; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[] {x0, 788, x1 - 170, 818})) { gui.focusField("ef_scene", () -> c.effPlaySceneId, v -> c.effPlaySceneId = v.trim(), false, 60); return; }
            if (gui.hit(dx, dy, new int[] {x1 - 162, 788, x1 - 80, 818})) {
                gui.pickers.open(EditorPickers.Mode.SCENE, "Выбрать скриптовую сцену", null, id -> { c.effPlaySceneId = id; draft.touch(); });
                return;
            }
            if (gui.hit(dx, dy, new int[] {x1 - 74, 788, x1, 818}) && !c.effPlaySceneId.isEmpty()) {
                gui.openSceneFromEditor(c.effPlaySceneId);
            }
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
        while (d.findNode(prefix + "_" + i) != null) {
            i++;
        }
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
        for (QuestDraftModel.DraftEntryRule r : d.entryRules) {
            if (old.equals(r.targetNodeId)) {
                r.targetNodeId = clean;
            }
        }
        for (QuestDraftModel.DraftNode other : d.nodes) {
            for (QuestDraftModel.DraftChoice c : other.choices) {
                if (old.equals(c.effNextNodeId)) {
                    c.effNextNodeId = clean;
                }
            }
        }
    }

    private void clickInspectorEntry(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, int x0, int x1, double dx, double dy) {
        boolean hasSel = selectedEntryIdx >= 0 && selectedEntryIdx < d.entryRules.size();
        if (gui.hit(dx, dy, new int[] {x0, 186, x0 + 104, 216})) {
            QuestDraftModel.DraftEntryRule rule = new QuestDraftModel.DraftEntryRule();
            rule.targetNodeId = selectedNodeId != null && !selectedNodeId.isEmpty() ? selectedNodeId : d.rootNodeId;
            rule.label = "Правило #" + (d.entryRules.size() + 1);
            d.entryRules.add(rule);
            selectedEntryIdx = d.entryRules.size() - 1;
            draft.touch();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (gui.hit(dx, dy, new int[] {x0 + 110, 186, x0 + 278, 216})) {
            gui.pickers.open(EditorPickers.Mode.QUEST, "Шаблон диалога для квеста", null, qId -> {
                if (qId != null && !qId.isEmpty()) {
                    applyQuestDialogTemplate(gui, draft, d, qId);
                }
            });
            return;
        }
        if (hasSel && selectedEntryIdx > 0 && gui.hit(dx, dy, new int[] {x0 + 284, 186, x0 + 324, 216})) {
            QuestDraftModel.DraftEntryRule cur = d.entryRules.get(selectedEntryIdx);
            d.entryRules.set(selectedEntryIdx, d.entryRules.get(selectedEntryIdx - 1));
            d.entryRules.set(selectedEntryIdx - 1, cur);
            selectedEntryIdx--;
            draft.touch();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (hasSel && selectedEntryIdx + 1 < d.entryRules.size() && gui.hit(dx, dy, new int[] {x0 + 330, 186, x0 + 370, 216})) {
            QuestDraftModel.DraftEntryRule cur = d.entryRules.get(selectedEntryIdx);
            d.entryRules.set(selectedEntryIdx, d.entryRules.get(selectedEntryIdx + 1));
            d.entryRules.set(selectedEntryIdx + 1, cur);
            selectedEntryIdx++;
            draft.touch();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (hasSel && gui.hit(dx, dy, new int[] {x0 + 376, 186, x1, 216})) {
            d.entryRules.remove(selectedEntryIdx);
            selectedEntryIdx = d.entryRules.isEmpty() ? -1 : Math.max(0, selectedEntryIdx - 1);
            draft.touch();
            UiSounds.play(ModSounds.ITEM_DROP);
            return;
        }

        // Клик по списку правил входа
        if (dx >= x0 && dx < x1 && dy >= ENTRY_LIST_Y0 && dy < ENTRY_LIST_Y1) {
            int scrollPx = entryScroll.pixels(ENTRY_LIST_ROW);
            int idx = (int) Math.floor((dy - (ENTRY_LIST_Y0 + 2) + scrollPx) / ENTRY_LIST_ROW);
            if (idx >= 0 && idx < d.entryRules.size()) {
                selectedEntryIdx = idx;
                String target = d.entryRules.get(idx).targetNodeId;
                if (d.findNode(target) != null) {
                    selectedNodeId = target;
                }
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }

        if (!hasSel) {
            return;
        }
        QuestDraftModel.DraftEntryRule r = d.entryRules.get(selectedEntryIdx);

        if (gui.hit(dx, dy, new int[] {x0, 392, x1 - 162, 420})) { gui.focusField("er_node", () -> r.targetNodeId, v -> r.targetNodeId = v.trim(), false, 48); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 156, 392, x1 - 78, 420})) {
            gui.pickers.open(EditorPickers.Mode.ENTRY_NODE, "Стартовый узел правила", d, id -> { r.targetNodeId = id; draft.touch(); });
            return;
        }
        if (gui.hit(dx, dy, new int[] {x1 - 72, 392, x1, 420}) && d.findNode(r.targetNodeId) != null) {
            selectNode(d, r.targetNodeId);
            subTab = SubTab.NODE;
            return;
        }
        if (gui.hit(dx, dy, new int[] {x0, 442, x1, 470})) { gui.focusField("er_lbl", () -> r.label, v -> r.label = v, false, 64); return; }

        if (gui.hit(dx, dy, new int[] {x0, 492, x1 - 92, 520})) { gui.focusField("er_turn", () -> r.condReadyTurnInQuest, v -> r.condReadyTurnInQuest = v.trim(), false, 60); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 492, x1, 520})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Квест готов к сдаче", null, id -> { r.condReadyTurnInQuest = id; draft.touch(); }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 542, x1 - 182, 570})) { gui.focusField("er_act", () -> r.condActiveQuest, v -> r.condActiveQuest = v.trim(), false, 60); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 176, 542, x1 - 90, 570})) {
            if (r.condActiveStage == null) {
                r.condActiveStage = 0;
            } else if (r.condActiveStage >= 5) {
                r.condActiveStage = null;
            } else {
                r.condActiveStage = r.condActiveStage + 1;
            }
            draft.touch();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 542, x1, 570})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Активный квест", null, id -> { r.condActiveQuest = id; draft.touch(); }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 592, x1 - 92, 620})) { gui.focusField("er_start", () -> r.condCanStartQuest, v -> r.condCanStartQuest = v.trim(), false, 60); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 592, x1, 620})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Можно начать квест", null, id -> { r.condCanStartQuest = id; draft.touch(); }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 642, x1 - 92, 670})) { gui.focusField("er_done", () -> QuestDraftModel.joinCsv(r.condRequiredCompleted), v -> r.condRequiredCompleted = QuestDraftModel.splitCsv(v), false, 200); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 642, x1, 670})) { gui.pickers.open(EditorPickers.Mode.QUEST_APPEND, "Пройденный квест", null, id -> { if (!id.isEmpty() && !r.condRequiredCompleted.contains(id)) { r.condRequiredCompleted.add(id); draft.touch(); } }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 692, x1 - 92, 720})) { gui.focusField("er_talk", () -> r.condTalkStepQuest, v -> r.condTalkStepQuest = v.trim(), false, 60); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 692, x1, 720})) { gui.pickers.open(EditorPickers.Mode.QUEST, "Ждёт разговора (TALK_NPC)", null, id -> { r.condTalkStepQuest = id; draft.touch(); }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 742, x1 - 92, 770})) { gui.focusField("er_reqf", () -> QuestDraftModel.joinCsv(r.condRequiredFlags), v -> r.condRequiredFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 742, x1, 770})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Нужный флаг", null, f -> { if (!f.isEmpty() && !r.condRequiredFlags.contains(f)) { r.condRequiredFlags.add(f); draft.touch(); } }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 792, x1 - 92, 820})) { gui.focusField("er_forbf", () -> QuestDraftModel.joinCsv(r.condForbiddenFlags), v -> r.condForbiddenFlags = QuestDraftModel.splitCsv(v), false, 200); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 792, x1, 820})) { gui.pickers.open(EditorPickers.Mode.FLAG_APPEND, "Запрещённый флаг", null, f -> { if (!f.isEmpty() && !r.condForbiddenFlags.contains(f)) { r.condForbiddenFlags.add(f); draft.touch(); } }); return; }

        if (gui.hit(dx, dy, new int[] {x0, 842, x1 - 92, 870})) { gui.focusField("er_item", () -> r.condHasItemId, v -> r.condHasItemId = v.trim(), false, 80); return; }
        if (gui.hit(dx, dy, new int[] {x1 - 84, 842, x1, 870})) { gui.pickers.open(EditorPickers.Mode.ITEM, "Предмет в инвентаре", null, id -> { r.condHasItemId = id; draft.touch(); }); return; }

        if (gui.hit(dx, dy, new int[] {x0 + 94, 880, x0 + 128, 908})) { r.condHasItemCount = Math.max(1, r.condHasItemCount - 1); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 132, 880, x0 + 166, 908})) { r.condHasItemCount++; draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 172, 880, x0 + 314, 908})) { r.condHasItemStudied = r.condHasItemStudied == null ? Boolean.TRUE : (r.condHasItemStudied ? Boolean.FALSE : null); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 320, 880, x1, 908})) { r.condTimeOfDay = r.condTimeOfDay.next(); draft.touch(); UiSounds.play(ModSounds.ITEM_MOVE); return; }

        if (gui.hit(dx, dy, new int[] {x0 + 166, 918, x0 + 232, 946})) { r.condMinMoney = Math.max(0L, r.condMinMoney - 500L); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 238, 918, x0 + 304, 946})) { r.condMinMoney = Math.max(0L, r.condMinMoney - 100L); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 310, 918, x0 + 376, 946})) { r.condMinMoney += 100L; draft.touch(); return; }
        if (gui.hit(dx, dy, new int[] {x0 + 382, 918, x1, 946})) { r.condMinMoney += 500L; draft.touch(); }
    }

    /**
     * Быстрый шаблон диалога под квест: создаёт ветки «сдача + благодарность», «в процессе», «после завершения»
     * и выстраивает правила входа в правильном приоритете сверху вниз.
     */
    private void applyQuestDialogTemplate(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, String questId) {
        QuestDraftModel.DraftQuest dq = draft.findQuest(questId);
        String qTitle = dq != null && !dq.title.isEmpty() ? dq.title : questId;

        // 1. Узел принятия и ветка старта на root (если ещё не заведён старт этого квеста)
        QuestDraftModel.DraftNode root = d.findNode(d.rootNodeId);
        if (root != null) {
            boolean hasStart = false;
            for (QuestDraftModel.DraftChoice ch : root.choices) {
                if (questId.equals(ch.effStartQuest)) {
                    hasStart = true;
                    break;
                }
            }
            if (!hasStart) {
                String accId = uniqueNodeId(d, "q_accepted");
                QuestDraftModel.DraftNode accNode = new QuestDraftModel.DraftNode();
                accNode.id = accId;
                accNode.text = "Отлично, жду тебя с результатом.";
                accNode.showServiceButtons = false;
                QuestDraftModel.DraftChoice accOk = new QuestDraftModel.DraftChoice();
                accOk.id = "c_ok";
                accOk.text = "Договорились.";
                accOk.tag = "";
                accOk.highlight = DialogHighlight.NONE;
                accOk.effNextNodeId = "close";
                accNode.choices.add(accOk);
                d.nodes.add(accNode);

                QuestDraftModel.DraftChoice take = new QuestDraftModel.DraftChoice();
                take.id = "c_start_" + root.choices.size();
                take.text = "Хорошо, я возьмусь.";
                take.tag = "";
                take.highlight = DialogHighlight.NONE;
                take.condCanStartQuest = questId;
                take.effStartQuest = questId;
                take.effNextNodeId = accId;
                root.choices.add(take);
            }
        }

        // 2. Узел благодарности после сдачи (и закрытие диалога)
        String thanksId = uniqueNodeId(d, "q_thanks");
        QuestDraftModel.DraftNode thanksNode = new QuestDraftModel.DraftNode();
        thanksNode.id = thanksId;
        thanksNode.text = "Спасибо, выручил! Держи обещанное.";
        thanksNode.showServiceButtons = false;
        QuestDraftModel.DraftChoice bye = new QuestDraftModel.DraftChoice();
        bye.id = "c_bye";
        bye.text = "Бывай.";
        bye.tag = "";
        bye.highlight = DialogHighlight.NONE;
        bye.effNextNodeId = "close";
        thanksNode.choices.add(bye);
        d.nodes.add(thanksNode);

        // 3. Узел сдачи квеста (когда цели выполнены)
        String turnId = uniqueNodeId(d, "q_turnin");
        QuestDraftModel.DraftNode turnNode = new QuestDraftModel.DraftNode();
        turnNode.id = turnId;
        turnNode.text = "Ну что, всё готово? Принёс?";
        turnNode.showServiceButtons = true;
        QuestDraftModel.DraftChoice handIn = new QuestDraftModel.DraftChoice();
        handIn.id = "c_handin";
        handIn.text = "Да, вот — держи.";
        handIn.tag = "";
        handIn.highlight = DialogHighlight.NONE;
        handIn.condReadyTurnInQuest = questId;
        handIn.effCompleteQuest = questId;
        handIn.effNextNodeId = thanksId;
        turnNode.choices.add(handIn);
        QuestDraftModel.DraftChoice notYet = new QuestDraftModel.DraftChoice();
        notYet.id = "c_later";
        notYet.text = "Загляну чуть позже.";
        notYet.tag = "";
        notYet.highlight = DialogHighlight.NONE;
        notYet.effNextNodeId = "close";
        turnNode.choices.add(notYet);
        d.nodes.add(turnNode);

        // 4. Узел «квест в процессе»
        String progId = uniqueNodeId(d, "q_progress");
        QuestDraftModel.DraftNode progNode = new QuestDraftModel.DraftNode();
        progNode.id = progId;
        progNode.text = "Пока без новостей? Жду, как справишься.";
        progNode.showServiceButtons = true;
        QuestDraftModel.DraftChoice working = new QuestDraftModel.DraftChoice();
        working.id = "c_working";
        working.text = "Ещё в процессе, скоро вернусь.";
        working.tag = "";
        working.highlight = DialogHighlight.NONE;
        working.effNextNodeId = "close";
        progNode.choices.add(working);
        d.nodes.add(progNode);

        // 5. Узел «после завершения квеста»
        String afterId = uniqueNodeId(d, "q_after");
        QuestDraftModel.DraftNode afterNode = new QuestDraftModel.DraftNode();
        afterNode.id = afterId;
        afterNode.text = "Спасибо ещё раз за помощь, сталкер.";
        afterNode.showServiceButtons = true;
        QuestDraftModel.DraftChoice afterBye = new QuestDraftModel.DraftChoice();
        afterBye.id = "c_done_bye";
        afterBye.text = "Удачи.";
        afterBye.tag = "";
        afterBye.highlight = DialogHighlight.NONE;
        afterBye.effNextNodeId = "close";
        afterNode.choices.add(afterBye);
        d.nodes.add(afterNode);

        // 6. Добавляем 3 правила входа в приоритетном порядке (сверху вниз): сдача -> в процессе -> пройден
        QuestDraftModel.DraftEntryRule rTurn = new QuestDraftModel.DraftEntryRule();
        rTurn.targetNodeId = turnId;
        rTurn.label = "Сдача: " + qTitle;
        rTurn.condReadyTurnInQuest = questId;

        QuestDraftModel.DraftEntryRule rProg = new QuestDraftModel.DraftEntryRule();
        rProg.targetNodeId = progId;
        rProg.label = "В процессе: " + qTitle;
        rProg.condActiveQuest = questId;

        QuestDraftModel.DraftEntryRule rAfter = new QuestDraftModel.DraftEntryRule();
        rAfter.targetNodeId = afterId;
        rAfter.label = "Пройден: " + qTitle;
        rAfter.condRequiredCompleted.add(questId);

        d.entryRules.add(0, rAfter);
        d.entryRules.add(0, rProg);
        d.entryRules.add(0, rTurn);

        selectedEntryIdx = 0;
        selectedNodeId = turnId;
        d.autoArrange();
        draft.touch();
        resetViewSmooth();
        UiSounds.play(ModSounds.ITEM_MOVE);
        gui.showToast("Шаблон «" + qTitle + "» добавлен: 3 правила входа + узлы");
    }

    /**
     * Обновляет панораму и перетаскивание узлов на КАЖДОМ кадре отрисовки (60–144 FPS)
     * вместо 20 TPS {@code mouseClickMove}, убирая ступенчатый лаг при движении влево-вправо.
     */
    private void updateLiveDrag(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftDialog d, double dx, double dy) {
        if (gui.pickers.active || gui.contextMenu.open) {
            return;
        }
        if (panning) {
            if (panButton < 0 || !Mouse.isButtonDown(panButton)) {
                panning = false;
                panButton = -1;
            } else {
                if (rightDownOnGraph && panButton == 1) {
                    double distSq = (dx - rightStartX) * (dx - rightStartX) + (dy - rightStartY) * (dy - rightStartY);
                    if (distSq > 25.0) {
                        rightMoved = true;
                    }
                }
                double deltaX = (dx - lastDragDx) / zoom;
                double deltaY = (dy - lastDragDy) / zoom;
                targetPanX -= deltaX;
                targetPanY -= deltaY;
                panX = targetPanX;
                panY = targetPanY;
                lastDragDx = dx;
                lastDragDy = dy;
            }
            return;
        }
        if (dragNodeId != null) {
            if (!Mouse.isButtonDown(0)) {
                if (dragNodeMoved) {
                    draft.touch();
                    dragNodeMoved = false;
                }
                dragNodeId = null;
                return;
            }
            if (d != null) {
                QuestDraftModel.DraftNode n = d.findNode(dragNodeId);
                if (n != null) {
                    int nextX = dragStartNodeX + (int) Math.round((dx - dragStartMouseX) / zoom);
                    int nextY = dragStartNodeY + (int) Math.round((dy - dragStartMouseY) / zoom);
                    if (nextX != n.uiX || nextY != n.uiY) {
                        n.uiX = nextX;
                        n.uiY = nextY;
                        dragNodeMoved = true;
                        draft.dirty = true;
                    }
                }
            }
        }
    }

    public void mouseReleased(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int state) {
        boolean openMenu = (state == 1 && rightDownOnGraph && !rightMoved);
        rightDownOnGraph = false;
        rightMoved = false;
        if (dragNodeMoved) {
            draft.touch();
            dragNodeMoved = false;
        }
        dragNodeId = null;
        panning = false;
        panButton = -1;
        if (openMenu && dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            openGraphContextMenu(gui, draft, ensureValid(draft), dx, dy);
        }
    }

    public void mouseWheel(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, boolean up) {
        if (subTab == SubTab.ENTRY && dx >= IX0 + 16 && dx < IX1 - 16 && dy >= ENTRY_LIST_Y0 && dy < ENTRY_LIST_Y1) {
            QuestDraftModel.DraftDialog d = ensureValid(draft);
            if (d != null) {
                int vis = (ENTRY_LIST_Y1 - ENTRY_LIST_Y0 - 4) / ENTRY_LIST_ROW;
                entryScroll.by(up ? -1 : 1, Math.max(0, d.entryRules.size() - vis));
            }
            return;
        }
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int vis = (LIST_Y1 - LIST_Y0 - 8) / LIST_ROW;
            listScroll.by(up ? -1 : 1, Math.max(0, draft.dialogs.size() - vis));
            return;
        }
        if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            double wxBefore = (dx - GX0) / targetZoom + targetPanX;
            double wyBefore = (dy - GY0) / targetZoom + targetPanY;
            targetZoom = Math.max(0.45, Math.min(1.5, targetZoom * (up ? 1.12 : 0.89)));
            targetPanX = wxBefore - (dx - GX0) / targetZoom;
            targetPanY = wyBefore - (dy - GY0) / targetZoom;
        }
    }

    private int sx(double wx) { return GX0 + (int) Math.round((wx - panX) * zoom); }
    private int sy(double wy) { return GY0 + (int) Math.round((wy - panY) * zoom); }
    private int sw(double w) { return Math.max(1, (int) Math.round(w * zoom)); }
    private int sh(double h) { return Math.max(1, (int) Math.round(h * zoom)); }
    private float zf() { return (float) Math.max(0.55, Math.min(1.25, zoom)); }
}
