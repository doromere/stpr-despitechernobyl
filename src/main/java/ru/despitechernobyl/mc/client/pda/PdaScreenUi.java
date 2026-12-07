package ru.despitechernobyl.mc.client.pda;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactBuild;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.pda.PdaGuideCatalog;
import ru.despitechernobyl.core.pda.PdaGuideEntry;
import ru.despitechernobyl.core.pda.PdaSignalMeter;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.mc.client.bleeding.ClientBleedingState;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.emission.ClientEmissionState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.psi.ClientPsiState;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.client.radiation.ClientRadiationState;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuestAction;

import static ru.despitechernobyl.mc.client.pda.PdaUiTheme.*;

/**
 * Живой 2D-интерфейс 3D-экрана ПДА в нативном разрешении 1536×1060 строго по 4 макетам автора:
 *   0 — 1 ПРОФИЛЬ    (art/ui/PDA_profile.png)
 *   1 — 2 КАРТА      (art/ui/PDA_map.png)
 *   2 — 3 ЗАДАНИЯ    (art/ui/PDA_zadan.png)
 *   3 — 4 СПРАВОЧНИК (art/ui/PDA_sprav.png)
 *
 * Правило OpenGL: никогда не вызываем GL11.glClearColor напрямую — только через GlStateManager и всё восстанавливаем.
 */
public final class PdaScreenUi {

    public static final int WIDTH = PdaUiTheme.W;   // 1536
    public static final int HEIGHT = PdaUiTheme.H;  // 1060

    public static final int TAB_PROFILE = 0;
    public static final int TAB_MAP = 1;
    public static final int TAB_QUESTS = 2;
    public static final int TAB_GUIDE = 3;
    public static final int TAB_MAIL = 4;
    public static final int TAB_AUCTION = 5;
    public static final int TAB_COUNT = 6;

    public enum ClickAction {
        NONE,
        TAB_NEXT,
        TAB_PREV,
        MAP_CLICKED
    }

    // Координаты 6 вкладок в шапке (1536×1060, строго по PDA_pochta.png / PDA_Auc.png)
    private static final int[][] TAB_RECTS = {
            {46, 36, 220, 86},
            {230, 36, 388, 86},
            {398, 36, 572, 86},
            {582, 36, 784, 86},
            {794, 36, 956, 86},
            {966, 36, 1148, 86}
    };
    private static final String[] TAB_LABELS = {
            "ПРОФИЛЬ", "КАРТА", "ЗАДАНИЯ", "СПРАВОЧНИК", "ПОЧТА", "АУКЦИОН"
    };

    // Почта: 4 фильтра в левой колонке
    private static final int[][] MAIL_FILTER_RECTS = {
            {52, 188, 116, 224},
            {124, 188, 226, 224},
            {234, 188, 338, 224},
            {346, 188, 466, 224}
    };
    private static final String[] MAIL_FILTERS = {"ВСЕ", "ПОСЫЛКИ", "АУКЦИОН", "СИСТЕМНЫЕ"};

    // Аукцион: 6 фильтров категорий (2×3) и 3 подвкладки рынка
    private static final int[][] AUC_CAT_RECTS = {
            {52, 236, 224, 270}, {234, 236, 404, 270},
            {52, 278, 224, 312}, {234, 278, 404, 312},
            {52, 320, 224, 354}, {234, 320, 404, 354}
    };
    private static final String[] AUC_CATS = {"ВСЕ", "ОРУЖИЕ", "КОСТЮМЫ", "АРТЕФАКТЫ", "МЕДИЦИНА", "ПРОЧЕЕ"};
    private static final int[][] AUC_SUB_RECTS = {
            {474, 146, 622, 184},
            {634, 146, 790, 184},
            {802, 146, 922, 184}
    };
    private static final String[] AUC_SUBS = {"РЫНОК (0)", "МОИ ЛОТЫ (0)", "ИСТОРИЯ"};

    // Профиль: кнопка ПОДРОБНЕЕ, кнопка подробной статистики и модальные окна
    private static final int PROF_DETAILS_X0 = 326, PROF_DETAILS_Y0 = 794, PROF_DETAILS_X1 = 442, PROF_DETAILS_Y1 = 824;
    private static final int PROF_STATS_BTN_X0 = 1038, PROF_STATS_BTN_Y0 = 144, PROF_STATS_BTN_X1 = 1072, PROF_STATS_BTN_Y1 = 176;
    private static final int MODAL_X0 = 148, MODAL_Y0 = 128, MODAL_X1 = 1388, MODAL_Y1 = 946;
    private static final int MODAL_CLOSE_X0 = 1234, MODAL_CLOSE_Y0 = 152, MODAL_CLOSE_X1 = 1362, MODAL_CLOSE_Y1 = 188;

    // Карта: кнопка развернуть/свернуть полную карту (правый нижний угол сетки)
    private static final int MAP_SIDE_TOGGLE_Y0 = 898, MAP_SIDE_TOGGLE_Y1 = 936;

    // Задания: подвкладки и список
    private static final int Q_SUB_ACT_X0 = 52, Q_SUB_ACT_Y0 = 186, Q_SUB_ACT_X1 = 184, Q_SUB_ACT_Y1 = 222;
    private static final int Q_SUB_DONE_X0 = 196, Q_SUB_DONE_Y0 = 186, Q_SUB_DONE_X1 = 356, Q_SUB_DONE_Y1 = 222;
    private static final int Q_LIST_X0 = 52, Q_LIST_Y0 = 240, Q_LIST_X1 = 558, Q_LIST_Y1 = 948;
    private static final int Q_CARD_H = 104;
    private static final int Q_CARD_GAP = 12;
    private static final int Q_TRACK_X0 = 1258, Q_TRACK_Y0 = 152, Q_TRACK_X1 = 1474, Q_TRACK_Y1 = 192;

    // Справочник: поиск, категории, списки
    private static final int G_SEARCH_X0 = 52, G_SEARCH_Y0 = 178, G_SEARCH_X1 = 564, G_SEARCH_Y1 = 220;
    private static final int[][] G_CAT_RECTS = {
            {52, 238, 124, 276},
            {134, 238, 272, 276},
            {282, 238, 404, 276},
            {414, 238, 564, 276}
    };
    private static final PdaGuideEntry.Category[] G_CATS = {
            PdaGuideEntry.Category.ALL,
            PdaGuideEntry.Category.SURVIVAL,
            PdaGuideEntry.Category.ANOMALIES,
            PdaGuideEntry.Category.GEAR
    };
    private static final int G_LIST_X0 = 52, G_LIST_Y0 = 294, G_LIST_X1 = 558, G_LIST_Y1 = 948;
    private static final int G_CARD_H = 88;
    private static final int G_CARD_GAP = 12;
    private static final int G_READ_X0 = 638, G_READ_Y0 = 144, G_READ_X1 = 1478, G_READ_Y1 = 950;

    private static Framebuffer fbo;
    private static int activeTab = TAB_PROFILE;

    // Состояние Профиля и Карты
    private static boolean profileDetailsExpanded;
    private static boolean profileStatsExpanded;
    private static boolean mapFullscreen;

    // Состояние Заданий
    private static boolean showCompletedQuests;
    private static String selectedQuestId = "";
    private static int questListScroll;
    private static int questListMaxScroll;

    // Состояние Справочника
    private static PdaGuideEntry.Category guideCategory = PdaGuideEntry.Category.ALL;
    private static String guideQuery = "";
    private static boolean guideSearchFocused;
    private static String selectedGuideId = "";
    private static int guideListScroll;
    private static int guideListMaxScroll;
    private static int guideArticleScroll;
    private static int guideArticleMaxScroll;

    // Состояние Почты, Аукциона и декоративной иконки загрузки при переключении вкладок
    private static int mailFilterIdx;
    private static int auctionCatIdx;
    private static int auctionSubIdx;
    private static long loadingUntilMs;
    private static int tabSwitchCounter;

    // Состояние наведения мыши
    private static boolean hoverInside;
    private static float hoverU;
    private static float hoverV;

    private PdaScreenUi() {
    }

    /** Иногда (примерно на каждом втором переходе, чаще на Почту/Аукцион) включает короткую иконку загрузки в шапке. */
    private static void maybeTriggerTabLoadSpinner(int targetTab) {
        tabSwitchCounter++;
        boolean networkTab = (targetTab == TAB_MAIL || targetTab == TAB_AUCTION);
        if (networkTab || (tabSwitchCounter % 2 == 0)) {
            long durMs = networkTab ? 950L : 620L;
            loadingUntilMs = System.currentTimeMillis() + durMs;
        }
    }

    public static int getActiveTab() {
        return activeTab;
    }

    public static boolean isModalOpen() {
        return activeTab == TAB_PROFILE && (profileDetailsExpanded || profileStatsExpanded);
    }

    public static void closeModal() {
        profileDetailsExpanded = false;
        profileStatsExpanded = false;
    }

    public static void setTab(int tab) {
        int next = ((tab % TAB_COUNT) + TAB_COUNT) % TAB_COUNT;
        if (next != activeTab) {
            activeTab = next;
            guideSearchFocused = false;
            profileDetailsExpanded = false;
            profileStatsExpanded = false;
            maybeTriggerTabLoadSpinner(next);
        }
    }

    public static void nextTab() {
        setTab(activeTab + 1);
    }

    public static void prevTab() {
        setTab(activeTab - 1);
    }

    public static boolean isTextInputFocused() {
        return activeTab == TAB_GUIDE && guideSearchFocused;
    }

    public static void clearTextFocus() {
        guideSearchFocused = false;
    }

    public static void setHover(boolean inside, float u, float v) {
        hoverInside = inside;
        hoverU = u;
        hoverV = v;
    }

    public static void clearHover() {
        hoverInside = false;
        guideSearchFocused = false;
    }

    public static int textureId() {
        return fbo != null ? fbo.framebufferTexture : 0;
    }

    /** Обрабатывает прокрутку колеса мыши на 3D-экране. */
    public static void handleScroll(int wheelDelta) {
        if (wheelDelta == 0) {
            return;
        }
        int step = wheelDelta > 0 ? -48 : 48;
        float px = hoverInside ? hoverU * WIDTH : WIDTH * 0.5F;
        if (activeTab == TAB_QUESTS) {
            questListScroll = clampInt(questListScroll + step, 0, questListMaxScroll);
        } else if (activeTab == TAB_GUIDE) {
            if (px < 600) {
                guideListScroll = clampInt(guideListScroll + step, 0, guideListMaxScroll);
            } else {
                guideArticleScroll = clampInt(guideArticleScroll + step, 0, guideArticleMaxScroll);
            }
        }
    }

    /** Обрабатывает ввод с клавиатуры, когда в фокусе строка поиска справочника. */
    public static boolean handleKeyTyped(char typedChar, int keyCode) {
        if (!isTextInputFocused()) {
            return false;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
            guideSearchFocused = false;
            return true;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (!guideQuery.isEmpty()) {
                guideQuery = guideQuery.substring(0, guideQuery.length() - 1);
                guideListScroll = 0;
            }
            return true;
        }
        if (typedChar >= 32 && typedChar != 127 && guideQuery.length() < 40) {
            guideQuery += typedChar;
            guideListScroll = 0;
            return true;
        }
        return true;
    }

    /** Обрабатывает клик ЛКМ по 3D-экрану в координатах (u, v) ∈ [0..1]×[0..1]. */
    public static ClickAction handleClick(float u, float v, Minecraft mc) {
        float px = u * WIDTH;
        float py = v * HEIGHT;

        // 1. Вкладки в шапке (1..6)
        for (int i = 0; i < TAB_COUNT; i++) {
            int[] r = TAB_RECTS[i];
            if (inRect(px, py, r[0], r[1], r[2], r[3])) {
                guideSearchFocused = false;
                profileDetailsExpanded = false;
                profileStatsExpanded = false;
                if (i != activeTab) {
                    boolean forward = i > activeTab;
                    activeTab = i;
                    maybeTriggerTabLoadSpinner(i);
                    return forward ? ClickAction.TAB_NEXT : ClickAction.TAB_PREV;
                }
                return ClickAction.MAP_CLICKED;
            }
        }

        // 2. Профиль (включая модальные окна «Подробнее» и «Подробная статистика»)
        if (activeTab == TAB_PROFILE) {
            if (profileDetailsExpanded || profileStatsExpanded) {
                if (inRect(px, py, MODAL_CLOSE_X0, MODAL_CLOSE_Y0, MODAL_CLOSE_X1, MODAL_CLOSE_Y1)
                        || !inRect(px, py, MODAL_X0, MODAL_Y0, MODAL_X1, MODAL_Y1)) {
                    profileDetailsExpanded = false;
                    profileStatsExpanded = false;
                }
                return ClickAction.MAP_CLICKED;
            }
            if (inRect(px, py, PROF_DETAILS_X0, PROF_DETAILS_Y0, PROF_DETAILS_X1, PROF_DETAILS_Y1)) {
                profileDetailsExpanded = true;
                return ClickAction.MAP_CLICKED;
            }
            if (inRect(px, py, PROF_STATS_BTN_X0, PROF_STATS_BTN_Y0, PROF_STATS_BTN_X1, PROF_STATS_BTN_Y1)) {
                profileStatsExpanded = true;
                return ClickAction.MAP_CLICKED;
            }
            return ClickAction.MAP_CLICKED;
        }

        // 3. Карта (кнопка развернуть/свернуть правую панель задач)
        if (activeTab == TAB_MAP) {
            int mx1 = mapFullscreen ? 1488 : 1026;
            if (inRect(px, py, mx1 - 54, MAP_SIDE_TOGGLE_Y0, mx1 - 16, MAP_SIDE_TOGGLE_Y1)) {
                mapFullscreen = !mapFullscreen;
                return ClickAction.MAP_CLICKED;
            }
            return ClickAction.MAP_CLICKED;
        }

        // 4. Задания
        if (activeTab == TAB_QUESTS) {
            if (inRect(px, py, Q_SUB_ACT_X0, Q_SUB_ACT_Y0, Q_SUB_ACT_X1, Q_SUB_ACT_Y1)) {
                showCompletedQuests = false;
                questListScroll = 0;
                return ClickAction.MAP_CLICKED;
            }
            if (inRect(px, py, Q_SUB_DONE_X0, Q_SUB_DONE_Y0, Q_SUB_DONE_X1, Q_SUB_DONE_Y1)) {
                showCompletedQuests = true;
                questListScroll = 0;
                return ClickAction.MAP_CLICKED;
            }
            if (inRect(px, py, Q_LIST_X0, Q_LIST_Y0, Q_LIST_X1, Q_LIST_Y1)) {
                List<String> ids = currentQuestIds();
                int idx = (int) ((py - Q_LIST_Y0 + questListScroll) / (Q_CARD_H + Q_CARD_GAP));
                if (idx >= 0 && idx < ids.size()) {
                    selectedQuestId = ids.get(idx);
                    if (!showCompletedQuests) {
                        ModNetwork.CHANNEL.sendToServer(PacketQuestAction.track(selectedQuestId));
                    }
                    return ClickAction.MAP_CLICKED;
                }
            }
            if (!showCompletedQuests && !selectedQuestId.isEmpty()
                    && inRect(px, py, Q_TRACK_X0, Q_TRACK_Y0, Q_TRACK_X1, Q_TRACK_Y1)) {
                ModNetwork.CHANNEL.sendToServer(PacketQuestAction.track(selectedQuestId));
                return ClickAction.MAP_CLICKED;
            }
            return ClickAction.MAP_CLICKED;
        }

        // 5. Справочник
        if (activeTab == TAB_GUIDE) {
            if (inRect(px, py, G_SEARCH_X0, G_SEARCH_Y0, G_SEARCH_X1, G_SEARCH_Y1)) {
                guideSearchFocused = true;
                return ClickAction.MAP_CLICKED;
            }
            guideSearchFocused = false;
            for (int i = 0; i < G_CAT_RECTS.length; i++) {
                int[] r = G_CAT_RECTS[i];
                if (inRect(px, py, r[0], r[1], r[2], r[3])) {
                    guideCategory = G_CATS[i];
                    guideListScroll = 0;
                    guideArticleScroll = 0;
                    return ClickAction.MAP_CLICKED;
                }
            }
            if (inRect(px, py, G_LIST_X0, G_LIST_Y0, G_LIST_X1, G_LIST_Y1)) {
                List<PdaGuideEntry> list = PdaGuideLoader.get().filter(guideCategory, guideQuery);
                int idx = (int) ((py - G_LIST_Y0 + guideListScroll) / (G_CARD_H + G_CARD_GAP));
                if (idx >= 0 && idx < list.size()) {
                    selectedGuideId = list.get(idx).id;
                    guideArticleScroll = 0;
                    return ClickAction.MAP_CLICKED;
                }
            }
            return ClickAction.MAP_CLICKED;
        }

        // 6. Почта (клики по фильтрам)
        if (activeTab == TAB_MAIL) {
            for (int i = 0; i < MAIL_FILTER_RECTS.length; i++) {
                int[] r = MAIL_FILTER_RECTS[i];
                if (inRect(px, py, r[0], r[1], r[2], r[3])) {
                    mailFilterIdx = i;
                    return ClickAction.MAP_CLICKED;
                }
            }
            return ClickAction.MAP_CLICKED;
        }

        // 7. Аукцион (клики по категориям и подвкладкам)
        if (activeTab == TAB_AUCTION) {
            for (int i = 0; i < AUC_CAT_RECTS.length; i++) {
                int[] r = AUC_CAT_RECTS[i];
                if (inRect(px, py, r[0], r[1], r[2], r[3])) {
                    auctionCatIdx = i;
                    return ClickAction.MAP_CLICKED;
                }
            }
            for (int i = 0; i < AUC_SUB_RECTS.length; i++) {
                int[] r = AUC_SUB_RECTS[i];
                if (inRect(px, py, r[0], r[1], r[2], r[3])) {
                    auctionSubIdx = i;
                    return ClickAction.MAP_CLICKED;
                }
            }
            return ClickAction.MAP_CLICKED;
        }

        return ClickAction.NONE;
    }

    /** Рисует актуальный интерфейс 1536×1060 в FBO. Вызывать ДО начала 3D-рендера ПДА. */
    public static void renderToFbo(Minecraft mc, double screenPower, boolean zoomed) {
        if (screenPower <= 0.01 || mc.player == null || mc.world == null) {
            return;
        }
        if (fbo == null) {
            // С буфером глубины (true), чтобы внутри вкладки ПРОФИЛЬ рисовалась живая 3D-модель игрока
            fbo = new Framebuffer(WIDTH, HEIGHT, true);
            fbo.setFramebufferFilter(GL11.GL_LINEAR);
        }

        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean lightWasEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);

        fbo.bindFramebuffer(true);
        try {
            GlStateManager.viewport(0, 0, WIDTH, HEIGHT);
            GlStateManager.clearColor(0.067F, 0.067F, 0.067F, 1.0F);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            GlStateManager.ortho(0.0, WIDTH, HEIGHT, 0.0, -1000.0, 1000.0);

            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();

            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            drawFrame(mc, zoomed);

            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
            if (depthWasEnabled) {
                GlStateManager.enableDepth();
            }
            if (cullWasEnabled) {
                GlStateManager.enableCull();
            }
            if (lightWasEnabled) {
                GlStateManager.enableLighting();
            }
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getFramebuffer().bindFramebuffer(true);
            GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        }
    }

    private static void drawFrame(Minecraft mc, boolean zoomed) {
        UiFont bold = UiFont.bold();
        UiFont reg = UiFont.regular();
        float hx = hoverInside ? hoverU * WIDTH : -999.0F;
        float hy = hoverInside ? hoverV * HEIGHT : -999.0F;

        // Общий фон
        Gui.drawRect(0, 0, WIDTH, HEIGHT, C_CANVAS);

        // Шапка (y = 22..100)
        drawCard(28, 22, WIDTH - 28, 100, C_PANEL, C_BORDER_CARD);
        for (int i = 0; i < TAB_COUNT; i++) {
            int[] r = TAB_RECTS[i];
            boolean act = (i == activeTab);
            boolean hov = inRect(hx, hy, r[0], r[1], r[2], r[3]);
            drawCard(r[0], r[1], r[2], r[3], act ? C_TAB_ACTIVE : (hov ? C_CARD_HOVER : C_TAB_IDLE),
                    act ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
            if (act) {
                Gui.drawRect(r[0] + 10, r[3] - 3, r[2] - 10, r[3] - 1, C_TEXT);
            }
            String lbl = TAB_LABELS[i];
            bold.drawMiddle(lbl, (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F - 0.5F, 16.5F, act ? C_TEXT : C_SUB, 0.55F);
        }

        // Правая часть шапки: [загрузка] + сигнал + батарея + локация + | + время
        String clock = formatWorldTime(mc.world.getWorldTime());
        float clockW = bold.width(clock, 24, 0.6F);
        float clockX = WIDTH - 50 - clockW;
        bold.draw(clock, clockX, 46, 24, C_TEXT, 0.6F);
        Gui.drawRect((int) clockX - 16, 50, (int) clockX - 15, 72, C_BORDER_CARD);

        String loc = trimText(reg, currentLocationName(mc), 16, 175);
        float locW = reg.width(loc, 16, 0.25F);
        float locX = clockX - 30 - locW;
        reg.draw(loc, locX, 51, 16, C_SUB, 0.25F);

        int batX = (int) locX - 38;
        drawBatteryIcon(batX, 52);

        double sec = System.nanoTime() * 1e-9;
        int sigX = batX - 30;
        int signalBars = PdaSignalMeter.barsAt(sec, ClientPsiState.getDose(), ClientRadiationState.getDose(),
                ClientEmissionState.isActive());
        drawSignalBars(sigX, 52, signalBars);

        if (System.currentTimeMillis() < loadingUntilMs) {
            drawLoadingSpinner(sigX - 18, 61, sec);
        }

        // Содержимое активной вкладки
        if (activeTab == TAB_PROFILE) {
            drawProfileTab(mc, bold, reg, hx, hy);
        } else if (activeTab == TAB_MAP) {
            drawMapTab(mc, bold, reg, hx, hy);
        } else if (activeTab == TAB_QUESTS) {
            drawQuestsTab(mc, bold, reg, hx, hy);
        } else if (activeTab == TAB_GUIDE) {
            drawGuideTab(mc, bold, reg, hx, hy);
        } else if (activeTab == TAB_MAIL) {
            drawMailTab(bold, reg, hx, hy);
        } else {
            drawAuctionTab(bold, reg, hx, hy);
        }

        // Нижняя строка подсказок (y = 994..1038)
        drawCard(28, 994, WIDTH - 28, 1038, C_PANEL, C_BORDER_CARD);
        int fx = 52;
        int fy = 1003;
        if (activeTab == TAB_PROFILE) {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Выбор / Подробнее");
            fx = drawKeyHint(bold, reg, fx, fy, "ПКМ / ESC", "Отдалить ПДА");
        } else if (activeTab == TAB_MAP) {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Клик по экрану");
            fx = drawKeyHint(bold, reg, fx, fy, "ПКМ / ESC", "Отдалить ПДА");
        } else if (activeTab == TAB_QUESTS) {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Выбрать / Отслеживать");
            fx = drawKeyHint(bold, reg, fx, fy, "КОЛЕСО", "Прокрутка списка");
        } else if (activeTab == TAB_GUIDE) {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Открыть статью");
            fx = drawKeyHint(bold, reg, fx, fy, "КОЛЕСО", "Прокрутка текста");
        } else if (activeTab == TAB_MAIL) {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Открыть письмо / Забрать");
            fx = drawKeyHint(bold, reg, fx, fy, "ПКМ / ESC", "Отдалить ПДА");
        } else {
            fx = drawKeyHint(bold, reg, fx, fy, "ЛКМ", "Ставка / Выкупить лот");
            fx = drawKeyHint(bold, reg, fx, fy, "КОЛЕСО", "Прокрутка лотов");
        }
        fx = drawKeyHint(bold, reg, fx, fy, "TAB / 1–6", "Переключить вкладку");
        drawKeyHint(bold, reg, fx, fy, "P", "Убрать ПДА");

        // Обычное белое перекрестие курсора на экране в режиме зума
        if (zoomed && hoverInside) {
            int cx = Math.round(hx);
            int cy = Math.round(hy);
            Gui.drawRect(cx - 10, cy - 2, cx + 11, cy + 3, 0x99000000);
            Gui.drawRect(cx - 2, cy - 10, cx + 3, cy + 11, 0x99000000);
            Gui.drawRect(cx - 9, cy - 1, cx + 10, cy + 2, 0xFFFFFFFF);
            Gui.drawRect(cx - 1, cy - 9, cx + 2, cy + 10, 0xFFFFFFFF);
        }
    }

    // ==================== 1. ПРОФИЛЬ (PDA_profile.png) ====================

    private static void drawProfileTab(Minecraft mc, UiFont bold, UiFont reg, float hx, float hy) {
        EntityPlayerSP player = mc.player;
        PlayerInventory inv = ClientInventoryState.get();

        // Левая панель (x = 28..466, y = 122..972)
        drawNotchedPanel(28, 122, 466, 972, true, false);

        // Ник и баланс
        Gui.drawRect(54, 152, 58, 180, C_GOLD);
        String nick = player.getName().toUpperCase(Locale.ROOT);
        bold.draw(trimText(bold, nick, 26, 220), 70, 152, 26, C_TEXT, 0.6F);

        String rub = formatRubles(ClientBalanceState.getBalance());
        float rubW = bold.width(rub, 22, 0.5F);
        bold.draw(rub, 442 - rubW, 155, 22, C_TEXT, 0.5F);

        // Ранг и группировка (в разработке)
        drawCard(54, 190, 178, 214, C_GOLD_BG, C_GOLD_BORDER);
        reg.drawMiddle("В РАЗРАБОТКЕ", (54 + 178) * 0.5F, (190 + 214) * 0.5F, 12, C_GOLD, 0.5F);
        String grp = "ГРУППИРОВКА: В РАЗРАБОТКЕ";
        float grpW = reg.width(grp, 12, 0.3F);
        reg.drawMiddle(grp, 442 - grpW * 0.5F, (190 + 214) * 0.5F, 12, C_MUTED, 0.3F);

        reg.draw("РАНГ-ПРОГРЕСС  -  В разработке", 54, 226, 12, C_MUTED, 0.3F);
        Gui.drawRect(54, 248, 442, 253, 0xFF282828);

        // Сетка превью персонажа (модель временно убрана по просьбе автора)
        drawCard(54, 266, 442, 718, C_CARD, C_BORDER_CARD);
        for (int gx = 54 + 64; gx < 442; gx += 64) {
            Gui.drawRect(gx, 267, gx + 1, 717, C_GRID);
        }
        for (int gy = 266 + 64; gy < 718; gy += 64) {
            Gui.drawRect(55, gy, 441, gy + 1, C_GRID);
        }

        // Кнопка НАВЫКИ (в разработке)
        drawCard(54, 740, 442, 780, C_GOLD_BG, C_GOLD_BORDER);
        bold.drawMiddle("НАВЫКИ  -  В РАЗРАБОТКЕ", (54 + 442) * 0.5F, (740 + 780) * 0.5F, 15, C_GOLD, 0.6F);

        // СОСТОЯНИЕ И ЗАЩИТА + кнопка ПОДРОБНЕЕ (открывает модальное окно полных характеристик и достижений)
        drawSectionHeader(bold, 54, 800, "СОСТОЯНИЕ И ЗАЩИТА", C_TEXT, C_TEXT);
        boolean detHov = !isModalOpen() && inRect(hx, hy, PROF_DETAILS_X0, PROF_DETAILS_Y0, PROF_DETAILS_X1, PROF_DETAILS_Y1);
        drawCard(PROF_DETAILS_X0, PROF_DETAILS_Y0, PROF_DETAILS_X1, PROF_DETAILS_Y1,
                detHov ? C_CARD_HOVER : C_CARD,
                detHov ? C_BORDER_HI : C_BORDER_CARD);
        reg.drawMiddle("ПОДРОБНЕЕ", (PROF_DETAILS_X0 + PROF_DETAILS_X1) * 0.5F,
                (PROF_DETAILS_Y0 + PROF_DETAILS_Y1) * 0.5F, 13, C_TEXT, 0.4F);

        drawMiniStatCard(bold, reg, 54, 838, 242, 888, "Пулестойкость", Math.round(inv.bulletResistance()) + "%");
        drawMiniStatCard(bold, reg, 254, 838, 442, 888, "Рад. защита", String.valueOf(Math.round(inv.protectionRating(HazardType.RADIATION))));
        drawMiniStatCard(bold, reg, 54, 900, 242, 950, "Хим. защита", String.valueOf(Math.round(inv.protectionRating(HazardType.CHEMICAL))));
        drawMiniStatCard(bold, reg, 254, 900, 442, 950, "Макс. нагрузка",
                String.format(Locale.ROOT, "%.1f кг", inv.carryProfile().getCapacity()));

        // Правая панель (x = 488..1508, y = 122..972)
        drawNotchedPanel(488, 122, 1508, 972, true, true);

        // Верхняя левая секция: СТАТИСТИКА СТАЛКЕРА + маленькая кнопка с иконкой подробной статистики
        drawSectionHeader(bold, 520, 150, "СТАТИСТИКА", C_TEXT, C_TEXT);
        boolean stBtnHov = !isModalOpen() && inRect(hx, hy, PROF_STATS_BTN_X0, PROF_STATS_BTN_Y0, PROF_STATS_BTN_X1, PROF_STATS_BTN_Y1);
        drawCard(PROF_STATS_BTN_X0, PROF_STATS_BTN_Y0, PROF_STATS_BTN_X1, PROF_STATS_BTN_Y1,
                stBtnHov ? C_CARD_HOVER : C_CARD, stBtnHov ? C_GOLD : C_BORDER_PANEL);
        drawStatsIcon((PROF_STATS_BTN_X0 + PROF_STATS_BTN_X1) / 2, (PROF_STATS_BTN_Y0 + PROF_STATS_BTN_Y1) / 2,
                stBtnHov ? C_GOLD : C_TEXT);

        int doneQuests = ClientQuestState.getData().getCompletedAtEpochSec().size();
        drawBigStatCard(bold, reg, 520, 190, 788, 276, "Время в Зоне", "В разработке", C_MUTED, 19);
        drawBigStatCard(bold, reg, 804, 190, 1072, 276, "Выполнено заданий", String.valueOf(doneQuests), C_TEXT, 28);
        drawBigStatCard(bold, reg, 520, 290, 788, 376, "Найдено артефактов", "В разработке", C_MUTED, 19);
        drawBigStatCard(bold, reg, 804, 290, 1072, 376, "Убийства", "В разработке", C_MUTED, 19);
        drawBigStatCard(bold, reg, 520, 390, 788, 476, "Создано предметов", "В разработке", C_MUTED, 19);
        drawBigStatCard(bold, reg, 804, 390, 1072, 476, "Тайников обыскано", "В разработке", C_MUTED, 19);

        // Вертикальный разделитель
        Gui.drawRect(1098, 150, 1099, 480, C_DIVIDER);

        // Верхняя правая секция: СВЯЗЬ И ОТРЯД (x = 1122..1476)
        drawSectionHeader(bold, 1122, 150, "ВАШ ОТРЯД", C_GREEN, C_GREEN);
        drawCard(1122, 190, 1476, 250, C_GREEN_BG, C_GREEN_BORDER);
        bold.draw("ОТРЯД: В РАЗРАБОТКЕ", 1140, 199, 15, C_GREEN, 0.5F);
        reg.draw("Локация: " + trimText(reg, currentLocationName(mc), 14, 290), 1140, 223, 14, C_SUB, 0.25F);

        reg.draw("СОСТАВ ОТРЯДА", 1122, 270, 14, C_SUB, 0.4F);
        drawCard(1122, 298, 1476, 476, C_CARD, C_BORDER_CARD);
        String sqStub = "В разработке";
        float sqW = bold.width(sqStub, 18, 0.4F);
        bold.draw(sqStub, 1122 + (354 - sqW) * 0.5F, 374, 18, C_MUTED, 0.4F);

        // Нижняя секция: ДРУЗЬЯ (x = 520..1476, y = 520..950)
        Gui.drawRect(520, 502, 1476, 503, C_DIVIDER);
        drawSectionHeader(bold, 520, 530, "ДРУЗЬЯ", C_TEXT, C_TEXT);
        String frTag = "В РАЗРАБОТКЕ";
        float frTagW = bold.width(frTag, 14, 0.5F);
        bold.draw(frTag, 1476 - frTagW, 530, 14, C_MUTED, 0.5F);

        drawCard(520, 570, 1476, 948, C_CARD, C_BORDER_CARD);
        String frMsg = "Друганы в разработке";
        float fmW = bold.width(frMsg, 22, 0.4F);
        bold.draw(frMsg, 520 + (956 - fmW) * 0.5F, 734, 22, C_MUTED, 0.4F);
        String frSub = "Похоже, у вас нету друзей. Печально.";
        float fsW = reg.width(frSub, 15, 0.25F);
        reg.draw(frSub, 520 + (956 - fsW) * 0.5F, 770, 15, 0xFF555555, 0.25F);

        // Модальные окна поверх Профиля
        if (profileDetailsExpanded) {
            drawProfileDetailsModal(mc, bold, reg, player, inv, hx, hy);
        } else if (profileStatsExpanded) {
            drawProfileStatsModal(bold, reg, player, doneQuests, hx, hy);
        }
    }

    private static void drawProfileStatsModal(UiFont bold, UiFont reg, EntityPlayerSP player, int doneQuests,
                                              float hx, float hy) {
        Gui.drawRect(28, 122, WIDTH - 28, 972, 0xCC0A0A0A);
        drawNotchedPanel(MODAL_X0, MODAL_Y0, MODAL_X1, MODAL_Y1, true, true);

        Gui.drawRect(MODAL_X0 + 28, MODAL_Y0 + 26, MODAL_X0 + 32, MODAL_Y0 + 54, C_GOLD);
        bold.draw("ПОДРОБНАЯ СТАТИСТИКА — " + player.getName().toUpperCase(Locale.ROOT),
                MODAL_X0 + 46, MODAL_Y0 + 26, 22, C_TEXT, 0.5F);

        boolean closeHov = inRect(hx, hy, MODAL_CLOSE_X0, MODAL_CLOSE_Y0, MODAL_CLOSE_X1, MODAL_CLOSE_Y1);
        drawCard(MODAL_CLOSE_X0, MODAL_CLOSE_Y0, MODAL_CLOSE_X1, MODAL_CLOSE_Y1,
                closeHov ? C_CARD_HOVER : C_CARD, closeHov ? C_GOLD : C_BORDER_PANEL);
        String clTxt = "×  ЗАКРЫТЬ";
        bold.drawMiddle(clTxt, (MODAL_CLOSE_X0 + MODAL_CLOSE_X1) * 0.5F,
                (MODAL_CLOSE_Y0 + MODAL_CLOSE_Y1) * 0.5F, 14, C_TEXT, 0.5F);

        Gui.drawRect(MODAL_X0 + 28, MODAL_Y0 + 76, MODAL_X1 - 28, MODAL_Y0 + 77, C_DIVIDER);

        int lx = MODAL_X0 + 28;
        int colW = 566;
        int midX = lx + colW + 26;
        int rx = midX + 26;
        Gui.drawRect(midX, MODAL_Y0 + 96, midX + 1, MODAL_Y1 - 28, C_DIVIDER);

        // Левая колонка: БОЕВАЯ СТАТИСТИКА (заглушки)
        drawSectionHeader(bold, lx, MODAL_Y0 + 96, "БОЕВАЯ СТАТИСТИКА", C_GOLD, C_GOLD);
        String[][] combatRows = {
                {"Убийства сталкеров", "В разработке"},
                {"Убийства мутантов", "В разработке"},
                {"Смерти", "В разработке"},
                {"Соотношение У/С", "В разработке"},
                {"Выстрелы в голову", "В разработке"},
                {"Точность стрельбы", "В разработке"},
                {"Нанесено урона", "В разработке"},
                {"Получено урона", "В разработке"},
                {"Наибольшая серия без смертей", "В разработке"}
        };
        int ry = MODAL_Y0 + 136;
        for (int i = 0; i < combatRows.length; i++) {
            drawCard(lx, ry, lx + colW, ry + 54, (i % 2 == 0) ? C_CARD : 0xFF171717, C_BORDER_CARD);
            reg.draw(combatRows[i][0], lx + 18, ry + 17, 15, C_SUB, 0.25F);
            float vw = bold.width(combatRows[i][1], 15, 0.35F);
            bold.draw(combatRows[i][1], lx + colW - 18 - vw, ry + 17, 15, C_MUTED, 0.35F);
            ry += 64;
        }

        // Правая колонка: ВЫЖИВАНИЕ И ИССЛЕДОВАНИЕ (заглушки + реальные выполненные задания)
        drawSectionHeader(bold, rx, MODAL_Y0 + 96, "ВЫЖИВАНИЕ И ИССЛЕДОВАНИЕ", C_GOLD, C_GOLD);
        String[][] survRows = {
                {"Время в Зоне", "В разработке"},
                {"Выполнено заданий", String.valueOf(doneQuests)},
                {"Пройдено дистанции", "В разработке"},
                {"Найдено артефактов", "В разработке"},
                {"Обыскано тайников", "В разработке"},
                {"Пережито выбросов", "В разработке"},
                {"Создано предметов", "В разработке"},
                {"Использовано медикаментов", "В разработке"},
                {"Заработано за всё время", "В разработке"}
        };
        ry = MODAL_Y0 + 136;
        for (int i = 0; i < survRows.length; i++) {
            drawCard(rx, ry, rx + colW, ry + 54, (i % 2 == 0) ? C_CARD : 0xFF171717, C_BORDER_CARD);
            reg.draw(survRows[i][0], rx + 18, ry + 17, 15, C_SUB, 0.25F);
            boolean isLive = (i == 1);
            float vw = bold.width(survRows[i][1], isLive ? 18 : 15, 0.35F);
            bold.draw(survRows[i][1], rx + colW - 18 - vw, ry + (isLive ? 15 : 17),
                    isLive ? 18 : 15, isLive ? C_TEXT : C_MUTED, 0.35F);
            ry += 64;
        }
    }

    private static void drawProfileDetailsModal(Minecraft mc, UiFont bold, UiFont reg,
                                                EntityPlayerSP player, PlayerInventory inv, float hx, float hy) {
        // Затемнение фона под модальным окном
        Gui.drawRect(28, 122, WIDTH - 28, 972, 0xCC0A0A0A);

        drawNotchedPanel(MODAL_X0, MODAL_Y0, MODAL_X1, MODAL_Y1, true, true);

        // Шапка модального окна
        Gui.drawRect(MODAL_X0 + 28, MODAL_Y0 + 26, MODAL_X0 + 32, MODAL_Y0 + 54, C_GOLD);
        bold.draw("О ВАС - " + player.getName().toUpperCase(Locale.ROOT),
                MODAL_X0 + 46, MODAL_Y0 + 28, 22, C_TEXT, 0.5F);

        boolean closeHov = inRect(hx, hy, MODAL_CLOSE_X0, MODAL_CLOSE_Y0, MODAL_CLOSE_X1, MODAL_CLOSE_Y1);
        drawCard(MODAL_CLOSE_X0, MODAL_CLOSE_Y0, MODAL_CLOSE_X1, MODAL_CLOSE_Y1,
                closeHov ? C_CARD_HOVER : C_CARD, closeHov ? C_GOLD : C_BORDER_PANEL);
        String clTxt = "×  ЗАКРЫТЬ";
        bold.drawMiddle(clTxt, (MODAL_CLOSE_X0 + MODAL_CLOSE_X1) * 0.5F,
                (MODAL_CLOSE_Y0 + MODAL_CLOSE_Y1) * 0.5F, 14, C_TEXT, 0.5F);

        Gui.drawRect(MODAL_X0 + 28, MODAL_Y0 + 76, MODAL_X1 - 28, MODAL_Y0 + 77, C_DIVIDER);

        // Левая колонка: ПОЛНЫЕ ХАРАКТЕРИСТИКИ ПЕРСОНАЖА (живые данные из PlayerInventory)
        int lx = MODAL_X0 + 28;
        int lw = 560;
        drawSectionHeader(bold, lx, MODAL_Y0 + 96, "ХАРАКТЕРИСТИКИ", C_GOLD, C_GOLD);

        ArtifactBuild arts = inv.getLoadout().artifactBuild();
        Encumbrance.Level loadLvl = inv.encumbrance().getLevel();
        double baseSpeed = loadLvl == Encumbrance.Level.IMMOBILE ? 0.0 : (loadLvl == Encumbrance.Level.HEAVY ? 0.70 : 1.0);
        int speedPct = (int) Math.round(baseSpeed * arts.speedMultiplier() * 100.0);
        int staminaPct = (int) Math.round(inv.carryProfile().getMaxStamina());
        int bulletPct = (int) Math.round(inv.bulletResistance());
        int bleedProtPct = (int) Math.round(inv.bleedProtection());
        int bleedNow = (int) Math.round(ClientBleedingState.getLevel());
        int rupturePct = (int) Math.round(arts.ruptureResist());
        double regen = arts.regenPerSecond();

        String[][] rows = {
                {"Скорость передвижения", speedPct + "%"},
                {"Макс. выносливость", staminaPct + "%"},
                {"Пулестойкость", bulletPct + "%"},
                {"Радиационная защита", String.valueOf(Math.round(inv.protectionRating(HazardType.RADIATION)))},
                {"Химическая защита", String.valueOf(Math.round(inv.protectionRating(HazardType.CHEMICAL)))},
                {"Термическая защита", String.valueOf(Math.round(inv.protectionRating(HazardType.THERMAL)))},
                {"Пси-защита", String.valueOf(Math.round(inv.protectionRating(HazardType.PSIONIC)))},
                {"Электрозащита", String.valueOf(Math.round(inv.protectionRating(HazardType.ELECTRIC)))},
                {"Защита от кровотечения", bleedProtPct + "%"},
                {"Текущее кровотечение", bleedNow + "%"},
                {"Защита от разрыва", rupturePct + "%"},
                {"Регенерация здоровья", String.format(Locale.ROOT, "%.1f /с", regen)},
                {"Переносимый вес", String.format(Locale.ROOT, "%.1f / %.1f кг", inv.totalWeight(), inv.carryProfile().getCapacity())}
        };
        int ry = MODAL_Y0 + 132;
        for (int i = 0; i < rows.length; i++) {
            int rowBg = (i % 2 == 0) ? C_CARD : 0xFF171717;
            drawCard(lx, ry, lx + lw, ry + 42, rowBg, C_BORDER_CARD);
            reg.draw(rows[i][0], lx + 16, ry + 11, 15, C_SUB, 0.25F);
            float vw = bold.width(rows[i][1], 16, 0.35F);
            bold.draw(rows[i][1], lx + lw - 16 - vw, ry + 10, 16, C_TEXT, 0.35F);
            ry += 48;
        }

        // Вертикальный разделитель
        int midX = lx + lw + 26;
        Gui.drawRect(midX, MODAL_Y0 + 96, midX + 1, MODAL_Y1 - 28, C_DIVIDER);

        // Правая колонка: ДОСТИЖЕНИЯ, СЕРВИСНЫЕ ДАННЫЕ ПДА И БЕЗДЕЛУШКИ
        int rx = midX + 26;
        int rw = MODAL_X1 - 28 - rx;

        drawSectionHeader(bold, rx, MODAL_Y0 + 96, "ДОСТИЖЕНИЯ СТАЛКЕРА", C_GOLD, C_GOLD);
        String[][] achievements = {
                {"TEST1", "111111111111111", "В разработке"},
                {"TEST2", "2222222222222222222", "В разработке"},
                {"TEST3", "3333333333333333333", "В разработке"},
                {"TEST4", "444444444444444444444", "В разработке"}
        };
        int ay = MODAL_Y0 + 132;
        for (String[] ach : achievements) {
            drawCard(rx, ay, rx + rw, ay + 68, C_CARD, C_BORDER_CARD);
            Gui.drawRect(rx, ay + 1, rx + 3, ay + 67, C_BORDER_PANEL);
            bold.draw(ach[0], rx + 18, ay + 14, 15, C_TEXT, 0.45F);
            reg.draw(ach[1], rx + 18, ay + 38, 13, C_MUTED, 0.25F);
            float stW = reg.width(ach[2], 12, 0.3F);
            reg.draw(ach[2], rx + rw - 16 - stW, ay + 16, 12, C_MUTED, 0.3F);
            ay += 78;
        }

        // Нижний блок: служебное досье и репутация
        ay += 12;
        drawSectionHeader(bold, rx, ay, "ДОСЬЕ", C_TEXT, C_TEXT);
        ay += 34;
        drawCard(rx, ay, rx + rw, MODAL_Y1 - 28, C_CARD, C_BORDER_CARD);
        int serial = Math.abs(player.getName().hashCode()) % 9000 + 1000;
        String[][] dossier = {
                {"Никнейм", player.getName()},
                {"Серийный № ПДА", "STDCCHER-04-" + serial},
                {"Прошивка", "UNKOWN OS v2.4 (60Hz)"},
                {"Локация", trimText(reg, currentLocationName(mc), 14, 280)},
                {"Репутация", "В разработке"},
                {"Особые отметки", "В разработке"}
        };
        int dy = ay + 18;
        for (String[] drow : dossier) {
            reg.draw(drow[0], rx + 18, dy, 14, C_MUTED, 0.25F);
            float dw = bold.width(drow[1], 14, 0.3F);
            bold.draw(drow[1], rx + rw - 18 - dw, dy, 14, C_TEXT, 0.3F);
            dy += 34;
        }
    }

    private static void drawMiniStatCard(UiFont bold, UiFont reg, int x0, int y0, int x1, int y1,
                                         String label, String value) {
        drawCard(x0, y0, x1, y1, C_CARD, C_BORDER_CARD);
        float vw = bold.width(value, 15, 0.3F);
        float maxLabelW = (x1 - x0) - vw - 26;
        float cy = y0 + (y1 - y0 - 17) * 0.5F;
        reg.draw(trimText(reg, label, 12.5F, maxLabelW), x0 + 10, cy + 1, 12.5F, C_SUB, 0.15F);
        bold.draw(value, x1 - 10 - vw, cy - 1, 15, C_TEXT, 0.3F);
    }

    private static void drawBigStatCard(UiFont bold, UiFont reg, int x0, int y0, int x1, int y1,
                                        String label, String value, int valueColor, float valSize) {
        drawCard(x0, y0, x1, y1, C_CARD, C_BORDER_CARD);
        reg.draw(label, x0 + 18, y0 + 14, 14, C_SUB, 0.25F);
        bold.draw(value, x0 + 18, y0 + 42, valSize, valueColor, 0.4F);
    }

    // ==================== 2. КАРТА (PDA_map.png) ====================

    private static void drawMapTab(Minecraft mc, UiFont bold, UiFont reg, float hx, float hy) {
        EntityPlayerSP player = mc.player;

        // Левая (или полноэкранная) панель карты
        int panelX1 = mapFullscreen ? 1508 : 1046;
        drawNotchedPanel(28, 122, panelX1, 972, true, mapFullscreen);
        int mx0 = 48, my0 = 142, mx1 = panelX1 - 20, my1 = 952;
        drawCard(mx0, my0, mx1, my1, C_CARD, C_BORDER_CARD);

        // Тактическая сетка
        int cols = mapFullscreen ? 14 : 10;
        int rows = 10;
        for (int i = 1; i < cols; i++) {
            int gx = mx0 + (mx1 - mx0) * i / cols;
            Gui.drawRect(gx, my0 + 1, gx + 1, my1 - 1, C_GRID);
        }
        for (int j = 1; j < rows; j++) {
            int gy = my0 + (my1 - my0) * j / rows;
            Gui.drawRect(mx0 + 1, gy, mx1 - 1, gy + 1, C_GRID);
        }

        // Стороны света
        int mcx = (mx0 + mx1) / 2;
        int mcy = (my0 + my1) / 2;
        bold.draw("С", mcx - 6, my0 + 14, 17, C_TEXT, 0.4F);
        reg.draw("Ю", mcx - 7, my1 - 30, 16, C_SUB, 0.4F);
        reg.draw("З", mx0 + 16, mcy - 8, 16, C_SUB, 0.4F);
        reg.draw("В", mx1 - 28, mcy - 8, 16, C_SUB, 0.4F);

        // Плашка масштаба ± 120 м в правом верхнем углу
        drawCard(mx1 - 154, my0 + 18, mx1 - 16, my0 + 54, C_PANEL, C_BORDER_PANEL);
        reg.drawMiddle("± 120 м", mx1 - 85, my0 + 36, 16, C_TEXT, 0.3F);

        // Кнопка-иконка «свернуть/развернуть боковую панель задач» в правом нижнем углу карты
        int tbX0 = mx1 - 54, tbX1 = mx1 - 16;
        boolean tbHov = inRect(hx, hy, tbX0, MAP_SIDE_TOGGLE_Y0, tbX1, MAP_SIDE_TOGGLE_Y1);
        drawCard(tbX0, MAP_SIDE_TOGGLE_Y0, tbX1, MAP_SIDE_TOGGLE_Y1,
                tbHov ? C_CARD_HOVER : C_PANEL, tbHov ? C_GOLD : C_BORDER_PANEL);
        drawSidebarToggleIcon((tbX0 + tbX1) / 2, (MAP_SIDE_TOGGLE_Y0 + MAP_SIDE_TOGGLE_Y1) / 2,
                mapFullscreen, tbHov ? C_GOLD : C_TEXT);

        // Центральная плашка «Недоступно :(» строго по макету PDA_map.png
        int bx0 = mcx - 178, by0 = mcy - 58, bx1 = mcx + 178, by1 = mcy + 58;
        drawCard(bx0, by0, bx1, by1, C_PANEL, C_BORDER_PANEL);
        drawFoldedMapIcon(mcx, by0 + 34, C_SUB);
        String na = "Недоступно :(";
        float naW = bold.width(na, 30, 0.5F);
        bold.draw(na, mcx - naW * 0.5F, by0 + 60, 30, C_TEXT, 0.5F);

        // Если включена полная карта — правая панель скрыта
        if (mapFullscreen) {
            return;
        }

        // Правая панель (x = 1068..1508, y = 122..972)
        drawNotchedPanel(1068, 122, 1508, 972, true, true);

        int rx = 1094;
        int rxEnd = 1482;
        drawSectionHeader(bold, rx, 152, "ЛОКАЦИЯ", C_TEXT, C_TEXT);
        bold.draw(trimText(bold, currentLocationName(mc), 22, rxEnd - rx), rx, 190, 22, C_TEXT, 0.35F);

        Gui.drawRect(rx, 240, rxEnd, 241, C_DIVIDER);

        drawSectionHeader(bold, rx, 270, "ВАША МЕТКА", C_CYAN, C_CYAN);
        reg.draw("В разработке", rx, 306, 17, C_MUTED, 0.3F);
        drawCard(rx, 344, rxEnd, 388, C_PANEL, C_BORDER_CARD);
        reg.drawMiddle("СБРОСИТЬ МЕТКУ", (rx + rxEnd) * 0.5F, (344 + 388) * 0.5F, 15, C_MUTED, 0.5F);

        Gui.drawRect(rx, 424, rxEnd, 425, C_DIVIDER);

        drawSectionHeader(bold, rx, 446, "ЦЕЛЬ КВЕСТА", C_GOLD, C_GOLD);
        drawCard(rx, 484, rxEnd, 616, C_CARD, C_BORDER_CARD);
        Gui.drawRect(rx, 485, rx + 3, 615, C_GOLD);

        QuestDefinition tracked = ClientQuestState.getTrackedDefinition();
        QuestProgress prog = ClientQuestState.getTrackedProgress();
        if (tracked != null && prog != null) {
            bold.draw(trimText(bold, tracked.getTitle(), 20, rxEnd - rx - 32), rx + 18, 504, 20, C_TEXT, 0.35F);
            String objLine = activeObjectiveSummary(tracked, prog);
            reg.draw(trimText(reg, "• " + objLine, 16, rxEnd - rx - 32), rx + 18, 538, 16, C_SUB, 0.25F);
            AreaPoint pt = findTrackedQuestPoint(tracked, prog);
            if (pt != null) {
                int dist = (int) Math.round(Math.hypot(pt.getX() - player.posX, pt.getZ() - player.posZ));
                bold.draw("До точки: " + dist + " м", rx + 18, 572, 16, C_GOLD, 0.35F);
            } else {
                reg.draw("Без координатной точки", rx + 18, 572, 15, C_MUTED, 0.25F);
            }
        } else {
            bold.draw("Нет активной цели", rx + 18, 514, 18, C_MUTED, 0.3F);
            reg.draw("Выберите задание на вкладке", rx + 18, 546, 15, 0xFF555555, 0.25F);
        }
    }

    private static void drawFoldedMapIcon(int cx, int cy, int color) {
        // Небольшая иконка сложенной карты из трёх секций
        int w = 26, h = 18;
        int x0 = cx - w / 2, y0 = cy - h / 2;
        drawBorder(x0, y0, x0 + w, y0 + h, color);
        Gui.drawRect(x0 + 9, y0 + 1, x0 + 10, y0 + h - 1, color);
        Gui.drawRect(x0 + 17, y0 + 1, x0 + 18, y0 + h - 1, color);
    }

    // ==================== 3. ЗАДАНИЯ (PDA_zadan.png) ====================

    private static void drawQuestsTab(Minecraft mc, UiFont bold, UiFont reg, float hx, float hy) {
        PlayerQuestData data = ClientQuestState.getData();
        QuestCatalog catalog = QuestCatalog.current();
        List<String> ids = currentQuestIds();

        // Автовыбор квеста
        if (selectedQuestId.isEmpty() || !ids.contains(selectedQuestId)) {
            if (!showCompletedQuests && !data.getTrackedQuestId().isEmpty() && ids.contains(data.getTrackedQuestId())) {
                selectedQuestId = data.getTrackedQuestId();
            } else if (!ids.isEmpty()) {
                selectedQuestId = ids.get(0);
            } else {
                selectedQuestId = "";
            }
        }

        // Левая панель (x = 28..588, y = 122..972)
        drawNotchedPanel(28, 122, 588, 972, true, false);
        drawSectionHeader(bold, 52, 150, "ЖУРНАЛ ЗАДАНИЙ", C_TEXT, C_TEXT);
        String cntText = (showCompletedQuests ? "ЗАВЕРШЁННЫХ: " : "АКТИВНЫХ: ") + ids.size();
        float cntW = reg.width(cntText, 14, 0.4F);
        reg.draw(cntText, 562 - cntW, 152, 14, C_SUB, 0.4F);

        // Подвкладки АКТИВНЫЕ / ЗАВЕРШЁННЫЕ
        drawSubTab(bold, Q_SUB_ACT_X0, Q_SUB_ACT_Y0, Q_SUB_ACT_X1, Q_SUB_ACT_Y1, "АКТИВНЫЕ",
                !showCompletedQuests, inRect(hx, hy, Q_SUB_ACT_X0, Q_SUB_ACT_Y0, Q_SUB_ACT_X1, Q_SUB_ACT_Y1));
        drawSubTab(bold, Q_SUB_DONE_X0, Q_SUB_DONE_Y0, Q_SUB_DONE_X1, Q_SUB_DONE_Y1, "ЗАВЕРШЁННЫЕ",
                showCompletedQuests, inRect(hx, hy, Q_SUB_DONE_X0, Q_SUB_DONE_Y0, Q_SUB_DONE_X1, Q_SUB_DONE_Y1));

        // Скроллируемый список карточек квестов
        int contentH = ids.size() * (Q_CARD_H + Q_CARD_GAP);
        int viewH = Q_LIST_Y1 - Q_LIST_Y0;
        questListMaxScroll = Math.max(0, contentH - viewH);
        questListScroll = clampInt(questListScroll, 0, questListMaxScroll);

        beginScissor(Q_LIST_X0, Q_LIST_Y0, Q_LIST_X1, Q_LIST_Y1);
        try {
            if (ids.isEmpty()) {
                String empty = showCompletedQuests ? "Завершённых заданий пока нет." : "Активных заданий пока нет.";
                reg.draw(empty, Q_LIST_X0 + 8, Q_LIST_Y0 + 18, 17, C_MUTED, 0.25F);
            } else {
                for (int i = 0; i < ids.size(); i++) {
                    String qid = ids.get(i);
                    QuestDefinition def = catalog.quest(qid);
                    int cy0 = Q_LIST_Y0 + i * (Q_CARD_H + Q_CARD_GAP) - questListScroll;
                    int cy1 = cy0 + Q_CARD_H;
                    if (cy1 < Q_LIST_Y0 || cy0 > Q_LIST_Y1) {
                        continue;
                    }
                    boolean sel = qid.equals(selectedQuestId);
                    boolean tracked = !showCompletedQuests && qid.equals(data.getTrackedQuestId());
                    boolean hov = inRect(hx, hy, Q_LIST_X0, Math.max(cy0, Q_LIST_Y0), Q_LIST_X1, Math.min(cy1, Q_LIST_Y1));

                    drawCard(Q_LIST_X0, cy0, Q_LIST_X1, cy1,
                            sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                            sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
                    if (tracked) {
                        Gui.drawRect(Q_LIST_X0, cy0 + 1, Q_LIST_X0 + 3, cy1 - 1, C_GOLD);
                    }

                    String title = def != null ? def.getTitle() : qid;
                    String prefix = tracked ? "★ " : "";
                    bold.draw(trimText(bold, prefix + title, 19, Q_LIST_X1 - Q_LIST_X0 - 36),
                            Q_LIST_X0 + 18, cy0 + 16, 19, tracked ? C_GOLD : C_TEXT, 0.35F);

                    QuestProgress prog = showCompletedQuests ? null : data.getActive(qid);
                    String stageSub;
                    if (showCompletedQuests) {
                        stageSub = "Задание завершено";
                    } else if (def != null && prog != null) {
                        QuestStage st = def.getStage(prog.getStageIndex());
                        String stName = st != null && !st.getTitle().isEmpty() ? st.getTitle() : "Текущая цель";
                        stageSub = "Этап " + (prog.getStageIndex() + 1) + ": " + stName;
                    } else {
                        stageSub = "Активно";
                    }
                    reg.draw(trimText(reg, stageSub, 15, Q_LIST_X1 - Q_LIST_X0 - 36),
                            Q_LIST_X0 + 18, cy0 + 46, 15, C_SUB, 0.25F);

                    String meta;
                    if (tracked) {
                        AreaPoint pt = (def != null && prog != null) ? findTrackedQuestPoint(def, prog) : null;
                        String dist = pt != null ? ("  •  " + Math.round(Math.hypot(pt.getX() - mc.player.posX, pt.getZ() - mc.player.posZ)) + " м") : "";
                        meta = "ОТСЛЕЖИВАЕТСЯ" + dist;
                    } else if (showCompletedQuests) {
                        meta = "ВЫПОЛНЕНО";
                    } else {
                        meta = def != null && !def.getGiverName().isEmpty() ? def.getGiverName().toUpperCase(Locale.ROOT) : "ЗАДАНИЕ";
                    }
                    reg.draw(meta, Q_LIST_X0 + 18, cy0 + 74, 13, tracked ? C_GOLD : C_MUTED, 0.35F);
                }
            }
        } finally {
            endScissor();
        }
        drawScrollBar(566, Q_LIST_Y0, Q_LIST_Y1, questListScroll, questListMaxScroll);

        // Правая панель подробностей квеста (x = 610..1508, y = 122..972)
        drawNotchedPanel(610, 122, 1508, 972, true, true);
        QuestDefinition def = selectedQuestId.isEmpty() ? null : catalog.quest(selectedQuestId);
        QuestProgress prog = (!showCompletedQuests && !selectedQuestId.isEmpty()) ? data.getActive(selectedQuestId) : null;

        if (def == null) {
            bold.draw("ЖУРНАЛ ЗАДАНИЙ", 640, 160, 26, C_TEXT, 0.4F);
            reg.draw("Выберите задание из списка слева, чтобы посмотреть подробности и цели.", 640, 206, 17, C_MUTED, 0.25F);
            return;
        }

        // Заголовок квеста + кнопка отслеживания
        Gui.drawRect(640, 154, 644, 186, C_GOLD);
        bold.draw(trimText(bold, def.getTitle(), 28, 590), 656, 154, 28, C_TEXT, 0.4F);

        if (!showCompletedQuests) {
            boolean isTracked = selectedQuestId.equals(data.getTrackedQuestId());
            boolean trHov = inRect(hx, hy, Q_TRACK_X0, Q_TRACK_Y0, Q_TRACK_X1, Q_TRACK_Y1);
            drawCard(Q_TRACK_X0, Q_TRACK_Y0, Q_TRACK_X1, Q_TRACK_Y1,
                    isTracked ? C_GREEN_BG : (trHov ? C_GOLD_BG : C_CARD),
                    isTracked ? C_GREEN_BORDER : (trHov ? C_GOLD : C_GOLD_BORDER));
            String btn = isTracked ? "★  ОТСЛЕЖИВАЕТСЯ" : "★  ОТСЛЕЖИВАТЬ";
            bold.drawMiddle(btn, (Q_TRACK_X0 + Q_TRACK_X1) * 0.5F, (Q_TRACK_Y0 + Q_TRACK_Y1) * 0.5F,
                    14, isTracked ? C_GREEN : C_GOLD, 0.5F);
        } else {
            drawCard(Q_TRACK_X0, Q_TRACK_Y0, Q_TRACK_X1, Q_TRACK_Y1, C_GREEN_BG, C_GREEN_BORDER);
            bold.drawMiddle("✓  ЗАВЕРШЕНО", (Q_TRACK_X0 + Q_TRACK_X1) * 0.5F, (Q_TRACK_Y0 + Q_TRACK_Y1) * 0.5F,
                    14, C_GREEN, 0.5F);
        }

        // Метаданные: Выдал • Стадия
        String giver = def.getGiverName().isEmpty() ? "Неизвестный сталкер" : def.getGiverName();
        int totalStages = Math.max(1, def.getStages().size());
        String stageInfo = prog != null ? ("Стадия " + (prog.getStageIndex() + 1) + " / " + totalStages) : "Выполнено";
        reg.draw("Выдал: " + giver + "   •   " + stageInfo, 640, 200, 15, C_SUB, 0.25F);
        Gui.drawRect(640, 232, 1474, 233, C_DIVIDER);

        // ОПИСАНИЕ
        int y = 256;
        drawSectionHeader(bold, 640, y, "ОПИСАНИЕ", C_TEXT, C_TEXT);
        y += 34;
        String desc = def.getDescription().isEmpty() ? "Описание отсутствует." : def.getDescription();
        for (String line : wrap(reg, desc, 18, 820, 4)) {
            reg.draw(line, 640, y, 18, C_TEXT, 0.25F);
            y += 28;
        }
        y += 18;
        Gui.drawRect(640, y, 1474, y + 1, C_DIVIDER);
        y += 24;

        // ЦЕЛИ ТЕКУЩЕЙ СТАДИИ
        QuestStage stage = prog != null ? def.getStage(prog.getStageIndex())
                : (def.getStages().isEmpty() ? null : def.getStage(def.getStages().size() - 1));
        String stageTitle = (stage != null && !stage.getTitle().isEmpty()) ? (" — " + stage.getTitle().toUpperCase(Locale.ROOT)) : "";
        drawSectionHeader(bold, 640, y, "ТЕКУЩАЯ ЦЕЛЬ" + stageTitle, C_GOLD, C_GOLD);
        y += 36;

        if (stage != null) {
            List<QuestObjective> objs = stage.getObjectives();
            for (int i = 0; i < objs.size() && y < 740; i++) {
                QuestObjective obj = objs.get(i);
                if (obj.isHidden()) {
                    continue;
                }
                int count = prog != null ? prog.getCount(i) : obj.getRequiredCount();
                int req = obj.getRequiredCount();
                boolean done = showCompletedQuests || (prog != null && (prog.getFlag(i) || count >= req));

                int ry0 = y;
                int ry1 = y + 50;
                drawCard(640, ry0, 1474, ry1, done ? C_CARD : C_GOLD_BG, done ? C_BORDER_CARD : C_GOLD_BORDER);

                // Квадратик статуса
                if (done) {
                    Gui.drawRect(660, ry0 + 19, 672, ry0 + 31, C_MUTED);
                } else {
                    Gui.drawRect(660, ry0 + 19, 672, ry0 + 31, C_GOLD);
                }

                String otext = obj.getDescription().isEmpty() ? obj.getType().name() : obj.getDescription();
                if (req > 1 && !done) {
                    otext += " (" + count + "/" + req + ")";
                }
                (done ? reg : bold).draw(trimText(bold, otext, 17, 620), 688, ry0 + 14, 17,
                        done ? C_SUB : C_TEXT, 0.25F);

                if (done) {
                    String ok = "ВЫПОЛНЕНО";
                    float okW = bold.width(ok, 14, 0.5F);
                    bold.draw(ok, 1456 - okW, ry0 + 15, 14, C_GREEN, 0.5F);
                } else if (prog != null) {
                    AreaPoint pt = ClientQuestState.resolveArea(def.getId(), prog.getStageIndex(), i, obj);
                    if (pt != null) {
                        String dm = Math.round(Math.hypot(pt.getX() - mc.player.posX, pt.getZ() - mc.player.posZ)) + " м";
                        float dmW = bold.width(dm, 15, 0.4F);
                        bold.draw(dm, 1456 - dmW, ry0 + 15, 15, C_GOLD, 0.4F);
                    }
                }
                y = ry1 + 12;
            }
        }

        // ЗАМЕТКА К ЭТАПУ (в нижней части правой панели)
        int noteY = Math.max(y + 18, 720);
        if (noteY < 860) {
            drawSectionHeader(bold, 640, noteY, "ЗАМЕТКА", C_TEXT, C_TEXT);
            drawCard(640, noteY + 34, 1474, 944, C_CARD, C_BORDER_CARD);
            String noteHeader = "ПДА // " + giver.toUpperCase(Locale.ROOT);
            reg.draw(noteHeader, 660, noteY + 52, 14, C_MUTED, 0.35F);
            String noteText = (stage != null && !stage.getDescription().isEmpty())
                    ? stage.getDescription()
                    : "Дополнительных заметок к текущему этапу нет.";
            int ny = noteY + 80;
            for (String line : wrap(reg, noteText, 16, 790, 3)) {
                reg.draw(line, 660, ny, 16, C_SUB, 0.25F);
                ny += 24;
            }
        }
    }

    private static void drawSubTab(UiFont bold, int x0, int y0, int x1, int y1, String label,
                                   boolean active, boolean hovered) {
        drawCard(x0, y0, x1, y1, active ? C_CARD_SEL : (hovered ? C_CARD_HOVER : C_CARD),
                active ? C_BORDER_HI : (hovered ? C_BORDER_PANEL : C_BORDER_CARD));
        bold.drawMiddle(label, (x0 + x1) * 0.5F, (y0 + y1) * 0.5F, 14, active ? C_TEXT : C_SUB, 0.5F);
    }

    // ==================== 4. СПРАВОЧНИК (PDA_sprav.png) ====================

    private static void drawGuideTab(Minecraft mc, UiFont bold, UiFont reg, float hx, float hy) {
        PdaGuideCatalog catalog = PdaGuideLoader.get();
        List<PdaGuideEntry> filtered = catalog.filter(guideCategory, guideQuery);

        if (selectedGuideId.isEmpty() || catalog.byId(selectedGuideId) == null) {
            selectedGuideId = filtered.isEmpty() ? "" : filtered.get(0).id;
        }
        PdaGuideEntry active = null;
        for (PdaGuideEntry e : filtered) {
            if (e.id.equals(selectedGuideId)) {
                active = e;
                break;
            }
        }
        if (active == null && !filtered.isEmpty()) {
            active = filtered.get(0);
            selectedGuideId = active.id;
        }

        // Левая панель (x = 28..588, y = 122..972)
        drawNotchedPanel(28, 122, 588, 972, true, false);
        drawSectionHeader(bold, 52, 146, "СПРАВОЧНИК", C_TEXT, C_TEXT);
        String scnt = "СТАТЕЙ: " + filtered.size();
        float scw = reg.width(scnt, 14, 0.4F);
        reg.draw(scnt, 562 - scw, 148, 14, C_SUB, 0.4F);

        // Поле поиска
        boolean searchHov = inRect(hx, hy, G_SEARCH_X0, G_SEARCH_Y0, G_SEARCH_X1, G_SEARCH_Y1);
        drawCard(G_SEARCH_X0, G_SEARCH_Y0, G_SEARCH_X1, G_SEARCH_Y1, C_CARD,
                guideSearchFocused ? C_GOLD : (searchHov ? C_BORDER_PANEL : C_BORDER_CARD));
        String searchDisp;
        int searchCol;
        if (guideQuery.isEmpty() && !guideSearchFocused) {
            searchDisp = "Поиск по гайдам и темам...";
            searchCol = C_MUTED;
        } else {
            boolean blink = ((System.currentTimeMillis() / 500L) & 1L) == 0L;
            searchDisp = guideQuery + (guideSearchFocused && blink ? "|" : "");
            searchCol = C_TEXT;
        }
        reg.draw(trimText(reg, searchDisp, 15, G_SEARCH_X1 - G_SEARCH_X0 - 32),
                G_SEARCH_X0 + 16, G_SEARCH_Y0 + 11, 15, searchCol, 0.25F);

        // Фильтры категорий
        for (int i = 0; i < G_CAT_RECTS.length; i++) {
            int[] r = G_CAT_RECTS[i];
            boolean sel = guideCategory == G_CATS[i];
            boolean hov = inRect(hx, hy, r[0], r[1], r[2], r[3]);
            drawCard(r[0], r[1], r[2], r[3], sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                    sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
            String lbl = G_CATS[i].label;
            bold.drawMiddle(lbl, (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F, 13, sel ? C_TEXT : C_SUB, 0.4F);
        }

        // Список статей
        int contentH = filtered.size() * (G_CARD_H + G_CARD_GAP);
        int viewH = G_LIST_Y1 - G_LIST_Y0;
        guideListMaxScroll = Math.max(0, contentH - viewH);
        guideListScroll = clampInt(guideListScroll, 0, guideListMaxScroll);

        beginScissor(G_LIST_X0, G_LIST_Y0, G_LIST_X1, G_LIST_Y1);
        try {
            if (filtered.isEmpty()) {
                reg.draw("Ничего не найдено.", G_LIST_X0 + 8, G_LIST_Y0 + 16, 16, C_MUTED, 0.25F);
            } else {
                for (int i = 0; i < filtered.size(); i++) {
                    PdaGuideEntry e = filtered.get(i);
                    int cy0 = G_LIST_Y0 + i * (G_CARD_H + G_CARD_GAP) - guideListScroll;
                    int cy1 = cy0 + G_CARD_H;
                    if (cy1 < G_LIST_Y0 || cy0 > G_LIST_Y1) {
                        continue;
                    }
                    boolean sel = active != null && e.id.equals(active.id);
                    boolean hov = inRect(hx, hy, G_LIST_X0, Math.max(cy0, G_LIST_Y0), G_LIST_X1, Math.min(cy1, G_LIST_Y1));
                    drawCard(G_LIST_X0, cy0, G_LIST_X1, cy1,
                            sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                            sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
                    bold.draw(trimText(bold, e.title, 18, G_LIST_X1 - G_LIST_X0 - 32),
                            G_LIST_X0 + 18, cy0 + 18, 18, C_TEXT, 0.3F);
                    String sub = e.category.label + (e.readTime.isEmpty() ? "" : ("  •  " + e.readTime));
                    reg.draw(sub, G_LIST_X0 + 18, cy0 + 50, 14, sel ? C_GOLD : C_MUTED, 0.35F);
                }
            }
        } finally {
            endScissor();
        }
        drawScrollBar(566, G_LIST_Y0, G_LIST_Y1, guideListScroll, guideListMaxScroll);

        // Правая панель чтения статьи (x = 610..1508, y = 122..972)
        drawNotchedPanel(610, 122, 1508, 972, true, true);
        if (active == null) {
            reg.draw("Выберите статью в списке слева.", 642, 170, 18, C_MUTED, 0.25F);
            return;
        }

        beginScissor(G_READ_X0, G_READ_Y0, G_READ_X1, G_READ_Y1);
        int totalH;
        try {
            int y = G_READ_Y0 + 12 - guideArticleScroll;
            int rx = 642;
            int rw = 818;

            String badge = active.category.label + (active.code.isEmpty() ? "" : ("  •  " + active.code));
            bold.draw(badge, rx, y, 14, C_GOLD, 0.5F);
            y += 28;

            Gui.drawRect(rx, y + 2, rx + 4, y + 34, C_TEXT);
            bold.draw(trimText(bold, active.title, 30, rw - 24), rx + 18, y, 30, C_TEXT, 0.4F);
            y += 48;
            Gui.drawRect(rx, y, rx + rw, y + 1, C_DIVIDER);
            y += 22;

            for (String line : wrap(reg, active.intro, 18, rw, 8)) {
                reg.draw(line, rx, y, 18, C_SUB, 0.25F);
                y += 28;
            }
            y += 18;

            // Блок иллюстрации 818 × 210
            int imgY0 = y, imgY1 = y + 210;
            drawCard(rx, imgY0, rx + rw, imgY1, C_CARD, C_BORDER_CARD);
            if (!active.illustration.isEmpty()) {
                ResourceLocation rl = new ResourceLocation(Reference.MOD_ID, active.illustration);
                mc.getTextureManager().bindTexture(rl);
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                Gui.drawModalRectWithCustomSizedTexture(rx + 1, imgY0 + 1, 0, 0, rw - 2, 208, rw - 2, 208);
            } else {
                String ph1 = "ИЛЛЮСТРАЦИЯ";
                float p1w = bold.width(ph1, 15, 0.4F);
                bold.draw(ph1, rx + (rw - p1w) * 0.5F, imgY0 + 84, 15, C_MUTED, 0.4F);
                String ph2 = "Не найдено";
                float p2w = reg.width(ph2, 14, 0.25F);
                reg.draw(ph2, rx + (rw - p2w) * 0.5F, imgY0 + 114, 14, 0xFF555555, 0.25F);
            }
            y = imgY1 + 30;

            // Разделы статьи
            for (PdaGuideEntry.Section sec : active.sections) {
                if (!sec.heading.isEmpty()) {
                    drawSectionHeader(bold, rx, y, sec.heading, C_TEXT, C_TEXT);
                    y += 34;
                }
                for (String b : sec.bullets) {
                    for (String line : wrap(reg, "•  " + b, 17, rw - 16, 4)) {
                        reg.draw(line, rx + 8, y, 17, C_SUB, 0.25F);
                        y += 26;
                    }
                    y += 4;
                }
                if (!sec.body.isEmpty()) {
                    for (String line : wrap(reg, sec.body, 17, rw, 8)) {
                        reg.draw(line, rx, y, 17, C_SUB, 0.25F);
                        y += 26;
                    }
                }
                y += 16;
            }

            // Блок «СОВЕТ / ВАЖНО»
            if (!active.tipText.isEmpty()) {
                List<String> tipLines = wrap(reg, active.tipText, 16, rw - 44, 6);
                int boxH = 54 + tipLines.size() * 25;
                drawCard(rx, y, rx + rw, y + boxH, C_GOLD_BG, C_GOLD_BORDER);
                Gui.drawRect(rx, y + 1, rx + 3, y + boxH - 1, C_GOLD);
                bold.draw(active.tipTitle.isEmpty() ? "СОВЕТ / ВАЖНО" : active.tipTitle,
                        rx + 22, y + 18, 15, C_GOLD, 0.5F);
                int ty = y + 44;
                for (String line : tipLines) {
                    reg.draw(line, rx + 22, ty, 16, C_TEXT, 0.25F);
                    ty += 25;
                }
                y += boxH + 20;
            }
            totalH = (y + guideArticleScroll) - G_READ_Y0;
        } finally {
            endScissor();
        }
        guideArticleMaxScroll = Math.max(0, totalH - (G_READ_Y1 - G_READ_Y0));
        guideArticleScroll = clampInt(guideArticleScroll, 0, guideArticleMaxScroll);
        drawScrollBar(1486, G_READ_Y0, G_READ_Y1, guideArticleScroll, guideArticleMaxScroll);
    }

    // ==================== 5. ПОЧТА (PDA_pochta.png) ====================

    private static void drawMailTab(UiFont bold, UiFont reg, float hx, float hy) {
        // Левая панель (x = 28..588, y = 122..972)
        drawNotchedPanel(28, 122, 588, 972, true, false);
        drawSectionHeader(bold, 52, 150, "ПОЧТА", C_TEXT, C_TEXT);

        // Кнопка + НАПИСАТЬ (зелёная как на макете)
        drawCard(420, 140, 564, 174, C_GREEN_BG, C_GREEN_BORDER);
        bold.drawMiddle("+  НАПИСАТЬ", (420 + 564) * 0.5F, (140 + 174) * 0.5F, 13, C_GREEN, 0.5F);

        // 4 фильтра: ВСЕ / ПОСЫЛКИ / АУКЦИОН / СИСТЕМНЫЕ
        for (int i = 0; i < MAIL_FILTER_RECTS.length; i++) {
            int[] r = MAIL_FILTER_RECTS[i];
            boolean sel = (i == mailFilterIdx);
            boolean hov = inRect(hx, hy, r[0], r[1], r[2], r[3]);
            drawCard(r[0], r[1], r[2], r[3], sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                    sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
            bold.drawMiddle(MAIL_FILTERS[i], (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F,
                    13, sel ? C_TEXT : C_SUB, 0.4F);
        }

        // Список писем (заглушка «В разработке»)
        drawCard(52, 240, 558, 948, C_CARD, C_BORDER_CARD);
        String mEmpty = "Почта в разработке";
        float meW = bold.width(mEmpty, 20, 0.4F);
        bold.draw(mEmpty, 52 + (506 - meW) * 0.5F, 560, 20, C_MUTED, 0.4F);
        String mSub = "Входящие письма, посылки и выплаты с аукциона";
        float msW = reg.width(mSub, 14, 0.25F);
        reg.draw(mSub, 52 + (506 - msW) * 0.5F, 594, 14, 0xFF555555, 0.25F);
        drawScrollBar(566, 240, 948, 0, 0);

        // Правая панель письма (x = 610..1508, y = 122..972)
        drawNotchedPanel(610, 122, 1508, 972, true, true);

        // Заголовок + кнопки ОТВЕТИТЬ / УДАЛИТЬ
        Gui.drawRect(640, 152, 644, 184, C_GOLD);
        bold.draw("Почтовый терминал", 656, 152, 28, C_TEXT, 0.4F);

        drawCard(1232, 150, 1358, 188, C_CARD, C_BORDER_CARD);
        bold.drawMiddle("ОТВЕТИТЬ", (1232 + 1358) * 0.5F, (150 + 188) * 0.5F, 13, C_MUTED, 0.45F);

        drawCard(1368, 150, 1476, 188, 0xFF231515, 0xFF663333);
        bold.drawMiddle("УДАЛИТЬ", (1368 + 1476) * 0.5F, (150 + 188) * 0.5F, 13, 0xFFB85454, 0.45F);

        reg.draw("Статус сервиса: В разработке  •  Хранение писем: 30 дн.", 640, 198, 15, C_MUTED, 0.25F);
        Gui.drawRect(640, 228, 1476, 229, C_DIVIDER);

        reg.draw("Здесь отображается текст выбранного письма, уведомления от торговцев и результаты сделок.",
                640, 256, 17, C_SUB, 0.25F);
        Gui.drawRect(640, 384, 1476, 385, C_DIVIDER);

        // ВЛОЖЕНИЯ К ПИСЬМУ (строго по PDA_pochta.png)
        drawSectionHeader(bold, 640, 412, "ВЛОЖЕНИЯ К ПИСЬМУ", C_GOLD, C_GOLD);

        drawCard(640, 450, 936, 538, C_CARD, C_GOLD_BORDER);
        reg.draw("ПЕРЕВОД", 658, 464, 13, C_SUB, 0.4F);
        bold.draw("В разработке", 658, 490, 22, C_MUTED, 0.4F);

        for (int s = 0; s < 4; s++) {
            int sx0 = 956 + s * 98;
            drawCard(sx0, 450, sx0 + 88, 538, C_CARD, C_BORDER_CARD);
            reg.drawMiddle("ПУСТО", sx0 + 44, (450 + 538) * 0.5F, 12, 0xFF4F4F4F, 0.4F);
        }

        drawCard(640, 558, 960, 602, C_GREEN_BG, C_GREEN_BORDER);
        bold.drawMiddle("ЗАБРАТЬ ВСЁ  -  В РАЗРАБОТКЕ", (640 + 960) * 0.5F, (558 + 602) * 0.5F, 14, C_GREEN, 0.45F);

        Gui.drawRect(640, 636, 1476, 637, C_DIVIDER);

        // БЫСТРАЯ ОТПРАВКА (КНОПКА «НАПИСАТЬ»)
        drawSectionHeader(bold, 640, 666, "БЫСТРАЯ ОТПРАВКА (КНОПКА «НАПИСАТЬ»)", C_TEXT, C_TEXT);
        drawCard(640, 704, 1476, 944, C_CARD, C_BORDER_CARD);

        drawCard(662, 722, 1044, 760, C_PANEL, C_BORDER_CARD);
        reg.draw("Кому: В разработке", 676, 732, 14, C_MUTED, 0.25F);

        drawCard(1058, 722, 1454, 760, C_PANEL, C_BORDER_CARD);
        reg.draw("Тема: В разработке", 1072, 732, 14, C_MUTED, 0.25F);

        drawCard(662, 774, 1454, 864, C_PANEL, C_BORDER_CARD);
        reg.draw("Отправка писем и посылок между игроками находится в разработке.", 676, 790, 15, C_MUTED, 0.25F);

        reg.draw("Комиссия почты: 25 ₽  •  Доставка предметов только с базы или в почтомат", 662, 892, 14, C_MUTED, 0.25F);
        drawCard(1288, 880, 1454, 922, C_PANEL, C_BORDER_PANEL);
        bold.drawMiddle("ОТПРАВИТЬ", (1288 + 1454) * 0.5F, (880 + 922) * 0.5F, 14, C_MUTED, 0.5F);
    }

    // ==================== 6. АУКЦИОН (PDA_Auc.png) ====================

    private static void drawAuctionTab(UiFont bold, UiFont reg, float hx, float hy) {
        // Левая панель фильтров рынка (x = 28..426, y = 122..972; блок выставления лота временно скрыт по просьбе автора)
        drawNotchedPanel(28, 122, 426, 972, true, false);
        drawSectionHeader(bold, 52, 150, "ФИЛЬТРЫ РЫНКА", C_TEXT, C_TEXT);

        // Поле поиска предмета
        drawCard(52, 182, 404, 220, C_CARD, C_BORDER_CARD);
        reg.draw("Название предмета...", 68, 192, 14, C_MUTED, 0.25F);

        // 2×3 кнопки категорий
        for (int i = 0; i < AUC_CAT_RECTS.length; i++) {
            int[] r = AUC_CAT_RECTS[i];
            boolean sel = (i == auctionCatIdx);
            boolean hov = inRect(hx, hy, r[0], r[1], r[2], r[3]);
            drawCard(r[0], r[1], r[2], r[3], sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                    sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
            bold.drawMiddle(AUC_CATS[i], (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F,
                    13, sel ? C_TEXT : C_SUB, 0.4F);
        }

        // Сортировка
        drawCard(52, 370, 404, 406, C_CARD, C_BORDER_CARD);
        reg.draw("Сортировка: Сначала дешевле", 66, 379, 14, C_SUB, 0.25F);
        reg.draw("↓", 384, 379, 14, C_SUB, 0.2F);

        // Правая панель рынка (x = 448..1508, y = 122..972)
        drawNotchedPanel(448, 122, 1508, 972, true, true);

        // Подвкладки: РЫНОК / МОИ ЛОТЫ / ИСТОРИЯ + живой баланс ₽ справа
        for (int i = 0; i < AUC_SUB_RECTS.length; i++) {
            int[] r = AUC_SUB_RECTS[i];
            boolean sel = (i == auctionSubIdx);
            boolean hov = inRect(hx, hy, r[0], r[1], r[2], r[3]);
            drawCard(r[0], r[1], r[2], r[3], sel ? C_CARD_SEL : (hov ? C_CARD_HOVER : C_CARD),
                    sel ? C_BORDER_HI : (hov ? C_BORDER_PANEL : C_BORDER_CARD));
            bold.drawMiddle(AUC_SUBS[i], (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F,
                    14, sel ? C_TEXT : C_SUB, 0.45F);
        }

        String balVal = formatRubles(ClientBalanceState.getBalance());
        float balValW = bold.width(balVal, 22, 0.4F);
        bold.draw(balVal, 1478 - balValW, 154, 22, C_TEXT, 0.4F);
        String balLbl = "БАЛАНС:";
        float balLblW = reg.width(balLbl, 14, 0.4F);
        reg.draw(balLbl, 1478 - balValW - 14 - balLblW, 160, 14, C_SUB, 0.4F);

        // Шапка таблицы лотов
        int ty = 204;
        reg.draw("ПРЕДМЕТ", 476, ty, 13, C_MUTED, 0.4F);
        reg.draw("ПРОДАВЕЦ", 858, ty, 13, C_MUTED, 0.4F);
        reg.draw("ОСТАЛОСЬ", 988, ty, 13, C_MUTED, 0.4F);
        reg.draw("СТАВКА", 1106, ty, 13, C_MUTED, 0.4F);
        reg.draw("ВЫКУП", 1210, ty, 13, C_MUTED, 0.4F);
        reg.draw("ДЕЙСТВИЕ", 1326, ty, 13, C_MUTED, 0.4F);
        Gui.drawRect(474, 226, 1474, 227, C_DIVIDER);

        // Область списка лотов (заглушка «В разработке»)
        drawCard(474, 240, 1468, 946, C_CARD, C_BORDER_CARD);
        String aMsg = "Аукцион в разработке";
        float amW = bold.width(aMsg, 24, 0.4F);
        bold.draw(aMsg, 474 + (994 - amW) * 0.5F, 564, 24, C_MUTED, 0.4F);
        String aSub = "Здесь появятся активные лоты игроков, ставки, мгновенный выкуп и история торгов";
        float asW = reg.width(aSub, 16, 0.25F);
        reg.draw(aSub, 474 + (994 - asW) * 0.5F, 604, 16, 0xFF555555, 0.25F);
        drawScrollBar(1478, 240, 946, 0, 0);
    }

    // ==================== Вспомогательные методы ====================

    private static void beginScissor(int x0, int y0, int x1, int y1) {
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x0, HEIGHT - y1, Math.max(1, x1 - x0), Math.max(1, y1 - y0));
    }

    private static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private static List<String> currentQuestIds() {
        PlayerQuestData data = ClientQuestState.getData();
        List<String> out = new ArrayList<>();
        if (showCompletedQuests) {
            for (String id : data.getCompletedAtEpochSec().keySet()) {
                out.add(id);
            }
        } else {
            // Отслеживаемый квест — первым, как на макете PDA_zadan.png
            String tracked = data.getTrackedQuestId();
            if (tracked != null && !tracked.isEmpty() && data.isActive(tracked)) {
                out.add(tracked);
            }
            for (Map.Entry<String, QuestProgress> e : data.getActive().entrySet()) {
                if (!e.getKey().equals(tracked)) {
                    out.add(e.getKey());
                }
            }
        }
        return out;
    }

    private static String activeObjectiveSummary(QuestDefinition def, QuestProgress prog) {
        QuestStage stage = def.getStage(prog.getStageIndex());
        if (stage == null) {
            return "";
        }
        for (int i = 0; i < stage.getObjectives().size(); i++) {
            QuestObjective obj = stage.getObjectives().get(i);
            if (!obj.isHidden() && !prog.getFlag(i) && prog.getCount(i) < obj.getRequiredCount()) {
                return obj.getDescription().isEmpty() ? obj.getType().name() : obj.getDescription();
            }
        }
        return stage.getTitle().isEmpty() ? "Завершите стадию" : stage.getTitle();
    }

    private static AreaPoint findTrackedQuestPoint(QuestDefinition def, QuestProgress prog) {
        QuestStage stage = def.getStage(prog.getStageIndex());
        if (stage == null) {
            return null;
        }
        List<QuestObjective> objs = stage.getObjectives();
        for (int i = 0; i < objs.size(); i++) {
            QuestObjective obj = objs.get(i);
            if (!obj.isHidden() && !prog.getFlag(i)) {
                AreaPoint p = ClientQuestState.resolveArea(def.getId(), prog.getStageIndex(), i, obj);
                if (p != null) {
                    return p;
                }
            }
        }
        return null;
    }

    private static String currentLocationName(Minecraft mc) {
        BlockPos pos = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
        return mc.world.getBiome(pos).getBiomeName();
    }

    private static String formatWorldTime(long worldTime) {
        long t = ((worldTime % 24000L) + 24000L) % 24000L;
        int totalMinutes = (int) (((t + 6000L) % 24000L) * 60L / 1000L);
        return String.format("%02d:%02d", (totalMinutes / 60) % 24, totalMinutes % 60);
    }

    private static String formatRubles(long amount) {
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("ru", "RU"));
        return nf.format(Math.max(0L, amount)).replace('\u00A0', ' ') + " ₽";
    }

    private static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
