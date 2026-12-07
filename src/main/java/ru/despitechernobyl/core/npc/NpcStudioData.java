package ru.despitechernobyl.core.npc;

/**
 * Единая модель состояния NPC для нашего нового редактора NPC (GuiNpcStudio) — чистое ядро без Minecraft.
 * Объединяет только нужные проекту поля: внешность (только человек Стив/Алекс), здоровье и нашу броню,
 * роль и диалог из Despite Chernobyl, и базовое поведение (без сложного боевого ИИ).
 */
public final class NpcStudioData {

    public static final int MODEL_STEVE = 0;
    public static final int MODEL_ALEX = 1;

    public static final int SKIN_TEXTURE = 0;
    public static final int SKIN_PLAYER = 1;
    public static final int SKIN_URL = 2;

    public static final int SHOW_NAME_ALWAYS = 0;
    public static final int SHOW_NAME_NEVER = 1;
    public static final int SHOW_NAME_HOVER = 2;

    public static final int VISIBLE_NORMAL = 0;
    public static final int VISIBLE_HIDDEN = 1;
    public static final int VISIBLE_GHOST = 2;

    public static final int MIN_SCALE = 1;
    public static final int MAX_SCALE = 15;
    public static final int DEFAULT_SCALE = 5;

    /** Поддерживаемые позы из AnimationType Custom NPCs. */
    public static final int POSE_NORMAL = 0;
    public static final int POSE_SIT = 1;
    public static final int POSE_SLEEP = 2;
    public static final int POSE_SNEAK = 4;
    public static final int POSE_AIM = 6;
    public static final int POSE_POINT = 8;
    public static final int POSE_WAVE = 10;

    public static final int[] ALLOWED_POSES = {
            POSE_NORMAL, POSE_SIT, POSE_SLEEP, POSE_SNEAK, POSE_AIM, POSE_POINT, POSE_WAVE
    };

    /** Базовая стойка взгляда (DataAI.standingType). */
    public static final int STANDING_ROTATE = 0;
    public static final int STANDING_STILL = 1;
    public static final int STANDING_LOOK_PLAYER = 2;
    public static final int STANDING_LOOK_ALL = 3;

    public static final String DEFAULT_HUMAN_SKIN = "customnpcs:textures/entity/humanmale/steve.png";

    private final String name;
    private final String title;
    private final int showName;
    private final int modelKind;
    private final int skinMode;
    private final String skinValue;
    private final int scale;
    private final int visible;
    private final boolean hasHitbox;
    private final int pose;

    private final NpcArmorProfile armor;
    private final NpcVisualGear visualGear;
    private final NpcVisibilityRule visibility;

    private final NpcRole role;
    private final String profileId;
    private final String roleLabel;
    private final String dialogId;
    private final boolean hasProfile;

    private final int standingType;
    private final int orientation;
    private final boolean returnToStart;
    private final boolean stopOnInteract;
    private final int factionId;
    private final String interactSound;
    private final String hurtSound;
    private final String deathSound;

    private NpcStudioData(Builder b) {
        this.name = trimMax(b.name, 64, "Сталкер");
        this.title = trimMax(b.title, 64, "");
        this.showName = clamp(b.showName, 0, 2);
        this.modelKind = b.modelKind == MODEL_ALEX ? MODEL_ALEX : MODEL_STEVE;
        this.skinMode = clamp(b.skinMode, 0, 2);
        this.skinValue = b.skinValue == null ? "" : b.skinValue.trim();
        this.scale = clamp(b.scale, MIN_SCALE, MAX_SCALE);
        this.visible = clamp(b.visible, 0, 2);
        this.hasHitbox = b.hasHitbox;
        this.pose = normalizePose(b.pose);
        this.armor = b.armor == null ? NpcArmorProfile.DEFAULT : b.armor;
        this.visualGear = b.visualGear == null ? NpcVisualGear.DEFAULT : b.visualGear;
        this.visibility = b.visibility == null ? NpcVisibilityRule.ALWAYS : b.visibility;
        this.role = b.role == null ? NpcRole.QUEST_GIVER : b.role;
        this.profileId = b.profileId == null ? "" : b.profileId.trim();
        this.roleLabel = trimMax(b.roleLabel, 48, "");
        this.dialogId = b.dialogId == null ? "" : b.dialogId.trim();
        this.hasProfile = b.hasProfile;
        this.standingType = clamp(b.standingType, 0, 3);
        this.orientation = ((b.orientation % 360) + 360) % 360;
        this.returnToStart = b.returnToStart;
        this.stopOnInteract = b.stopOnInteract;
        this.factionId = clamp(b.factionId, 0, 2);
        this.interactSound = trimMax(b.interactSound, 128, "");
        this.hurtSound = trimMax(b.hurtSound, 128, "");
        this.deathSound = trimMax(b.deathSound, 128, "");
    }

    public static int normalizePose(int pose) {
        for (int allowed : ALLOWED_POSES) {
            if (allowed == pose) {
                return allowed;
            }
        }
        return POSE_NORMAL;
    }

    public static String poseLabelRu(int pose) {
        switch (normalizePose(pose)) {
            case POSE_SIT:
                return "Сидит";
            case POSE_SLEEP:
                return "Лежит";
            case POSE_SNEAK:
                return "Крадётся";
            case POSE_AIM:
                return "Прицел";
            case POSE_POINT:
                return "Указывает";
            case POSE_WAVE:
                return "Машет";
            case POSE_NORMAL:
            default:
                return "Стоит";
        }
    }

    public static String standingLabelRu(int standingType) {
        switch (clamp(standingType, 0, 3)) {
            case STANDING_STILL:
                return "Стоит ровно";
            case STANDING_LOOK_PLAYER:
                return "Смотрит на игрока";
            case STANDING_LOOK_ALL:
                return "Смотрит на всех";
            case STANDING_ROTATE:
            default:
                return "Оглядывается";
        }
    }

    public static String factionLabelRu(int factionId) {
        switch (clamp(factionId, 0, 2)) {
            case 0:
                return "Дружелюбный";
            case 2:
                return "Враждебный";
            case 1:
            default:
                return "Нейтральный";
        }
    }

    public String getName() {
        return name;
    }

    public String getTitle() {
        return title;
    }

    public int getShowName() {
        return showName;
    }

    public int getModelKind() {
        return modelKind;
    }

    public String getModelRegistryName() {
        return modelKind == MODEL_ALEX ? CustomNpcCleanupRules.MODEL_ALEX : CustomNpcCleanupRules.MODEL_STEVE;
    }

    public int getSkinMode() {
        return skinMode;
    }

    public String getSkinValue() {
        return skinValue;
    }

    public int getScale() {
        return scale;
    }

    public int getVisible() {
        return visible;
    }

    public boolean isHasHitbox() {
        return hasHitbox;
    }

    public int getPose() {
        return pose;
    }

    public NpcArmorProfile getArmor() {
        return armor;
    }

    public NpcVisualGear getVisualGear() {
        return visualGear;
    }

    public NpcVisibilityRule getVisibility() {
        return visibility;
    }

    public NpcRole getRole() {
        return role;
    }

    public String getProfileId() {
        return profileId;
    }

    public String getRoleLabel() {
        return roleLabel;
    }

    public String getDialogId() {
        return dialogId;
    }

    public boolean isHasProfile() {
        return hasProfile;
    }

    public int getStandingType() {
        return standingType;
    }

    public int getOrientation() {
        return orientation;
    }

    public boolean isReturnToStart() {
        return returnToStart;
    }

    public boolean isStopOnInteract() {
        return stopOnInteract;
    }

    public int getFactionId() {
        return factionId;
    }

    public String getInteractSound() {
        return interactSound;
    }

    public String getHurtSound() {
        return hurtSound;
    }

    public String getDeathSound() {
        return deathSound;
    }

    public Builder toBuilder() {
        return new Builder()
                .name(name)
                .title(title)
                .showName(showName)
                .modelKind(modelKind)
                .skinMode(skinMode)
                .skinValue(skinValue)
                .scale(scale)
                .visible(visible)
                .hasHitbox(hasHitbox)
                .pose(pose)
                .armor(armor)
                .visualGear(visualGear)
                .visibility(visibility)
                .role(role)
                .profileId(profileId)
                .roleLabel(roleLabel)
                .dialogId(dialogId)
                .hasProfile(hasProfile)
                .standingType(standingType)
                .orientation(orientation)
                .returnToStart(returnToStart)
                .stopOnInteract(stopOnInteract)
                .factionId(factionId)
                .interactSound(interactSound)
                .hurtSound(hurtSound)
                .deathSound(deathSound);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String trimMax(String raw, int max, String fallback) {
        if (raw == null) {
            return fallback;
        }
        String t = raw.trim();
        if (t.isEmpty()) {
            return fallback;
        }
        return t.length() > max ? t.substring(0, max) : t;
    }

    public static final class Builder {
        private String name = "Сталкер";
        private String title = "";
        private int showName = SHOW_NAME_ALWAYS;
        private int modelKind = MODEL_STEVE;
        private int skinMode = SKIN_TEXTURE;
        private String skinValue = DEFAULT_HUMAN_SKIN;
        private int scale = DEFAULT_SCALE;
        private int visible = VISIBLE_NORMAL;
        private boolean hasHitbox = true;
        private int pose = POSE_NORMAL;
        private NpcArmorProfile armor = NpcArmorProfile.DEFAULT;
        private NpcVisualGear visualGear = NpcVisualGear.DEFAULT;
        private NpcVisibilityRule visibility = NpcVisibilityRule.ALWAYS;
        private NpcRole role = NpcRole.QUEST_GIVER;
        private String profileId = "";
        private String roleLabel = "";
        private String dialogId = "";
        private boolean hasProfile = false;
        private int standingType = STANDING_LOOK_PLAYER;
        private int orientation = 0;
        private boolean returnToStart = true;
        private boolean stopOnInteract = true;
        private int factionId = 0;
        private String interactSound = "";
        private String hurtSound = "";
        private String deathSound = "";

        public Builder name(String v) {
            this.name = v;
            return this;
        }

        public Builder title(String v) {
            this.title = v;
            return this;
        }

        public Builder showName(int v) {
            this.showName = v;
            return this;
        }

        public Builder modelKind(int v) {
            this.modelKind = v;
            return this;
        }

        public Builder skinMode(int v) {
            this.skinMode = v;
            return this;
        }

        public Builder skinValue(String v) {
            this.skinValue = v;
            return this;
        }

        public Builder scale(int v) {
            this.scale = v;
            return this;
        }

        public Builder visible(int v) {
            this.visible = v;
            return this;
        }

        public Builder hasHitbox(boolean v) {
            this.hasHitbox = v;
            return this;
        }

        public Builder pose(int v) {
            this.pose = v;
            return this;
        }

        public Builder armor(NpcArmorProfile v) {
            this.armor = v;
            return this;
        }

        public Builder visualGear(NpcVisualGear v) {
            this.visualGear = v;
            return this;
        }

        public Builder visibility(NpcVisibilityRule v) {
            this.visibility = v;
            return this;
        }

        public Builder role(NpcRole v) {
            this.role = v;
            return this;
        }

        public Builder profileId(String v) {
            this.profileId = v;
            return this;
        }

        public Builder roleLabel(String v) {
            this.roleLabel = v;
            return this;
        }

        public Builder dialogId(String v) {
            this.dialogId = v;
            return this;
        }

        public Builder hasProfile(boolean v) {
            this.hasProfile = v;
            return this;
        }

        public Builder standingType(int v) {
            this.standingType = v;
            return this;
        }

        public Builder orientation(int v) {
            this.orientation = v;
            return this;
        }

        public Builder returnToStart(boolean v) {
            this.returnToStart = v;
            return this;
        }

        public Builder stopOnInteract(boolean v) {
            this.stopOnInteract = v;
            return this;
        }

        public Builder factionId(int v) {
            this.factionId = v;
            return this;
        }

        public Builder interactSound(String v) {
            this.interactSound = v;
            return this;
        }

        public Builder hurtSound(String v) {
            this.hurtSound = v;
            return this;
        }

        public Builder deathSound(String v) {
            this.deathSound = v;
            return this;
        }

        public NpcStudioData build() {
            return new NpcStudioData(this);
        }
    }
}
