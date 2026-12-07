package ru.despitechernobyl.core.npc;

/**
 * Дополнительная внешность и слоты под будущие 3D-броню, 3D-оружие и 3D-объекты на NPC (чистое ядро, без Minecraft).
 * Сохраняется уже сейчас, чтобы при добавлении первых .glb-моделей брони и оружия
 * не пришлось переделывать NPC, сохранения мира и интерфейс студии.
 */
public final class NpcVisualGear {

    public static final int DEFAULT_TINT = 0xFFFFFF;
    public static final float MIN_PART_SCALE = 0.75F;
    public static final float MAX_PART_SCALE = 1.25F;

    public static final NpcVisualGear DEFAULT = new Builder().build();

    private final String overlayTexture;
    private final int tintColor;
    private final float headScale;
    private final float bodyScale;
    private final float armScale;

    // Слоты под будущие 3D-модели (.glb)
    private final String armorModelId;
    private final String rightHandModelId;
    private final String leftHandModelId;
    private final String backModelId;

    private NpcVisualGear(Builder b) {
        this.overlayTexture = trim(b.overlayTexture, 200);
        this.tintColor = b.tintColor & 0xFFFFFF;
        this.headScale = clampScale(b.headScale);
        this.bodyScale = clampScale(b.bodyScale);
        this.armScale = clampScale(b.armScale);
        this.armorModelId = trim(b.armorModelId, 128);
        this.rightHandModelId = trim(b.rightHandModelId, 128);
        this.leftHandModelId = trim(b.leftHandModelId, 128);
        this.backModelId = trim(b.backModelId, 128);
    }

    public String getOverlayTexture() {
        return overlayTexture;
    }

    public int getTintColor() {
        return tintColor;
    }

    public float getHeadScale() {
        return headScale;
    }

    public float getBodyScale() {
        return bodyScale;
    }

    public float getArmScale() {
        return armScale;
    }

    public String getArmorModelId() {
        return armorModelId;
    }

    public String getRightHandModelId() {
        return rightHandModelId;
    }

    public String getLeftHandModelId() {
        return leftHandModelId;
    }

    public String getBackModelId() {
        return backModelId;
    }

    public boolean hasAnyCustomProportions() {
        return Math.abs(headScale - 1.0F) > 0.005F
                || Math.abs(bodyScale - 1.0F) > 0.005F
                || Math.abs(armScale - 1.0F) > 0.005F;
    }

    public Builder toBuilder() {
        return new Builder()
                .overlayTexture(overlayTexture)
                .tintColor(tintColor)
                .headScale(headScale)
                .bodyScale(bodyScale)
                .armScale(armScale)
                .armorModelId(armorModelId)
                .rightHandModelId(rightHandModelId)
                .leftHandModelId(leftHandModelId)
                .backModelId(backModelId);
    }

    private static float clampScale(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            return 1.0F;
        }
        return Math.max(MIN_PART_SCALE, Math.min(MAX_PART_SCALE, v));
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    public static final class Builder {
        private String overlayTexture = "";
        private int tintColor = DEFAULT_TINT;
        private float headScale = 1.0F;
        private float bodyScale = 1.0F;
        private float armScale = 1.0F;
        private String armorModelId = "";
        private String rightHandModelId = "";
        private String leftHandModelId = "";
        private String backModelId = "";

        public Builder overlayTexture(String v) {
            this.overlayTexture = v;
            return this;
        }

        public Builder tintColor(int v) {
            this.tintColor = v;
            return this;
        }

        public Builder headScale(float v) {
            this.headScale = v;
            return this;
        }

        public Builder bodyScale(float v) {
            this.bodyScale = v;
            return this;
        }

        public Builder armScale(float v) {
            this.armScale = v;
            return this;
        }

        public Builder armorModelId(String v) {
            this.armorModelId = v;
            return this;
        }

        public Builder rightHandModelId(String v) {
            this.rightHandModelId = v;
            return this;
        }

        public Builder leftHandModelId(String v) {
            this.leftHandModelId = v;
            return this;
        }

        public Builder backModelId(String v) {
            this.backModelId = v;
            return this;
        }

        public NpcVisualGear build() {
            return new NpcVisualGear(this);
        }
    }
}
