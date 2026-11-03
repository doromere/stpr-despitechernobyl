package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.Rarity;

/**
 * Один артефакт: какие у него свойства (плюсы и минусы) и где он появляется. Редкость не хранится, а считается из свойств
 * ({@link ArtifactRarity}), как просил автор. Сам предмет (размер, вес, значок) задаётся в items.json, здесь только то, что делает артефакт.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactSpec {

    /** Где артефакт может появиться: вид аномалии (например {@code fuzz}) и вес выбора среди остальных артефактов этой аномалии. */
    public static final class SpawnRule {
        private final String anomaly;
        private final double weight;

        public SpawnRule(String anomaly, double weight) {
            if (anomaly == null || anomaly.isEmpty()) {
                throw new IllegalArgumentException("spawn anomaly must not be empty");
            }
            if (!(weight > 0.0) || Double.isInfinite(weight)) {
                throw new IllegalArgumentException("spawn weight must be positive: " + anomaly);
            }
            this.anomaly = anomaly;
            this.weight = weight;
        }

        public String getAnomaly() {
            return anomaly;
        }

        public double getWeight() {
            return weight;
        }
    }

    private final String id;
    private final Map<ArtifactStat, Double> effects;
    private final List<SpawnRule> spawn;
    private final Rarity rarity;

    public ArtifactSpec(String id, Map<ArtifactStat, Double> effects, List<SpawnRule> spawn) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("artifact id must not be empty");
        }
        EnumMap<ArtifactStat, Double> copy = new EnumMap<>(ArtifactStat.class);
        for (Map.Entry<ArtifactStat, Double> e : effects.entrySet()) {
            double v = e.getValue();
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                throw new IllegalArgumentException("bad artifact value: " + id + " " + e.getKey());
            }
            if (v != 0.0) {
                copy.put(e.getKey(), v);
            }
        }
        this.id = id;
        this.effects = Collections.unmodifiableMap(copy);
        this.spawn = Collections.unmodifiableList(new ArrayList<>(spawn));
        this.rarity = ArtifactRarity.of(this.effects);
    }

    /** Идентификатор предмета (как в items.json, например {@code despitechernobyl:porcupine}). */
    public String getId() {
        return id;
    }

    /** Свойства с плюсом или минусом (нулевые не хранятся). */
    public Map<ArtifactStat, Double> getEffects() {
        return effects;
    }

    public double get(ArtifactStat stat) {
        Double v = effects.get(stat);
        return v == null ? 0.0 : v;
    }

    /** Редкость по свойствам. */
    public Rarity getRarity() {
        return rarity;
    }

    /** Где появляется (может быть пусто: артефакт добывается иначе). */
    public List<SpawnRule> getSpawn() {
        return spawn;
    }
}
