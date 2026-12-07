package ru.despitechernobyl.mc.client.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.bleeding.BleedingLevel;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.core.ui.TrailBar;
import ru.despitechernobyl.mc.client.bleeding.ClientBleedingState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.stamina.ClientStaminaState;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Новый правый нижний блок HUD v3 по авторским макетам (art/ui/new_VIEW.png, 1920x1080):
 * - Нижний ярус: плашка патронов (212x76, пока заглушка 30 /120, если нет оружия в руках).
 * - Средний ярус: панель здоровья и выносливости (273x116, 4-секционные полосы, крупные числа /100).
 * - Верхний ярус: строка статусов (еда, вода, вес, кровотечение — появляются по мере необходимости)
 *   + разделитель | + свёрнутые мини-иконки заражений с убывающей шкалой накопленной дозы.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class StatusHud {

    public static final int HEALTH_W = 273;
    public static final int HEALTH_H = 116;
    public static final int AMMO_W = 212;
    public static final int AMMO_H = 76;
    public static final int TILE_SIZE = 36;
    public static final int TILE_GAP = 8;
    public static final int BLOCK_GAP = 20;
    public static final int HAZARD_GAP = 24;

    private static final int HUNGRY_FOOD_LEVEL = 6;
    private static final int STARVING_FOOD_LEVEL = 2;
    private static final int STATUS_COUNT = 4; // 0=еда, 1=вода, 2=вес, 3=кровотечение
    private static final double FADE_PER_SECOND = 4.5;

    private static final HazardType[] MINI_ORDER = {
            HazardType.CHEMICAL, HazardType.RADIATION, HazardType.THERMAL, HazardType.PSIONIC
    };

    private static final TrailBar HEALTH_BAR = new TrailBar();
    private static final TrailBar STAMINA_BAR = new TrailBar();
    private static final double[] STATUS_FADE = new double[STATUS_COUNT];
    private static long lastNanos = -1L;

    private StatusHud() {
    }

    /** Панель в правом нижнем углу (по умолчанию) или в левом: настройка ui.statusHudSide. */
    public static boolean onRight() {
        return !"left".equalsIgnoreCase(ModConfig.ui.statusHudSide);
    }

    /** Нижняя Y-граница стека больших карточек заражений в дизайн-единицах кадра (ровно 740 на 1080p при scale=1). */
    public static double hazardStackBottomY(HudLayout.Frame hud) {
        double stackH = AMMO_H + BLOCK_GAP + HEALTH_H + BLOCK_GAP + TILE_SIZE + HAZARD_GAP;
        return hud.bottomY() - stackH;
    }

    private static boolean enabled(Minecraft mc) {
        return ModConfig.ui.showStatusHud && mc.player != null && mc.world != null && !mc.player.isSpectator();
    }

    /** Прячем ванильные сердечки, еду и броню и поднимаем чат, если панель стоит слева. */
    @SubscribeEvent
    public static void onPre(RenderGameOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!enabled(mc)) {
            return;
        }
        switch (event.getType()) {
            case HEALTH:
            case FOOD:
            case ARMOR:
            case HEALTHMOUNT:
                event.setCanceled(true);
                break;
            case CHAT:
                if (!onRight() && event instanceof RenderGameOverlayEvent.Chat) {
                    HudLayout.Frame hud = HudScreen.current(mc);
                    double lift = (AMMO_H + BLOCK_GAP + HEALTH_H + BLOCK_GAP + TILE_SIZE + hud.marginY) * hud.guiScale;
                    RenderGameOverlayEvent.Chat chat = (RenderGameOverlayEvent.Chat) event;
                    chat.setPosY(chat.getPosY() - (int) Math.round(lift));
                }
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0L ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (!enabled(mc)) {
            HEALTH_BAR.reset();
            STAMINA_BAR.reset();
            return;
        }
        EntityPlayerSP player = mc.player;
        float max = Math.max(1.0F, player.getMaxHealth());
        double healthShare = Math.max(0.0, Math.min(1.0, player.getHealth() / max));
        float capacity = ClientStaminaState.getCapacity();
        double staminaShare = Math.max(0.0, Math.min(1.0, ClientStaminaState.getValue() / capacity));

        // Уровни статусов: 0=нет, 1=лёгкий, 2=средний, 3=критический
        int[] severity = new int[STATUS_COUNT];
        int food = player.getFoodStats().getFoodLevel();
        severity[0] = food <= STARVING_FOOD_LEVEL ? 3 : (food <= HUNGRY_FOOD_LEVEL ? 2 : 0);
        severity[1] = 0; // жажды в игре ещё нет — скрыто
        Encumbrance.Level load = ClientInventoryState.get().encumbrance().getLevel();
        severity[2] = load == Encumbrance.Level.IMMOBILE ? 3 : (load == Encumbrance.Level.HEAVY ? 2 : 0);
        BleedingLevel bleedKind = ClientBleedingState.getKind();
        severity[3] = bleedKind == BleedingLevel.HEAVY ? 3 : (bleedKind == BleedingLevel.MEDIUM ? 2 : (bleedKind == BleedingLevel.LIGHT ? 1 : 0));

        if (!mc.isGamePaused()) {
            HEALTH_BAR.update(dt, healthShare);
            STAMINA_BAR.update(dt, staminaShare);
            for (int i = 0; i < STATUS_COUNT; i++) {
                double goal = severity[i] > 0 ? 1.0 : 0.0;
                STATUS_FADE[i] += Math.max(-FADE_PER_SECOND * dt, Math.min(FADE_PER_SECOND * dt, goal - STATUS_FADE[i]));
            }
        }
        if (HudVisibility.isHidden()) {
            return;
        }
        int health = (int) Math.ceil(healthShare * 100.0 - 1.0e-9);
        int stamina = (int) Math.round(ClientStaminaState.getValue() / capacity * 100.0);
        double lockedFrom = Math.max(0.0, Math.min(1.0, ClientStaminaState.getMax() / capacity));
        draw(mc, health, stamina, lockedFrom, ClientStaminaState.isExhausted(), severity);
    }

    private static void draw(Minecraft mc, int health, int stamina, double lockedFrom, boolean tired, int[] severity) {
        HudLayout.Frame hud = HudScreen.begin(mc);

        boolean right = onRight();
        double anchorX = right ? hud.rightX() : hud.leftX();
        double bottomY = hud.bottomY();

        // 1. Плашка патронов (самый низ: 212x76, выровнена по краю)
        double ammoX = right ? (anchorX - AMMO_W) : anchorX;
        double ammoY = bottomY - AMMO_H;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) ammoX, (float) ammoY, 0.0F);
        drawAmmoPanel();
        GlStateManager.popMatrix();

        // 2. Панель здоровья и выносливости (над патронами: 273x116)
        double hpX = right ? (anchorX - HEALTH_W) : anchorX;
        double hpY = ammoY - (BLOCK_GAP + HEALTH_H);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) hpX, (float) hpY, 0.0F);
        drawHealthStaminaPanel(health, stamina, lockedFrom, tired);
        GlStateManager.popMatrix();

        // 3. Строка статусов + разделитель | + свёрнутые мини-иконки заражений (над здоровьем: h=36)
        double rowY = hpY - (BLOCK_GAP + TILE_SIZE);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) anchorX, (float) rowY, 0.0F);
        drawStatusAndMiniRow(right, severity);
        GlStateManager.popMatrix();

        // 4. В режиме /dchud preview показываем демо-карточки заражений над строкой статусов (как в new_VIEW.png)
        if (HudPreviewState.isActive()) {
            drawPreviewHazardCards(hud, anchorX, right);
        }

        HudScreen.end();
    }

    private static void drawPreviewHazardCards(HudLayout.Frame hud, double anchorX, boolean right) {
        double cardW = ZoneHudV2.W;
        double cardH = ZoneHudV2.H;
        double step = ZoneHudV2.H + ZoneHudV2.GAP;
        double x = right ? (anchorX - cardW) : anchorX;
        double bottom = hazardStackBottomY(hud);

        // Нижняя карточка: ПСИ-ИЗЛУЧЕНИЕ (УР. 3 • КРИТИЧЕСКОЕ, 78 %)
        ZoneHudV2.Data psi = new ZoneHudV2.Data();
        psi.title = net.minecraft.client.resources.I18n.format("ui.despitechernobyl.hud.psi_title");
        psi.tier = 3;
        psi.value = "78";
        psi.unit = "%";
        psi.fill = 0.78;
        psi.icon = HudV3Draw.ICON_HAZARD_PSI;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) (bottom - cardH), 0.0F);
        ZoneHudV2.drawCard(psi, 1.0);
        GlStateManager.popMatrix();

        // Верхняя карточка: РАДИАЦИЯ (обычный preview: 0.48 мЗв/ч, crit: 60.00 мЗв/ч УР. 3 • КРИТИЧЕСКОЕ)
        boolean crit = HudPreviewState.isCriticalDemo();
        ZoneHudV2.Data rad = new ZoneHudV2.Data();
        rad.title = net.minecraft.client.resources.I18n.format("ui.despitechernobyl.hud.rad_title");
        rad.tier = crit ? 3 : 2;
        rad.value = crit ? "60.00" : "0.48";
        rad.unit = net.minecraft.client.resources.I18n.format("ui.despitechernobyl.rad.unit");
        rad.fill = crit ? 0.94 : 0.54;
        rad.icon = HudV3Draw.ICON_HAZARD_RAD;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) (bottom - cardH - step), 0.0F);
        ZoneHudV2.drawCard(rad, 1.0);
        GlStateManager.popMatrix();
    }

    /** Панель здоровья и выносливости 273x116 (точно по new_stamina_health.png). */
    private static void drawHealthStaminaPanel(int health, int stamina, double lockedFrom, boolean tired) {
        HudV3Draw.drawStaminaHealthFrame(1.0);
        UiFont regular = UiFont.regular();

        boolean preview = HudPreviewState.isActive();
        int shownHp = preview ? 84 : health;
        double shownHpFill = preview ? 0.84 : HEALTH_BAR.getValue();
        double shownHpTrail = preview ? 0.84 : HEALTH_BAR.getTrail();
        int shownSt = preview ? 67 : stamina;
        double shownStFill = preview ? 0.67 : STAMINA_BAR.getValue();

        // Верхняя секция: здоровье
        Gui.drawRect(16, 18, 18, 49, 0xFF949494);
        HudV3Draw.drawIcon(HudV3Draw.ICON_HEART, 26, 17, 22, 22, 0xFFB0B0B0);
        drawFractionValue(regular, String.valueOf(shownHp), "/100", 256.0F, 36.0F, HudV3Draw.C_TEXT);
        HudV3Draw.drawQuadBar(28, 45, 228, 4, shownHpFill, shownHpTrail, 1.0,
                HudV3Draw.C_HEALTH, HudV3Draw.C_HEALTH_TRAIL, 1.0);

        // Нижняя секция: выносливость
        Gui.drawRect(16, 66, 18, 97, 0xFF6A6A6A);
        HudV3Draw.drawIcon(HudV3Draw.ICON_BOLT, 26, 65, 22, 22, 0xFF9A9A9A);
        int stCol = (!preview && tired) ? HudV3Draw.C_STAMINA_TIRED : HudV3Draw.C_STAMINA;
        drawFractionValue(regular, String.valueOf(shownSt), "/100", 256.0F, 84.0F, 0xFFB5B5B5);
        HudV3Draw.drawQuadBar(28, 93, 228, 4, shownStFill, shownStFill, preview ? 1.0 : lockedFrom,
                stCol, stCol, 1.0);
    }

    /** Панель патронов 212x76 (точно по new_amuniton.png; при отсутствии оружия — заглушка 30 /120). */
    private static void drawAmmoPanel() {
        HudV3Draw.drawAmmoFrame(1.0);
        ru.despitechernobyl.mc.client.weapon.WeaponHandler.Instance weapon = ru.despitechernobyl.mc.client.weapon.WeaponHandler.drawn();
        int ammoNow = weapon == null ? 30 : weapon.animator.getAmmo();
        int ammoReserve = weapon == null ? 120 : weapon.animator.getCapacity() * 4;

        UiFont regular = UiFont.regular();
        String nowStr = String.valueOf(ammoNow);
        String resStr = "/" + ammoReserve;
        float valSize = 26.0F;
        float subSize = 11.5F;
        float baseline = 48.0F;
        float valCol = ammoNow == 0 ? 1.0F : 0.0F;
        int mainColor = valCol > 0.5F ? HudV3Draw.C_HEALTH : HudV3Draw.C_TEXT;

        float valX = 22.0F;
        regular.draw(nowStr, valX, baseline - regular.baselineOffset(valSize), valSize, mainColor, 0.0F);
        float resX = valX + regular.width(nowStr, valSize, 0.0F) + 6.0F;
        regular.draw(resStr, resX, baseline - regular.baselineOffset(subSize), subSize, HudV3Draw.C_MUTED, 0.2F);

        // Вертикальный разделитель по центру (x=109, y=26..50)
        Gui.drawRect(109, 26, 110, 50, 0xFF6E6E6E);

        // Иконки режима огня (одиночный тусклый, очередь яркая с подчёркиванием)
        HudV3Draw.drawIcon(HudV3Draw.ICON_FIRE_SINGLE, 132, 29, 18, 18, 0xFF7A7A7A);
        HudV3Draw.drawIcon(HudV3Draw.ICON_FIRE_AUTO, 163, 24, 28, 28, HudV3Draw.C_TEXT);
    }

    /**
     * Общая строка статусов и мини-иконок заражений (y=764..800 на 1080p):
     * [мини-иконки заражений]  |  [еда, вода, вес, кровотечение]
     */
    private static void drawStatusAndMiniRow(boolean alignRight, int[] severity) {
        boolean preview = HudPreviewState.isActive();
        ResourceLocation[] statusIcons = {
                HudV3Draw.ICON_FOOD, HudV3Draw.ICON_WATER, HudV3Draw.ICON_WEIGHT, HudV3Draw.ICON_BLEED
        };
        List<Integer> activeStatuses = new ArrayList<>();
        if (preview) {
            for (int i = 0; i < STATUS_COUNT; i++) {
                activeStatuses.add(i);
            }
        } else {
            for (int i = 0; i < STATUS_COUNT; i++) {
                if (STATUS_FADE[i] > 0.01) {
                    activeStatuses.add(i);
                }
            }
        }
        List<ZoneHudV2.MiniEntry> activeMinis = new ArrayList<>();
        if (preview) {
            activeMinis.add(new ZoneHudV2.MiniEntry(HudV3Draw.ICON_HAZARD_CHEM, 0.22, 1, 1.0));
            activeMinis.add(new ZoneHudV2.MiniEntry(HudV3Draw.ICON_HAZARD_THERM, 0.58, 2, 1.0));
        } else {
            for (HazardType type : MINI_ORDER) {
                ZoneHudV2.MiniEntry m = ZoneHudV2.getMini(type);
                if (m != null && m.alpha > 0.01) {
                    activeMinis.add(m);
                }
            }
        }
        if (activeStatuses.isEmpty() && activeMinis.isEmpty()) {
            return;
        }

        int statusCount = activeStatuses.size();
        int miniCount = activeMinis.size();
        int statusW = statusCount > 0 ? statusCount * TILE_SIZE + (statusCount - 1) * TILE_GAP : 0;
        int miniW = miniCount > 0 ? miniCount * TILE_SIZE + (miniCount - 1) * TILE_GAP : 0;
        boolean drawDivider = statusCount > 0;
        int divGapRight = drawDivider ? 12 : 0;
        int divGapLeft = (drawDivider && miniCount > 0) ? 12 : 0;
        int divW = drawDivider ? 1 : 0;

        float statusStartX;
        float divX;
        float miniStartX;
        if (alignRight) {
            // Прижато к x=0 (anchorX справа)
            statusStartX = -statusW;
            divX = statusStartX - divGapRight - divW;
            miniStartX = (drawDivider ? divX - divGapLeft : 0.0F) - miniW;
        } else {
            miniStartX = 0.0F;
            divX = miniStartX + miniW + divGapLeft;
            statusStartX = divX + divW + divGapRight;
        }

        // 1. Мини-иконки заражений (слева от разделителя)
        for (int i = 0; i < miniCount; i++) {
            float tx = miniStartX + i * (TILE_SIZE + TILE_GAP);
            ZoneHudV2.drawMiniTile(tx, 0.0F, activeMinis.get(i));
        }

        // 2. Вертикальный разделитель | (1x24, как new_razdel_status.png)
        if (drawDivider) {
            double maxAlpha = preview ? 1.0 : 0.0;
            if (!preview) {
                for (int idx : activeStatuses) {
                    maxAlpha = Math.max(maxAlpha, STATUS_FADE[idx]);
                }
            }
            int dx = Math.round(divX);
            Gui.drawRect(dx, 6, dx + 1, 30, HudV3Draw.withAlpha(0xFF707070, maxAlpha));
        }

        // 3. Плитки статусов (справа: еда, вода, вес, кровотечение)
        double nowSec = System.nanoTime() / 1.0e9;
        int[] previewColors = {HudV3Draw.C_STATUS_GREEN, HudV3Draw.C_STATUS_WHITE, HudV3Draw.C_STATUS_YELLOW, HudV3Draw.C_STATUS_RED};
        for (int i = 0; i < statusCount; i++) {
            int idx = activeStatuses.get(i);
            float tx = statusStartX + i * (TILE_SIZE + TILE_GAP);
            double alpha = preview ? 1.0 : STATUS_FADE[idx];
            HudV3Draw.drawTileFrame(tx, 0.0F, TILE_SIZE, alpha);
            int iconCol = preview ? previewColors[idx] : statusColor(idx, severity[idx]);
            double pulse = (!preview && idx == 3 && severity[idx] >= 3) ? (0.72 + 0.28 * Math.sin(nowSec * 6.0)) : 1.0;
            HudV3Draw.drawIcon(statusIcons[idx], tx + 8.0F, 8.0F, 20.0F, 20.0F,
                    HudV3Draw.withAlpha(iconCol, alpha * pulse));
        }
    }

    private static int statusColor(int idx, int sev) {
        // Кровотечение: слабое (1) — зелёный/жёлтый -> жёлтый; среднее (2) — жёлтый/оранжевый; сильное (3) — красный
        if (idx == 3) {
            if (sev >= 3) {
                return HudV3Draw.C_STATUS_RED;
            }
            if (sev == 2) {
                return HudV3Draw.C_STATUS_YELLOW;
            }
            return HudV3Draw.C_STATUS_GREEN;
        }
        // Еда, вода, вес: лёгкое — зелёный, среднее — жёлтый, критическое — красный
        if (sev >= 3) {
            return HudV3Draw.C_STATUS_RED;
        }
        if (sev == 2) {
            return HudV3Draw.C_STATUS_YELLOW;
        }
        return HudV3Draw.C_STATUS_GREEN;
    }

    private static void drawFractionValue(UiFont font, String num, String denom, float right, float baseline, int numColor) {
        float valSize = 22.0F;
        float subSize = 10.5F;
        float subW = font.width(denom, subSize, 0.2F);
        float numW = font.width(num, valSize, 0.0F);
        float subX = right - subW;
        float numX = subX - 5.0F - numW;
        font.draw(num, numX, baseline - font.baselineOffset(valSize), valSize, numColor, 0.0F);
        font.draw(denom, subX, baseline - font.baselineOffset(subSize), subSize, HudV3Draw.C_MUTED, 0.2F);
    }
}
