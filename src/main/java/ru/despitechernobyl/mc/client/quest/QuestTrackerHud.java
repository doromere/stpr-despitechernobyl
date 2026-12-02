package ru.despitechernobyl.mc.client.quest;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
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
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.ui.UiFont;

/**
 * Компактный трекер отслеживаемого задания в правом верхнем углу HUD.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class QuestTrackerHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int BOX_X1 = 1884;
    private static final int BOX_W = 420;
    private static final int BOX_X0 = BOX_X1 - BOX_W;
    private static final int BOX_Y0 = 36;

    private static final int C_BG = 0xCC181818;
    private static final int C_BORDER = 0x99343434;
    private static final int C_TEXT = 0xFFEAEAEA;
    private static final int C_DIM = 0xFF8C8C8C;
    private static final int C_DONE = 0xFF7FB77E;

    private QuestTrackerHud() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (!ClientQuestState.isTrackerVisible() || HudVisibility.isHidden()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.currentScreen != null) {
            return;
        }
        QuestDefinition def = ClientQuestState.getTrackedDefinition();
        QuestProgress prog = ClientQuestState.getTrackedProgress();
        if (def == null || prog == null) {
            return;
        }
        QuestStage stage = def.getStage(prog.getStageIndex());
        if (stage == null) {
            return;
        }

        ScaledResolution res = new ScaledResolution(mc);
        int sf = res.getScaleFactor();
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        double offX = (res.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (res.getScaledHeight_double() - CANVAS_H * cs) / 2.0;

        PlayerInventory inv = ClientInventoryState.get();
        List<QuestObjective> objs = stage.getObjectives();
        QuestConstraints c = def.effectiveConstraints(prog.getStageIndex());
        long nowSec = System.currentTimeMillis() / 1000L;
        boolean hasTimer = prog.getStageDeadlineEpochSec() > 0L;
        int linesH = 54 + objs.size() * 26 + (hasTimer ? 22 : 0) + (c.isNightOnly() ? 20 : 0) + 22;

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        int y1 = BOX_Y0 + linesH;
        Gui.drawRect(BOX_X0, BOX_Y0, BOX_X1, y1, C_BORDER);
        Gui.drawRect(BOX_X0 + 1, BOX_Y0 + 1, BOX_X1 - 1, y1 - 1, C_BG);
        int accentColor = def.getCategory() == QuestCategory.MAIN ? 0xFFE8B84A : 0xFFEAEAEA;
        Gui.drawRect(BOX_X0, BOX_Y0, BOX_X0 + 3, y1, accentColor);

        float tx = BOX_X0 + 14;
        float ty = BOX_Y0 + 10;
        UiFont.bold().draw(def.getCategory().getLabel(), tx, ty, 11.5F, accentColor, 0.4F);
        UiFont.regular().draw("J", BOX_X1 - 24, ty, 11.5F, C_DIM, 0.0F);
        ty += 16;
        drawFit(UiFont.bold(), def.getTitle(), tx, ty, 15.0F, BOX_W - 26, accentColor);
        ty += 22;

        for (int i = 0; i < objs.size(); i++) {
            QuestObjective o = objs.get(i);
            boolean done = QuestEngine.isObjectiveSatisfied(o, prog, i, inv);
            String line = formatObjectiveShort(def.getId(), prog.getStageIndex(), i, o, prog, inv, done);
            drawFit(UiFont.regular(), line, tx, ty, 12.5F, BOX_W - 26, done ? C_DONE : C_TEXT);
            ty += 26;
        }

        if (c.isNightOnly()) {
            drawFit(UiFont.regular(), "Условие: только ночью", tx, ty, 11.5F, BOX_W - 26, C_DIM);
            ty += 20;
        }
        if (hasTimer) {
            long rem = Math.max(0L, prog.getStageDeadlineEpochSec() - nowSec);
            drawFit(UiFont.bold(), "Осталось: " + formatSeconds(rem), tx, ty, 12.0F, BOX_W - 26, 0xFFE5645A);
            ty += 22;
        }
        drawFit(UiFont.regular(), stage.getTitle(), tx, ty, 11.0F, BOX_W - 26, C_DIM);

        GlStateManager.popMatrix();
    }

    private static String formatObjectiveShort(String questId, int stageIdx, int objIdx,
                                               QuestObjective o, QuestProgress prog,
                                               PlayerInventory inv, boolean done) {
        String mark = done ? "[+] " : "[-] ";
        String base = o.getDescription().isEmpty() ? o.getTargetId() : o.getDescription();
        if (o.getType() == ObjectiveType.MEASURE_ANOMALY) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            String extra = cur + "/" + o.getRequiredCount() + "с";
            if (o.isRequireBolt()) {
                extra += prog.getFlag(objIdx) ? " · болт ок" : " · болт!";
            }
            return mark + base + " (" + extra + ")";
        }
        if (o.getType() == ObjectiveType.VISIT_AREA) {
            if (!o.isHidden()) {
                AreaPoint pt = ClientQuestState.resolveArea(questId, stageIdx, objIdx, o);
                if (pt != null && !done) {
                    return mark + base + " (" + Math.round(pt.getX()) + ", " + Math.round(pt.getZ()) + ")";
                }
            }
            return mark + base;
        }
        if (o.getRequiredCount() > 1 || o.getType() == ObjectiveType.COLLECT_ITEM
                || o.getType() == ObjectiveType.CRAFT_ITEM
                || o.getType() == ObjectiveType.KILL_ENTITY
                || o.getType() == ObjectiveType.STUDY_ARTIFACT) {
            int cur = QuestEngine.objectiveCurrentCount(o, prog, objIdx, inv);
            return mark + base + " (" + cur + "/" + o.getRequiredCount() + ")";
        }
        return mark + base;
    }

    private static String formatSeconds(long totalSec) {
        long m = totalSec / 60L;
        long s = totalSec % 60L;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    private static void drawFit(UiFont font, String s, float x, float y, float size, float maxW, int color) {
        float w = font.width(s, size, 0.0F);
        float sz = w > maxW ? Math.max(size * 0.65F, size * maxW / w) : size;
        font.draw(s, x, y, sz, color, 0.0F);
    }
}
