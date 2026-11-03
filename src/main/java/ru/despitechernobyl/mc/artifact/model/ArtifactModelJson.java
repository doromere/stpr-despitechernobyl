package ru.despitechernobyl.mc.artifact.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import ru.despitechernobyl.core.artifact.model.ArtifactModelData;
import ru.despitechernobyl.core.artifact.model.ArtifactModelPart;

/**
 * Читает файл модели артефакта ({@code artifact_models/<имя>.json}, его делает {@code tools/prepare_artifact_model.py}) в {@link ArtifactModelData}.
 * Формат описан в {@code docs/34-artifact-models-guide.md}. При ошибке в файле бросает {@link IllegalArgumentException} с понятным текстом
 * (клиент пишет её в журнал и рисует артефакт обычным значком).
 */
public final class ArtifactModelJson {

    public static final String FORMAT = "despitechernobyl-artifact-model";

    private ArtifactModelJson() {
    }

    public static ArtifactModelData parse(InputStream in) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
            return parse(root);
        } catch (IllegalStateException | ClassCastException | NullPointerException | com.google.gson.JsonParseException e) {
            throw new IllegalArgumentException("модель артефакта повреждена или не того формата: " + e, e);
        }
    }

    static ArtifactModelData parse(JsonObject root) {
        if (!root.has("format") || !FORMAT.equals(root.get("format").getAsString())) {
            throw new IllegalArgumentException("это не файл модели артефакта (нет format=" + FORMAT + ")");
        }
        if (root.get("version").getAsInt() != 1) {
            throw new IllegalArgumentException("неизвестная версия модели: " + root.get("version"));
        }
        List<String> textures = new ArrayList<>();
        for (JsonElement t : root.getAsJsonArray("textures")) {
            textures.add(t.getAsString());
        }
        List<ArtifactModelPart> parts = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray("parts")) {
            parts.add(parsePart(e.getAsJsonObject()));
        }
        return new ArtifactModelData(root.get("name").getAsString(), number(root, "fps", 30.0), (int) number(root, "frames", 1.0),
                number(root, "scale", 0.35), number(root, "lift", 0.0), number(root, "spin", 0.0),
                !root.has("bob") || root.get("bob").getAsBoolean(), root.has("glow") && root.get("glow").getAsBoolean(), textures, parts);
    }

    private static ArtifactModelPart parsePart(JsonObject o) {
        float[] mat = o.has("mat") ? floats(o.getAsJsonArray("mat")) : null;
        int joints = 0;
        int[] ji = null;
        float[] jw = null;
        float[] jm = null;
        if (o.has("skin")) {
            JsonObject s = o.getAsJsonObject("skin");
            joints = s.get("n").getAsInt();
            ji = ints(s.getAsJsonArray("ji"));
            jw = floats(s.getAsJsonArray("jw"));
            jm = floats(s.getAsJsonArray("jm"));
        }
        int targets = 0;
        float[][] deltas = null;
        float[] weights = null;
        if (o.has("morph")) {
            JsonObject m = o.getAsJsonObject("morph");
            targets = m.get("t").getAsInt();
            JsonArray d = m.getAsJsonArray("d");
            deltas = new float[d.size()][];
            for (int i = 0; i < d.size(); i++) {
                deltas[i] = floats(d.get(i).getAsJsonArray());
            }
            weights = floats(m.getAsJsonArray("w"));
        }
        return new ArtifactModelPart(o.get("tex").getAsInt(), o.has("blend") && o.get("blend").getAsBoolean(),
                o.has("double") && o.get("double").getAsBoolean(), floats(o.getAsJsonArray("pos")), floats(o.getAsJsonArray("nrm")),
                floats(o.getAsJsonArray("uv")), ints(o.getAsJsonArray("idx")), mat, joints, ji, jw, jm, targets, deltas, weights);
    }

    private static double number(JsonObject o, String key, double dflt) {
        return o.has(key) ? o.get(key).getAsDouble() : dflt;
    }

    private static float[] floats(JsonArray a) {
        float[] r = new float[a.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = a.get(i).getAsFloat();
        }
        return r;
    }

    private static int[] ints(JsonArray a) {
        int[] r = new int[a.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = a.get(i).getAsInt();
        }
        return r;
    }
}
