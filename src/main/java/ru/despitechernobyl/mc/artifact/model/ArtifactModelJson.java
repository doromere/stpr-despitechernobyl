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
import ru.despitechernobyl.core.artifact.model.ArtifactFx;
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
        double[] size = {1.0, 1.0, 1.0};
        if (root.has("size")) {
            JsonArray a = root.getAsJsonArray("size");
            size = new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
        }
        return new ArtifactModelData(root.get("name").getAsString(), number(root, "fps", 30.0), (int) number(root, "frames", 1.0),
                number(root, "scale", 0.35), number(root, "lift", 0.0), number(root, "spin", 0.0),
                !root.has("bob") || root.get("bob").getAsBoolean(), root.has("glow") && root.get("glow").getAsBoolean(), textures, parts,
                size, root.has("fx") ? parseFx(root.getAsJsonObject("fx")) : ArtifactFx.NONE);
    }

    /** Блок {@code fx}: все части необязательны, чего нет, того нет. Числа и цвет проверяет {@link ArtifactFx} (лишнее обрезает). */
    static ArtifactFx parseFx(JsonObject o) {
        ArtifactFx.Builder b = new ArtifactFx.Builder();
        if (o.has("color")) {
            JsonArray c = o.getAsJsonArray("color");
            b.color(c.get(0).getAsFloat(), c.get(1).getAsFloat(), c.get(2).getAsFloat());
        }
        if (o.has("halo")) {
            JsonObject h = o.getAsJsonObject("halo");
            b.halo(number(h, "size", 0.0), number(h, "alpha", 0.0), number(h, "pulse", 0.0), number(h, "speed", 0.5));
        }
        if (o.has("ground")) {
            JsonObject g = o.getAsJsonObject("ground");
            b.ground(number(g, "size", 0.0), number(g, "alpha", 0.0));
        }
        if (o.has("emissive")) {
            JsonObject e = o.getAsJsonObject("emissive");
            b.emissive(number(e, "gain", 0.0), number(e, "pulse", 0.0), number(e, "speed", 0.5));
        }
        if (o.has("sparks")) {
            JsonObject s = o.getAsJsonObject("sparks");
            b.sparks((int) number(s, "count", 0.0), number(s, "size", 0.05), number(s, "rise", 0.8), number(s, "spread", 0.45), number(s, "life", 1.5));
        }
        if (o.has("arcs")) {
            JsonObject a = o.getAsJsonObject("arcs");
            b.arcs((int) number(a, "count", 0.0), number(a, "length", 0.7), number(a, "period", 1.0), number(a, "alpha", 1.0));
        }
        if (o.has("opacity")) {
            JsonObject p = o.getAsJsonObject("opacity");
            b.opacity(number(p, "value", 1.0), number(p, "pulse", 0.0), number(p, "speed", 0.4), p.has("additive") && p.get("additive").getAsBoolean());
        }
        return b.build();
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
