package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.core.scene.SceneMode;
import ru.despitechernobyl.core.scene.SceneShot;
import ru.despitechernobyl.core.scene.SceneShotType;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketSceneControl;
import ru.despitechernobyl.mc.npc.NpcTradeService;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Вкладка 3 визуального редактора: «3. Скриптовые сцены» (мини-катсцены).
 * - Слева: список сцен (с плавным скроллом и контекстным меню ПКМ).
 * - По центру: наглядная лента кадров (таймлайн: Кадр 1 -> Кадр 2 -> ...) с быстрым запуском предпросмотра.
 * - Справа: инспектор сцены (режим, кинополосы, fade) и кадра (тип, длительность, FOV, кнопки захвата камеры/цели, субтитр, звук).
 */
public final class SceneEditorPane {

    private enum SubTab {
        SCENE,
        SHOT
    }

    private static final int LIST_X0 = 56, LIST_X1 = 314, LIST_Y0 = 176, LIST_Y1 = 986, LIST_ROW = 54;
    private static final int[] BTN_ADD_SCENE = {56, 132, 180, 166};
    private static final int[] BTN_DEL_SCENE = {188, 132, 314, 166};

    private static final int GX0 = 326, GX1 = 1346, GY0 = 176, GY1 = 986;
    private static final int[] BTN_ADD_SHOT = {326, 132, 442, 166};
    private static final int[] BTN_DUP_SHOT = {450, 132, 574, 166};
    private static final int[] BTN_MOVE_L = {582, 132, 650, 166};
    private static final int[] BTN_MOVE_R = {658, 132, 726, 166};
    private static final int[] BTN_DEL_SHOT = {734, 132, 854, 166};
    private static final int[] BTN_PREVIEW = {1096, 132, 1346, 166};

    private static final int IX0 = 1358, IX1 = 1864, IY0 = 176, IY1 = 986;
    private static final int[] STAB_SCENE = {1358, 132, 1608, 166};
    private static final int[] STAB_SHOT = {1614, 132, 1864, 166};

    private static final String[] SHOT_SOUND_PRESETS = {
            "", "despitechernobyl:ui_open", "despitechernobyl:ui_click", "minecraft:entity.villager.ambient"
    };

    private String selectedSceneId = "";
    private int selectedShotIdx = 0;
    private SubTab subTab = SubTab.SHOT;
    private final SmoothScroll listScroll = new SmoothScroll();
    private final SmoothScroll timelineScroll = new SmoothScroll();

    public void selectScene(QuestDraftModel draft, String sceneId) {
        this.selectedSceneId = sceneId == null ? "" : sceneId;
        this.selectedShotIdx = 0;
        ensureValid(draft);
    }

    private QuestDraftModel.DraftScene ensureValid(QuestDraftModel draft) {
        QuestDraftModel.DraftScene s = draft.findScene(selectedSceneId);
        if (s == null && !draft.scenes.isEmpty()) {
            s = draft.scenes.get(0);
            selectedSceneId = s.id;
        }
        if (s != null) {
            if (s.shots.isEmpty()) {
                selectedShotIdx = -1;
            } else if (selectedShotIdx < 0 || selectedShotIdx >= s.shots.size()) {
                selectedShotIdx = 0;
            }
        }
        return s;
    }

    public void draw(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        QuestDraftModel.DraftScene s = ensureValid(draft);

        gui.btn(BTN_ADD_SCENE, "+ Сцена", gui.hit(dmx, dmy, BTN_ADD_SCENE));
        gui.btn(BTN_DEL_SCENE, "- Удалить", !draft.scenes.isEmpty() && gui.hit(dmx, dmy, BTN_DEL_SCENE));
        drawSceneList(gui, draft, dmx, dmy);

        boolean hasShot = s != null && selectedShotIdx >= 0 && selectedShotIdx < s.shots.size();
        gui.btn(BTN_ADD_SHOT, "+ Кадр", s != null && gui.hit(dmx, dmy, BTN_ADD_SHOT));
        gui.btn(BTN_DUP_SHOT, "Дублировать", hasShot && gui.hit(dmx, dmy, BTN_DUP_SHOT));
        gui.btn(BTN_MOVE_L, "<", hasShot && selectedShotIdx > 0 && gui.hit(dmx, dmy, BTN_MOVE_L));
        gui.btn(BTN_MOVE_R, ">", hasShot && selectedShotIdx < s.shots.size() - 1 && gui.hit(dmx, dmy, BTN_MOVE_R));
        gui.btn(BTN_DEL_SHOT, "- Кадр", hasShot && gui.hit(dmx, dmy, BTN_DEL_SHOT));

        boolean hovPrev = s != null && !s.shots.isEmpty() && gui.hit(dmx, dmy, BTN_PREVIEW);
        gui.chamfer(BTN_PREVIEW[0], BTN_PREVIEW[1], BTN_PREVIEW[2], BTN_PREVIEW[3], 6, false,
                s != null && !s.shots.isEmpty() ? (hovPrev ? 0xFFFFFFFF : 0xFFE6E6E6) : 0xFF22252C,
                0xFFFFFFFF, 0xFFFFFFFF, 1.0F);
        gui.textCenter("Проиграть сцену сейчас", (BTN_PREVIEW[0] + BTN_PREVIEW[2]) / 2.0F, BTN_PREVIEW[1] + 10,
                12.5F, s != null && !s.shots.isEmpty() ? 0xFF111111 : 0xFF666B74, 0.2F, true, 230);

        drawTimeline(gui, s, dmx, dmy);

        drawSubTab(gui, STAB_SCENE, "Настройки сцены", subTab == SubTab.SCENE, dmx, dmy);
        drawSubTab(gui, STAB_SHOT, "Выбранный кадр", subTab == SubTab.SHOT, dmx, dmy);
        drawInspector(gui, draft, s, dmx, dmy);
    }

    private void drawSubTab(GuiQuestEditor gui, int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = gui.hit(dmx, dmy, r);
        gui.box(r[0], r[1], r[2], r[3], active ? 0xFFFFFFFF : (hov ? 0xFF282C34 : 0xFF1B1D22),
                active ? 0xFFFFFFFF : 0xFF343842);
        gui.textCenter(label, (r[0] + r[2]) / 2.0F, r[1] + 10, 12.5F, active ? 0xFF111111 : 0xFFE4E4E4, 0.1F, true, r[2] - r[0] - 8);
    }

    private void drawSceneList(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        gui.box(LIST_X0, LIST_Y0, LIST_X1, LIST_Y1, 0xFF121418, 0xFF2B2E36);
        int visible = (LIST_Y1 - LIST_Y0) / LIST_ROW;
        listScroll.tick(Math.max(0, draft.scenes.size() - visible));
        int shift = listScroll.pixels(LIST_ROW);

        gui.scissor(LIST_X0 + 2, LIST_Y0 + 2, LIST_X1 - 2, LIST_Y1 - 2);
        for (int i = 0; i < draft.scenes.size(); i++) {
            QuestDraftModel.DraftScene ds = draft.scenes.get(i);
            int y0 = LIST_Y0 + 6 + i * LIST_ROW - shift;
            int y1 = y0 + LIST_ROW - 6;
            if (y1 < LIST_Y0 || y0 > LIST_Y1) {
                continue;
            }
            boolean sel = ds.id.equals(selectedSceneId);
            boolean hov = dmx >= LIST_X0 + 6 && dmx < LIST_X1 - 6 && dmy >= y0 && dmy < y1;
            gui.box(LIST_X0 + 6, y0, LIST_X1 - 6, y1, sel ? 0xFF242830 : (hov ? 0xFF1E2128 : 0xFF17191E),
                    sel ? 0xFFFFFFFF : 0xFF2B2E36);
            if (sel) {
                gui.rect(LIST_X0 + 6, y0, LIST_X0 + 10, y1, 0xFFFFFFFF);
            }
            gui.textMid(ds.id, LIST_X0 + 18, y0 + 16, 13.0F, sel ? 0xFFFFFFFF : 0xFFE0E0E0, 0.0F, sel, 224);
            String sub = (ds.mode == SceneMode.IN_DIALOG ? "Диалог" : "Катсцена")
                    + " · " + ds.shots.size() + " кадр. · " + String.format(Locale.ROOT, "%.1fс", ds.totalDuration());
            gui.textMid(sub, LIST_X0 + 18, y0 + 34, 10.5F, 0xFF848B96, 0.0F, false, 224);
        }
        gui.endScissor();
    }

    private void drawTimeline(GuiQuestEditor gui, QuestDraftModel.DraftScene s, double dmx, double dmy) {
        gui.box(GX0, GY0, GX1, GY1, 0xFF0E1013, 0xFF2B2E36);
        if (s == null) {
            gui.textCenter("Нажмите [+ Сцена] слева, чтобы создать первую мини-катсцену",
                    (GX0 + GX1) / 2.0F, (GY0 + GY1) / 2.0F - 10, 15.0F, 0xFF7D838E, 0.0F, false, 680);
            return;
        }

        // Шапка ленты кадров
        gui.rect(GX0 + 2, GY0 + 2, GX1 - 2, GY0 + 48, 0xFF15181E);
        gui.rect(GX0 + 2, GY0 + 48, GX1 - 2, GY0 + 49, 0xFF2B2E36);
        String hdr = s.title + " (" + s.id + ") · " + s.mode.getLabelRu()
                + " · Итого: " + String.format(Locale.ROOT, "%.1f с", s.totalDuration());
        gui.textMid(hdr, GX0 + 18, GY0 + 25, 14.0F, 0xFFFFFFFF, 0.1F, true, 760);
        String flagsInfo = (s.mode == SceneMode.FULLSCREEN ? (s.letterbox ? "Кинополосы: ВКЛ" : "Кинополосы: ВЫКЛ") : "Плавный возврат к NPC")
                + " · Fade " + String.format(Locale.ROOT, "%.1f/%.1fс", s.fadeInSeconds, s.fadeOutSeconds);
        gui.textMidRight(flagsInfo, GX1 - 18, GY0 + 25, 12.0F, 0xFF8C93A0, 0.0F, false, 360);

        if (s.shots.isEmpty()) {
            gui.textCenter("У этой сцены пока нет кадров. Нажмите [+ Кадр] выше.",
                    (GX0 + GX1) / 2.0F, (GY0 + GY1) / 2.0F, 14.5F, 0xFF7D838E, 0.0F, false, 600);
            return;
        }

        // Сетка карточек-кадров (3 в ряд, с соединительными стрелками Кадр 1 -> Кадр 2 -> ...)
        int cols = 3;
        int cardW = 304;
        int cardH = 196;
        int gapX = 28;
        int gapY = 26;
        int startX = GX0 + 24;
        int startY = GY0 + 68;
        int totalRows = (s.shots.size() + cols - 1) / cols;
        int visRows = 3;
        timelineScroll.tick(Math.max(0, totalRows - visRows));
        int shiftY = timelineScroll.pixels(cardH + gapY);

        gui.scissor(GX0 + 2, GY0 + 50, GX1 - 2, GY1 - 2);
        for (int i = 0; i < s.shots.size(); i++) {
            QuestDraftModel.DraftShot sh = s.shots.get(i);
            int row = i / cols;
            int col = i % cols;
            int x0 = startX + col * (cardW + gapX);
            int y0 = startY + row * (cardH + gapY) - shiftY;
            int x1 = x0 + cardW;
            int y1 = y0 + cardH;
            if (y1 < GY0 + 48 || y0 > GY1) {
                continue;
            }

            boolean sel = i == selectedShotIdx;
            boolean hov = dmx >= x0 && dmx < x1 && dmy >= y0 && dmy < y1;
            gui.box(x0, y0, x1, y1, sel ? 0xFF20242C : (hov ? 0xFF1A1D24 : 0xFF15171C),
                    sel ? 0xFFFFFFFF : (hov ? 0xFF555C68 : 0xFF2C303A));
            gui.rect(x0, y0, x1, y0 + 34, sel ? 0xFF2C313C : 0xFF1B1E25);
            if (sel) {
                gui.rect(x0, y0, x1, y0 + 2, 0xFFFFFFFF);
            }

            gui.textMid("КАДР " + (i + 1) + " · " + sh.type.getLabelRu(), x0 + 12, y0 + 17, 12.0F,
                    sel ? 0xFFFFFFFF : 0xFFE0E0E0, 0.1F, true, cardW - 74);
            gui.textMidRight(String.format(Locale.ROOT, "%.1f с", sh.durationSeconds), x1 - 12, y0 + 17, 12.0F,
                    0xFF7FB77E, 0.0F, true, 56);

            // Детали кадра
            String targetDesc;
            if (sh.type == SceneShotType.FLY_POINT) {
                targetDesc = String.format(Locale.ROOT, "Камера: %.1f, %.1f, %.1f (%.0f°/%.0f°)",
                        sh.camX, sh.camY, sh.camZ, sh.camYaw, sh.camPitch);
            } else if (sh.type == SceneShotType.LOOK_AT_NPC) {
                targetDesc = "NPC: " + (sh.targetNpcId.isEmpty() ? "(не задан)" : sh.targetNpcId);
            } else {
                targetDesc = String.format(Locale.ROOT, "Точка: %.1f, %.1f, %.1f", sh.targetX, sh.targetY, sh.targetZ);
            }
            gui.textMid(targetDesc, x0 + 12, y0 + 54, 11.5F, 0xFFC5CCD6, 0.0F, false, cardW - 24);

            String meta = "FOV " + Math.round(sh.fov) + "°"
                    + (sh.soundId.isEmpty() ? "" : " · Звук: " + shortSound(sh.soundId));
            gui.textMid(meta, x0 + 12, y0 + 76, 11.0F, 0xFF8A919E, 0.0F, false, cardW - 24);

            // Превью субтитра
            gui.box(x0 + 10, y0 + 96, x1 - 10, y1 - 12, 0xFF101216, 0xFF252932);
            String spk = sh.speaker.isEmpty() ? "" : (sh.speaker + ": ");
            String sub = sh.subtitle.isEmpty() ? "(без субтитра)" : (spk + sh.subtitle);
            List<String> lines = gui.wrapLines(sub, cardW - 36, 11.5F);
            for (int li = 0; li < Math.min(4, lines.size()); li++) {
                gui.text(lines.get(li), x0 + 18, y0 + 104 + li * 18, 11.5F,
                        sh.subtitle.isEmpty() ? 0xFF5D636E : 0xFFE4E4E4, 0.0F, false, cardW - 36);
            }

            // Стрелка к следующему кадру
            if (i + 1 < s.shots.size() && col < cols - 1) {
                int ax0 = x1 + 4;
                int ax1 = x1 + gapX - 4;
                int ay = y0 + cardH / 2;
                gui.lineSeg(ax0, ay, ax1, ay, 2.0F, 0xFF6B7280);
                gui.lineSeg(ax1 - 6, ay - 5, ax1, ay, 2.0F, 0xFF6B7280);
                gui.lineSeg(ax1 - 6, ay + 5, ax1, ay, 2.0F, 0xFF6B7280);
            }
        }
        gui.endScissor();
    }

    private void drawInspector(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftScene s, double dmx, double dmy) {
        gui.box(IX0, IY0, IX1, IY1, 0xFF131519, 0xFF2B2E36);
        if (s == null) {
            gui.textCenter("Нет выбранной сцены", (IX0 + IX1) / 2.0F, IY0 + 60, 14.0F, 0xFF7D838E, 0.0F, false, 400);
            return;
        }
        int x0 = IX0 + 16;
        int x1 = IX1 - 16;

        if (subTab == SubTab.SCENE) {
            gui.drawField(new int[]{x0, 206, x1, 240}, "sc_id", "ID сцены (ссылка из диалога / квеста)", s.id, gui.isFocused("sc_id"));
            gui.drawField(new int[]{x0, 270, x1, 304}, "sc_title", "Название сцены", s.title, gui.isFocused("sc_title"));

            gui.text("Режим воспроизведения", x0, 326, 11.5F, 0xFF8A919E, 0.1F, false, 400);
            int half = (x1 - x0 - 10) / 2;
            drawChoice(gui, new int[]{x0, 344, x0 + half, 384}, "Внутри диалога", s.mode == SceneMode.IN_DIALOG, dmx, dmy);
            drawChoice(gui, new int[]{x0 + half + 10, 344, x1, 384}, "Полноэкранная", s.mode == SceneMode.FULLSCREEN, dmx, dmy);

            drawChoice(gui, new int[]{x0, 402, x1, 442}, "Чёрные кинополосы (для полноэкранной): " + (s.letterbox ? "ВКЛ" : "ВЫКЛ"),
                    s.letterbox, dmx, dmy);

            drawNumRow(gui, x0, 466, x1, "Плавное появление (Fade In)", String.format(Locale.ROOT, "%.1f с", s.fadeInSeconds), dmx, dmy);
            drawNumRow(gui, x0, 518, x1, "Плавное затухание (Fade Out)", String.format(Locale.ROOT, "%.1f с", s.fadeOutSeconds), dmx, dmy);
            drawNumRow(gui, x0, 570, x1, "Плавный возврат к NPC", String.format(Locale.ROOT, "%.1f с", s.returnBlendSeconds), dmx, dmy);

            gui.box(x0, 640, x1, 770, 0xFF101216, 0xFF252932);
            gui.text("Правила сцены (по решению автора):", x0 + 12, 654, 12.0F, 0xFFFFFFFF, 0.1F, true, x1 - x0 - 24);
            gui.text("· Игрок заморожен и неуязвим на время сцены", x0 + 12, 680, 11.5F, 0xFF8C93A0, 0.0F, false, x1 - x0 - 24);
            gui.text("· Сцену нельзя пропустить; проигрывается индивидуально", x0 + 12, 704, 11.5F, 0xFF8C93A0, 0.0F, false, x1 - x0 - 24);
            gui.text("· Запуск: Развязка ответа диалога или Этап квеста", x0 + 12, 728, 11.5F, 0xFF8C93A0, 0.0F, false, x1 - x0 - 24);
            return;
        }

        // Подвкладка «Кадр»
        if (selectedShotIdx < 0 || selectedShotIdx >= s.shots.size()) {
            gui.btn(new int[]{x0, 210, x1, 250}, "+ Добавить первый кадр", gui.hit(dmx, dmy, new int[]{x0, 210, x1, 250}));
            return;
        }
        QuestDraftModel.DraftShot sh = s.shots.get(selectedShotIdx);

        gui.text("Кадр " + (selectedShotIdx + 1) + " из " + s.shots.size() + " · Тип кадра", x0, 190, 11.5F, 0xFF8C93A0, 0.1F, false, 440);
        int tw = (x1 - x0 - 12) / 3;
        drawChoice(gui, new int[]{x0, 210, x0 + tw, 246}, "Наезд на NPC", sh.type == SceneShotType.LOOK_AT_NPC, dmx, dmy);
        drawChoice(gui, new int[]{x0 + tw + 6, 210, x0 + tw * 2 + 6, 246}, "Наезд на точку", sh.type == SceneShotType.LOOK_AT_POINT, dmx, dmy);
        drawChoice(gui, new int[]{x0 + tw * 2 + 12, 210, x1, 246}, "Пролёт камеры", sh.type == SceneShotType.FLY_POINT, dmx, dmy);

        // Быстрые кнопки захвата камеры и цели
        gui.btn(new int[]{x0, 260, x1, 296}, "Взять мою камеру (где стою и смотрю -> Пролёт)", gui.hit(dmx, dmy, new int[]{x0, 260, x1, 296}));
        gui.btn(new int[]{x0, 304, x1, 340}, "Взять цель под прицелом (NPC или блок -> Наезд)", gui.hit(dmx, dmy, new int[]{x0, 304, x1, 340}));

        drawNumRow(gui, x0, 356, x1, "Длительность кадра", String.format(Locale.ROOT, "%.1f с", sh.durationSeconds), dmx, dmy);
        drawNumRow(gui, x0, 404, x1, "Угол обзора (FOV)", Math.round(sh.fov) + "°", dmx, dmy);

        if (sh.type == SceneShotType.LOOK_AT_NPC) {
            gui.drawField(new int[]{x0, 474, x1 - 96, 508}, "sh_npc", "Цель NPC (профиль или имя)", sh.targetNpcId, gui.isFocused("sh_npc"));
            gui.btn(new int[]{x1 - 88, 474, x1, 508}, "Выбрать", gui.hit(dmx, dmy, new int[]{x1 - 88, 474, x1, 508}));
        } else if (sh.type == SceneShotType.LOOK_AT_POINT) {
            String pt = String.format(Locale.ROOT, "Точка цели: X=%.1f  Y=%.1f  Z=%.1f", sh.targetX, sh.targetY, sh.targetZ);
            gui.box(x0, 466, x1, 506, 0xFF101216, 0xFF282C36);
            gui.textMid(pt, x0 + 12, 486, 12.0F, 0xFFD2D8E0, 0.0F, false, x1 - x0 - 24);
        } else {
            String cam = String.format(Locale.ROOT, "Камера: X=%.1f Y=%.1f Z=%.1f | Yaw %.0f° Pitch %.0f°",
                    sh.camX, sh.camY, sh.camZ, sh.camYaw, sh.camPitch);
            gui.box(x0, 466, x1, 506, 0xFF101216, 0xFF282C36);
            gui.textMid(cam, x0 + 12, 486, 11.5F, 0xFFD2D8E0, 0.0F, false, x1 - x0 - 24);
        }

        gui.drawField(new int[]{x0, 534, x1, 568}, "sh_spk", "Имя говорящего (в субтитрах)", sh.speaker, gui.isFocused("sh_spk"));
        gui.drawMultiField(new int[]{x0, 596, x1, 748}, "Субтитр / реплика на этом кадре", sh.subtitle, gui.isFocused("sh_sub"));

        gui.drawField(new int[]{x0, 776, x1 - 96, 810}, "sh_snd", "Звук кадра (ID из sounds.json)", sh.soundId, gui.isFocused("sh_snd"));
        gui.btn(new int[]{x1 - 88, 776, x1, 810}, "Пресет", gui.hit(dmx, dmy, new int[]{x1 - 88, 776, x1, 810}));
    }

    private void drawChoice(GuiQuestEditor gui, int[] r, String label, boolean active, double dmx, double dmy) {
        boolean hov = gui.hit(dmx, dmy, r);
        gui.box(r[0], r[1], r[2], r[3], active ? 0xFFFFFFFF : (hov ? 0xFF282C34 : 0xFF1C1F26),
                active ? 0xFFFFFFFF : 0xFF343842);
        gui.textCenter(label, (r[0] + r[2]) / 2.0F, (r[1] + r[3]) / 2.0F - 7.5F, 12.0F,
                active ? 0xFF111111 : 0xFFE4E4E4, 0.1F, active, r[2] - r[0] - 8);
    }

    private void drawNumRow(GuiQuestEditor gui, int x0, int y0, int x1, String label, String val, double dmx, double dmy) {
        gui.textMid(label, x0, y0 + 18, 12.0F, 0xFF9AA1AE, 0.0F, false, x1 - x0 - 170);
        int cx = x1 - 166;
        gui.btn(new int[]{cx, y0, cx + 36, y0 + 36}, "-", gui.hit(dmx, dmy, new int[]{cx, y0, cx + 36, y0 + 36}));
        gui.box(cx + 42, y0, x1 - 42, y0 + 36, 0xFF101216, 0xFF2B2E36);
        gui.textCenter(val, (cx + 42 + x1 - 42) / 2.0F, y0 + 11, 12.5F, 0xFFFFFFFF, 0.0F, false, 78);
        gui.btn(new int[]{x1 - 36, y0, x1, y0 + 36}, "+", gui.hit(dmx, dmy, new int[]{x1 - 36, y0, x1, y0 + 36}));
    }

    public void mouseClicked(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy, int btn) {
        QuestDraftModel.DraftScene s = ensureValid(draft);

        // Контекстное меню по ПКМ в списке сцен
        if (btn == 1 && dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int shift = listScroll.pixels(LIST_ROW);
            int idx = (int) ((dy - (LIST_Y0 + 6) + shift) / LIST_ROW);
            if (idx >= 0 && idx < draft.scenes.size()) {
                QuestDraftModel.DraftScene target = draft.scenes.get(idx);
                selectedSceneId = target.id;
                List<EditorContextMenu.Item> items = Arrays.asList(
                        new EditorContextMenu.Item("Проиграть сцену", false, !target.shots.isEmpty(), () -> previewScene(gui, draft, target)),
                        new EditorContextMenu.Item("Дублировать сцену", false, true, () -> {
                            QuestDraftModel.DraftScene cp = QuestDraftModel.DraftScene.from(target.toCore());
                            cp.id = draft.uniqueSceneId(target.id + "_copy");
                            draft.scenes.add(cp);
                            selectedSceneId = cp.id;
                            draft.touch();
                        }),
                        new EditorContextMenu.Item("Удалить сцену", true, true, () -> {
                            draft.scenes.remove(target);
                            selectedSceneId = draft.scenes.isEmpty() ? "" : draft.scenes.get(0).id;
                            draft.touch();
                        })
                );
                gui.contextMenu.show(dx, dy, target.id, items);
            }
            return;
        }

        // Контекстное меню по ПКМ на карточке кадра
        if (btn == 1 && s != null && dx >= GX0 && dx < GX1 && dy >= GY0 + 50 && dy < GY1) {
            int hitIdx = hitShotCard(s, dx, dy);
            if (hitIdx >= 0) {
                selectedShotIdx = hitIdx;
                List<EditorContextMenu.Item> items = Arrays.asList(
                        new EditorContextMenu.Item("Редактировать кадр", false, true, () -> subTab = SubTab.SHOT),
                        new EditorContextMenu.Item("Дублировать кадр", false, true, () -> {
                            s.shots.add(hitIdx + 1, s.shots.get(hitIdx).copy());
                            selectedShotIdx = hitIdx + 1;
                            draft.touch();
                        }),
                        new EditorContextMenu.Item("Удалить кадр", true, true, () -> {
                            s.shots.remove(hitIdx);
                            selectedShotIdx = s.shots.isEmpty() ? -1 : Math.max(0, hitIdx - 1);
                            draft.touch();
                        })
                );
                gui.contextMenu.show(dx, dy, "Кадр " + (hitIdx + 1), items);
            } else {
                List<EditorContextMenu.Item> items = Arrays.asList(
                        new EditorContextMenu.Item("+ Добавить кадр", false, true, () -> addShot(gui, draft, s)),
                        new EditorContextMenu.Item("Проиграть сцену", false, !s.shots.isEmpty(), () -> previewScene(gui, draft, s))
                );
                gui.contextMenu.show(dx, dy, s.id, items);
            }
            return;
        }

        if (btn != 0) {
            return;
        }

        if (gui.hit(dx, dy, BTN_ADD_SCENE)) {
            QuestDraftModel.DraftScene ns = new QuestDraftModel.DraftScene();
            ns.id = draft.uniqueSceneId("scene_intro");
            ns.title = "Новая сцена";
            ns.mode = SceneMode.IN_DIALOG;
            addShot(gui, draft, ns);
            draft.scenes.add(ns);
            selectedSceneId = ns.id;
            selectedShotIdx = 0;
            subTab = SubTab.SCENE;
            draft.touch();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (gui.hit(dx, dy, BTN_DEL_SCENE) && s != null) {
            draft.scenes.remove(s);
            selectedSceneId = draft.scenes.isEmpty() ? "" : draft.scenes.get(0).id;
            draft.touch();
            UiSounds.play(ModSounds.ITEM_DROP);
            return;
        }

        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int shift = listScroll.pixels(LIST_ROW);
            int idx = (int) ((dy - (LIST_Y0 + 6) + shift) / LIST_ROW);
            if (idx >= 0 && idx < draft.scenes.size()) {
                selectedSceneId = draft.scenes.get(idx).id;
                selectedShotIdx = draft.scenes.get(idx).shots.isEmpty() ? -1 : 0;
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }

        if (gui.hit(dx, dy, STAB_SCENE)) { subTab = SubTab.SCENE; return; }
        if (gui.hit(dx, dy, STAB_SHOT)) { subTab = SubTab.SHOT; return; }

        if (s == null) {
            return;
        }

        if (gui.hit(dx, dy, BTN_ADD_SHOT)) { addShot(gui, draft, s); UiSounds.play(ModSounds.ITEM_MOVE); return; }
        if (gui.hit(dx, dy, BTN_DUP_SHOT) && selectedShotIdx >= 0 && selectedShotIdx < s.shots.size()) {
            s.shots.add(selectedShotIdx + 1, s.shots.get(selectedShotIdx).copy());
            selectedShotIdx++;
            draft.touch();
            return;
        }
        if (gui.hit(dx, dy, BTN_MOVE_L) && selectedShotIdx > 0) {
            QuestDraftModel.DraftShot cur = s.shots.remove(selectedShotIdx);
            s.shots.add(--selectedShotIdx, cur);
            draft.touch();
            return;
        }
        if (gui.hit(dx, dy, BTN_MOVE_R) && selectedShotIdx >= 0 && selectedShotIdx < s.shots.size() - 1) {
            QuestDraftModel.DraftShot cur = s.shots.remove(selectedShotIdx);
            s.shots.add(++selectedShotIdx, cur);
            draft.touch();
            return;
        }
        if (gui.hit(dx, dy, BTN_DEL_SHOT) && selectedShotIdx >= 0 && selectedShotIdx < s.shots.size()) {
            s.shots.remove(selectedShotIdx);
            selectedShotIdx = s.shots.isEmpty() ? -1 : Math.max(0, selectedShotIdx - 1);
            draft.touch();
            return;
        }
        if (gui.hit(dx, dy, BTN_PREVIEW) && !s.shots.isEmpty()) {
            previewScene(gui, draft, s);
            return;
        }

        // Клик по карточке кадра на таймлайне
        if (dx >= GX0 && dx < GX1 && dy >= GY0 + 50 && dy < GY1) {
            int hitIdx = hitShotCard(s, dx, dy);
            if (hitIdx >= 0) {
                selectedShotIdx = hitIdx;
                subTab = SubTab.SHOT;
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }

        // Клики по инспектору справа
        int x0 = IX0 + 16;
        int x1 = IX1 - 16;
        if (subTab == SubTab.SCENE) {
            if (gui.hit(dx, dy, new int[]{x0, 206, x1, 240})) {
                gui.focusField("sc_id", () -> s.id, v -> renameSceneId(draft, s, v), false, 48);
                return;
            }
            if (gui.hit(dx, dy, new int[]{x0, 270, x1, 304})) {
                gui.focusField("sc_title", () -> s.title, v -> { s.title = v; draft.touch(); }, false, 64);
                return;
            }
            int half = (x1 - x0 - 10) / 2;
            if (gui.hit(dx, dy, new int[]{x0, 344, x0 + half, 384})) { s.mode = SceneMode.IN_DIALOG; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{x0 + half + 10, 344, x1, 384})) { s.mode = SceneMode.FULLSCREEN; draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{x0, 402, x1, 442})) { s.letterbox = !s.letterbox; draft.touch(); return; }
            int cx = x1 - 166;
            if (gui.hit(dx, dy, new int[]{cx, 466, cx + 36, 502})) { s.fadeInSeconds = Math.max(0.0F, round1(s.fadeInSeconds - 0.1F)); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{x1 - 36, 466, x1, 502})) { s.fadeInSeconds = Math.min(SceneDefinition.MAX_FADE_SECONDS, round1(s.fadeInSeconds + 0.1F)); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{cx, 518, cx + 36, 554})) { s.fadeOutSeconds = Math.max(0.0F, round1(s.fadeOutSeconds - 0.1F)); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{x1 - 36, 518, x1, 554})) { s.fadeOutSeconds = Math.min(SceneDefinition.MAX_FADE_SECONDS, round1(s.fadeOutSeconds + 0.1F)); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{cx, 570, cx + 36, 606})) { s.returnBlendSeconds = Math.max(0.2F, round1(s.returnBlendSeconds - 0.1F)); draft.touch(); return; }
            if (gui.hit(dx, dy, new int[]{x1 - 36, 570, x1, 606})) { s.returnBlendSeconds = Math.min(2.5F, round1(s.returnBlendSeconds + 0.1F)); draft.touch(); }
            return;
        }

        if (selectedShotIdx < 0 || selectedShotIdx >= s.shots.size()) {
            if (gui.hit(dx, dy, new int[]{x0, 210, x1, 250})) {
                addShot(gui, draft, s);
            }
            return;
        }
        QuestDraftModel.DraftShot sh = s.shots.get(selectedShotIdx);
        int tw = (x1 - x0 - 12) / 3;
        if (gui.hit(dx, dy, new int[]{x0, 210, x0 + tw, 246})) { sh.type = SceneShotType.LOOK_AT_NPC; draft.touch(); return; }
        if (gui.hit(dx, dy, new int[]{x0 + tw + 6, 210, x0 + tw * 2 + 6, 246})) { sh.type = SceneShotType.LOOK_AT_POINT; draft.touch(); return; }
        if (gui.hit(dx, dy, new int[]{x0 + tw * 2 + 12, 210, x1, 246})) { sh.type = SceneShotType.FLY_POINT; draft.touch(); return; }

        if (gui.hit(dx, dy, new int[]{x0, 260, x1, 296})) {
            capturePlayerCamera(gui, draft, sh);
            return;
        }
        if (gui.hit(dx, dy, new int[]{x0, 304, x1, 340})) {
            captureLookedTarget(gui, draft, sh);
            return;
        }

        int cx = x1 - 166;
        if (gui.hit(dx, dy, new int[]{cx, 356, cx + 36, 392})) { sh.durationSeconds = Math.max(SceneShot.MIN_DURATION, round1((float) (sh.durationSeconds - 0.5))); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[]{x1 - 36, 356, x1, 392})) { sh.durationSeconds = Math.min(SceneShot.MAX_DURATION, round1((float) (sh.durationSeconds + 0.5))); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[]{cx, 404, cx + 36, 440})) { sh.fov = Math.max(SceneShot.MIN_FOV, sh.fov - 4.0F); draft.touch(); return; }
        if (gui.hit(dx, dy, new int[]{x1 - 36, 404, x1, 440})) { sh.fov = Math.min(SceneShot.MAX_FOV, sh.fov + 4.0F); draft.touch(); return; }

        if (sh.type == SceneShotType.LOOK_AT_NPC) {
            if (gui.hit(dx, dy, new int[]{x0, 474, x1 - 96, 508})) {
                gui.focusField("sh_npc", () -> sh.targetNpcId, v -> { sh.targetNpcId = v; draft.touch(); }, false, 64);
                return;
            }
            if (gui.hit(dx, dy, new int[]{x1 - 88, 474, x1, 508})) {
                gui.pickers.open(EditorPickers.Mode.NPC_TARGET, "Выберите NPC-цель", null, id -> { sh.targetNpcId = id; draft.touch(); });
                return;
            }
        }
        if (gui.hit(dx, dy, new int[]{x0, 534, x1, 568})) {
            gui.focusField("sh_spk", () -> sh.speaker, v -> { sh.speaker = v; draft.touch(); }, false, 64);
            return;
        }
        if (gui.hit(dx, dy, new int[]{x0, 596, x1, 748})) {
            gui.focusField("sh_sub", () -> sh.subtitle, v -> { sh.subtitle = v; draft.touch(); }, true, 240);
            return;
        }
        if (gui.hit(dx, dy, new int[]{x0, 776, x1 - 96, 810})) {
            gui.focusField("sh_snd", () -> sh.soundId, v -> { sh.soundId = v; draft.touch(); }, false, 128);
            return;
        }
        if (gui.hit(dx, dy, new int[]{x1 - 88, 776, x1, 810})) {
            int cur = -1;
            for (int i = 0; i < SHOT_SOUND_PRESETS.length; i++) {
                if (SHOT_SOUND_PRESETS[i].equals(sh.soundId)) {
                    cur = i;
                    break;
                }
            }
            sh.soundId = SHOT_SOUND_PRESETS[(cur + 1) % SHOT_SOUND_PRESETS.length];
            draft.touch();
        }
    }

    private void addShot(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftScene s) {
        QuestDraftModel.DraftShot sh = new QuestDraftModel.DraftShot();
        EntityPlayer p = gui.player();
        if (p != null) {
            sh.camX = p.posX;
            sh.camY = p.posY + p.getEyeHeight();
            sh.camZ = p.posZ;
            sh.camYaw = p.rotationYaw;
            sh.camPitch = p.rotationPitch;
            Vec3d look = p.getLookVec();
            sh.targetX = p.posX + look.x * 5.0;
            sh.targetY = p.posY + p.getEyeHeight() + look.y * 5.0;
            sh.targetZ = p.posZ + look.z * 5.0;
        }
        s.shots.add(sh);
        selectedShotIdx = s.shots.size() - 1;
        subTab = SubTab.SHOT;
        draft.touch();
    }

    private void capturePlayerCamera(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftShot sh) {
        EntityPlayer p = gui.player();
        if (p == null) {
            return;
        }
        sh.type = SceneShotType.FLY_POINT;
        sh.camX = p.posX;
        sh.camY = p.posY + p.getEyeHeight();
        sh.camZ = p.posZ;
        sh.camYaw = p.rotationYaw;
        sh.camPitch = p.rotationPitch;
        draft.touch();
        gui.showToast("Захвачена позиция и взгляд вашей камеры");
    }

    private void captureLookedTarget(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftShot sh) {
        EntityPlayer p = gui.player();
        if (p == null || p.world == null) {
            return;
        }
        double reach = 32.0;
        Vec3d start = p.getPositionEyes(1.0F);
        Vec3d look = p.getLook(1.0F);
        Vec3d end = start.addVector(look.x * reach, look.y * reach, look.z * reach);
        AxisAlignedBB box = p.getEntityBoundingBox().expand(look.x * reach, look.y * reach, look.z * reach).grow(1.5);
        List<Entity> npcs = p.world.getEntitiesInAABBexcluding(p, box, NpcTradeService::isCustomNpcEntity);
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : npcs) {
            if (e.getEntityBoundingBox().grow(0.4).calculateIntercept(start, end) != null) {
                double d = start.squareDistanceTo(e.getPositionVector());
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        if (best != null) {
            sh.type = SceneShotType.LOOK_AT_NPC;
            sh.targetNpcId = best.getName();
            sh.targetX = best.posX;
            sh.targetY = best.posY + best.getEyeHeight() * 0.85;
            sh.targetZ = best.posZ;
            draft.touch();
            gui.showToast("Захвачен NPC под прицелом: " + best.getName());
            return;
        }
        RayTraceResult hit = p.world.rayTraceBlocks(start, end, false, true, false);
        sh.type = SceneShotType.LOOK_AT_POINT;
        if (hit != null && hit.hitVec != null) {
            sh.targetX = hit.hitVec.x;
            sh.targetY = hit.hitVec.y;
            sh.targetZ = hit.hitVec.z;
        } else {
            sh.targetX = start.x + look.x * 8.0;
            sh.targetY = start.y + look.y * 8.0;
            sh.targetZ = start.z + look.z * 8.0;
        }
        draft.touch();
        gui.showToast(String.format(Locale.ROOT, "Захвачена точка: %.1f, %.1f, %.1f", sh.targetX, sh.targetY, sh.targetZ));
    }

    private void previewScene(GuiQuestEditor gui, QuestDraftModel draft, QuestDraftModel.DraftScene s) {
        if (s == null || s.shots.isEmpty()) {
            return;
        }
        SceneDefinition built = s.toCore();
        Minecraft.getMinecraft().displayGuiScreen(null);
        ModNetwork.CHANNEL.sendToServer(PacketSceneControl.previewPlay(built));
    }

    private void renameSceneId(QuestDraftModel draft, QuestDraftModel.DraftScene s, String raw) {
        String clean = raw == null ? "" : raw.trim();
        String old = s.id;
        s.id = clean;
        selectedSceneId = clean;
        if (!old.isEmpty() && !old.equals(clean)) {
            for (QuestDraftModel.DraftDialog d : draft.dialogs) {
                for (QuestDraftModel.DraftNode n : d.nodes) {
                    for (QuestDraftModel.DraftChoice c : n.choices) {
                        if (old.equals(c.effPlaySceneId)) {
                            c.effPlaySceneId = clean;
                        }
                    }
                }
            }
            for (QuestDraftModel.DraftQuest q : draft.quests) {
                for (QuestDraftModel.DraftStage st : q.stages) {
                    if (old.equals(st.onStartSceneId)) {
                        st.onStartSceneId = clean;
                    }
                }
            }
        }
        draft.touch();
    }

    private int hitShotCard(QuestDraftModel.DraftScene s, double dx, double dy) {
        int cols = 3, cardW = 304, cardH = 196, gapX = 28, gapY = 26;
        int startX = GX0 + 24, startY = GY0 + 68;
        int shiftY = timelineScroll.pixels(cardH + gapY);
        for (int i = 0; i < s.shots.size(); i++) {
            int row = i / cols, col = i % cols;
            int x0 = startX + col * (cardW + gapX);
            int y0 = startY + row * (cardH + gapY) - shiftY;
            if (dx >= x0 && dx < x0 + cardW && dy >= y0 && dy < y0 + cardH) {
                return i;
            }
        }
        return -1;
    }

    public void mouseWheel(QuestDraftModel draft, double dx, double dy, boolean up) {
        int delta = up ? -1 : 1;
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y1) {
            int visible = (LIST_Y1 - LIST_Y0) / LIST_ROW;
            listScroll.by(delta, Math.max(0, draft.scenes.size() - visible));
            return;
        }
        if (dx >= GX0 && dx < GX1 && dy >= GY0 && dy < GY1) {
            QuestDraftModel.DraftScene s = ensureValid(draft);
            if (s != null) {
                int rows = (s.shots.size() + 2) / 3;
                timelineScroll.by(delta, Math.max(0, rows - 3));
            }
        }
    }

    private static String shortSound(String id) {
        int c = id.indexOf(':');
        return c >= 0 ? id.substring(c + 1) : id;
    }

    private static float round1(float v) {
        return Math.round(v * 10.0F) / 10.0F;
    }
}
