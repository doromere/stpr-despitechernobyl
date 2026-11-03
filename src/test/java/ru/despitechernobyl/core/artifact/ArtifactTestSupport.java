package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Короткие помощники для тестов артефактов. */
final class ArtifactTestSupport {

    private ArtifactTestSupport() {
    }

    static ArtifactSpec artifact(String id, Object... statsAndValues) {
        return artifact(id, Collections.<ArtifactSpec.SpawnRule>emptyList(), statsAndValues);
    }

    static ArtifactSpec artifact(String id, List<ArtifactSpec.SpawnRule> spawn, Object... statsAndValues) {
        Map<ArtifactStat, Double> map = new EnumMap<>(ArtifactStat.class);
        for (int i = 0; i < statsAndValues.length; i += 2) {
            map.put((ArtifactStat) statsAndValues[i], ((Number) statsAndValues[i + 1]).doubleValue());
        }
        return new ArtifactSpec(id, map, spawn);
    }

    static List<ArtifactSpec.SpawnRule> rules(Object... anomalyAndWeight) {
        List<ArtifactSpec.SpawnRule> out = new ArrayList<>();
        for (int i = 0; i < anomalyAndWeight.length; i += 2) {
            out.add(new ArtifactSpec.SpawnRule((String) anomalyAndWeight[i], ((Number) anomalyAndWeight[i + 1]).doubleValue()));
        }
        return out;
    }
}
