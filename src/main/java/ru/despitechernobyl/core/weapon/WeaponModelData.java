package ru.despitechernobyl.core.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;

/**
 * Готовая модель оружия от первого лица (файл weapon.json, его делает tools/prepare_weapon.py): части с группами,
 * дорожки, камера, дыхание и кадры действий. Это данные (ядро): без Minecraft.
 *
 * Положение части: у частей с {@link Part#rel} это {@code корень(основной кадр) * дорожка части(кадр канала)}, поэтому затвор и
 * гильзу можно двигать по своему кадру, не отрывая от оружия; у остальных (руки) просто дорожка на основном кадре.
 */
public final class WeaponModelData {

    public static final String CHANNEL_MAIN = "main";
    public static final String CHANNEL_BOLT = "bolt";
    public static final String CHANNEL_CASING = "casing";

    /** Одна часть модели. */
    public static final class Part {
        public final PdaPart mesh;
        public final String group;
        public final String channel;
        public final boolean rel;
        /** Рисуется сложением цветов, без света и записи глубины (луч лазера). */
        public final boolean additive;

        public Part(PdaPart mesh, String group, String channel, boolean rel, boolean additive) {
            this.mesh = mesh;
            this.group = group;
            this.channel = channel;
            this.rel = rel;
            this.additive = additive;
        }
    }

    public final String id;
    public final WeaponClips clips;
    public final RigidTrack camera;
    public final double fovY;
    public final RigidTrack root;
    /** Поправка вида от дыхания (петля) или null. */
    public final RigidTrack breath;
    public final int breathFrames;
    public final List<Part> parts;

    public WeaponModelData(String id, WeaponClips clips, RigidTrack camera, double fovY, RigidTrack root,
                           RigidTrack breath, int breathFrames, List<Part> parts) {
        this.id = id;
        this.clips = clips;
        this.camera = camera;
        this.fovY = fovY;
        this.root = root;
        this.breath = breath;
        this.breathFrames = breathFrames;
        this.parts = Collections.unmodifiableList(new ArrayList<>(parts));
    }

    /** Кадр для части по её каналу. */
    public static double channelFrame(String channel, double main, double bolt, double casing) {
        if (CHANNEL_BOLT.equals(channel)) {
            return bolt;
        }
        if (CHANNEL_CASING.equals(channel)) {
            return casing;
        }
        return main;
    }
}
