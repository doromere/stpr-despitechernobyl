package ru.despitechernobyl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.itemanim.ItemAnimData;
import ru.despitechernobyl.core.itemanim.SkinnedPart;
import ru.despitechernobyl.mc.client.itemanim.ItemAnimLoader;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;

/** Ролики применения предметов (item_anims/&lt;имя&gt;/anim.json): читаются, кадры и текстуры на месте, у предмета есть время применения. */
public class ItemAnimResourcesTest {

    private static String[] ids() {
        File dir = new File("src/main/resources/assets/" + Reference.MOD_ID + "/item_anims");
        String[] names = dir.list();
        return names == null ? new String[0] : names;
    }

    @Test
    public void antiRadHasItsAnimation() {
        assertTrue(ItemAnimLoader.exists("anti_rad"));
        ItemAnimData m = ItemAnimLoader.load("anti_rad");
        assertNotNull(m);
        assertEquals(1, m.clip.first);
        assertEquals(200, m.clip.last);
        assertNotNull("движение камеры из ролика", m.cameraMotion);
        assertEquals(1, m.skinned.size()); // руки гнутся в локтях
        // автор: применение длится 2.5 секунды
        ItemSpec spec = ModItemCatalog.get().get("despitechernobyl:anti_rad");
        assertEquals(2.5, spec.getUseSeconds(), 1e-9);
    }

    @Test
    public void medkitHasItsAnimation() {
        assertTrue(ItemAnimLoader.exists("medkit"));
        ItemAnimData m = ItemAnimLoader.load("medkit");
        assertNotNull(m);
        assertEquals(1, m.clip.first);
        assertEquals(120, m.clip.last);
        assertNotNull("движение камеры из ролика (камера взята из .blend автора)", m.cameraMotion);
        assertEquals(1, m.skinned.size());
        // ролик автора 2 секунды (кадры 1..120 при 60 к/с), применение столько же
        ItemSpec spec = ModItemCatalog.get().get("despitechernobyl:medkit");
        assertEquals(2.0, spec.getUseSeconds(), 1e-9);
    }

    @Test
    public void bandageWrapsAroundTheArmStepByStep() {
        ItemAnimData m = ItemAnimLoader.load("bandage");
        assertNotNull(m);
        assertEquals(1, m.clip.first);
        assertEquals(150, m.clip.last);
        assertNotNull("движение камеры из ролика (камера взята из .blend автора)", m.cameraMotion);
        ItemAnimData.RigidPart wrap = null;
        for (ItemAnimData.RigidPart p : m.rigid) {
            if (p.mesh.name.equals("bandage_wrap")) {
                wrap = p;
            }
        }
        assertNotNull("намотка бинта на предплечье", wrap);
        assertNotNull("намотка появляется по граням (модификатор Build)", wrap.reveal);
        int all = wrap.mesh.indices.length / 3;
        assertEquals(0, wrap.visibleTriangles(63));                     // в Blender первые грани на кадре 64
        assertTrue(wrap.visibleTriangles(90) > 0 && wrap.visibleTriangles(90) < all);
        assertEquals(all, wrap.visibleTriangles(127));                  // к 127-му бинт намотан полностью
        assertEquals(all, wrap.visibleTriangles(150));
        // ролик автора 2,5 секунды (кадры 1..150 при 60 к/с), применение столько же
        ItemSpec spec = ModItemCatalog.get().get("despitechernobyl:bandage");
        assertEquals(2.5, spec.getUseSeconds(), 1e-9);
    }

    @Test
    public void antidoteHasItsAnimation() {
        ItemAnimData m = ItemAnimLoader.load("antidote");
        assertNotNull(m);
        assertEquals(1, m.clip.first);
        assertEquals(150, m.clip.last);
        assertNotNull("движение камеры из ролика (камера взята из .blend автора)", m.cameraMotion);
        assertEquals(1, m.skinned.size());
        boolean blister = false;
        for (ItemAnimData.RigidPart p : m.rigid) {
            blister |= p.mesh.name.equals("PackageFront_low") && p.blend; // прозрачный пластик блистера рисуется последним
        }
        assertTrue("прозрачная крышка блистера", blister);
        // ролик автора 2,5 секунды (кадры 1..150 при 60 к/с), применение столько же
        ItemSpec spec = ModItemCatalog.get().get("despitechernobyl:antidote");
        assertEquals(2.5, spec.getUseSeconds(), 1e-9);
    }

    @Test
    public void everyAnimationIsConsistent() {
        for (String id : ids()) {
            ItemAnimData m = ItemAnimLoader.load(id);
            assertNotNull(id, m);
            ItemSpec spec = ModItemCatalog.get().get(Reference.MOD_ID + ":" + id);
            assertNotNull("ролик " + id + " без предмета в items.json", spec);
            assertTrue("у предмета " + id + " нет времени применения (useSeconds)", spec.getUseSeconds() > 0);
            String dir = "/assets/" + Reference.MOD_ID + "/" + ItemAnimLoader.textureDir(id);
            for (ItemAnimData.RigidPart p : m.rigid) {
                int frames = p.mesh.track.frameCount();
                assertTrue(p.mesh.name, frames == 1 || frames > m.clip.last);
                if (p.mesh.color == null) {
                    assertNotNull("нет текстуры " + p.mesh.texture, ItemAnimResourcesTest.class.getResourceAsStream(dir + p.mesh.texture + ".png"));
                }
            }
            for (SkinnedPart p : m.skinned) {
                assertNotNull("нет текстуры " + p.texture, ItemAnimResourcesTest.class.getResourceAsStream(dir + p.texture + ".png"));
                for (int v = 0; v < p.vertexCount(); v++) {
                    float sum = p.weights[v * 4] + p.weights[v * 4 + 1] + p.weights[v * 4 + 2] + p.weights[v * 4 + 3];
                    assertEquals(p.name + " вершина " + v, 1.0, sum, 2e-3);
                }
            }
            if (m.cameraMotion != null) {
                float[] mat = new float[16];
                m.cameraMotion.sampleMatrix(m.clip.first, mat);
                for (int i = 0; i < 16; i++) {
                    assertEquals(id + ": движение камеры на первом кадре ролика должно быть нулевым, элемент " + i,
                            (i % 5 == 0) ? 1.0 : 0.0, mat[i], 1e-3);
                }
            }
        }
    }
}
