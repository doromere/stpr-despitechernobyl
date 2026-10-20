package ru.despitechernobyl.core.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Лента подбора: короткие строки «+ Бинт ×2» и предупреждения («Нет места»), которые гаснут сами.
 * Одинаковые события подряд складываются в одну строку (количество растёт, время жизни обновляется).
 * Это правила (ядро): без Minecraft.
 */
public final class PickupFeed {

    /** Одна строка ленты. */
    public static final class Entry {
        private final String key;
        private final String label;
        private final boolean warning;
        private int count;
        private double age;

        Entry(String key, String label, int count, boolean warning) {
            this.key = key;
            this.label = label;
            this.count = count;
            this.warning = warning;
        }

        public String getLabel() {
            return label;
        }

        /** Сколько штук набралось (0 для предупреждений). */
        public int getCount() {
            return count;
        }

        public boolean isWarning() {
            return warning;
        }
    }

    private final List<Entry> entries = new ArrayList<>(); // самая новая в конце
    private final double lifetime;
    private final double fade;
    private final int maxEntries;

    public PickupFeed(double lifetimeSeconds, double fadeSeconds, int maxEntries) {
        this.lifetime = lifetimeSeconds;
        this.fade = Math.min(fadeSeconds, lifetimeSeconds);
        this.maxEntries = Math.max(1, maxEntries);
    }

    /** Добавляет подобранное: тот же предмет в живой строке складывается, иначе новая строка. */
    public void addPickup(String itemKey, String label, int count) {
        add("item:" + itemKey, label, Math.max(1, count), false);
    }

    /** Добавляет предупреждение (одинаковые не дублируются, только продлеваются). */
    public void addWarning(String warningKey, String label) {
        add("warn:" + warningKey, label, 0, true);
    }

    private void add(String key, String label, int count, boolean warning) {
        for (Entry e : entries) {
            if (e.key.equals(key)) {
                e.count += count;
                e.age = 0.0;
                entries.remove(e);
                entries.add(e); // свежая строка снова внизу
                return;
            }
        }
        entries.add(new Entry(key, label, count, warning));
        while (entries.size() > maxEntries) {
            entries.remove(0);
        }
    }

    /** Состаривает строки и убирает погасшие. */
    public void update(double dt) {
        for (Entry e : new ArrayList<>(entries)) {
            e.age += Math.max(0.0, dt);
            if (e.age >= lifetime) {
                entries.remove(e);
            }
        }
    }

    /** Строки от старой к новой (новая последняя). */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    /** Непрозрачность строки 0..1: в начале полная, перед исчезновением плавно гаснет. */
    public double alpha(Entry e) {
        double left = lifetime - e.age;
        return left >= fade ? 1.0 : Math.max(0.0, left / fade);
    }

    public void clear() {
        entries.clear();
    }
}
