package ru.despitechernobyl.core.itemanim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;

/**
 * Готовая анимация применения предмета (файл item_anims/&lt;имя&gt;/anim.json, его делает tools/prepare_item_anim.py):
 * жёсткие части, гнущиеся части (руки), камера и её движение, кадры ролика. Это данные (ядро): без Minecraft.
 */
public final class ItemAnimData {

    /** Жёсткая часть: сетка с дорожкой и как её рисовать. */
    public static final class RigidPart {
        public final PdaPart mesh;
        public final boolean pixel;
        public final boolean blend;
        /** Появление по граням (модификатор Build) или null: часть видна целиком. */
        public final RevealTrack reveal;

        public RigidPart(PdaPart mesh, boolean pixel, boolean blend) {
            this(mesh, pixel, blend, null);
        }

        public RigidPart(PdaPart mesh, boolean pixel, boolean blend, RevealTrack reveal) {
            if (reveal != null && reveal.maxVisible() > mesh.indices.length / 3) {
                throw new IllegalArgumentException("reveal track shows more triangles than part " + mesh.name + " has");
            }
            this.mesh = mesh;
            this.pixel = pixel;
            this.blend = blend;
            this.reveal = reveal;
        }

        /** Сколько первых треугольников рисовать на кадре (все, если части не нужно появляться по граням). */
        public int visibleTriangles(double frame) {
            int all = mesh.indices.length / 3;
            return reveal == null ? all : Math.min(all, reveal.visibleTriangles(frame));
        }
    }

    public final String id;
    public final ItemAnimClip clip;
    public final RigidTrack camera;
    public final double fovY;
    /** Движение камеры (поворот и сдвиг в её осях от первого кадра ролика) или null. */
    public final RigidTrack cameraMotion;
    public final List<RigidPart> rigid;
    public final List<SkinnedPart> skinned;

    public ItemAnimData(String id, ItemAnimClip clip, RigidTrack camera, double fovY, RigidTrack cameraMotion,
                        List<RigidPart> rigid, List<SkinnedPart> skinned) {
        this.id = id;
        this.clip = clip;
        this.camera = camera;
        this.fovY = fovY;
        this.cameraMotion = cameraMotion;
        this.rigid = Collections.unmodifiableList(new ArrayList<>(rigid));
        this.skinned = Collections.unmodifiableList(new ArrayList<>(skinned));
    }
}
