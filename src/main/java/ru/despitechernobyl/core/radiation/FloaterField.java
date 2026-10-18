package ru.despitechernobyl.core.radiation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * «Мушки» перед глазами: набор полупрозрачных пятен, которые плавно появляются, медленно сползают вниз и, как настоящие,
 * запаздывают за движением взгляда (повернули голову вправо, пятна на миг смещаются влево и возвращаются).
 * Класс только считает положения; рисует их клиент Minecraft.
 *
 * Координаты экранные: {@code x} от -1 (левый край) до 1 (правый), {@code y} от -1 (низ) до 1 (верх), размер в долях высоты экрана.
 *
 * Это правила (ядро): без Minecraft.
 */
public final class FloaterField {

    /** Одно пятно: положение, размер, вид и прозрачность. */
    public static final class Floater {
        double vx;
        double vy;
        double phase;
        private double x;
        private double y;
        private double size;
        private double rotation;
        private double spin;
        private int shape;
        private double presence;
        private boolean parked = true; // выключено и не видно: при включении появится в новом месте

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        public double getSize() {
            return size;
        }

        /** Поворот в градусах. */
        public double getRotation() {
            return rotation;
        }

        /** Номер формы: 0..shapes-1 (картинка выбирается рисующим кодом). */
        public int getShape() {
            return shape;
        }

        /** Насколько пятно проявилось, 0..1. */
        public double getPresence() {
            return presence;
        }
    }

    private static final double DAMPING = 2.2; // как быстро гаснет «занос» после поворота головы (1/с)
    private static final double LAG_PER_DEGREE = 0.035; // размах «заноса» на градус поворота
    private static final double SINK = 0.012; // постоянное медленное сползание вниз (доли экрана в секунду)
    private static final double FADE_PER_SECOND = 0.45;

    private final List<Floater> floaters = new ArrayList<>();
    private final Random random;
    private final int shapes;
    private double time;

    public FloaterField(int maxCount, int shapes, long seed) {
        if (maxCount < 1 || shapes < 1) {
            throw new IllegalArgumentException("maxCount and shapes must be at least 1");
        }
        this.random = new Random(seed);
        this.shapes = shapes;
        for (int i = 0; i < maxCount; i++) {
            Floater f = new Floater();
            respawn(f);
            floaters.add(f);
        }
    }

    private void respawn(Floater f) {
        f.x = (random.nextDouble() * 2.0 - 1.0) * 0.9;
        f.y = (random.nextDouble() * 2.0 - 1.0) * 0.75;
        f.size = 0.12 + random.nextDouble() * 0.26;
        f.rotation = random.nextDouble() * 360.0;
        f.spin = (random.nextDouble() - 0.5) * 6.0;
        f.shape = random.nextInt(shapes);
        f.vx = 0.0;
        f.vy = 0.0;
        f.phase = random.nextDouble() * Math.PI * 2.0;
        f.presence = 0.0;
    }

    /**
     * Продвигает время. {@code strength} 0..1 задаёт, сколько пятен нужно; {@code dYaw} и {@code dPitch} это поворот головы
     * за этот шаг в градусах (как в Minecraft: yaw растёт вправо, pitch растёт вниз).
     */
    public void update(double dt, double strength, double dYaw, double dPitch) {
        if (!(dt > 0.0)) {
            return;
        }
        time += dt;
        double clamped = Double.isNaN(strength) ? 0.0 : Math.max(0.0, Math.min(1.0, strength));
        int wanted = (int) Math.ceil(floaters.size() * clamped - 1.0e-9); // хоть немного силы: хотя бы одно пятно
        double damp = Math.exp(-DAMPING * dt);
        for (int i = 0; i < floaters.size(); i++) {
            Floater f = floaters.get(i);
            boolean active = i < wanted;
            if (active) {
                if (f.parked) {
                    respawn(f);
                    f.parked = false;
                }
                f.presence = Math.min(1.0, f.presence + FADE_PER_SECOND * dt);
            } else {
                f.presence = Math.max(0.0, f.presence - FADE_PER_SECOND * dt);
                if (f.presence <= 0.0) {
                    f.parked = true;
                    continue;
                }
            }
            // пятно запаздывает за взглядом: смещается против движения глаза, потом возвращается к дрейфу
            f.vx += -dYaw * LAG_PER_DEGREE;
            f.vy += dPitch * LAG_PER_DEGREE;
            f.vx *= damp;
            f.vy *= damp;
            double wobbleX = Math.sin(time * 0.37 + f.phase) * 0.012;
            double wobbleY = Math.cos(time * 0.29 + f.phase * 1.7) * 0.008;
            f.x += (f.vx + wobbleX) * dt;
            f.y += (f.vy + wobbleY - SINK * (0.5 + f.size * 4.0)) * dt;
            f.rotation += f.spin * dt;
            if (Math.abs(f.x) > 1.35 || f.y < -1.3 || f.y > 1.3) {
                // ушло за край: появляется заново, если пятно ещё нужно
                respawn(f);
            }
        }
    }

    /** Пятна, которые сейчас хоть немного видны. */
    public List<Floater> visible() {
        List<Floater> out = new ArrayList<>();
        for (Floater f : floaters) {
            if (f.presence > 0.0) {
                out.add(f);
            }
        }
        return Collections.unmodifiableList(out);
    }
}
