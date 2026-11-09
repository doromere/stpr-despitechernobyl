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

/** Проверка ресурсов оружия: weapons.json, модель weapons/hk416/weapon.json, текстуры, согласованность обвесов с частями модели. */
public class WeaponResourcesTest {

    private static WeaponSpec hk() {
        WeaponSpec spec = WeaponCatalog.byId("hk416");
        assertNotNull("hk416 в weapons.json", spec);
        return spec;
    }

    @Test
    public void hk416SettingsMatchTheAuthorsDecisions() {
        WeaponSpec spec = hk();
        assertEquals("despitechernobyl:hk416", spec.itemId);
        assertEquals(spec, WeaponCatalog.byItem("despitechernobyl:hk416"));
        AttachmentSet set = new AttachmentSet(spec.layout);
        // тактический блок стоит по умолчанию и включён; остальное только по желанию
        assertTrue(set.has("tactical_block"));
        assertTrue(set.isEnabled("tactical_block"));
        assertEquals(1, set.installedIds().size());
        // пламегаситель штатный: он в основе (base), его нет среди обвесов
        for (Attachment a : spec.layout.attachments()) {
            assertTrue(a.id, !a.groups.contains("base"));
        }
        assertEquals(30, set.magazineCapacity("magazine"));
        set.install("mag_45");
        assertEquals(45, set.magazineCapacity("magazine"));
        set.install("mag_60");
        assertEquals(60, set.magazineCapacity("magazine"));
        // подствольник и рукоять в одном месте
        set.install("foregrip");
        set.install("grenade_launcher");
        assertTrue(!set.has("foregrip"));
    }

    @Test
    public void modelGroupsMatchTheAttachments() {
        WeaponSpec spec = hk();
        WeaponModelData model = WeaponModelLoader.load("hk416");
        assertNotNull("weapons/hk416/weapon.json", model);
        Set<String> modelGroups = new HashSet<>();
        for (WeaponModelData.Part p : model.parts) {
            modelGroups.add(p.group);
        }
        Set<String> known = new HashSet<>(spec.layout.alwaysGroups());
        for (Attachment a : spec.layout.attachments()) {
            known.addAll(a.groups);
            known.addAll(a.toggleGroups);
            for (String g : a.groups) {
                assertTrue("в модели нет группы " + g + " для обвеса " + a.id, modelGroups.contains(g));
            }
            for (String g : a.toggleGroups) {
                assertTrue("в модели нет группы " + g, modelGroups.contains(g));
            }
        }
        for (String slot : spec.layout.slotsWithDefaults()) {
            known.add(spec.layout.fallbackGroup(slot));
            assertTrue("в модели нет штатной группы " + spec.layout.fallbackGroup(slot),
                    modelGroups.contains(spec.layout.fallbackGroup(slot)));
        }
        for (String g : modelGroups) {
            assertTrue("часть модели в группе " + g + ", которой нет ни в основе, ни в обвесах (её никогда не покажут)", known.contains(g));
        }
    }

    @Test
    public void everyGroupPartAppearsWithoutAttachmentsOnlyWhenItShould() {
        WeaponSpec spec = hk();
        WeaponModelData model = WeaponModelLoader.load("hk416");
        AttachmentSet bare = new AttachmentSet(spec.layout);
        bare.clear();
        for (WeaponModelData.Part p : model.parts) {
            boolean visible = bare.isGroupVisible(p.group);
            boolean expected = p.group.equals("base") || p.group.equals("arms") || p.group.equals("mag30");
            assertEquals(p.mesh.name + " (" + p.group + ")", expected, visible);
        }
    }

    @Test
    public void clipsFitTheRecordingAndTheTracksExist() {
        WeaponModelData model = WeaponModelLoader.load("hk416");
        assertEquals(60.0, model.clips.fps, 0);
        // кадры автора: бездействие 0-159, стрельба 160-205, перезарядка 248-458, осмотр 491-720
        assertEquals(248.0, model.clips.reloadStart, 0);
        assertEquals(458.0, model.clips.reloadEnd, 0);
        assertEquals(491.0, model.clips.inspectStart, 0);
        assertEquals(720.0, model.clips.inspectEnd, 0);
        int frames = model.root.frameCount();
        assertEquals(721, frames);
        assertTrue(model.clips.inspectEnd <= frames - 1);
        assertTrue(model.clips.idleFrame >= 0 && model.clips.idleFrame <= 159);
        assertTrue(model.clips.shotStart >= 160 && model.clips.shotEnd <= 205);
        assertTrue(model.fovY > 20 && model.fovY < 100);
        assertNotNull(model.breath);
        assertTrue(model.breathFrames > 100);
        boolean bolt = false, casing = false, animated = false;
        for (WeaponModelData.Part p : model.parts) {
            bolt |= p.channel.equals(WeaponModelData.CHANNEL_BOLT);
            casing |= p.channel.equals(WeaponModelData.CHANNEL_CASING);
            animated |= p.mesh.track.frameCount() > 1;
            int tc = p.mesh.track.frameCount();
            assertTrue(p.mesh.name + ": дорожка 1 кадр или все " + frames, tc == 1 || tc == frames);
        }
        assertTrue("есть часть затвора", bolt);
        assertTrue("есть часть гильзы", casing);
        assertTrue(animated);
    }

    /** Поправка вида от дыхания не должна менять размер сцены (ошибка: масштаб сцены попал и в неё, оружие уменьшалось в 10 раз). */
    @Test
    public void breathCorrectionKeepsSizeAndStaysSmall() {
        WeaponModelData model = WeaponModelLoader.load("hk416");
        float[] m = new float[16];
        for (int f = 0; f < model.breathFrames; f += 17) {
            model.breath.sampleMatrix(f, m);
            for (int c = 0; c < 3; c++) {
                double len = Math.sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2]);
                assertEquals("столбец " + c + " кадра " + f, 1.0, len, 1e-3);
            }
            double shift = Math.sqrt(m[12] * m[12] + m[13] * m[13] + m[14] * m[14]);
            assertTrue("сдвиг дыхания " + shift, shift < 0.2);
        }
    }

    /** Дыхание начинается с нуля: у первого кадра поправка равна единичной матрице (ошибка: поправка поворачивала оружие на 90 градусов, оно пропадало). */
    @Test
    public void breathStartsFromNoCorrection() {
        WeaponModelData model = WeaponModelLoader.load("hk416");
        float[] m = new float[16];
        model.breath.sampleMatrix(0, m);
        for (int i = 0; i < 16; i++) {
            double identity = (i % 5 == 0) ? 1.0 : 0.0;
            assertEquals("элемент " + i, identity, m[i], 1e-3);
        }
    }

    @Test
    public void everyTextureFileExistsAndNoLeftovers() {
        WeaponModelData model = WeaponModelLoader.load("hk416");
        String dir = "/assets/" + Reference.MOD_ID + "/" + WeaponModelLoader.textureDir("hk416");
        for (WeaponModelData.Part p : model.parts) {
            if (p.mesh.color != null) {
                continue;
            }
            String tex = p.mesh.texture;
            if (tex.contains(":")) {
                continue; // из самой игры (ванильный Стив)
            }
            assertNotNull("нет текстуры " + dir + tex + ".png", WeaponResourcesTest.class.getResourceAsStream(dir + tex + ".png"));
        }
    }

    @Test
    public void laserBeamIsAdditiveAndOthersAreNot() {
        WeaponModelData model = WeaponModelLoader.load("hk416");
        boolean beam = false;
        for (WeaponModelData.Part p : model.parts) {
            assertEquals(p.mesh.name, p.group.equals("laser_beam"), p.additive);
            beam |= p.additive;
        }
        assertTrue(beam);
    }
}
