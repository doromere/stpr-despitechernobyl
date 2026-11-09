package ru.despitechernobyl.mc.client.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;
import ru.despitechernobyl.core.weapon.WeaponClips;
import ru.despitechernobyl.core.weapon.WeaponModelData;

/** Читает assets/despitechernobyl/weapons/&lt;id&gt;/weapon.json (его делает tools/prepare_weapon.py). При ошибке оружие просто не показывается. */
public final class WeaponModelLoader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    public static String textureDir(String id) {
        return "textures/weapons/" + id + "/";
    }

    /** Возвращает модель или null, если файла нет или он повреждён. */
    public static WeaponModelData load(String id) {
        String path = "/assets/" + Reference.MOD_ID + "/weapons/" + id + "/weapon.json";
        try (InputStream in = WeaponModelLoader.class.getResourceAsStream(path)) {
            if (in == null) {
                LOG.warn("Weapon: {} not found, the weapon is not shown", path);
                return null;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            double fps = root.get("fps").getAsDouble();
            JsonObject c = root.getAsJsonObject("clips");
            double[] reload = range(c, "reload");
            double[] inspect = range(c, "inspect");
            double[] shot = range(c, "shot");
            double[] casing = range(c, "casing");
            WeaponClips clips = new WeaponClips(fps, root.get("idleFrame").getAsDouble(), root.get("boltBackFrame").getAsDouble(),
                    reload[0], reload[1], inspect[0], inspect[1], shot[0], shot[1], casing[0], casing[1]);

            JsonObject cam = root.getAsJsonObject("camera");
            RigidTrack camera = new RigidTrack(flat(cam.getAsJsonArray("t")), flat(cam.getAsJsonArray("r")),
                    ones(cam.getAsJsonArray("t").size()));
            RigidTrack rootTrack = track(root.getAsJsonObject("root"));
            RigidTrack breath = null;
            int breathFrames = 0;
            if (root.has("breath") && !root.get("breath").isJsonNull()) {
                JsonObject b = root.getAsJsonObject("breath");
                breath = track(b);
                breathFrames = b.get("frames").getAsInt();
            }
            List<WeaponModelData.Part> parts = new ArrayList<>();
            for (JsonElement element : root.getAsJsonArray("objects")) {
                JsonObject o = element.getAsJsonObject();
                float[] color = o.has("color") && !o.get("color").isJsonNull() ? floats(o.getAsJsonArray("color")) : null;
                PdaPart mesh = new PdaPart(o.get("name").getAsString(), o.get("texture").getAsString(),
                        floats(o.getAsJsonArray("positions")), floats(o.getAsJsonArray("normals")),
                        floats(o.getAsJsonArray("uvs")), ints(o.getAsJsonArray("indices")), track(o.getAsJsonObject("track")), color);
                parts.add(new WeaponModelData.Part(mesh, o.get("group").getAsString(), o.get("channel").getAsString(),
                        o.get("rel").getAsBoolean(), o.has("additive") && o.get("additive").getAsBoolean()));
            }
            LOG.info("Weapon {}: loaded {} parts, {} frames at {} fps", id, parts.size(), root.get("frames").getAsInt(), fps);
            return new WeaponModelData(id, clips, camera, cam.get("fovY").getAsDouble(), rootTrack, breath, breathFrames, parts);
        } catch (Exception e) {
            LOG.error("Weapon: could not read " + path + ", the weapon is not shown", e);
            return null;
        }
    }

    private static double[] range(JsonObject clips, String key) {
        JsonArray a = clips.getAsJsonArray(key);
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
    }

    private static RigidTrack track(JsonObject t) {
        return new RigidTrack(flat(t.getAsJsonArray("t")), flat(t.getAsJsonArray("r")), flat(t.getAsJsonArray("s")));
    }

    private static float[] ones(int n) {
        float[] r = new float[n * 3];
        Arrays.fill(r, 1.0F);
        return r;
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

    private static float[] flat(JsonArray rows) {
        List<Float> out = new ArrayList<>();
        for (JsonElement row : rows) {
            for (JsonElement v : row.getAsJsonArray()) {
                out.add(v.getAsFloat());
            }
        }
        float[] r = new float[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }

    private WeaponModelLoader() {
    }
}
