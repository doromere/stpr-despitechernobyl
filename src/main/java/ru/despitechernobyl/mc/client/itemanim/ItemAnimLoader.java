package ru.despitechernobyl.mc.client.itemanim;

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
import ru.despitechernobyl.core.itemanim.ItemAnimClip;
import ru.despitechernobyl.core.itemanim.ItemAnimData;
import ru.despitechernobyl.core.itemanim.RevealTrack;
import ru.despitechernobyl.core.itemanim.SkinnedPart;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;

/** Читает assets/despitechernobyl/item_anims/&lt;имя&gt;/anim.json (делает tools/prepare_item_anim.py). Нет файла: у предмета нет ролика. */
public final class ItemAnimLoader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    public static String textureDir(String id) {
        return "textures/item_anims/" + id + "/";
    }

    /** Есть ли у предмета ролик (файл в ресурсах). */
    public static boolean exists(String id) {
        try (InputStream in = ItemAnimLoader.class.getResourceAsStream(path(id))) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static String path(String id) {
        return "/assets/" + Reference.MOD_ID + "/item_anims/" + id + "/anim.json";
    }

    /** Модель или null (нет файла или он повреждён; причина в журнале). */
    public static ItemAnimData load(String id) {
        String path = path(id);
        try (InputStream in = ItemAnimLoader.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            double fps = root.get("fps").getAsDouble();
            JsonArray clip = root.getAsJsonArray("clip");
            ItemAnimClip c = new ItemAnimClip(fps, clip.get(0).getAsInt(), clip.get(1).getAsInt());
            JsonObject cam = root.getAsJsonObject("camera");
            RigidTrack camera = new RigidTrack(flat(cam.getAsJsonArray("t")), flat(cam.getAsJsonArray("r")), ones(cam.getAsJsonArray("t").size()));
            RigidTrack motion = null;
            if (root.has("cameraMotion") && !root.get("cameraMotion").isJsonNull()) {
                JsonObject m = root.getAsJsonObject("cameraMotion");
                motion = new RigidTrack(flat(m.getAsJsonArray("t")), flat(m.getAsJsonArray("r")), ones(m.getAsJsonArray("t").size()));
            }
            List<ItemAnimData.RigidPart> rigid = new ArrayList<>();
            List<SkinnedPart> skinned = new ArrayList<>();
            for (JsonElement e : root.getAsJsonArray("objects")) {
                JsonObject o = e.getAsJsonObject();
                String name = o.get("name").getAsString();
                String texture = o.get("texture").getAsString();
                boolean pixel = o.has("pixel") && o.get("pixel").getAsBoolean();
                boolean blend = o.has("blend") && o.get("blend").getAsBoolean();
                float[] color = o.has("color") && !o.get("color").isJsonNull() ? floats(o.getAsJsonArray("color")) : null;
                float[] pos = floats(o.getAsJsonArray("positions"));
                float[] nor = floats(o.getAsJsonArray("normals"));
                float[] uv = floats(o.getAsJsonArray("uvs"));
                int[] idx = ints(o.getAsJsonArray("indices"));
                if ("skinned".equals(o.get("kind").getAsString())) {
                    JsonArray tracks = o.getAsJsonArray("jointTracks");
                    RigidTrack[] jt = new RigidTrack[tracks.size()];
                    for (int i = 0; i < jt.length; i++) {
                        jt[i] = track(tracks.get(i).getAsJsonObject());
                    }
                    skinned.add(new SkinnedPart(name, texture, pixel, blend, pos, nor, uv, idx, ints(o.getAsJsonArray("joints")),
                            floats(o.getAsJsonArray("weights")), jt));
                } else {
                    PdaPart mesh = new PdaPart(name, texture, pos, nor, uv, idx, track(o.getAsJsonObject("track")), color);
                    RevealTrack reveal = o.has("reveal") ? new RevealTrack(ints(o.getAsJsonArray("reveal"))) : null;
                    rigid.add(new ItemAnimData.RigidPart(mesh, pixel, blend, reveal));
                }
            }
            LOG.info("Item animation {}: {} rigid and {} bending parts, clip {}..{} at {} fps, camera motion: {}", id, rigid.size(),
                    skinned.size(), c.first, c.last, fps, motion != null);
            return new ItemAnimData(id, c, camera, cam.get("fovY").getAsDouble(), motion, rigid, skinned);
        } catch (Exception e) {
            LOG.error("Item animation: could not read " + path + ", the animation is not shown", e);
            return null;
        }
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

    private ItemAnimLoader() {
    }
}
