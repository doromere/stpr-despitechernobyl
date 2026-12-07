package ru.despitechernobyl.core.ui;

/**
 * Расчёт адаптивного масштаба и реальных координат HUD v3 под любое разрешение и соотношение сторон
 * (720p, 1080p, 1440p, 4K, 16:10, 21:9, 4:3, оконный режим) с учётом пользовательского множителя.
 * <p>
 * Базовый дизайн-макет: 1920×1080 (при 1920×1080 и {@code userScale = 1.0} даёт ровно 1920×1080 и отступы 48 px).
 * В отличие от фиксированного холста с полями (letterboxing), возвращает реальные размеры экрана
 * в дизайн-единицах HUD, благодаря чему угловые виджеты (миникарта, статус, быстрые слоты,
 * трекер квестов, компас) всегда прижаты к настоящим краям экрана на любом мониторе.
 */
public final class HudLayout {

    public static final double DESIGN_W = 1920.0;
    public static final double DESIGN_H = 1080.0;
    public static final double BASE_MARGIN = 48.0;
    public static final double MIN_MARGIN = 20.0;

    /** Минимальное виртуальное поле для авто-масштаба (при userScale=1.0 виджеты гарантированно не наложатся). */
    public static final double AUTO_MIN_VIRTUAL_W = 1280.0;
    public static final double AUTO_MIN_VIRTUAL_H = 760.0;

    /** Жёсткий предел даже при максимальном ручном увеличении /dchud, чтобы HUD не уехал за экран. */
    public static final double HARD_MIN_VIRTUAL_W = 960.0;
    public static final double HARD_MIN_VIRTUAL_H = 540.0;

    public static final double MIN_USER_SCALE = 0.5;
    public static final double MAX_USER_SCALE = 2.5;

    /** Доля мягкого подъёма читаемости на экранах ниже 1080p (0 = чистая линейность, 1 = квадратный корень). */
    private static final double SMALL_SCREEN_LIFT = 0.45;

    private HudLayout() {
    }

    /**
     * Неизменяемый кадр разметки HUD в дизайн-единицах для текущего окна.
     * Все виджеты масштабируют матрицу ровно на {@link #guiScale} без смещения (offX=0, offY=0)
     * и работают в координатах {@code [0..width] × [0..height]}.
     */
    public static final class Frame {
        /** Реальная ширина экрана в дизайн-единицах HUD (1920 на 1080p при scale=1, шире на 21:9). */
        public final double width;
        /** Реальная высота экрана в дизайн-единицах HUD (1080 на 1080p при scale=1, выше на 16:10). */
        public final double height;
        /** Сколько физических пикселей экрана приходится на 1 дизайн-единицу HUD. */
        public final double pixelScale;
        /** Множитель для GUI-пространства движка ({@code pixelScale / guiScaleFactor}). */
        public final double guiScale;
        /** Горизонтальный безопасный отступ от краёв экрана в дизайн-единицах (48 на 1080p). */
        public final double marginX;
        /** Вертикальный безопасный отступ от нижнего края экрана в дизайн-единицах (48 на 1080p). */
        public final double marginY;
        /** Было ли срабатывание защитного ограничения масштаба от наложения угловых панелей. */
        public final boolean clamped;

        public Frame(double width, double height, double pixelScale, double guiScale,
                     double marginX, double marginY, boolean clamped) {
            this.width = width;
            this.height = height;
            this.pixelScale = pixelScale;
            this.guiScale = guiScale;
            this.marginX = marginX;
            this.marginY = marginY;
            this.clamped = clamped;
        }

        public double leftX() {
            return marginX;
        }

        public double rightX() {
            return width - marginX;
        }

        public double centerX() {
            return width * 0.5;
        }

        public double bottomY() {
            return height - marginY;
        }

        /** Верхний отступ, пропорциональный {@link #marginY} (на 1080p точно равен {@code designTopY}). */
        public double topY(double designTopY) {
            return designTopY * (marginY / BASE_MARGIN);
        }
    }

    /**
     * Вычисляет параметры разметки HUD для физического разрешения окна и фактора GUI-масштаба движка.
     *
     * @param displayWidth   физическая ширина окна в пикселях
     * @param displayHeight  физическая высота окна в пикселях
     * @param guiScaleFactor целый масштаб GUI движка ({@code ScaledResolution.getScaleFactor()}, >= 1)
     * @param userScale      пользовательский множитель из конфига / {@code /dchud} (0.5..2.5)
     * @param autoScale      включить ли адаптивное усиление читаемости на экранах меньше 1080p
     */
    public static Frame compute(int displayWidth, int displayHeight, int guiScaleFactor,
                                double userScale, boolean autoScale) {
        int dw = Math.max(320, displayWidth);
        int dh = Math.max(240, displayHeight);
        int sf = Math.max(1, guiScaleFactor);
        double user = clamp(Double.isNaN(userScale) ? 1.0 : userScale, MIN_USER_SCALE, MAX_USER_SCALE);

        double rawBase = Math.min(dw / DESIGN_W, dh / DESIGN_H);
        double baseScale = rawBase;
        if (autoScale && rawBase < 1.0) {
            // На экранах ниже 1080p (720p, 768p, оконный режим) плавно приподнимаем масштаб,
            // чтобы шрифты 10–12 pt не превращались в нечитаемую пыль.
            double lifted = rawBase + (Math.sqrt(rawBase) - rawBase) * SMALL_SCREEN_LIFT;
            double autoCap = Math.min(dw / AUTO_MIN_VIRTUAL_W, dh / AUTO_MIN_VIRTUAL_H);
            baseScale = Math.min(lifted, Math.max(rawBase, autoCap));
        }

        double desired = baseScale * user;
        double hardCap = Math.min(dw / HARD_MIN_VIRTUAL_W, dh / HARD_MIN_VIRTUAL_H);
        // Для дефолтного user<=1.0 бережём расширенную зону без наложений; при ручном /dchud > 1
        // разрешаем увеличение до жёсткого порога HARD_MIN_VIRTUAL_*.
        double activeCap = user <= 1.0001
                ? Math.min(dw / AUTO_MIN_VIRTUAL_W, dh / AUTO_MIN_VIRTUAL_H)
                : hardCap;
        // На сверхмаленьких окнах (< 320..640px) не опускаем масштаб ниже разумного минимума.
        double cap = Math.max(0.25, activeCap);
        boolean clamped = desired > cap + 1.0e-9;
        double pixelScale = Math.max(0.25, Math.min(desired, cap));

        double width = dw / pixelScale;
        double height = dh / pixelScale;
        double guiScale = pixelScale / sf;

        double marginX = clamp(BASE_MARGIN * Math.min(1.0, width / DESIGN_W), MIN_MARGIN, BASE_MARGIN);
        double marginY = clamp(BASE_MARGIN * Math.min(1.0, height / DESIGN_H), MIN_MARGIN, BASE_MARGIN);

        return new Frame(width, height, pixelScale, guiScale, marginX, marginY, clamped);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
