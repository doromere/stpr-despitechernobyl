package ru.despitechernobyl.mc.client.pda;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Читает assets/despitechernobyl/pda/pda.json (его делает tools/prepare_glb.py).
 * При ошибке в файле игра не падает: ПДА просто не работает, причина пишется в лог.
 */
public final class PdaModelLoader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String PATH = "/assets/" + Reference.MOD_ID + "/pda/pda.json";

    /** Возвращает модель или null, если файла нет или он повреждён. */
    public static PdaModel load() {
        return load(PATH, "textures/pda/");
    }

    /** То же для другого файла сцены (например, тестовое оружие): {@code path} внутри jar, {@code textureDir} папка текстур в assets. */
    public static PdaModel load(String path, String textureDir) {
        try (InputStream in = PdaModelLoader.class.getResourceAsStream(path)) {
            if (in == null) {
                LOG.warn("PDA: {} not found, the scene is disabled", path);
                return null;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            double fps = root.get("fps").getAsDouble();
            int frames = root.get("frames").getAsInt();
            double hold = root.has("holdFrame") ? root.get("holdFrame").getAsDouble() : 0.0;
            List<PdaPart> parts = new ArrayList<>();
            for (com.google.gson.JsonElement element : root.getAsJsonArray("objects")) {
                JsonObject o = element.getAsJsonObject();
                JsonObject t = o.getAsJsonObject("track");
                RigidTrack track = new RigidTrack(
                        flatFloats(t.getAsJsonArray("t")), flatFloats(t.getAsJsonArray("r")), flatFloats(t.getAsJsonArray("s")));
                float[] color = o.has("color") && !o.get("color").isJsonNull() ? floats(o.getAsJsonArray("color")) : null;
                parts.add(new PdaPart(o.get("name").getAsString(), o.get("texture").getAsString(),
                        floats(o.getAsJsonArray("positions")), floats(o.getAsJsonArray("normals")),
                        floats(o.getAsJsonArray("uvs")), ints(o.getAsJsonArray("indices")), track, color));
            }
            if (hold >= frames) {
                hold = frames - 1;
            }
            RigidTrack camera = null;
            double fov = ModConfig.Pda.DEFAULT_FOV;
            if (root.has("camera") && !root.get("camera").isJsonNull()) {
                JsonObject c = root.getAsJsonObject("camera");
                fov = c.get("fovY").getAsDouble();
                int n = c.getAsJsonArray("t").size();
                float[] scale = new float[n * 3];
                java.util.Arrays.fill(scale, 1.0F);
                camera = new RigidTrack(flatFloats(c.getAsJsonArray("t")), flatFloats(c.getAsJsonArray("r")), scale);
            } else {
                LOG.warn("PDA: pda.json has no camera, the PDA animation is disabled (export the .glb with Include > Cameras)");
            }
            List<PdaModel.Camera> cameras = new ArrayList<>();
            if (root.has("cameras")) {
                for (com.google.gson.JsonElement element : root.getAsJsonArray("cameras")) {
                    JsonObject c = element.getAsJsonObject();
                    int n = c.getAsJsonArray("t").size();
                    float[] scale = new float[n * 3];
                    java.util.Arrays.fill(scale, 1.0F);
                    cameras.add(new PdaModel.Camera(c.get("name").getAsString(), c.get("fovY").getAsDouble(),
                            new RigidTrack(flatFloats(c.getAsJsonArray("t")), flatFloats(c.getAsJsonArray("r")), scale)));
                }
                if (camera == null && !cameras.isEmpty()) {
                    camera = cameras.get(0).track;
                    fov = cameras.get(0).fovY;
                }
            }
            LOG.info("PDA: loaded {} parts, {} frames at {} fps, camera: {}", parts.size(), frames, fps, camera != null);
            return new PdaModel(fps, frames, hold, camera, fov, parts, textureDir, cameras);
        } catch (Exception e) {
            LOG.error("PDA: could not read pda.json, the PDA animation is disabled", e);
            return null;
        }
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

    /** Массив массивов [[x,y,z],...] в один плоский массив. */
    private static float[] flatFloats(JsonArray rows) {
        List<Float> out = new ArrayList<>();
        for (com.google.gson.JsonElement row : rows) {
            for (com.google.gson.JsonElement v : row.getAsJsonArray()) {
                out.add(v.getAsFloat());
            }
        }
        float[] r = new float[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }

    private PdaModelLoader() {
    }
}
