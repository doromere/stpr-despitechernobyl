package ru.despitechernobyl.mc.client.hud;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationReadout;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Новые карточки и мини-иконки зон заражения (HUD v3 по макетам art/ui/new_zaraz.png,
 * new_himhazard.png, new_thermohazard.png, new_miniicons.png, new_miniicons_color.png):
 * - Большая карточка 273x64 выезжает справа НАД строкой статусов (растёт снизу вверх от y=740).
 * - Когда игрок вышел из зоны, но остаточная доза ещё держится, карточка уезжает и появляется
 *   компактная мини-иконка 36x36 с убывающей шкалой дозы внизу (рисуется в общей строке в StatusHud).
 */
public final class ZoneHudV2 {

    public static final int W = 273;
    public static final int H = 64;
    public static final int GAP = 12;
    /** Нижний край самой нижней карточки заражения на холсте 1920x1080 (из new_VIEW.png: y1=740). */
    public static final double STACK_BOTTOM_Y = 740.0;

    /** Данные большой карточки заражения (273x64). */
    public static final class Data {
        public String title = "";
        /** Уровень опасности 1 (белый), 2 (жёлтый), 3 (красный). */
        public int tier = 1;
        public String value = "";
        public String unit = "";
        /** Заполнение 4-секционной шкалы 0..1. */
        public double fill;
        /** Иконка заражения из textures/gui/hud_new/. */
        public ResourceLocation icon;
        /** Яркость мигания иконки 0..1 (на высоком уровне слегка пульсирует). */
        public double iconBrightness = 1.0;
    }

    /** Состояние свёрнутой мини-иконки заражения (для общей строки статусов слева от разделителя |). */
    public static final class MiniEntry {
        public final ResourceLocation icon;
        public final double doseFraction; // 0..1 накопленная доза (убывает со временем)
        public final int tier;            // 1 белый, 2 жёлтый, 3 красный
        public final double alpha;        // 0..1 плавный выезд SlidePanel

        public MiniEntry(ResourceLocation icon, double doseFraction, int tier, double alpha) {
            this.icon = icon;
            this.doseFraction = Math.max(0.0, Math.min(1.0, doseFraction));
            this.tier = tier;
            this.alpha = Math.max(0.0, Math.min(1.0, alpha));
        }
    }

    private static final Map<HazardType, MiniEntry> MINI_ENTRIES = new EnumMap<>(HazardType.class);

    private ZoneHudV2() {
    }

    /** Общий масштаб правого нижнего HUD (общая база со StatusHud для идеального выравнивания по правому краю). */
    public static double scale() {
        return ModConfig.ui.hudScale;
    }

    /** Переводит тон RadiationReadout (GREEN/YELLOW/RED) и дозу в уровень 1..3 (белый / жёлтый / красный). */
    public static int tierOf(RadiationReadout r, double intensityFill) {
        if (r == null) {
            return 1;
        }
        if (r.getTone() == RadiationReadout.Tone.RED || intensityFill >= 0.70) {
            return 3;
        }
        if (r.getTone() == RadiationReadout.Tone.YELLOW || intensityFill >= 0.35) {
            return 2;
        }
        return 1;
    }

    /** Уровень 1..3 строго по накопленной дозе (для мини-иконки вне зоны). */
    public static int tierFromDose(RadiationReadout r) {
        if (r == null) {
            return 1;
        }
        switch (r.getTone()) {
            case RED:
                return 3;
            case YELLOW:
                return 2;
            default:
                return 1;
        }
    }

    public static String tierLabel(int tier) {
        if (tier >= 3) {
            return I18n.format("ui.despitechernobyl.hazard.lvl3");
        }
        if (tier == 2) {
            return I18n.format("ui.despitechernobyl.hazard.lvl2");
        }
        return I18n.format("ui.despitechernobyl.hazard.lvl1");
    }

    /** Обновляет состояние свёрнутой мини-иконки для данного заражения (вызывается из Radiation/Toxic/Psi/ThermalHud). */
    public static void setMini(HazardType type, MiniEntry entry) {
        if (entry == null || entry.alpha <= 0.01) {
            MINI_ENTRIES.remove(type);
        } else {
            MINI_ENTRIES.put(type, entry);
        }
    }

    public static MiniEntry getMini(HazardType type) {
        return MINI_ENTRIES.get(type);
    }

    /** Рисует новую компактную карточку заражения 273x64 в текущем локальном пространстве (0,0 -> 273,64). */
    public static void drawCard(Data d, double alpha) {
        HudV3Draw.drawHazardCardFrame(alpha);

        int accent = HudV3Draw.hazardLevelColor(d.tier);

        // Вертикальная цветная полоска слева (x=14..16, y=13..51)
        Gui.drawRect(14, 13, 16, 51, HudV3Draw.withAlpha(accent, alpha));

        // Иконка заражения (20x20, x=24, y=14)
        if (d.icon != null) {
            HudV3Draw.drawIcon(d.icon, 24, 14, 20, 20, HudV3Draw.withAlpha(accent, alpha * d.iconBrightness));
        }

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();

        // Заголовок и подзаголовок уровня
        String tierStr = tierLabel(d.tier);
        bold.draw(d.title, 50, 11.5F, 12.5F, HudV3Draw.withAlpha(HudV3Draw.C_TEXT, alpha), 0.3F);
        regular.draw(tierStr, 50, 28.5F, 9.0F, HudV3Draw.withAlpha(accent, alpha), 0.3F);

        // Справа: число + единица с защитой от наложения на заголовок/подзаголовок (например «КРИТИЧЕСКОЕ» + «60.00 мЗв/ч»)
        float right = 258.0F;
        float leftLimit = Math.max(
                50.0F + bold.width(d.title, 12.5F, 0.3F),
                50.0F + regular.width(tierStr, 9.0F, 0.3F)) + 8.0F;
        float availW = Math.max(46.0F, right - leftLimit);

        float valSize = 18.0F;
        float unitSize = 9.5F;
        float unitW = d.unit.isEmpty() ? 0.0F : regular.width(d.unit, unitSize, 0.1F);
        float gap = unitW > 0.0F ? 3.5F : 0.0F;
        float valW = regular.width(d.value, valSize, 0.0F);
        if (valW + gap + unitW > availW) {
            float k = Math.max(0.68F, availW / (valW + gap + unitW));
            valSize *= k;
            unitSize = Math.max(8.0F, unitSize * k);
            unitW = d.unit.isEmpty() ? 0.0F : regular.width(d.unit, unitSize, 0.1F);
            valW = regular.width(d.value, valSize, 0.0F);
        }
        float baseline = 26.5F;
        float unitX = right - unitW;
        float valX = unitX - gap - valW;

        regular.draw(d.value, valX, baseline - regular.baselineOffset(valSize), valSize,
                HudV3Draw.withAlpha(HudV3Draw.C_TEXT, alpha), 0.0F);
        if (!d.unit.isEmpty()) {
            regular.draw(d.unit, unitX, baseline - regular.baselineOffset(unitSize), unitSize,
                    HudV3Draw.withAlpha(HudV3Draw.C_MUTED, alpha), 0.1F);
        }

        // Нижняя 4-секционная шкала (x=24..258, y=47..51)
        HudV3Draw.drawQuadBar(24, 47, 234, 4, d.fill, d.fill, 1.0, accent, accent, alpha);
    }

    /** Рисует мини-иконку заражения 36x36 (new_miniicons.png): иконка ровно по центру + тонкая шкала накопленной дозы внизу. */
    public static void drawMiniTile(float x, float y, MiniEntry entry) {
        HudV3Draw.drawTileFrame(x, y, 36.0F, entry.alpha);
        int col = HudV3Draw.hazardLevelColor(entry.tier);
        HudV3Draw.drawIcon(entry.icon, x + 10.0F, y + 7.5F, 16.0F, 16.0F, HudV3Draw.withAlpha(col, entry.alpha));
        int bx = Math.round(x) + 5;
        int by = Math.round(y) + 28;
        int bw = 26;
        Gui.drawRect(bx, by, bx + bw, by + 3, HudV3Draw.withAlpha(HudV3Draw.C_TRACK, entry.alpha));
        int fillW = Math.max(entry.doseFraction > 0.01 ? 1 : 0, (int) Math.round(bw * entry.doseFraction));
        if (fillW > 0) {
            Gui.drawRect(bx, by, bx + fillW, by + 3, HudV3Draw.withAlpha(col, entry.alpha));
        }
    }
}
