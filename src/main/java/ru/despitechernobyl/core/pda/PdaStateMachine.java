package ru.despitechernobyl.core.pda;

import java.util.EnumMap;
import java.util.Map;

/**
 * Конечный автомат 3D-ПДА на 10 клипов (60 к/с):
 * доставание, удержание, переключение вкладок, клик по карте, приближение к глазам (зум),
 * действия в зуме, отдаление, убирание, плавный кроссфейд при прерывании и плавное включение экрана.
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaStateMachine {

    /** Длительность плавного смешивания поз при переключении клипов (секунды). */
    public static final double CROSSFADE_SECONDS = 0.08;
    /** Замедление клипа убирания ПДА (чтобы убирался плавнее и весомее, ~1.2 с вместо 0.75 с). */
    public static final double HOLSTER_SPEED_MULTIPLIER = 0.62;

    private final double fps;
    private final EnumMap<PdaClipId, Integer> clipFrames = new EnumMap<>(PdaClipId.class);

    private boolean visible;
    private PdaClipId clip = PdaClipId.DRAW;
    private double frame;

    /** Предыдущий клип и кадр для короткого плавного перехода (cross-fade). */
    private PdaClipId prevClip;
    private double prevFrame;
    private double fadeTimer;

    /** Нужно ли убрать ПДА сразу после окончания ZOOM_OUT (когда нажали P или открыли инвентарь в зуме). */
    private boolean holsterAfterZoomOut;

    /** Степень приближения к глазам: 0 = в руках, 1 = приближен. */
    private double zoomBlend;

    /** Яркость/питание экрана ПДА: 0 = выключен, 1 = полностью светится. */
    private double screenPower;

    public PdaStateMachine(double fps, Map<PdaClipId, Integer> frameCounts) {
        if (fps <= 0.0) {
            throw new IllegalArgumentException("fps must be positive");
        }
        this.fps = fps;
        for (PdaClipId id : PdaClipId.values()) {
            Integer n = frameCounts.get(id);
            clipFrames.put(id, n != null && n >= 2 ? n : 2);
        }
    }

    public boolean isVisible() {
        return visible;
    }

    public PdaClipId getClip() {
        return clip;
    }

    public double getFrame() {
        return frame;
    }

    public PdaClipId getPreviousClip() {
        return prevClip;
    }

    public double getPreviousFrame() {
        return prevFrame;
    }

    /** Доля текущего клипа в смешивании (1.0 = без смешивания, 0..1 = переход от prevClip к clip). */
    public double getCrossFadeWeight() {
        if (prevClip == null || fadeTimer <= 0.0) {
            return 1.0;
        }
        double t = 1.0 - Math.min(1.0, fadeTimer / CROSSFADE_SECONDS);
        return smoothstep(t);
    }

    /** Степень приближения к глазам [0..1] (для плавного приближения камеры и сужения FOV). */
    public double getZoomBlend() {
        return zoomBlend;
    }

    /** Яркость экрана [0..1] (плавно загорается после доставания и гаснет при убирании). */
    public double getScreenPower() {
        return screenPower;
    }

    /** ПДА сейчас в режиме приближения или в процессе приближения. */
    public boolean isZoomedOrZoomingIn() {
        return visible && (clip == PdaClipId.ZOOM_IN || clip == PdaClipId.ZOOM_IDLE
                || clip == PdaClipId.ZOOM_TAB_NEXT || clip == PdaClipId.ZOOM_TAB_PREV
                || clip == PdaClipId.ZOOM_MAP_CLICK);
    }

    /** ПДА уже приближен к глазам и готов к кликам мышкой по экрану. */
    public boolean isZoomInteractive() {
        return visible && (clip == PdaClipId.ZOOM_IDLE || clip == PdaClipId.ZOOM_TAB_NEXT
                || clip == PdaClipId.ZOOM_TAB_PREV || clip == PdaClipId.ZOOM_MAP_CLICK
                || (clip == PdaClipId.ZOOM_IN && progress() >= 0.45));
    }

    /** Нажатие P: достать ПДА или убрать его (если в зуме — сначала плавно отдалить, потом убрать). */
    public void toggle() {
        if (!visible) {
            visible = true;
            holsterAfterZoomOut = false;
            prevClip = null;
            fadeTimer = 0.0;
            clip = PdaClipId.DRAW;
            frame = 0.0;
            zoomBlend = 0.0;
            screenPower = 0.0;
            return;
        }
        if (clip == PdaClipId.HOLSTER) {
            double p = progress();
            holsterAfterZoomOut = false;
            transitionTo(PdaClipId.DRAW, (1.0 - p) * lastFrame(PdaClipId.DRAW), true);
            return;
        }
        if (clip == PdaClipId.DRAW) {
            double p = progress();
            holsterAfterZoomOut = false;
            transitionTo(PdaClipId.HOLSTER, (1.0 - p) * lastFrame(PdaClipId.HOLSTER), true);
            return;
        }
        if (isZoomedOrZoomingIn()) {
            holsterAfterZoomOut = true;
            double start = (clip == PdaClipId.ZOOM_IN) ? (1.0 - progress()) * lastFrame(PdaClipId.ZOOM_OUT) : 0.0;
            transitionTo(PdaClipId.ZOOM_OUT, start, true);
            return;
        }
        if (clip == PdaClipId.ZOOM_OUT) {
            holsterAfterZoomOut = true;
            return;
        }
        holsterAfterZoomOut = false;
        transitionTo(PdaClipId.HOLSTER, 0.0, true);
    }

    /** Принудительно убрать ПДА (открыт инвентарь/диалог и т.п.). */
    public void forceHolster() {
        if (!visible || clip == PdaClipId.HOLSTER) {
            return;
        }
        if (isZoomedOrZoomingIn()) {
            holsterAfterZoomOut = true;
            transitionTo(PdaClipId.ZOOM_OUT, 0.0, true);
            return;
        }
        if (clip == PdaClipId.ZOOM_OUT) {
            holsterAfterZoomOut = true;
            return;
        }
        holsterAfterZoomOut = false;
        transitionTo(PdaClipId.HOLSTER, 0.0, true);
    }

    /** Переключить зум (ПКМ). */
    public void toggleZoom() {
        if (!visible || clip == PdaClipId.DRAW || clip == PdaClipId.HOLSTER) {
            return;
        }
        setZoom(!isZoomedOrZoomingIn());
    }

    /** Включить или выключить приближение к глазам. */
    public void setZoom(boolean wantZoom) {
        if (!visible || clip == PdaClipId.DRAW || clip == PdaClipId.HOLSTER) {
            return;
        }
        if (wantZoom) {
            holsterAfterZoomOut = false;
            if (isZoomedOrZoomingIn()) {
                return;
            }
            double start = (clip == PdaClipId.ZOOM_OUT) ? (1.0 - progress()) * lastFrame(PdaClipId.ZOOM_IN) : 0.0;
            transitionTo(PdaClipId.ZOOM_IN, start, true);
        } else {
            if (!isZoomedOrZoomingIn()) {
                return;
            }
            double start = (clip == PdaClipId.ZOOM_IN) ? (1.0 - progress()) * lastFrame(PdaClipId.ZOOM_OUT) : 0.0;
            transitionTo(PdaClipId.ZOOM_OUT, start, true);
        }
    }

    /** Спринт разрешён в любом режиме (включая зум — по решению автора ПДА не отдаляется при беге). */
    public void onSprint(boolean sprinting) {
        // Оставлено для совместимости API: зум больше не сбрасывается при беге.
    }

    /** Анимация переключения вкладки вперёд (верхняя физическая кнопка). */
    public boolean triggerTabNext() {
        if (!visible || clip == PdaClipId.DRAW || clip == PdaClipId.HOLSTER
                || clip == PdaClipId.ZOOM_IN || clip == PdaClipId.ZOOM_OUT) {
            return false;
        }
        PdaClipId target = isZoomedOrZoomingIn() ? PdaClipId.ZOOM_TAB_NEXT : PdaClipId.TAB_NEXT;
        transitionTo(target, 0.0, true);
        return true;
    }

    /** Анимация переключения вкладки назад (нижняя физическая кнопка btn_bot_out). */
    public boolean triggerTabPrev() {
        if (!visible || clip == PdaClipId.DRAW || clip == PdaClipId.HOLSTER
                || clip == PdaClipId.ZOOM_IN || clip == PdaClipId.ZOOM_OUT) {
            return false;
        }
        PdaClipId target = isZoomedOrZoomingIn() ? PdaClipId.ZOOM_TAB_PREV : PdaClipId.TAB_PREV;
        transitionTo(target, 0.0, true);
        return true;
    }

    /** Анимация клика по карте/кнопке ОК на ПДА. */
    public boolean triggerMapClick() {
        if (!visible || clip == PdaClipId.DRAW || clip == PdaClipId.HOLSTER
                || clip == PdaClipId.ZOOM_IN || clip == PdaClipId.ZOOM_OUT) {
            return false;
        }
        PdaClipId target = isZoomedOrZoomingIn() ? PdaClipId.ZOOM_MAP_CLICK : PdaClipId.MAP_CLICK;
        transitionTo(target, 0.0, true);
        return true;
    }

    /** Немедленный сброс (смерть игрока, выход из мира). */
    public void reset() {
        visible = false;
        clip = PdaClipId.DRAW;
        frame = 0.0;
        prevClip = null;
        prevFrame = 0.0;
        fadeTimer = 0.0;
        holsterAfterZoomOut = false;
        zoomBlend = 0.0;
        screenPower = 0.0;
    }

    /** Шаг времени {@code dt} в секундах. */
    public void update(double dt) {
        if (!visible || dt <= 0.0) {
            return;
        }
        if (fadeTimer > 0.0) {
            fadeTimer = Math.max(0.0, fadeTimer - dt);
            if (fadeTimer == 0.0) {
                prevClip = null;
            }
        }
        double last = lastFrame(clip);
        double clipRate = (clip == PdaClipId.HOLSTER) ? HOLSTER_SPEED_MULTIPLIER : 1.0;
        frame += dt * fps * clipRate;

        if (clip.looping) {
            if (last > 0.0) {
                frame = frame % last;
            } else {
                frame = 0.0;
            }
        } else if (frame >= last) {
            double overflow = (frame - last) / fps;
            onClipFinished();
            if (visible && overflow > 0.0 && clip.looping) {
                double nextLast = lastFrame(clip);
                frame = nextLast > 0.0 ? (overflow * fps) % nextLast : 0.0;
            }
        }

        updateDerivedWeights();
    }

    private void onClipFinished() {
        switch (clip) {
            case DRAW:
            case TAB_NEXT:
            case TAB_PREV:
            case MAP_CLICK:
                transitionTo(PdaClipId.IDLE, 0.0, false);
                break;
            case ZOOM_IN:
            case ZOOM_TAB_NEXT:
            case ZOOM_TAB_PREV:
            case ZOOM_MAP_CLICK:
                transitionTo(PdaClipId.ZOOM_IDLE, 0.0, false);
                break;
            case ZOOM_OUT:
                if (holsterAfterZoomOut) {
                    holsterAfterZoomOut = false;
                    transitionTo(PdaClipId.HOLSTER, 0.0, false);
                } else {
                    transitionTo(PdaClipId.IDLE, 0.0, false);
                }
                break;
            case HOLSTER:
                reset();
                break;
            default:
                frame = 0.0;
                break;
        }
    }

    private void updateDerivedWeights() {
        if (!visible) {
            zoomBlend = 0.0;
            screenPower = 0.0;
            return;
        }
        switch (clip) {
            case ZOOM_IN:
                zoomBlend = smoothstep(progress());
                break;
            case ZOOM_IDLE:
            case ZOOM_TAB_NEXT:
            case ZOOM_TAB_PREV:
            case ZOOM_MAP_CLICK:
                zoomBlend = 1.0;
                break;
            case ZOOM_OUT:
                zoomBlend = smoothstep(1.0 - progress());
                break;
            default:
                zoomBlend = 0.0;
                break;
        }

        if (clip == PdaClipId.DRAW) {
            // Экран включается плавно в середине доставания (примерно с 35% до 65% ролика)
            double p = progress();
            screenPower = smoothstep((p - 0.35) / 0.30);
        } else if (clip == PdaClipId.HOLSTER) {
            // Экран гаснет в начале убирания (первые 40% ролика)
            double p = progress();
            screenPower = smoothstep(1.0 - p / 0.40);
        } else {
            screenPower = 1.0;
        }
    }

    private void transitionTo(PdaClipId next, double startFrame, boolean crossfade) {
        if (crossfade && visible) {
            this.prevClip = this.clip;
            this.prevFrame = this.frame;
            this.fadeTimer = CROSSFADE_SECONDS;
        } else {
            this.prevClip = null;
            this.fadeTimer = 0.0;
        }
        this.clip = next;
        this.frame = clamp(startFrame, 0.0, lastFrame(next));
        updateDerivedWeights();
    }

    public double progress() {
        double last = lastFrame(clip);
        return last <= 0.0 ? 1.0 : clamp(frame / last, 0.0, 1.0);
    }

    public int frameCount(PdaClipId id) {
        Integer n = clipFrames.get(id);
        return n != null ? n : 2;
    }

    private double lastFrame(PdaClipId id) {
        return Math.max(1, frameCount(id) - 1);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static double smoothstep(double x) {
        double t = clamp(x, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
