package ru.despitechernobyl.mc.client.anomaly;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;

/**
 * Модель «Жгучего пуха» автора (сетка из .glb: вершины, развёртка, треугольники). Файлы делает {@code tools/prepare_fuzz_model.py}:
 * {@code assets/despitechernobyl/fuzz_model/fuzz.json} (сетка) и {@code textures/fuzz_model/fuzz.png} (тёмно-серая прозрачная текстура). Модель из X-Ray,
 * поэтому в репозиторий она не попадает (папки в {@code .gitignore}), и пока файлов нет, {@link #get()} возвращает {@code null}, а {@link FuzzRenderer}
 * рисует запасной пух из прядей.
 * <p>
 * Размеры в единицах модели (метры): {@link #top} и {@link #bottom} это верх (у потолка) и низ, {@link #radius} это средний радиус по горизонтали;
 * по ним клиент подгоняет модель под зону маркера. Для колыхания у каждой вершины заранее посчитана доля длины {@link #h} (0 у потолка, 1 внизу).
 */
@SideOnly(Side.CLIENT)
final class FuzzModel {

    static final ResourceLocation DATA = new ResourceLocation(Reference.MOD_ID, "fuzz_model/fuzz.json");
    static final ResourceLocation TEXTURE = new ResourceLocation(Reference.MOD_ID, "textures/fuzz_model/fuzz.png");
    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    /** Вершины подряд: x, y, z. */
    final float[] pos;
    /** Развёртка: u, v на вершину (выходит за 0..1, поэтому текстура повторяется). */
    final float[] uv;
    /** Треугольники: по три индекса вершин. */
    final int[] idx;
    /** Доля длины от потолка вниз для каждой вершины, 0..1. */
    final float[] h;
    /** Степень изгиба для каждой вершины (h в степени 1.5, заранее). */
    final float[] bend;
    final double top;
    final double bottom;
    final double radius;

    private static FuzzModel instance;
    private static boolean tried;

    private FuzzModel(float[] pos, float[] uv, int[] idx, double top, double bottom, double radius) {
        this.pos = pos;
        this.uv = uv;
        this.idx = idx;
        this.top = top;
        this.bottom = bottom;
        this.radius = radius;
        int n = pos.length / 3;
        h = new float[n];
        bend = new float[n];
        double span = Math.max(1.0e-6, top - bottom);
        for (int i = 0; i < n; i++) {
            double f = Math.max(0.0, Math.min(1.0, (top - pos[i * 3 + 1]) / span));
            h[i] = (float) f;
            bend[i] = (float) ru.despitechernobyl.core.anomaly.FuzzSway.bend(f);
        }
    }

    int vertexCount() {
        return pos.length / 3;
    }

    /** Модель, если её файлы есть (загружается один раз при первом вызове); иначе {@code null}. */
    static FuzzModel get() {
        if (!tried) {
            tried = true;
            // для сравнения и проверок можно запустить игру с -Ddespitechernobyl.fuzzModel=off: тогда модель не берётся и рисуются пряди запасного вида
            instance = "off".equalsIgnoreCase(System.getProperty("despitechernobyl.fuzzModel")) ? null : load();
        }
        return instance;
    }

    private static FuzzModel load() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            mc.getResourceManager().getResource(TEXTURE).close(); // без текстуры модель не нужна (иначе будет «фиолетовая клетка»)
            IResource res = mc.getResourceManager().getResource(DATA);
            JsonObject o;
            try (InputStreamReader r = new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8)) {
                o = new JsonParser().parse(r).getAsJsonObject();
            } finally {
                res.close();
            }
            float[] pos = floats(o.getAsJsonArray("positions"));
            float[] uv = floats(o.getAsJsonArray("uvs"));
            JsonArray ia = o.getAsJsonArray("indices");
            int[] idx = new int[ia.size()];
            for (int i = 0; i < idx.length; i++) {
                idx[i] = ia.get(i).getAsInt();
            }
            int n = pos.length / 3;
            if (pos.length % 3 != 0 || uv.length != n * 2 || idx.length % 3 != 0) {
                throw new IllegalStateException("sizes do not match");
            }
            for (int i : idx) {
                if (i < 0 || i >= n) {
                    throw new IllegalStateException("index out of range");
                }
            }
            FuzzModel m = new FuzzModel(pos, uv, idx, o.get("top").getAsDouble(), o.get("bottom").getAsDouble(), o.get("radius").getAsDouble());
            LOG.info("Burnt fuzz model loaded: {} vertices, {} triangles", n, idx.length / 3);
            return m;
        } catch (IOException e) {
            LOG.info("Burnt fuzz model files not found (run tools/prepare_fuzz_model.py), using the fallback strands");
            return null;
        } catch (RuntimeException e) {
            LOG.error("Burnt fuzz model is broken, using the fallback strands: {}", e.toString());
            return null;
        }
    }

    private static float[] floats(JsonArray a) {
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }
}
