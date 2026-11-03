package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Правила появления артефактов после выброса (просьба автора: «артефакты появляются в аномалиях только после выброса», «максимум 4 на
 * аномалию, и не сразу после выброса, а спустя некоторое время»). У каждой аномалии есть до {@code maxPerAnomaly} попыток; в каждой
 * бросается шанс {@code chance}, и если выпал, из артефактов этого вида аномалии выбирается один по весам ({@link ArtifactCatalog#pickFor}).
 * Каждому выбранному артефакту дана задержка: сколько секунд после выброса он появится (случайно между {@code minDelay} и {@code maxDelay}).
 * Всего не больше {@code maxTotal}; порядок аномалий перемешивается, чтобы при нехватке мест не всегда доставалось одним и тем же.
 * Снаружи приходит только список видов аномалий и генератор случайных чисел, поэтому правила проверяются тестами.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactSpawnRules {

    /** Один выбор: у аномалии с номером {@link #getAnomalyIndex} (в переданном списке) появится артефакт {@link #getSpec} через {@link #getDelaySeconds}. */
    public static final class Pick {
        private final int anomalyIndex;
        private final ArtifactSpec spec;
        private final double delaySeconds;

        public Pick(int anomalyIndex, ArtifactSpec spec) {
            this(anomalyIndex, spec, 0.0);
        }

        public Pick(int anomalyIndex, ArtifactSpec spec, double delaySeconds) {
            this.anomalyIndex = anomalyIndex;
            this.spec = spec;
            this.delaySeconds = delaySeconds;
        }

        public int getAnomalyIndex() {
            return anomalyIndex;
        }

        public ArtifactSpec getSpec() {
            return spec;
        }

        /** Через сколько секунд после выброса артефакт появится (0: сразу). */
        public double getDelaySeconds() {
            return delaySeconds;
        }
    }

    private ArtifactSpawnRules() {
    }

    /** Сразу и не больше одного на аномалию (проверка командой оператора). */
    public static List<Pick> plan(ArtifactCatalog catalog, List<String> kinds, double chance, int maxCount, Random random) {
        return plan(catalog, kinds, chance, 1, maxCount, 0.0, 0.0, random);
    }

    /**
     * Кому из аномалий что достанется и когда.
     *
     * @param kinds         виды аномалий (ключи из artifacts.json: fuzz, fry, ...), по одному на аномалию
     * @param chance        шанс 0..1 в каждой из попыток
     * @param maxPerAnomaly сколько попыток (и значит артефактов не больше) у одной аномалии
     * @param maxTotal      сколько артефактов можно выбрать за раз (0 и меньше: ни одного)
     * @param minDelay      самая короткая задержка появления, секунд
     * @param maxDelay      самая длинная задержка появления, секунд (не меньше минимальной)
     */
    public static List<Pick> plan(ArtifactCatalog catalog, List<String> kinds, double chance, int maxPerAnomaly, int maxTotal,
                                  double minDelay, double maxDelay, Random random) {
        List<Pick> picks = new ArrayList<>();
        if (maxTotal <= 0 || maxPerAnomaly <= 0 || chance <= 0.0) {
            return picks;
        }
        double low = Math.max(0.0, minDelay);
        double high = Math.max(low, maxDelay);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            order.add(i);
        }
        Collections.shuffle(order, random);
        for (int index : order) {
            for (int attempt = 0; attempt < maxPerAnomaly; attempt++) {
                if (picks.size() >= maxTotal) {
                    return picks;
                }
                if (random.nextDouble() >= chance) {
                    continue;
                }
                ArtifactSpec spec = catalog.pickFor(kinds.get(index), random);
                if (spec == null) {
                    break; // для такой аномалии артефактов нет, остальные попытки не нужны
                }
                double delay = high > low ? low + random.nextDouble() * (high - low) : low;
                picks.add(new Pick(index, spec, delay));
            }
        }
        return picks;
    }
}
