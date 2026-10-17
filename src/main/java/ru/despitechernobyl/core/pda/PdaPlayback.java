package ru.despitechernobyl.core.pda;

/**
 * Управление воспроизведением анимации «достать ПДА». Время в кадрах анимации (по умолчанию 60 кадров в секунду).
 *
 *  - Кнопка (P) в покое запускает «достать»: кадры 0 → holdFrame, ПДА остаётся в руках.
 *  - Кнопка, когда ПДА достан, запускает «убрать»: та же анимация в обратную сторону holdFrame → 0.
 *  - Кнопка посреди анимации меняет направление с текущего места (без скачков).
 * Это правила (ядро): без Minecraft.
 */
public final class PdaPlayback {

    private final double fps;
    private final double holdFrame;
    private double position;  // текущий кадр, 0..holdFrame
    private int direction;    // +1 достаём, -1 убираем, 0 стоим

    public PdaPlayback(double fps, double holdFrame) {
        if (fps <= 0 || holdFrame <= 0) {
            throw new IllegalArgumentException("fps and holdFrame must be positive");
        }
        this.fps = fps;
        this.holdFrame = holdFrame;
    }

    /** Нажата кнопка: достать или убрать, смотря в каком состоянии ПДА. */
    public void toggle() {
        if (direction > 0) {
            direction = -1;
        } else if (direction < 0) {
            direction = +1;
        } else {
            direction = position <= 0 ? +1 : -1;
        }
    }

    /** Продвигает время. {@code seconds} реального времени (с учётом множителя скорости передаёт вызывающий). */
    public void update(double seconds) {
        if (direction == 0 || seconds <= 0 || Double.isNaN(seconds)) {
            return;
        }
        position += direction * fps * seconds;
        if (position >= holdFrame) {
            position = holdFrame;
            direction = 0;
        } else if (position <= 0) {
            position = 0;
            direction = 0;
        }
    }

    /** Полностью останавливает и убирает ПДА (смерть, выход из мира). */
    public void reset() {
        position = 0;
        direction = 0;
    }

    public double getFrame() {
        return position;
    }

    /** Нужно ли рисовать ПДА: он виден, пока не убран полностью. */
    public boolean isVisible() {
        return position > 0 || direction > 0;
    }

    public boolean isHeld() {
        return direction == 0 && position >= holdFrame;
    }

    public boolean isMoving() {
        return direction != 0;
    }

    public int getDirection() {
        return direction;
    }

    public double getHoldFrame() {
        return holdFrame;
    }
}
