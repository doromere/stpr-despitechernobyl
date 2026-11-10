package ru.despitechernobyl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import ru.despitechernobyl.core.weapon.Attachment;
import ru.despitechernobyl.core.weapon.AttachmentSet;
import ru.despitechernobyl.core.weapon.WeaponModelData;
import ru.despitechernobyl.core.weapon.WeaponSpec;
import ru.despitechernobyl.mc.client.weapon.WeaponModelLoader;
import ru.despitechernobyl.mc.weapon.WeaponCatalog;

/**
 * Проверка ресурсов оружия для КАЖДОГО оружия из weapons.json: модель weapons/&lt;имя&gt;/weapon.json читается, части и обвесы
 * согласованы, кадры и текстуры на месте. Пока оружия в игре нет (weapons.json пуст), цикл ничего не проверяет: каталог просто
 * должен читаться. Появится оружие, и все эти проверки включатся сами.
 */
public class WeaponResourcesTest {

    @Test
    public void catalogLoadsAndEveryWeaponHasItsModel() {
        assertNotNull(WeaponCatalog.all());
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            assertNotNull("weapons/" + spec.id + "/weapon.json", WeaponModelLoader.load(spec.id));
            assertEquals(spec, WeaponCatalog.byItem(spec.itemId));
        }
    }

    @Test
    public void modelGroupsMatchTheAttachments() {
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            WeaponModelData model = WeaponModelLoader.load(spec.id);
            Set<String> modelGroups = new HashSet<>();
            for (WeaponModelData.Part p : model.parts) {
                modelGroups.add(p.group);
            }
            Set<String> known = new HashSet<>(spec.layout.alwaysGroups());
            for (Attachment a : spec.layout.attachments()) {
                known.addAll(a.groups);
                known.addAll(a.toggleGroups);
                for (String g : a.groups) {
                    assertTrue(spec.id + ": в модели нет группы " + g + " для обвеса " + a.id, modelGroups.contains(g));
                }
                for (String g : a.toggleGroups) {
                    assertTrue(spec.id + ": в модели нет группы " + g, modelGroups.contains(g));
                }
            }
            for (String slot : spec.layout.slotsWithDefaults()) {
                known.add(spec.layout.fallbackGroup(slot));
                assertTrue(spec.id + ": в модели нет штатной группы " + spec.layout.fallbackGroup(slot),
                        modelGroups.contains(spec.layout.fallbackGroup(slot)));
            }
            for (String g : modelGroups) {
                assertTrue(spec.id + ": часть модели в группе " + g + ", которой нет ни в основе, ни в обвесах (её никогда не покажут)",
                        known.contains(g));
            }
        }
    }

    @Test
    public void withoutAttachmentsOnlyBaseArmsAndStandardPartsShow() {
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            WeaponModelData model = WeaponModelLoader.load(spec.id);
            AttachmentSet bare = new AttachmentSet(spec.layout);
            bare.clear();
            Set<String> allowed = new HashSet<>(spec.layout.alwaysGroups());
            for (String slot : spec.layout.slotsWithDefaults()) {
                allowed.add(spec.layout.fallbackGroup(slot));
            }
            for (WeaponModelData.Part p : model.parts) {
                assertEquals(spec.id + ": " + p.mesh.name + " (" + p.group + ")", allowed.contains(p.group), bare.isGroupVisible(p.group));
            }
        }
    }

    @Test
    public void clipsFitTheRecordingAndTracksAreSane() {
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            WeaponModelData model = WeaponModelLoader.load(spec.id);
            int frames = model.root.frameCount();
            assertTrue(model.clips.fps > 0);
            assertTrue(spec.id + ": осмотр выходит за запись", model.clips.inspectEnd <= frames - 1);
            assertTrue(spec.id + ": перезарядка выходит за запись", model.clips.reloadEnd <= frames - 1);
            assertTrue(spec.id + ": гильза выходит за запись", model.clips.casingEnd <= frames - 1);
            assertTrue(model.fovY > 20 && model.fovY < 100);
            boolean bolt = false;
            boolean casing = false;
            for (WeaponModelData.Part p : model.parts) {
                bolt |= p.channel.equals(WeaponModelData.CHANNEL_BOLT);
                casing |= p.channel.equals(WeaponModelData.CHANNEL_CASING);
                int tc = p.mesh.track.frameCount();
                assertTrue(p.mesh.name + ": дорожка 1 кадр или все " + frames, tc == 1 || tc == frames);
                assertEquals(p.mesh.name, p.group.equals("laser_beam") || p.additive, p.additive);
            }
            assertTrue(spec.id + ": нет части затвора (канал bolt)", bolt);
            assertTrue(spec.id + ": нет части гильзы (канал casing)", casing);
        }
    }

    /** Поправка вида от дыхания не должна менять размер сцены и должна начинаться с нуля (две ошибки первой версии: оружие пропадало). */
    @Test
    public void breathCorrectionStartsFromZeroKeepsSizeAndStaysSmall() {
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            WeaponModelData model = WeaponModelLoader.load(spec.id);
            if (model.breath == null) {
                continue;
            }
            float[] m = new float[16];
            model.breath.sampleMatrix(0, m);
            for (int i = 0; i < 16; i++) {
                assertEquals(spec.id + ": элемент " + i, (i % 5 == 0) ? 1.0 : 0.0, m[i], 1e-3);
            }
            for (int f = 0; f < model.breathFrames; f += 17) {
                model.breath.sampleMatrix(f, m);
                for (int c = 0; c < 3; c++) {
                    double len = Math.sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2]);
                    assertEquals(spec.id + ": столбец " + c + " кадра " + f, 1.0, len, 1e-3);
                }
                assertTrue(spec.id + ": сдвиг дыхания", Math.sqrt(m[12] * m[12] + m[13] * m[13] + m[14] * m[14]) < 0.2);
            }
        }
    }

    @Test
    public void everyTextureFileExists() {
        for (WeaponSpec spec : WeaponCatalog.all().values()) {
            WeaponModelData model = WeaponModelLoader.load(spec.id);
            String dir = "/assets/" + Reference.MOD_ID + "/" + WeaponModelLoader.textureDir(spec.id);
            for (WeaponModelData.Part p : model.parts) {
                if (p.mesh.color != null || p.mesh.texture.contains(":")) {
                    continue; // однотонная часть или текстура из самой игры
                }
                assertNotNull("нет текстуры " + dir + p.mesh.texture + ".png",
                        WeaponResourcesTest.class.getResourceAsStream(dir + p.mesh.texture + ".png"));
            }
        }
    }
}
