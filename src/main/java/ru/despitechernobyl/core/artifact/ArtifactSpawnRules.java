package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Правила появления артефактов после выброса (просьба автора: «артефакты появляются в аномалиях только после выброса»).
 * Для каждой загруженной аномалии бросается шанс {@code chance}; если выпал, из артефактов этого вида аномалии выбирается один по весам
 * ({@link ArtifactCatalog#pickFor}). Не больше {@code maxCount} за один выброс; порядок аномалий перемешивается, чтобы при нехватке мест
 * не всегда доставалось одним и тем же. Снаружи приходит только список видов аномалий и генератор случайных чисел, поэтому правила
 * проверяются тестами. Это правила (ядро): без Minecraft.
 */
public final class ArtifactSpawnRules {

    /** Один выбор: у аномалии с номером {@link #anomalyIndex} (в переданном списке) появляется артефакт {@link #spec}. */
    public static final class Pick {
        private final int anomalyIndex;
        private final ArtifactSpec spec;

        public Pick(int anomalyIndex, ArtifactSpec spec) {
            this.anomalyIndex = anomalyIndex;
            this.spec = spec;
        }

        public int getAnomalyIndex() {
            return anomalyIndex;
        }

        public ArtifactSpec getSpec() {
            return spec;
        }
    }

    private ArtifactSpawnRules() {
    }

    /**
     * Кому из аномалий достанется артефакт.
     *
     * @param kinds    виды аномалий (ключи из artifacts.json: fuzz, fry, ...), по одному на аномалию
     * @param chance   шанс 0..1, что у аномалии появится артефакт
     * @param maxCount сколько артефактов можно создать за раз (0 и меньше: ни одного)
     */
    public static List<Pick> plan(ArtifactCatalog catalog, List<String> kinds, double chance, int maxCount, Random random) {
        List<Pick> picks = new ArrayList<>();
        if (maxCount <= 0 || chance <= 0.0) {
            return picks;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            order.add(i);
        }
        Collections.shuffle(order, random);
        for (int index : order) {
            if (picks.size() >= maxCount) {
                break;
            }
            if (random.nextDouble() >= chance) {
                continue;
            }
            ArtifactSpec spec = catalog.pickFor(kinds.get(index), random);
            if (spec != null) {
                picks.add(new Pick(index, spec));
            }
        }
        return picks;
    }
}
