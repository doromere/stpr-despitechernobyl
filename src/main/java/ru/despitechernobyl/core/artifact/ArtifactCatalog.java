package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Справочник артефактов: свойства по идентификатору предмета, число ячеек у контейнеров артефактов и выбор артефакта, который появится в
 * аномалии. Текущий справочник загружает мод при запуске ({@link #setCurrent}), правила снаружи берут его через {@link #current}.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactCatalog {

    /** Больше ячеек у контейнера быть не может: столько мест под артефакты отведено в экипировке. */
    public static final int MAX_CONTAINER_SLOTS = 6;

    private static volatile ArtifactCatalog current = new ArtifactCatalog(Collections.<ArtifactSpec>emptyList(), Collections.<String, Integer>emptyMap());

    private final Map<String, ArtifactSpec> specs = new HashMap<>();
    private final Map<String, Integer> containerSlots = new HashMap<>();

    public ArtifactCatalog(Collection<ArtifactSpec> artifacts, Map<String, Integer> containerSlots) {
        for (ArtifactSpec spec : artifacts) {
            if (specs.put(spec.getId(), spec) != null) {
                throw new IllegalArgumentException("duplicate artifact id: " + spec.getId());
            }
        }
        for (Map.Entry<String, Integer> e : containerSlots.entrySet()) {
            int n = e.getValue();
            if (n < 1 || n > MAX_CONTAINER_SLOTS) {
                throw new IllegalArgumentException("container slots must be 1.." + MAX_CONTAINER_SLOTS + ": " + e.getKey());
            }
            this.containerSlots.put(e.getKey(), n);
        }
    }

    public static ArtifactCatalog current() {
        return current;
    }

    public static void setCurrent(ArtifactCatalog catalog) {
        current = catalog;
    }

    /** Свойства артефакта или null, если предмет не артефакт. */
    public ArtifactSpec get(String id) {
        return specs.get(id);
    }

    public boolean isArtifact(String id) {
        return specs.containsKey(id);
    }

    public Collection<ArtifactSpec> all() {
        return Collections.unmodifiableCollection(specs.values());
    }

    /** Сколько ячеек у контейнера артефактов {@code containerId} (0, если предмет не контейнер артефактов). */
    public int containerSlots(String containerId) {
        Integer n = containerSlots.get(containerId);
        return n == null ? 0 : n;
    }

    /**
     * Выбирает артефакт для аномалии вида {@code anomaly} по весам из правил появления, или null, если для такой аномалии артефактов нет.
     * {@code random01} это случайное число 0..1 (снаружи, чтобы проверять тестами).
     */
    public ArtifactSpec pickFor(String anomaly, double random01) {
        List<ArtifactSpec> candidates = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0.0;
        for (ArtifactSpec spec : specs.values()) {
            for (ArtifactSpec.SpawnRule rule : spec.getSpawn()) {
                if (rule.getAnomaly().equals(anomaly)) {
                    candidates.add(spec);
                    weights.add(rule.getWeight());
                    total += rule.getWeight();
                }
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        // сортировка по id: результат не зависит от порядка в справочнике
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            order.add(i);
        }
        Collections.sort(order, (a, b) -> candidates.get(a).getId().compareTo(candidates.get(b).getId()));
        double target = Math.max(0.0, Math.min(0.999999999, random01)) * total;
        double acc = 0.0;
        for (int i : order) {
            acc += weights.get(i);
            if (target < acc) {
                return candidates.get(i);
            }
        }
        return candidates.get(order.get(order.size() - 1));
    }

    /** Вариант для игры: свой генератор случайных чисел. */
    public ArtifactSpec pickFor(String anomaly, Random random) {
        return pickFor(anomaly, random.nextDouble());
    }
}
