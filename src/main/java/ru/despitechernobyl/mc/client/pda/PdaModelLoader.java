package ru.despitechernobyl.mc.client.pda;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaClipId;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Читает assets/despitechernobyl/pda/pda_v2.json (60 FPS, 10 клипов, tools/prepare_pda.py)
 * и старый формат pda.json (для совместимости с другими сценами).
 * При ошибке в файле игра не падает: ПДА просто не работает, причина пишется в лог.
 */
public final class PdaModelLoader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String PATH = "/assets/" + Reference.MOD_ID + "/pda/pda.json";
    private static final String PATH_V2 = "/assets/" + Reference.MOD_ID + "/pda/pda_v2.json";

    /** Загружает новую многоклиповую 60 FPS модель ПДА (pda_v2.json) или null при ошибке. */
    public static PdaV2Model loadV2() {
        try (InputStream in = PdaModelLoader.class.getResourceAsStream(PATH_V2)) {
            if (in == null) {
                LOG.warn("PDA v2: {} not found", PATH_V2);
                return null;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            double fps = root.get("fps").getAsDouble();
            double fovY = root.has("fovY") ? root.get("fovY").getAsDouble() : ModConfig.Pda.DEFAULT_FOV;
            RigidTrack identityTrack = new RigidTrack(
                    new float[] {0f, 0f, 0f}, new float[] {0f, 0f, 0f, 1f}, new float[] {1f, 1f, 1f});

            List<PdaV2Model.RigidMesh> rigidParts = new ArrayList<>();
            for (com.google.gson.JsonElement el : root.getAsJsonArray("rigidParts")) {
                JsonObject o = el.getAsJsonObject();
                PdaPart mesh = new PdaPart(
                        o.get("name").getAsString(),
                        o.get("texture").getAsString(),
                        floats(o.getAsJsonArray("positions")),
                        floats(o.getAsJsonArray("normals")),
                        floats(o.getAsJsonArray("uvs")),
                        ints(o.getAsJsonArray("indices")),
                        identityTrack,
                        null);
                boolean pixel = o.has("pixel") && o.get("pixel").getAsBoolean();
                boolean blend = o.has("blend") && o.get("blend").getAsBoolean();
                rigidParts.add(new PdaV2Model.RigidMesh(mesh, pixel, blend));
            }

            List<PdaV2Model.SkinnedMesh> skinnedParts = new ArrayList<>();
            for (com.google.gson.JsonElement el : root.getAsJsonArray("skinnedParts")) {
                JsonObject o = el.getAsJsonObject();
                int jointCount = o.getAsJsonArray("jointNames").size();
                skinnedParts.add(new PdaV2Model.SkinnedMesh(
                        o.get("name").getAsString(),
                        o.get("texture").getAsString(),
                        o.has("pixel") && o.get("pixel").getAsBoolean(),
                        o.has("blend") && o.get("blend").getAsBoolean(),
                        floats(o.getAsJsonArray("positions")),
                        floats(o.getAsJsonArray("normals")),
                        floats(o.getAsJsonArray("uvs")),
                        ints(o.getAsJsonArray("indices")),
                        ints(o.getAsJsonArray("joints")),
                        floats(o.getAsJsonArray("weights")),
                        jointCount));
            }

            JsonObject sc = root.getAsJsonObject("screenPart");
            PdaV2Model.ScreenMesh screen = new PdaV2Model.ScreenMesh(
                    sc.get("name").getAsString(),
                    floats(sc.getAsJsonArray("positions")),
                    floats(sc.getAsJsonArray("normals")),
                    floats(sc.getAsJsonArray("uvs")),
                    ints(sc.getAsJsonArray("indices")),
                    floats(sc.getAsJsonArray("corners")));

            JsonObject clipsObj = root.getAsJsonObject("clips");
            EnumMap<PdaClipId, PdaV2Model.ClipData> clips = new EnumMap<>(PdaClipId.class);
            for (PdaClipId clipId : PdaClipId.values()) {
                if (!clipsObj.has(clipId.key)) {
                    LOG.warn("PDA v2: missing clip '{}'", clipId.key);
                    continue;
                }
                JsonObject co = clipsObj.getAsJsonObject(clipId.key);
                int frames = co.get("frames").getAsInt();
                JsonArray rtArr = co.getAsJsonArray("rigidTracks");
                RigidTrack[] rigidTracks = new RigidTrack[rtArr.size()];
                for (int i = 0; i < rigidTracks.length; i++) {
                    rigidTracks[i] = readTrack(rtArr.get(i).getAsJsonObject());
                }
                JsonArray stArr = co.getAsJsonArray("skinnedJointTracks");
                RigidTrack[][] skinnedTracks = new RigidTrack[stArr.size()][];
                for (int i = 0; i < skinnedTracks.length; i++) {
                    JsonArray jtArr = stArr.get(i).getAsJsonArray();
                    skinnedTracks[i] = new RigidTrack[jtArr.size()];
                    for (int j = 0; j < skinnedTracks[i].length; j++) {
                        skinnedTracks[i][j] = readTrack(jtArr.get(j).getAsJsonObject());
                    }
                }
                RigidTrack screenTrack = readTrack(co.getAsJsonObject("screenTrack"));
                RigidTrack camTrack = co.has("cameraMotion") ? readTrack(co.getAsJsonObject("cameraMotion")) : identityTrack;
                clips.put(clipId, new PdaV2Model.ClipData(frames, rigidTracks, skinnedTracks, screenTrack, camTrack));
            }

            LOG.info("PDA v2: loaded {} rigid parts, {} skinned parts, {} clips at {} fps (fovY={})",
                    rigidParts.size(), skinnedParts.size(), clips.size(), fps, fovY);
            return new PdaV2Model(fps, fovY, "textures/pda/", rigidParts, skinnedParts, screen, clips);
        } catch (Exception e) {
            LOG.error("PDA v2: could not read pda_v2.json", e);
            return null;
        }
    }

    private static RigidTrack readTrack(JsonObject t) {
        return new RigidTrack(
                flatFloats(t.getAsJsonArray("t")),
                flatFloats(t.getAsJsonArray("r")),
                flatFloats(t.getAsJsonArray("s")));
    }

    /** Возвращает модель старого формата или null, если файла нет или он повреждён. */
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
