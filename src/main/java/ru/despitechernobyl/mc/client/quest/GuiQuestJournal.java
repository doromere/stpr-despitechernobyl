package ru.despitechernobyl.mc.client.quest;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestCategory;
import ru.despitechernobyl.core.quest.QuestConstraints;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.core.quest.QuestRewards;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuestAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Временный экран журнала заданий (клавиша J). Позднее переедет в полноценный интерфейс КПК (M9).
 */
@SideOnly(Side.CLIENT)
public class GuiQuestJournal extends GuiCanvasScreen {

    private static final int[] PANEL = {200, 120, 1720, 960};

    private static final int[] TAB_ACTIVE = {232, 224, 412, 260};
    private static final int[] TAB_DONE = {422, 224, 602, 260};
    private static final int[] TAB_ALL = {612, 224, 752, 260};
    private static final int[] BTN_TRACKER_TOGGLE = {1430, 224, 1688, 260};

    private static final int LIST_X = 232;
    private static final int LIST_W = 520;
    private static final int LIST_Y = 280;
    private static final int LIST_ROW = 74;
    private static final int LIST_VISIBLE = 8;

    private static final int DET_X0 = 780;
    private static final int DET_X1 = 1688;
    private static final int DET_Y0 = 280;
    private static final int DET_Y1 = 874;

    private static final int[] BTN_TRACK = {780, 892, 1020, 932};
    private static final int[] BTN_ABANDON = {1040, 892, 1290, 932};
    private static final int[] BTN_CLOSE = {1520, 892, 1688, 932};

    private static final int C_STORY = 0xFFE8B84A;
    private static final int C_SIDE = 0xFFEAEAEA;
    private static final int C_DONE = 0xFF7FB77E;
    private static final int C_WARN = 0xFFE5645A;

    private enum Tab {
        ACTIVE,
        COMPLETED,
        ALL
    }

    private final SmoothScroll listScroll = new SmoothScroll();
    private final SmoothScroll detailScroll = new SmoothScroll();
    private Tab tab = Tab.ACTIVE;
    private String selectedQuestId = "";
    private String confirmAbandonId = "";
    private long confirmAbandonUntilMs = 0L;

    @Override
    public void initGui() {
        UiSounds.play(ModSounds.UI_OPEN);
        if (selectedQuestId.isEmpty()) {
            selectedQuestId = ClientQuestState.getData().getTrackedQuestId();
        }
    }

    @Override
    public void onGuiClosed() {
        UiSounds.play(ModSounds.UI_CLOSE);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        PlayerQuestData data = ClientQuestState.getData();
        List<QuestDefinition> shown = collectVisible(data);
        ensureSelection(shown);
        listScroll.tick(Math.max(0, shown.size() - LIST_VISIBLE));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        chamferBox(PANEL[0], PANEL[1], PANEL[2], PANEL[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        heading(PANEL, "Журнал заданий", "Активно: " + data.getActive().size() + " · Выполнено: " + data.getCompletedAtEpochSec().size());

        drawTab(TAB_ACTIVE, "Активные", tab == Tab.ACTIVE, dmx, dmy);
        drawTab(TAB_DONE, "Выполненные", tab == Tab.COMPLETED, dmx, dmy);
        drawTab(TAB_ALL, "Все", tab == Tab.ALL, dmx, dmy);
        drawSmallButton(BTN_TRACKER_TOGGLE,
                ClientQuestState.isTrackerVisible() ? "Трекер HUD: ВКЛ" : "Трекер HUD: ВЫКЛ",
                in(dmx, dmy, BTN_TRACKER_TOGGLE));

        drawList(shown, data);
        QuestDefinition sel = QuestCatalog.current().quest(selectedQuestId);
        drawDetails(sel, data);

        if (sel != null && data.isActive(sel.getId())) {
            boolean isTracked = sel.getId().equals(data.getTrackedQuestId());
            drawSmallButton(BTN_TRACK, isTracked ? "Отслеживается" : "Отслеживать", in(dmx, dmy, BTN_TRACK));
            boolean confirming = sel.getId().equals(confirmAbandonId) && System.currentTimeMillis() < confirmAbandonUntilMs;
            drawSmallButton(BTN_ABANDON, confirming ? "Точно отказаться?" : "Отказаться", in(dmx, dmy, BTN_ABANDON));
        }
        drawSmallButton(BTN_CLOSE, "Закрыть", in(dmx, dmy, BTN_CLOSE));
        drawKeyHintsText("J / Esc — закрыть · Колесо — прокрутка списка и описания", 988, LIST_X);

        GlStateManager.popMatrix();
    }

    private void drawTab(int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hover = in(dmx, dmy, r);
        chamferBox(r[0], r[1], r[2], r[3], 8, false,
                active ? C_ACCENT : (hover ? 0xFF282828 : C_CARD),
                active ? C_ACCENT : C_CARD_EDGE, active ? C_ACCENT : C_CARD_EDGE, 1.0F);
        textCentered(label, (r[0] + r[2]) / 2.0F, r[1] + 10, 13.5F, active ? C_ON_ACCENT : C_TEXT, 0.2F, true, r[2] - r[0] - 12);
    }

    private void drawList(List<QuestDefinition> shown, PlayerQuestData data) {
        int viewH = LIST_VISIBLE * LIST_ROW - 6;
        box(LIST_X, LIST_Y, LIST_X + LIST_W, LIST_Y + viewH, C_CELL, C_CELL_EDGE);
        if (shown.isEmpty()) {
            textCentered("Заданий в этом разделе пока нет", LIST_X + LIST_W / 2.0F, LIST_Y + 60, 14.0F, C_LABEL, 0.0F, false, LIST_W - 24);
            return;
        }
        scissor(LIST_X + 2, LIST_Y + 2, LIST_X + LIST_W - 2, LIST_Y + viewH - 2);
        int shift = listScroll.pixels(LIST_ROW);
        long nowSec = System.currentTimeMillis() / 1000L;
        for (int i = 0; i < shown.size(); i++) {
            int y0 = LIST_Y + 4 + i * LIST_ROW - shift;
            if (y0 + 66 < LIST_Y || y0 > LIST_Y + viewH) {
                continue;
            }
            QuestDefinition q = shown.get(i);
            boolean sel = q.getId().equals(selectedQuestId);
            boolean tracked = q.getId().equals(data.getTrackedQuestId());
            int catColor = q.getCategory() == QuestCategory.MAIN ? C_STORY : C_SIDE;
            box(LIST_X + 6, y0, LIST_X + LIST_W - 6, y0 + 66, sel ? 0xFF2A2A2A : C_CARD, sel ? catColor : C_CARD_EDGE);
            drawRect(LIST_X + 6, y0 + 4, LIST_X + 10, y0 + 62, catColor);

            String title = (tracked ? "* " : "") + q.getTitle();
            textMiddleLeft(title, LIST_X + 20, y0 + 22, 14.5F, catColor, 0.0F, true, LIST_W - 140);
            textMiddleRight(q.getCategory().getLabel(), LIST_X + LIST_W - 16, y0 + 22, 12.0F, catColor, 0.2F, false, 110);

            String stateLine;
            int stateColor = C_LABEL;
            if (data.isActive(q.getId())) {
                QuestProgress p = data.getActive(q.getId());
                QuestStage st = q.getStage(p.getStageIndex());
                stateLine = st != null ? ("Этап: " + st.getTitle()) : "В процессе";
            } else if (data.isCompleted(q.getId())) {
                long cd = data.cooldownRemainingSec(q, nowSec);
                stateLine = cd > 0L ? ("Выполнено · повтор через " + cd + " с") : "Выполнено";
                stateColor = C_DONE;
            } else {
                stateLine = q.getGiverName().isEmpty() ? "Не начато" : ("Источник: " + q.getGiverName());
            }
            textMiddleLeft(stateLine, LIST_X + 20, y0 + 47, 12.0F, stateColor, 0.0F, false, LIST_W - 34);
        }
        endScissor();
    }

    private void drawDetails(QuestDefinition q, PlayerQuestData data) {
        box(DET_X0, DET_Y0, DET_X1, DET_Y1, C_CELL, C_CELL_EDGE);
        if (q == null) {
            textCentered("Выберите задание из списка слева", (DET_X0 + DET_X1) / 2.0F, DET_Y0 + 120, 15.0F, C_LABEL, 0.0F, false, 500);
            return;
        }
        int catColor = q.getCategory() == QuestCategory.MAIN ? C_STORY : C_SIDE;
        int tx = DET_X0 + 24;
        int maxW = DET_X1 - DET_X0 - 48;
        int y = DET_Y0 + 20;

        text(q.getCategory().getLabel().toUpperCase(), tx, y, 12.0F, catColor, 1.2F, true, 260);
        if (!q.getGiverName().isEmpty()) {
            textRight("От: " + q.getGiverName(), DET_X1 - 24, y, 12.5F, C_LABEL, 0.0F, false);
        }
        y += 22;
        text(q.getTitle(), tx, y, 21.0F, catColor, 0.0F, true, maxW);
        y += 30;

        // Строки описания + стадии + награды скроллируем в scissor-области
        int bodyTop = y;
        int bodyBottom = DET_Y1 - 14;
        List<DetailLine> lines = buildDetailLines(q, data, maxW);
        int lineH = 24;
        int visibleLines = Math.max(1, (bodyBottom - bodyTop) / lineH);
        int maxScroll = Math.max(0, lines.size() - visibleLines);
        detailScroll.tick(maxScroll);
        int shift = detailScroll.pixels(lineH);

        scissor(DET_X0 + 8, bodyTop, DET_X1 - 8, bodyBottom);
        for (int i = 0; i < lines.size(); i++) {
            float ly = bodyTop + i * lineH - shift;
            if (ly + lineH < bodyTop || ly > bodyBottom) {
                continue;
            }
            DetailLine dl = lines.get(i);
            text(dl.text, tx, ly, dl.size, dl.color, 0.0F, dl.bold, maxW);
        }
        endScissor();
    }

    private static final class DetailLine {
        final String text;
        final float size;
        final int color;
        final boolean bold;

        DetailLine(String text, float size, int color, boolean bold) {
            this.text = text;
            this.size = size;
            this.color = color;
            this.bold = bold;
        }
    }

    private List<DetailLine> buildDetailLines(QuestDefinition q, PlayerQuestData data, int maxW) {
        List<DetailLine> out = new ArrayList<>();
        for (String s : wrap(q.getDescription(), maxW, 14.0F)) {
            out.add(new DetailLine(s, 14.0F, C_TEXT, false));
        }
        out.add(new DetailLine("", 14.0F, C_TEXT, false));

        QuestProgress prog = data.getActive(q.getId());
        PlayerInventory inv = ClientInventoryState.get();
        int showStageIdx = prog != null ? prog.getStageIndex() : 0;
        QuestConstraints c = q.effectiveConstraints(showStageIdx);
        if (!c.isEmpty()) {
            List<String> tags = new ArrayList<>();
            if (c.isNightOnly()) tags.add("Только ночью");
            if (c.isBeforeEmissionWave()) tags.add("До начала выброса");
            if (c.isNoDeath()) tags.add("Не погибать");
            if (c.getTimeLimitSeconds() > 0) tags.add("Лимит: " + c.getTimeLimitSeconds() + " с");
            out.add(new DetailLine("Условия: " + String.join(" · ", tags), 13.5F, C_WARN, true));
            out.add(new DetailLine("", 12.0F, C_TEXT, false));
        }

        if (prog != null) {
            QuestStage stage = q.getStage(prog.getStageIndex());
            if (stage != null) {
                out.add(new DetailLine("Текущий этап: " + stage.getTitle(), 15.0F, C_ACCENT, true));
                if (!stage.getDescription().isEmpty()) {
                    for (String s : wrap(stage.getDescription(), maxW, 13.5F)) {
                        out.add(new DetailLine(s, 13.5F, C_LABEL, false));
                    }
                }
                List<QuestObjective> objs = stage.getObjectives();
                for (int i = 0; i < objs.size(); i++) {
                    QuestObjective o = objs.get(i);
                    boolean done = QuestEngine.isObjectiveSatisfied(o, prog, i, inv);
                    String line = formatJournalObjective(q.getId(), prog.getStageIndex(), i, o, prog, inv, done);
                    for (String s : wrap(line, maxW, 14.0F)) {
                        out.add(new DetailLine(s, 14.0F, done ? C_DONE : C_TEXT, false));
                    }
                }
                if (prog.getStageDeadlineEpochSec() > 0L) {
                    long rem = Math.max(0L, prog.getStageDeadlineEpochSec() - (System.currentTimeMillis() / 1000L));
                    out.add(new DetailLine("Осталось времени: " + rem + " с", 14.0F, C_WARN, true));
                }
            }
        } else if (data.isCompleted(q.getId())) {
            out.add(new DetailLine("Статус: задание выполнено.", 15.0F, C_DONE, true));
        } else {
            out.add(new DetailLine("Статус: ещё не взято.", 14.5F, C_LABEL, true));
        }

        QuestRewards rew = q.getRewards();
        if (rew.getMoney() > 0L || !rew.getItems().isEmpty()) {
            out.add(new DetailLine("", 12.0F, C_TEXT, false));
            out.add(new DetailLine("Награда:", 15.0F, C_ACCENT, true));
            if (rew.getMoney() > 0L) {
                out.add(new DetailLine("  + " + MoneyBalance.format(rew.getMoney()), 14.0F, C_STORY, false));
            }
            for (QuestRewards.RewardItem ri : rew.getItems()) {
                ItemSpec spec = ModItemCatalog.get().get(ri.getItemId());
                String name = spec == null ? ri.getItemId() : itemTitle(spec);
                out.add(new DetailLine("  + " + name + " ×" + ri.getCount(), 14.0F, C_TEXT, false));
            }
        }
        return out;
    }

    private String formatJournalObjective(String qId, int stageIdx, int objIdx,
                                          QuestObjective o, QuestProgress prog,
                                          PlayerInventory inv, boolean done) {
        String mark = done ? "[+] " : "[ ] ";
        String base = o.getDescription().isEmpty() ? o.getTargetId() : o.getDescription();
        if (o.getType() == ObjectiveType.MEASURE_ANOMALY) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            StringBuilder sb = new StringBuilder(mark).append(base)
                    .append(" (").append(cur).append("/").append(o.getRequiredCount()).append(" с");
            if (o.isRequireBolt()) {
                sb.append(prog.getFlag(objIdx) ? ", болт брошен" : ", нужен болт");
            }
            sb.append(")");
            if (!o.isHidden() && !done) {
                AreaPoint pt = ClientQuestState.resolveArea(qId, stageIdx, objIdx, o);
                if (pt != null) {
                    sb.append(" [").append(Math.round(pt.getX())).append(", ")
                            .append(Math.round(pt.getY())).append(", ").append(Math.round(pt.getZ())).append("]");
                }
            }
            return sb.toString();
        }
        if (o.getType() == ObjectiveType.VISIT_AREA) {
            if (o.isHidden()) {
                return mark + base + (done ? "" : " (по приметам, координаты скрыты)");
            }
            AreaPoint pt = ClientQuestState.resolveArea(qId, stageIdx, objIdx, o);
            if (pt != null && !done) {
                return mark + base + " [" + Math.round(pt.getX()) + ", " + Math.round(pt.getY()) + ", " + Math.round(pt.getZ()) + "]";
            }
            return mark + base;
        }
        if (o.getType() == ObjectiveType.COLLECT_ITEM || o.getType() == ObjectiveType.CRAFT_ITEM
                || o.getType() == ObjectiveType.STUDY_ARTIFACT || o.getType() == ObjectiveType.KILL_ENTITY) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            return mark + base + " (" + cur + "/" + o.getRequiredCount() + ")";
        }
        return mark + base;
    }

    private String itemTitle(ItemSpec spec) {
        String name = ItemNames.lookup(spec.getId(), mc.gameSettings.language);
        return name != null && !name.isEmpty() ? name : spec.getId();
    }

    private List<String> wrap(String raw, float maxW, float size) {
        List<String> out = new ArrayList<>();
        String txt = raw == null ? "" : raw;
        for (String paragraph : txt.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ", -1)) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && textWidth(candidate, size, 0.0F, false) > maxW) {
                    out.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    private List<QuestDefinition> collectVisible(PlayerQuestData data) {
        List<QuestDefinition> out = new ArrayList<>();
        for (QuestDefinition q : QuestCatalog.current().allQuests()) {
            boolean active = data.isActive(q.getId());
            boolean done = data.isCompleted(q.getId());
            if (tab == Tab.ACTIVE && active) {
                out.add(q);
            } else if (tab == Tab.COMPLETED && done) {
                out.add(q);
            } else if (tab == Tab.ALL) {
                out.add(q);
            }
        }
        return out;
    }

    private void ensureSelection(List<QuestDefinition> shown) {
        for (QuestDefinition q : shown) {
            if (q.getId().equals(selectedQuestId)) {
                return;
            }
        }
        selectedQuestId = shown.isEmpty() ? "" : shown.get(0).getId();
        detailScroll.jumpTo(0, 0);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        updateCanvas();
        double dx = toDesignX(mouseX);
        double dy = toDesignY(mouseY);

        if (in(dx, dy, TAB_ACTIVE)) {
            tab = Tab.ACTIVE; listScroll.jumpTo(0, 0); detailScroll.jumpTo(0, 0); return;
        }
        if (in(dx, dy, TAB_DONE)) {
            tab = Tab.COMPLETED; listScroll.jumpTo(0, 0); detailScroll.jumpTo(0, 0); return;
        }
        if (in(dx, dy, TAB_ALL)) {
            tab = Tab.ALL; listScroll.jumpTo(0, 0); detailScroll.jumpTo(0, 0); return;
        }
        if (in(dx, dy, BTN_TRACKER_TOGGLE)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ClientQuestState.toggleTracker();
            return;
        }
        if (in(dx, dy, BTN_CLOSE)) {
            mc.displayGuiScreen(null);
            return;
        }

        PlayerQuestData data = ClientQuestState.getData();
        List<QuestDefinition> shown = collectVisible(data);
        int viewH = LIST_VISIBLE * LIST_ROW - 6;
        if (dx >= LIST_X + 6 && dx < LIST_X + LIST_W - 6 && dy >= LIST_Y && dy < LIST_Y + viewH) {
            int shift = listScroll.pixels(LIST_ROW);
            for (int i = 0; i < shown.size(); i++) {
                int y0 = LIST_Y + 4 + i * LIST_ROW - shift;
                if (dy >= y0 && dy < y0 + 66) {
                    selectedQuestId = shown.get(i).getId();
                    detailScroll.jumpTo(0, 0);
                    confirmAbandonId = "";
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    return;
                }
            }
        }

        if (!selectedQuestId.isEmpty() && data.isActive(selectedQuestId)) {
            if (in(dx, dy, BTN_TRACK)) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                ModNetwork.CHANNEL.sendToServer(PacketQuestAction.track(selectedQuestId));
                return;
            }
            if (in(dx, dy, BTN_ABANDON)) {
                long now = System.currentTimeMillis();
                if (selectedQuestId.equals(confirmAbandonId) && now < confirmAbandonUntilMs) {
                    UiSounds.play(ModSounds.ITEM_DROP);
                    ModNetwork.CHANNEL.sendToServer(PacketQuestAction.abandon(selectedQuestId));
                    confirmAbandonId = "";
                } else {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    confirmAbandonId = selectedQuestId;
                    confirmAbandonUntilMs = now + 4000L;
                }
                return;
            }
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            updateCanvas();
            double dx = toDesignX(Mouse.getEventX() * width / mc.displayWidth);
            int delta = wheel > 0 ? -1 : 1;
            if (dx >= DET_X0) {
                QuestDefinition q = QuestCatalog.current().quest(selectedQuestId);
                int max = q == null ? 0 : Math.max(0, buildDetailLines(q, ClientQuestState.getData(), DET_X1 - DET_X0 - 48).size() - 20);
                detailScroll.by(delta, max);
            } else {
                List<QuestDefinition> shown = collectVisible(ClientQuestState.getData());
                listScroll.by(delta, Math.max(0, shown.size() - LIST_VISIBLE));
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (QuestKey.OPEN_JOURNAL.isActiveAndMatches(keyCode)) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }
}
