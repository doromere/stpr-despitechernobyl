package ru.despitechernobyl.mc.client.quest.editor;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuestEditorAction;
import ru.despitechernobyl.mc.quest.QuestSerializer;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Полноэкранный визуальный редактор схем диалогов и квестов (/dc quest editor и кнопка в /dc npc edit).
 * Состоит из двух связанных вкладок-схем: графа диалога и графа квеста/стадий.
 */
@SideOnly(Side.CLIENT)
public class GuiQuestEditor extends GuiCanvasScreen {

    public enum EditorTab {
        DIALOGS,
        QUESTS,
        SCENES
    }

    static final int[] SHELL = {36, 36, 1884, 1044};
    private static final int[] TAB_DIALOGS = {56, 60, 256, 102};
    private static final int[] TAB_QUESTS = {264, 60, 464, 102};
    private static final int[] TAB_SCENES = {472, 60, 688, 102};

    private static final int[] BTN_TEST_RESET = {880, 60, 1072, 102};
    private static final int[] BTN_TEST_START = {1080, 60, 1266, 102};
    private static final int[] BTN_SAVE_WORLD = {1274, 60, 1468, 102};
    private static final int[] BTN_EXPORT_JSON = {1476, 60, 1666, 102};
    private static final int[] BTN_RESET_WORLD = {1674, 60, 1796, 102};
    private static final int[] BTN_CLOSE = {1804, 60, 1864, 102};

    private final String initialTargetId;
    public final QuestDraftModel draft;
    public final EditorPickers pickers = new EditorPickers();
    public final EditorContextMenu contextMenu = new EditorContextMenu();
    public final DialogGraphPane dialogPane = new DialogGraphPane();
    public final QuestGraphPane questPane = new QuestGraphPane();
    public final SceneEditorPane scenePane = new SceneEditorPane();

    private EditorTab tab = EditorTab.DIALOGS;
    private String activeFieldId = "";
    private Supplier<String> fieldGetter;
    private Consumer<String> fieldSetter;
    private boolean fieldMultiline;
    private int fieldMaxLen = 200;
    private long resetConfirmUntilMs = 0L;
    private String statusToast = "";
    private long statusToastUntilMs = 0L;

    public GuiQuestEditor(String initialTargetId) {
        this.initialTargetId = initialTargetId == null ? "" : initialTargetId.trim();
        this.draft = QuestDraftModel.from(QuestCatalog.current());
        initInitialSelection();
    }

    private void initInitialSelection() {
        if (!initialTargetId.isEmpty()) {
            if (initialTargetId.startsWith("scene:")) {
                String sid = initialTargetId.substring("scene:".length()).trim();
                tab = EditorTab.SCENES;
                scenePane.selectScene(draft, sid);
                return;
            }
            if (draft.findScene(initialTargetId) != null) {
                tab = EditorTab.SCENES;
                scenePane.selectScene(draft, initialTargetId);
                return;
            }
            if (draft.findQuest(initialTargetId) != null) {
                tab = EditorTab.QUESTS;
                questPane.selectQuest(draft, initialTargetId);
                return;
            }
            if (draft.findDialog(initialTargetId) != null) {
                tab = EditorTab.DIALOGS;
                dialogPane.selectDialog(draft, initialTargetId);
                return;
            }
        }
        if (!draft.dialogs.isEmpty()) {
            dialogPane.selectDialog(draft, draft.dialogs.get(0).id);
        }
        if (!draft.quests.isEmpty()) {
            questPane.selectQuest(draft, draft.quests.get(0).id);
        }
        if (!draft.scenes.isEmpty()) {
            scenePane.selectScene(draft, draft.scenes.get(0).id);
        }
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        UiSounds.play(ModSounds.UI_OPEN);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        UiSounds.play(ModSounds.UI_CLOSE);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    public void showToast(String msg) {
        statusToast = msg == null ? "" : msg;
        statusToastUntilMs = System.currentTimeMillis() + 3500L;
    }

    public void openSceneFromEditor(String sceneId) {
        clearFocus();
        contextMenu.close();
        if (sceneId != null && !sceneId.trim().isEmpty()) {
            scenePane.selectScene(draft, sceneId.trim());
        }
        tab = EditorTab.SCENES;
        UiSounds.play(ModSounds.ITEM_MOVE);
    }

    public void openQuestFromDialog(String questId) {
        clearFocus();
        if (questId != null && !questId.isEmpty() && draft.findQuest(questId) != null) {
            questPane.selectQuest(draft, questId);
        }
        tab = EditorTab.QUESTS;
        UiSounds.play(ModSounds.ITEM_MOVE);
    }

    public void openDialogForQuest(String questId) {
        clearFocus();
        for (QuestDraftModel.DraftDialog d : draft.dialogs) {
            for (QuestDraftModel.DraftNode n : d.nodes) {
                for (QuestDraftModel.DraftChoice c : n.choices) {
                    if (questId.equals(c.effStartQuest) || questId.equals(c.effCompleteQuest)
                            || questId.equals(c.condCanStartQuest) || questId.equals(c.condReadyTurnInQuest)) {
                        dialogPane.selectDialog(draft, d.id);
                        dialogPane.selectNode(d, n.id);
                        tab = EditorTab.DIALOGS;
                        UiSounds.play(ModSounds.ITEM_MOVE);
                        return;
                    }
                }
            }
        }
        tab = EditorTab.DIALOGS;
        showToast("Ни один диалог пока не ссылается на этот квест");
    }

    public void focusField(String id, Supplier<String> getter, Consumer<String> setter, boolean multiline, int maxLen) {
        this.activeFieldId = id;
        this.fieldGetter = getter;
        this.fieldSetter = setter;
        this.fieldMultiline = multiline;
        this.fieldMaxLen = maxLen;
    }

    public void clearFocus() {
        this.activeFieldId = "";
        this.fieldGetter = null;
        this.fieldSetter = null;
    }

    public boolean isFocused(String id) {
        return id != null && id.equals(activeFieldId);
    }

    // Батчинг проводов графа (один OpenGL draw call вместо десятков вызовов polygon + glIsEnabled)
    private boolean wireBatchActive = false;
    private boolean wirePrevCull = false;
    private BufferBuilder wireBuf;
    private final Map<String, List<String>> wrapCache = new HashMap<>();

    /** Точные координаты курсора в дизайн-пространстве по физическим пикселям экрана (убирает ступеньки GUI-scale при панораме). */
    private double liveDesignMouseX(int fallbackGuiX) {
        double physScale = cs * sf;
        if (physScale <= 1.0e-6 || mc == null || mc.displayWidth <= 0) {
            return toDesignX(fallbackGuiX);
        }
        return (Mouse.getX() - offX * sf) / physScale;
    }

    private double liveDesignMouseY(int fallbackGuiY) {
        double physScale = cs * sf;
        if (physScale <= 1.0e-6 || mc == null || mc.displayHeight <= 0) {
            return toDesignY(fallbackGuiY);
        }
        double physY = mc.displayHeight - Mouse.getY() - 1;
        return (physY - offY * sf) / physScale;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        double dmx = liveDesignMouseX(mouseX);
        double dmy = liveDesignMouseY(mouseY);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        chamferBox(SHELL[0], SHELL[1], SHELL[2], SHELL[3], 18, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 1.5F);
        drawTopTab(TAB_DIALOGS, "1. Диалоги", tab == EditorTab.DIALOGS, dmx, dmy);
        drawTopTab(TAB_QUESTS, "2. Квесты", tab == EditorTab.QUESTS, dmx, dmy);
        drawTopTab(TAB_SCENES, "3. Скриптовые сцены", tab == EditorTab.SCENES, dmx, dmy);

        String dirtyStr = draft.dirty ? "Есть правки" : "Сохранено";
        text(dirtyStr, 704, 74, 13.0F, draft.dirty ? 0xFFE8B84A : 0xFF7FB77E, 0.0F, true, 168);

        drawSmallButton(BTN_TEST_RESET, "Сброс прогресса", hit(dmx, dmy, BTN_TEST_RESET));
        String selQ = questPane.getSelectedQuestId();
        drawSmallButton(BTN_TEST_START, "Тест квеста", !selQ.isEmpty() && hit(dmx, dmy, BTN_TEST_START));

        boolean hovSave = hit(dmx, dmy, BTN_SAVE_WORLD);
        chamferBox(BTN_SAVE_WORLD[0], BTN_SAVE_WORLD[1], BTN_SAVE_WORLD[2], BTN_SAVE_WORLD[3], 8, false,
                hovSave ? 0xFFFFFFFF : (draft.dirty ? 0xFFF0F0F0 : 0xFFD8D8D8), 0xFFFFFFFF, 0xFFFFFFFF, 1.0F);
        textCentered("Сохранить в мир", (BTN_SAVE_WORLD[0] + BTN_SAVE_WORLD[2]) / 2.0F, BTN_SAVE_WORLD[1] + 13, 13.5F, C_ON_ACCENT, 0.2F, true, 184);

        drawSmallButton(BTN_EXPORT_JSON, "Экспорт JSON", hit(dmx, dmy, BTN_EXPORT_JSON));
        boolean confirmReset = System.currentTimeMillis() < resetConfirmUntilMs;
        drawSmallButton(BTN_RESET_WORLD, confirmReset ? "Точно сбросить?" : "К файлу", hit(dmx, dmy, BTN_RESET_WORLD));
        drawSmallButton(BTN_CLOSE, "X", hit(dmx, dmy, BTN_CLOSE));

        drawRect(56, 114, 1864, 116, 0xFF2B2E36);

        if (tab == EditorTab.DIALOGS) {
            dialogPane.draw(this, draft, dmx, dmy);
        } else if (tab == EditorTab.QUESTS) {
            questPane.draw(this, draft, dmx, dmy);
        } else {
            scenePane.draw(this, draft, dmx, dmy);
        }

        if (System.currentTimeMillis() < statusToastUntilMs && !statusToast.isEmpty()) {
            text(statusToast, 56, 1006, 13.5F, 0xFF7FB77E, 0.0F, true, 1300);
        } else {
            text("ЛКМ — выбрать / двигать · ПКМ (клик) — контекстное меню · ПКМ (тянуть) — панорама · Колесо — плавный масштаб",
                    56, 1006, 12.5F, C_LABEL, 0.0F, false, 1650);
        }

        pickers.draw(this, draft, dmx, dmy);
        contextMenu.draw(this, dmx, dmy);
        GlStateManager.popMatrix();
    }

    private void drawTopTab(int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = hit(dmx, dmy, r);
        chamferBox(r[0], r[1], r[2], r[3], 8, false,
                active ? C_ACCENT : (hov ? 0xFF282B33 : C_CARD),
                active ? C_ACCENT : C_CARD_EDGE, active ? C_ACCENT : C_CARD_EDGE, 1.0F);
        textCentered(label, (r[0] + r[2]) / 2.0F, r[1] + 13, 14.0F, active ? C_ON_ACCENT : C_TEXT, 0.2F, true, r[2] - r[0] - 12);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        updateCanvas();
        double dx = liveDesignMouseX(mouseX);
        double dy = liveDesignMouseY(mouseY);

        if (contextMenu.open) {
            if (contextMenu.mouseClicked(dx, dy, mouseButton)) {
                return;
            }
        }

        if (pickers.active) {
            if (mouseButton == 0) {
                pickers.mouseClicked(this, draft, dx, dy);
            } else if (mouseButton == 1) {
                pickers.close();
            }
            return;
        }

        if (mouseButton == 0) {
            if (hit(dx, dy, TAB_DIALOGS)) {
                clearFocus(); tab = EditorTab.DIALOGS; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (hit(dx, dy, TAB_QUESTS)) {
                clearFocus(); tab = EditorTab.QUESTS; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (hit(dx, dy, TAB_SCENES)) {
                clearFocus(); tab = EditorTab.SCENES; UiSounds.play(ModSounds.ITEM_MOVE); return;
            }
            if (hit(dx, dy, BTN_CLOSE)) {
                mc.displayGuiScreen(null); return;
            }
            if (hit(dx, dy, BTN_TEST_RESET)) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                ModNetwork.CHANNEL.sendToServer(PacketQuestEditorAction.testResetSelf());
                showToast("Запрос на сброс личного прогресса отправлен");
                return;
            }
            if (hit(dx, dy, BTN_TEST_START)) {
                String qId = questPane.getSelectedQuestId();
                if (!qId.isEmpty()) {
                    saveCatalogToServer(false);
                    ModNetwork.CHANNEL.sendToServer(PacketQuestEditorAction.testStartQuest(qId));
                    showToast("Сохранено и запущен тест квеста: " + qId);
                }
                return;
            }
            if (hit(dx, dy, BTN_SAVE_WORLD)) {
                saveCatalogToServer(false);
                return;
            }
            if (hit(dx, dy, BTN_EXPORT_JSON)) {
                saveCatalogToServer(true);
                return;
            }
            if (hit(dx, dy, BTN_RESET_WORLD)) {
                long now = System.currentTimeMillis();
                if (now < resetConfirmUntilMs) {
                    UiSounds.play(ModSounds.ITEM_DROP);
                    ModNetwork.CHANNEL.sendToServer(PacketQuestEditorAction.resetWorld());
                    resetConfirmUntilMs = 0L;
                    showToast("Мир сброшен к quests.json");
                } else {
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    resetConfirmUntilMs = now + 4000L;
                }
                return;
            }
        }

        clearFocus();
        if (tab == EditorTab.DIALOGS) {
            dialogPane.mouseClicked(this, draft, dx, dy, mouseButton);
        } else if (tab == EditorTab.QUESTS) {
            questPane.mouseClicked(this, draft, dx, dy, mouseButton);
        } else {
            scenePane.mouseClicked(this, draft, dx, dy, mouseButton);
        }
    }

    private void saveCatalogToServer(boolean exportAlso) {
        QuestCatalog built = draft.toCatalog();
        String json = QuestSerializer.toJsonString(built);
        QuestCatalog.install(built);
        draft.dirty = false;
        UiSounds.play(ModSounds.ITEM_MOVE);
        ModNetwork.CHANNEL.sendToServer(exportAlso
                ? PacketQuestEditorAction.exportJson(json)
                : PacketQuestEditorAction.saveWorld(json));
        showToast(exportAlso ? "Сохранено и экспортировано в config/despitechernobyl/quests_export.json" : "Сохранено в мире");
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        // Панорама и перетаскивание узлов обновляются каждый кадр в drawScreen по физическим координатам мыши
        // (60–144 FPS вместо 20 TPS runTick), поэтому здесь лишних пересчётов не нужно.
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        updateCanvas();
        double dx = liveDesignMouseX(mouseX);
        double dy = liveDesignMouseY(mouseY);
        dialogPane.mouseReleased(this, draft, dx, dy, state);
        questPane.mouseReleased(this, draft, dx, dy, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            updateCanvas();
            double dx = liveDesignMouseX(Mouse.getEventX() * width / mc.displayWidth);
            double dy = liveDesignMouseY(height - Mouse.getEventY() * height / mc.displayHeight);
            int delta = wheel > 0 ? -1 : 1;
            if (pickers.active) {
                pickers.mouseWheel(this, draft, delta);
                return;
            }
            if (tab == EditorTab.DIALOGS) {
                dialogPane.mouseWheel(this, draft, dx, dy, wheel > 0);
            } else if (tab == EditorTab.QUESTS) {
                questPane.mouseWheel(this, draft, dx, dy, wheel > 0);
            } else {
                scenePane.mouseWheel(draft, dx, dy, wheel > 0);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (contextMenu.open) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                contextMenu.close();
            }
            return;
        }
        if (pickers.active) {
            pickers.keyTyped(typedChar, keyCode);
            return;
        }
        if (!activeFieldId.isEmpty() && fieldGetter != null && fieldSetter != null) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                clearFocus();
                return;
            }
            String cur = fieldGetter.get();
            if (cur == null) cur = "";
            if (keyCode == Keyboard.KEY_BACK) {
                if (!cur.isEmpty()) {
                    fieldSetter.accept(cur.substring(0, cur.length() - 1));
                    draft.touch();
                }
                return;
            }
            if (keyCode == Keyboard.KEY_V && isCtrlKeyDown()) {
                String clip = getClipboardString();
                if (clip != null && !clip.isEmpty()) {
                    String next = cur + clip;
                    if (next.length() > fieldMaxLen) next = next.substring(0, fieldMaxLen);
                    fieldSetter.accept(next);
                    draft.touch();
                }
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                if (fieldMultiline && cur.length() < fieldMaxLen) {
                    fieldSetter.accept(cur + "\n");
                    draft.touch();
                } else {
                    clearFocus();
                }
                return;
            }
            if (typedChar >= 32 && typedChar != 127 && cur.length() < fieldMaxLen) {
                fieldSetter.accept(cur + typedChar);
                draft.touch();
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    // --- package-private UI-делегаты для подпанелей ---

    String language() {
        return mc.gameSettings.language;
    }

    boolean hit(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }

    void rect(int x0, int y0, int x1, int y1, int color) {
        drawRect(x0, y0, x1, y1, color);
    }

    public void box(int x0, int y0, int x1, int y1, int fill, int edge) {
        super.box(x0, y0, x1, y1, fill, edge);
    }

    void chamfer(int x0, int y0, int x1, int y1, int cut, boolean top, int fill, int edge, int cutColor, float thick) {
        chamferBox(x0, y0, x1, y1, cut, top, fill, edge, cutColor, thick);
    }

    void beginWires() {
        if (wireBatchActive) {
            return;
        }
        wirePrevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        wireBuf = Tessellator.getInstance().getBuffer();
        wireBuf.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        wireBatchActive = true;
    }

    void endWires() {
        if (!wireBatchActive) {
            return;
        }
        Tessellator.getInstance().draw();
        wireBatchActive = false;
        wireBuf = null;
        if (wirePrevCull) {
            GlStateManager.enableCull();
        }
        GlStateManager.enableTexture2D();
    }

    void lineSeg(float x0, float y0, float x1, float y1, float thick, int color) {
        if (!wireBatchActive) {
            line(x0, y0, x1, y1, thick, color);
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0e-4F) {
            return;
        }
        float nx = -dy / len * thick * 0.5F;
        float ny = dx / len * thick * 0.5F;
        float a = (color >>> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        float ax = x0 + nx, ay = y0 + ny;
        float bx = x1 + nx, by = y1 + ny;
        float cx = x1 - nx, cy = y1 - ny;
        float ex = x0 - nx, ey = y0 - ny;
        wireBuf.pos(ax, ay, 0.0).color(r, g, b, a).endVertex();
        wireBuf.pos(bx, by, 0.0).color(r, g, b, a).endVertex();
        wireBuf.pos(cx, cy, 0.0).color(r, g, b, a).endVertex();
        wireBuf.pos(ax, ay, 0.0).color(r, g, b, a).endVertex();
        wireBuf.pos(cx, cy, 0.0).color(r, g, b, a).endVertex();
        wireBuf.pos(ex, ey, 0.0).color(r, g, b, a).endVertex();
    }

    public float text(String s, float x, float y, float size, int color, float spacing, boolean bold, float maxW) {
        return super.text(s, x, y, size, color, spacing, bold, maxW);
    }

    void textMid(String s, float x, float yMid, float size, int color, float spacing, boolean bold, float maxW) {
        textMiddleLeft(s, x, yMid, size, color, spacing, bold, maxW);
    }

    void textMidRight(String s, float right, float yMid, float size, int color, float spacing, boolean bold, float maxW) {
        textMiddleRight(s, right, yMid, size, color, spacing, bold, maxW);
    }

    void textCenter(String s, float cx, float y, float size, int color, float spacing, boolean bold, float maxW) {
        textCentered(s, cx, y, size, color, spacing, bold, maxW);
    }

    float textW(String s, float size, boolean bold) {
        return textWidth(s, size, 0.0F, bold);
    }

    void btn(int[] r, String label, boolean hover) {
        drawSmallButton(r, label, hover);
    }

    public void scissor(int x0, int y0, int x1, int y1) {
        super.scissor(x0, y0, x1, y1);
    }

    public void endScissor() {
        super.endScissor();
    }

    void itemIcon(ItemSpec spec, int count, int x, int y, int w, int h) {
        drawItem(spec, count, x, y, w, h, false, false);
    }

    /** Рисует фоновую сетку графа одним вызовом Tessellator (убирает лаги при панораме и зуме). */
    void drawGridBatch(int x0, int y0, int x1, int y1, double panX, double panY, double zoom, int color) {
        double step = 64.0 * zoom;
        if (step < 16.0) {
            return;
        }
        float a = (color >>> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder buf = tess.getBuffer();
        buf.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        double startX = x0 + ((-panX * zoom) % step);
        if (startX < x0) startX += step;
        for (double x = startX; x < x1; x += step) {
            buf.pos(x, y1, 0).color(r, g, b, a).endVertex();
            buf.pos(x + 1, y1, 0).color(r, g, b, a).endVertex();
            buf.pos(x + 1, y0, 0).color(r, g, b, a).endVertex();
            buf.pos(x, y0, 0).color(r, g, b, a).endVertex();
        }
        double startY = y0 + ((-panY * zoom) % step);
        if (startY < y0) startY += step;
        for (double y = startY; y < y1; y += step) {
            buf.pos(x0, y + 1, 0).color(r, g, b, a).endVertex();
            buf.pos(x1, y + 1, 0).color(r, g, b, a).endVertex();
            buf.pos(x1, y, 0).color(r, g, b, a).endVertex();
            buf.pos(x0, y, 0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    void drawField(int[] r, String id, String label, String val, boolean focused) {
        text(label, r[0], r[1] - 15, 11.0F, C_LABEL, 0.1F, false, r[2] - r[0]);
        box(r[0], r[1], r[2], r[3], 0xFF121316, focused ? 0xFFFFFFFF : 0xFF343842);
        String shown = (val == null ? "" : val) + (focused && (System.currentTimeMillis() / 450L) % 2L == 0L ? "|" : "");
        scissor(r[0] + 4, r[1] + 2, r[2] - 4, r[3] - 2);
        textMid(shown.replace('\n', ' '), r[0] + 8, (r[1] + r[3]) / 2.0F, 12.5F, C_TEXT, 0.0F, false, 0.0F);
        endScissor();
    }

    void drawMultiField(int[] r, String label, String val, boolean focused) {
        text(label, r[0], r[1] - 15, 11.0F, C_LABEL, 0.1F, false, r[2] - r[0]);
        box(r[0], r[1], r[2], r[3], 0xFF121316, focused ? 0xFFFFFFFF : 0xFF343842);
        String shown = (val == null ? "" : val) + (focused && (System.currentTimeMillis() / 450L) % 2L == 0L ? "|" : "");
        int maxW = r[2] - r[0] - 16;
        int lineH = 16;
        java.util.List<String> lines = wrapLines(shown, maxW, 12.0F);
        int maxLines = Math.max(1, (r[3] - r[1] - 10) / lineH);
        int start = Math.max(0, lines.size() - maxLines);
        scissor(r[0] + 4, r[1] + 4, r[2] - 4, r[3] - 4);
        for (int i = start; i < lines.size(); i++) {
            text(lines.get(i), r[0] + 8, r[1] + 6 + (i - start) * lineH, 12.0F, C_TEXT, 0.0F, false, 0.0F);
        }
        endScissor();
    }

    java.util.List<String> wrapLines(String raw, float maxW, float size) {
        String txt = raw == null ? "" : raw;
        String key = Math.round(maxW) + "|" + Math.round(size * 10.0F) + "|" + txt;
        List<String> cached = wrapCache.get(key);
        if (cached != null) {
            return cached;
        }
        if (wrapCache.size() > 32) {
            wrapCache.clear();
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String p : txt.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String w : p.split(" ", -1)) {
                String cand = line.length() == 0 ? w : line + " " + w;
                if (line.length() > 0 && textWidth(cand, size, 0.0F, false) > maxW) {
                    out.add(line.toString());
                    line = new StringBuilder(w);
                } else {
                    line = new StringBuilder(cand);
                }
            }
            out.add(line.toString());
        }
        wrapCache.put(key, out);
        return out;
    }

    net.minecraft.entity.player.EntityPlayer player() {
        return mc.player;
    }
}
