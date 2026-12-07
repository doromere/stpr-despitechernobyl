package ru.despitechernobyl.mc.client.quest;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.ObjectiveType;
import ru.despitechernobyl.core.quest.QuestCategory;
import ru.despitechernobyl.core.quest.QuestConstraints;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.core.quest.QuestStage;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.client.hud.HudScreen;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.ui.UiFont;

/**
 * Новый минималистичный трекер отслеживаемого квеста HUD v3 (art/ui/new_quest.png + new_VIEW.png):
 * левый верхний угол (x=48, y=22 на 1920x1080), вертикальная акцентная полоска, заголовок заглавными,
 * выполненные цели зачёркнуты серым, активная цель с жёлтым квадратом и дистанцией в метрах, будущий этап с полым квадратом.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class QuestTrackerHud {

    private static final double TOP_Y = 22.0;
    private static final float MAX_W = 340.0F;
    private static final float ROW_STEP = 19.0F;

    private static final int C_ACCENT_MAIN = 0xFFD8A838;
    private static final int C_ACCENT_SIDE = 0xFFEAEAEA;
    private static final int C_ACTIVE_TEXT = 0xFFEAEAEA;
    private static final int C_DONE_TEXT = 0xFF7D7D7D;
    private static final int C_FUTURE_TEXT = 0xFF8C8C8C;
    private static final int C_SHADOW = 0x88000000;

    private QuestTrackerHud() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (HudVisibility.isHidden()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        boolean preview = ru.despitechernobyl.mc.client.hud.HudPreviewState.isActive();
        if (!preview && !ClientQuestState.isTrackerVisible()) {
            return;
        }
        QuestDefinition def = preview ? null : ClientQuestState.getTrackedDefinition();
        QuestProgress prog = preview ? null : ClientQuestState.getTrackedProgress();
        if (!preview && (def == null || prog == null)) {
            return;
        }
        int stageIdx = preview ? 0 : prog.getStageIndex();
        QuestStage stage = preview ? null : def.getStage(stageIdx);
        if (!preview && stage == null) {
            return;
        }

        HudLayout.Frame hud = HudScreen.begin(mc);
        GlStateManager.translate((float) hud.leftX(), (float) hud.topY(TOP_Y), 0.0F);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        if (preview) {
            Gui.drawRect(0, 0, 2, 14, C_ACCENT_MAIN);
            drawShadowFit(bold, "В ПОИСКАХ СИГНАЛА", 10.0F, 0.0F, 13.0F, MAX_W, HudV3Draw.C_TEXT, 0.4F);
            drawObjectiveRow(regular, "Добраться до старой вышки", "", true, false, 24.0F, C_ACCENT_MAIN);
            drawObjectiveRow(regular, "Проверить ретранслятор", "180 м", false, true, 24.0F + ROW_STEP, C_ACCENT_MAIN);
            drawObjectiveRow(regular, "Вернуться на «Перепутье»", "", false, false, 24.0F + ROW_STEP * 2.0F, C_ACCENT_MAIN);
            HudScreen.end();
            return;
        }

        PlayerInventory inv = ClientInventoryState.get();
        List<QuestObjective> objs = stage.getObjectives();
        QuestConstraints c = def.effectiveConstraints(stageIdx);
        long nowSec = System.currentTimeMillis() / 1000L;
        boolean hasTimer = prog.getStageDeadlineEpochSec() > 0L;

        int accentColor = def.getCategory() == QuestCategory.MAIN ? C_ACCENT_MAIN : C_ACCENT_SIDE;

        // 1. Заголовок квеста: вертикальная палочка 2x14 + текст заглавными
        Gui.drawRect(0, 0, 2, 14, accentColor);
        String header = def.getTitle().toUpperCase(Locale.ROOT);
        drawShadowFit(bold, header, 10.0F, 0.0F, 13.0F, MAX_W, HudV3Draw.C_TEXT, 0.4F);

        float ty = 24.0F;

        // 2. Предыдущий пройденный этап (показываем как выполненную зачёркнутую строку, как в new_quest.png)
        if (stageIdx > 0) {
            QuestStage prev = def.getStage(stageIdx - 1);
            if (prev != null && !prev.getTitle().isEmpty()) {
                drawObjectiveRow(regular, prev.getTitle(), "", true, false, ty, accentColor);
                ty += ROW_STEP;
            }
        }

        // 3. Цели текущего этапа
        for (int i = 0; i < objs.size(); i++) {
            QuestObjective o = objs.get(i);
            boolean done = QuestEngine.isObjectiveSatisfied(o, prog, i, inv);
            String text = formatObjectiveText(o, prog, i, inv);
            String dist = "";
            if (!done && !o.isHidden()) {
                AreaPoint pt = ClientQuestState.resolveArea(def.getId(), stageIdx, i, o);
                if (pt != null && pt.getDimension() == player.dimension) {
                    double dx = pt.getX() - player.posX;
                    double dz = pt.getZ() - player.posZ;
                    long meters = Math.round(Math.sqrt(dx * dx + dz * dz));
                    dist = meters + " м";
                }
            }
            drawObjectiveRow(regular, text, dist, done, !done, ty, accentColor);
            ty += ROW_STEP;
        }

        // 4. Следующий этап (если есть) — как будущая неактивная цель с полым квадратиком
        if (stageIdx + 1 < def.getStages().size()) {
            QuestStage next = def.getStage(stageIdx + 1);
            if (next != null && !next.getTitle().isEmpty()) {
                drawObjectiveRow(regular, next.getTitle(), "", false, false, ty, accentColor);
                ty += ROW_STEP;
            }
        }

        // 5. Ограничения (таймер / ночь), если есть
        if (hasTimer) {
            long rem = Math.max(0L, prog.getStageDeadlineEpochSec() - nowSec);
            drawShadowFit(bold, "Осталось: " + formatSeconds(rem), 10.0F, ty, 11.0F, MAX_W, HudV3Draw.C_LVL_3, 0.2F);
            ty += 17.0F;
        }
        if (c.isNightOnly()) {
            drawShadowFit(regular, "Условие: только ночью", 10.0F, ty, 10.5F, MAX_W, C_FUTURE_TEXT, 0.1F);
        }

        HudScreen.end();
    }

    private static void drawObjectiveRow(UiFont font, String text, String distText,
                                         boolean done, boolean active, float y, int accentColor) {
        int sqX = 10;
        int sqY = Math.round(y) + 3;
        int sqS = 5;
        if (done) {
            Gui.drawRect(sqX, sqY, sqX + sqS, sqY + sqS, C_DONE_TEXT);
        } else if (active) {
            Gui.drawRect(sqX, sqY, sqX + sqS, sqY + sqS, accentColor);
        } else {
            // Полый квадратик для будущей цели
            Gui.drawRect(sqX, sqY, sqX + sqS, sqY + 1, C_FUTURE_TEXT);
            Gui.drawRect(sqX, sqY + sqS - 1, sqX + sqS, sqY + sqS, C_FUTURE_TEXT);
            Gui.drawRect(sqX, sqY, sqX + 1, sqY + sqS, C_FUTURE_TEXT);
            Gui.drawRect(sqX + sqS - 1, sqY, sqX + sqS, sqY + sqS, C_FUTURE_TEXT);
        }

        float textX = 22.0F;
        float size = 11.5F;
        float distW = distText.isEmpty() ? 0.0F : (font.width(distText, size, 0.0F) + 10.0F);
        float maxTextW = MAX_W - 22.0F - distW;
        int col = done ? C_DONE_TEXT : (active ? C_ACTIVE_TEXT : C_FUTURE_TEXT);
        String fitted = fitText(font, text, size, maxTextW);
        drawShadowFit(font, fitted, textX, y, size, maxTextW + 4.0F, col, 0.0F);
        float actualW = font.width(fitted, size, 0.0F);

        if (done && actualW > 2.0F) {
            int sy = Math.round(y + size * 0.52F);
            Gui.drawRect(Math.round(textX), sy, Math.round(textX + actualW), sy + 1, C_DONE_TEXT);
        }
        if (!distText.isEmpty()) {
            drawShadowFit(font, distText, textX + actualW + 10.0F, y, size, distW + 10.0F, accentColor, 0.0F);
        }
    }

    private static String formatObjectiveText(QuestObjective o, QuestProgress prog, int objIdx, PlayerInventory inv) {
        String base = o.getDescription().isEmpty() ? o.getTargetId() : o.getDescription();
        if (o.getType() == ObjectiveType.MEASURE_ANOMALY) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            String extra = cur + "/" + o.getRequiredCount() + "с";
            if (o.isRequireBolt()) {
                extra += prog.getFlag(objIdx) ? " · болт ок" : " · болт!";
            }
            return base + " (" + extra + ")";
        }
        if (o.getRequiredCount() > 1 || o.getType() == ObjectiveType.COLLECT_ITEM
                || o.getType() == ObjectiveType.CRAFT_ITEM
                || o.getType() == ObjectiveType.KILL_ENTITY
                || o.getType() == ObjectiveType.STUDY_ARTIFACT) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            return base + " (" + cur + "/" + o.getRequiredCount() + ")";
        }
        return base;
    }

    private static String formatSeconds(long totalSec) {
        long m = totalSec / 60L;
        long s = totalSec % 60L;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    private static String fitText(UiFont font, String s, float size, float maxW) {
        if (s == null || s.isEmpty() || font.width(s, size, 0.0F) <= maxW) {
            return s == null ? "" : s;
        }
        String t = s;
        while (t.length() > 1 && font.width(t + "…", size, 0.0F) > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }

    private static void drawShadowFit(UiFont font, String s, float x, float y, float size, float maxW, int color, float spacing) {
        String fitted = fitText(font, s, size, maxW);
        font.draw(fitted, x + 1.0F, y + 1.0F, size, C_SHADOW, spacing);
        font.draw(fitted, x, y, size, color, spacing);
    }
}
