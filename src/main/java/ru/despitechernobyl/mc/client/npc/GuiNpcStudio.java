package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.NpcArmorProfile;
import ru.despitechernobyl.core.npc.NpcPreset;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.core.npc.NpcVisualGear;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcStudioAction;
import ru.despitechernobyl.mc.network.PacketNpcStudioOpen;

/**
 * Студия NPC v2 в едином стиле HUD v2 (холст 1920×1080, шрифт Inter через UiFont, графит и чистые белые акценты),
 * но со своей 3-модульной студийной раскладкой (не копия окна торговли):
 * - слева: вертикальная навигация по 6 разделам и быстрые переходы;
 * - по центру: просторная рабочая область (внешность, смерть/респавн, броня и 3D-слоты, роль/диалог, поведение/условия, пресеты);
 * - справа: высокая 3D-витрина NPC с вращением мышкой, сводка и кнопки Сохранить / Удалить (без клонирования).
 */
@SideOnly(Side.CLIENT)
public class GuiNpcStudio extends GuiCanvasScreen {

    private static final int SEC_APPEARANCE = 0;
    private static final int SEC_HEALTH = 1;
    private static final int SEC_ARMOR = 2;
    private static final int SEC_ROLE = 3;
    private static final int SEC_BEHAVIOR = 4;
    private static final int SEC_PRESETS = 5;

    // 3 раздельных модуля на холсте 1920×1080
    private static final int[] RAIL = {80, 68, 370, 1012};
    private static final int[] WORK = {390, 68, 1370, 1012};
    private static final int[] STAGE = {1390, 68, 1840, 742};
    private static final int[] SUMMARY = {1390, 758, 1840, 864};

    // Идентификаторы редактируемых полей ввода (Inter, в координатах холста)
    private static final int F_NONE = -1;
    private static final int F_NAME = 0;
    private static final int F_TITLE = 1;
    private static final int F_SKIN = 2;
    private static final int F_OVERLAY = 3;
    private static final int F_ARMOR_MODEL = 4;
    private static final int F_RIGHT_MODEL = 5;
    private static final int F_LEFT_MODEL = 6;
    private static final int F_BACK_MODEL = 7;
    private static final int F_ROLE_LABEL = 8;
    private static final int F_DIALOG_ID = 9;
    private static final int F_REQ_FLAG = 10;
    private static final int F_FORB_FLAG = 11;
    private static final int F_SND_INTERACT = 12;
    private static final int F_SND_HURT = 13;
    private static final int F_SND_DEATH = 14;
    private static final int F_PRESET_NAME = 15;

    private static final String[] SECTION_NUMS = {"01", "02", "03", "04", "05", "06"};
    private static final String[] SECTION_TITLES = {
            "Внешность",
            "Здоровье и смерть",
            "Броня и 3D-слоты",
            "Роль и диалог",
            "Поведение и условия",
            "Пресеты NPC"
    };

    private static final String[] PRESET_SKINS = {
            NpcStudioData.DEFAULT_HUMAN_SKIN,
            "customnpcs:textures/entity/humanfemale/alex.png",
            "customnpcs:textures/entity/humanmale/steve64x32.png"
    };
    private static final String[] PRESET_SKIN_NAMES = {"Стив", "Алекс", "Стив 64×32"};

    private static final int[] TINT_VALUES = {0xFFFFFF, 0xCFCFCF, 0xE6D8C5, 0xC5D8E6};
    private static final String[] TINT_NAMES = {"Без оттенка", "Приглуш.", "Тёплый", "Холодный"};

    private static final String[] SOUND_INTERACT_PRESETS = {
            "", "minecraft:entity.villager.ambient", "despitechernobyl:ui_click"
    };
    private static final String[] SOUND_HURT_PRESETS = {
            "", "minecraft:entity.player.hurt", "minecraft:entity.villager.hurt"
    };
    private static final String[] SOUND_DEATH_PRESETS = {
            "", "minecraft:entity.player.death", "minecraft:entity.villager.death"
    };

    private int entityId;
    private float currentHealth;
    private List<String> availableProfiles = new ArrayList<>();
    private List<String> availableDialogs = new ArrayList<>();
    private List<NpcPreset> presets = new ArrayList<>();
    private final List<ItemSpec> armorCatalog = new ArrayList<>();

    private int activeSection = SEC_APPEARANCE;
    private int focusedField = F_NONE;
    private boolean dirty;
    private boolean confirmDelete;
    private String notice = "";
    private boolean noticeError;
    private long noticeUntilMs;

    // 3D-витрина
    private float previewYaw = -22.0F;
    private boolean draggingPreview;
    private int dragLastX;

    // Скроллы списков
    private int armorScroll;
    private int presetScroll;

    // Состояние полей NPC
    private String editName = "Сталкер";
    private String editTitle = "";
    private int showName;
    private int modelKind;
    private int skinMode;
    private String editSkin = NpcStudioData.DEFAULT_HUMAN_SKIN;
    private String editOverlay = "";
    private int tintColor = NpcVisualGear.DEFAULT_TINT;
    private int scale = NpcStudioData.DEFAULT_SCALE;
    private float headScale = 1.0F;
    private float bodyScale = 1.0F;
    private float armScale = 1.0F;
    private int visible;
    private boolean hasHitbox = true;
    private int pose = NpcStudioData.POSE_NORMAL;

    private int maxHealth = NpcArmorProfile.DEFAULT_HEALTH;
    private int healthRegen = 1;
    private int combatRegen = 0;
    private int respawnSeconds = NpcArmorProfile.DEFAULT_RESPAWN_SECONDS;
    private int respawnMode = NpcArmorProfile.RESPAWN_TIMER;
    private int deathBodyMode = NpcArmorProfile.BODY_STAY;
    private boolean invulnerable;
    private String armorItemId = "";
    private int armorGrade;
    private int extraRuptureResist;

    private String editArmorModel = "";
    private String editRightModel = "";
    private String editLeftModel = "";
    private String editBackModel = "";

    private NpcRole role = NpcRole.QUEST_GIVER;
    private String profileId = "";
    private String editRoleLabel = "";
    private String editDialogId = "";
    private boolean hasProfile = true;

    private int standingType = NpcStudioData.STANDING_LOOK_PLAYER;
    private int orientation;
    private boolean returnToStart = true;
    private boolean stopOnInteract = true;
    private int factionId;
    private String editReqFlag = "";
    private String editForbFlag = "";
    private int timeWindow = NpcVisibilityRule.TIME_ALWAYS;
    private String editSoundInteract = "";
    private String editSoundHurt = "";
    private String editSoundDeath = "";

    private String editPresetName = "";

    private final List<HitArea> hits = new ArrayList<>();

    private static final class HitArea {
        final int x0, y0, x1, y1;
        final Runnable action;

        HitArea(int x0, int y0, int x1, int y1, Runnable action) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.action = action;
        }

        boolean contains(double x, double y) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1;
        }
    }

    public GuiNpcStudio(PacketNpcStudioOpen packet) {
        loadArmorCatalog();
        loadFromPacket(packet);
    }

    public int getEntityId() {
        return entityId;
    }

    public void applyServerUpdate(PacketNpcStudioOpen packet) {
        loadFromPacket(packet);
    }

    private void loadArmorCatalog() {
        armorCatalog.clear();
        for (ItemSpec spec : ModItemCatalog.get().all()) {
            if (spec.getSlotKind() == SlotKind.ARMOR) {
                armorCatalog.add(spec);
            }
        }
        Collections.sort(armorCatalog, Comparator.comparing(ItemSpec::getId));
    }

    private void loadFromPacket(PacketNpcStudioOpen p) {
        this.entityId = p.getEntityId();
        this.currentHealth = p.getCurrentHealth();
        this.availableProfiles = new ArrayList<>(p.getAvailableProfiles());
        this.availableDialogs = new ArrayList<>(p.getAvailableDialogs());
        this.presets = new ArrayList<>(p.getPresets());
        if (p.getNotice() != null && !p.getNotice().isEmpty()) {
            showNotice(p.getNotice(), p.isNoticeError());
        }
        this.confirmDelete = false;
        this.dirty = false;
        applyDataToFields(p.getData());
    }

    private void applyDataToFields(NpcStudioData d) {
        this.editName = d.getName();
        this.editTitle = d.getTitle();
        this.showName = d.getShowName();
        this.modelKind = d.getModelKind();
        this.skinMode = d.getSkinMode();
        this.editSkin = d.getSkinValue();
        this.scale = d.getScale();
        this.visible = d.getVisible();
        this.hasHitbox = d.isHasHitbox();
        this.pose = d.getPose();

        NpcVisualGear vg = d.getVisualGear();
        this.editOverlay = vg.getOverlayTexture();
        this.tintColor = vg.getTintColor();
        this.headScale = vg.getHeadScale();
        this.bodyScale = vg.getBodyScale();
        this.armScale = vg.getArmScale();
        this.editArmorModel = vg.getArmorModelId();
        this.editRightModel = vg.getRightHandModelId();
        this.editLeftModel = vg.getLeftHandModelId();
        this.editBackModel = vg.getBackModelId();

        NpcArmorProfile a = d.getArmor();
        this.maxHealth = a.getMaxHealth();
        this.healthRegen = a.getHealthRegen();
        this.combatRegen = a.getCombatRegen();
        this.respawnSeconds = a.getRespawnSeconds();
        this.respawnMode = a.getRespawnMode();
        this.deathBodyMode = a.getDeathBodyMode();
        this.invulnerable = a.isInvulnerable();
        this.armorItemId = a.getArmorItemId();
        this.armorGrade = a.getArmorGrade();
        this.extraRuptureResist = (int) Math.round(a.getExtraRuptureResist());

        this.role = d.getRole();
        this.profileId = d.getProfileId();
        this.editRoleLabel = d.getRoleLabel();
        this.editDialogId = d.getDialogId();
        this.hasProfile = d.isHasProfile();

        this.standingType = d.getStandingType();
        this.orientation = d.getOrientation();
        this.returnToStart = d.isReturnToStart();
        this.stopOnInteract = d.isStopOnInteract();
        this.factionId = d.getFactionId();
        this.editSoundInteract = d.getInteractSound();
        this.editSoundHurt = d.getHurtSound();
        this.editSoundDeath = d.getDeathSound();

        NpcVisibilityRule vis = d.getVisibility();
        this.editReqFlag = vis.getRequiredFlag();
        this.editForbFlag = vis.getForbiddenFlag();
        this.timeWindow = vis.getTimeWindow();
    }

    private void showNotice(String msg, boolean error) {
        this.notice = msg == null ? "" : msg;
        this.noticeError = error;
        this.noticeUntilMs = System.currentTimeMillis() + 5000L;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        hits.clear();
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        if (draggingPreview) {
            previewYaw += (mouseX - dragLastX) * 1.15F;
            dragLastX = mouseX;
        }

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        drawLeftRail(dmx, dmy);
        drawCenterWorkspace(dmx, dmy);
        drawRightColumnFrames(dmx, dmy);

        GlStateManager.popMatrix();

        // 3D-превью рисуем в немасштабированных координатах экрана, чтобы ось Z не искажалась
        EntityLivingBase npcEntity = findNpcEntity();
        if (npcEntity != null) {
            int cx = (int) Math.round(offX + 1615.0 * cs);
            int by = (int) Math.round(offY + 600.0 * cs);
            int sc = Math.max(24, (int) Math.round(185.0 * cs));
            drawEntityPreview(cx, by, sc, previewYaw, npcEntity);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawLeftRail(double dmx, double dmy) {
        chamferBox(RAIL[0], RAIL[1], RAIL[2], RAIL[3], 18, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 1.5F);
        drawRect(RAIL[0] + 24, 102, RAIL[0] + 30, 126, C_ACCENT);
        text("Редактор NPC", RAIL[0] + 42, 99, 19.5F, C_TEXT, 1.0F, true, 220);
        text("STPR", RAIL[0] + 42, 128, 12.5F, C_LABEL, 0.4F, false, 220);
        drawRect(RAIL[0] + 20, 156, RAIL[2] - 20, 157, C_PANEL_EDGE);

        for (int i = 0; i < SECTION_TITLES.length; i++) {
            int y0 = 176 + i * 74;
            int y1 = y0 + 62;
            boolean sel = activeSection == i;
            boolean hov = inRect(dmx, dmy, 98, y0, 352, y1);
            int fill = sel ? C_CARD : (hov ? 0xFF1F1F1F : C_CELL);
            int edge = sel ? C_ACCENT : (hov ? C_CARD_EDGE : C_CELL_EDGE);
            box(98, y0, 352, y1, fill, edge);
            if (sel) {
                drawRect(98, y0, 103, y1, C_ACCENT);
            }
            text(SECTION_NUMS[i], 116, y0 + 13, 12.0F, sel ? C_ACCENT : C_LABEL, 0.8F, true, 36);
            text(SECTION_TITLES[i], 116, y0 + 33, 14.5F, sel ? C_TEXT : 0xFFB8B8B8, 0.0F, sel, 222);
            final int sec = i;
            addHit(98, y0, 352, y1, () -> {
                activeSection = sec;
                focusedField = F_NONE;
            });
        }

        // Быстрые переходы внизу левой колонки
        drawRect(RAIL[0] + 20, 790, RAIL[2] - 20, 791, C_PANEL_EDGE);
        text("ПЕРЕХОДЫ", 104, 804, 11.5F, C_LABEL, 1.0F, true, 240);
        drawFlatButton(98, 830, 352, 878, "Схема диалога ->", false, dmx, dmy, this::openQuestEditor);
        drawFlatButton(98, 888, 352, 936, "Торговля / услуги ->", false, dmx, dmy, this::openTradeAdmin);
        drawFlatButton(98, 946, 352, 992, "Закрыть (Esc)", false, dmx, dmy, () -> mc.displayGuiScreen(null));
    }

    private void drawCenterWorkspace(double dmx, double dmy) {
        chamferBox(WORK[0], WORK[1], WORK[2], WORK[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        text(SECTION_NUMS[activeSection] + "  " + SECTION_TITLES[activeSection], 428, 96, 21.0F, C_TEXT, 0.3F, true, 640);
        String status = dirty ? "Есть несохранённые изменения" : "Изменений нет";
        textRight(status, 1332, 103, 13.5F, dirty ? 0xFFE58A64 : C_LABEL, 0.2F, false);
        drawRect(428, 142, 1332, 143, C_PANEL_EDGE);

        switch (activeSection) {
            case SEC_APPEARANCE:
                drawSecAppearance(dmx, dmy);
                break;
            case SEC_HEALTH:
                drawSecHealth(dmx, dmy);
                break;
            case SEC_ARMOR:
                drawSecArmor(dmx, dmy);
                break;
            case SEC_ROLE:
                drawSecRole(dmx, dmy);
                break;
            case SEC_BEHAVIOR:
                drawSecBehavior(dmx, dmy);
                break;
            case SEC_PRESETS:
            default:
                drawSecPresets(dmx, dmy);
                break;
        }

        if (!notice.isEmpty() && System.currentTimeMillis() < noticeUntilMs) {
            int col = noticeError ? 0xFFE5645A : 0xFF7FB77E;
            box(428, 954, 1332, 994, 0xFF141414, col);
            textMiddleLeft(notice, 444, 974, 14.0F, col, 0.0F, false, 872);
        }
    }

    // --- 01. ВНЕШНОСТЬ ---

    private void drawSecAppearance(double dmx, double dmy) {
        drawInputField(428, 166, 868, 214, "Имя NPC", editName, F_NAME, dmx, dmy);
        drawInputField(892, 166, 1332, 214, "Титул / подпись под именем", editTitle, F_TITLE, dmx, dmy);

        // Модель (только Стив / Алекс) и показ имени
        text("Модель (только человек)", 428, 236, 13.0F, C_LABEL, 0.2F, false, 400);
        drawChoiceButton(428, 258, 642, 304, "Стив", modelKind == NpcStudioData.MODEL_STEVE, dmx, dmy, () -> {
            modelKind = NpcStudioData.MODEL_STEVE;
            dirty = true;
        });
        drawChoiceButton(654, 258, 868, 304, "Алекс", modelKind == NpcStudioData.MODEL_ALEX, dmx, dmy, () -> {
            modelKind = NpcStudioData.MODEL_ALEX;
            dirty = true;
        });

        text("Показ имени над головой", 892, 236, 13.0F, C_LABEL, 0.2F, false, 400);
        drawChoiceButton(892, 258, 1032, 304, "Всегда", showName == NpcStudioData.SHOW_NAME_ALWAYS, dmx, dmy, () -> {
            showName = NpcStudioData.SHOW_NAME_ALWAYS;
            dirty = true;
        });
        drawChoiceButton(1042, 258, 1182, 304, "Навед.", showName == NpcStudioData.SHOW_NAME_HOVER, dmx, dmy, () -> {
            showName = NpcStudioData.SHOW_NAME_HOVER;
            dirty = true;
        });
        drawChoiceButton(1192, 258, 1332, 304, "Скрыто", showName == NpcStudioData.SHOW_NAME_NEVER, dmx, dmy, () -> {
            showName = NpcStudioData.SHOW_NAME_NEVER;
            dirty = true;
        });

        // Карточка скина
        box(428, 324, 1332, 498, C_CELL, C_CELL_EDGE);
        text("Скин и источник текстуры", 448, 338, 14.0F, C_TEXT, 0.2F, true, 360);
        drawChoiceButton(880, 334, 1020, 370, "Текстура", skinMode == NpcStudioData.SKIN_TEXTURE, dmx, dmy, () -> {
            skinMode = NpcStudioData.SKIN_TEXTURE;
            dirty = true;
        });
        drawChoiceButton(1030, 334, 1170, 370, "Ник игрока", skinMode == NpcStudioData.SKIN_PLAYER, dmx, dmy, () -> {
            skinMode = NpcStudioData.SKIN_PLAYER;
            dirty = true;
        });
        drawChoiceButton(1180, 334, 1312, 370, "URL PNG", skinMode == NpcStudioData.SKIN_URL, dmx, dmy, () -> {
            skinMode = NpcStudioData.SKIN_URL;
            dirty = true;
        });

        String skinLbl = skinMode == NpcStudioData.SKIN_PLAYER ? "Ник игрока"
                : (skinMode == NpcStudioData.SKIN_URL ? "Ссылка (URL)" : "Путь к текстуре");
        drawInputField(448, 380, 1312, 424, skinLbl, editSkin, F_SKIN, dmx, dmy);

        textMiddleLeft("Быстрый выбор:", 448, 468, 13.0F, C_LABEL, 0.1F, false, 140);
        for (int i = 0; i < PRESET_SKINS.length; i++) {
            final int idx = i;
            int bx0 = 590 + i * 180;
            drawFlatButton(bx0, 450, bx0 + 168, 486, PRESET_SKIN_NAMES[i],
                    skinMode == NpcStudioData.SKIN_TEXTURE && PRESET_SKINS[i].equals(editSkin), dmx, dmy, () -> {
                        skinMode = NpcStudioData.SKIN_TEXTURE;
                        editSkin = PRESET_SKINS[idx];
                        dirty = true;
                    });
        }

        // Доп. слой (overlay) и оттенок
        drawInputField(428, 514, 868, 562, "Доп. слой поверх скина (overlay, напр. линзы)", editOverlay, F_OVERLAY, dmx, dmy);
        text("Оттенок скина", 892, 514, 13.0F, C_LABEL, 0.2F, false, 400);
        int tw = 104;
        for (int i = 0; i < TINT_VALUES.length; i++) {
            final int val = TINT_VALUES[i];
            int tx0 = 892 + i * (tw + 8);
            drawChoiceButton(tx0, 536, tx0 + tw, 578, TINT_NAMES[i], tintColor == val, dmx, dmy, () -> {
                tintColor = val;
                dirty = true;
            });
        }

        // Рост и пропорции
        box(428, 602, 1332, 774, C_CELL, C_CELL_EDGE);
        text("Рост и пропорции фигуры", 448, 616, 14.0F, C_TEXT, 0.2F, true, 360);
        drawFlatButton(1126, 612, 1312, 646, "Сбросить в 100%", false, dmx, dmy, () -> {
            scale = NpcStudioData.DEFAULT_SCALE;
            headScale = 1.0F;
            bodyScale = 1.0F;
            armScale = 1.0F;
            dirty = true;
        });

        drawStepperRow(448, 662, 860, "Общий рост", (scale * 20) + "% (" + scale + ")",
                () -> { scale = Math.max(NpcStudioData.MIN_SCALE, scale - 1); dirty = true; },
                () -> { scale = Math.min(NpcStudioData.MAX_SCALE, scale + 1); dirty = true; }, dmx, dmy);
        drawStepperRow(892, 662, 1312, "Голова", Math.round(headScale * 100) + "%",
                () -> { headScale = Math.max(NpcVisualGear.MIN_PART_SCALE, round2(headScale - 0.05F)); dirty = true; },
                () -> { headScale = Math.min(NpcVisualGear.MAX_PART_SCALE, round2(headScale + 0.05F)); dirty = true; }, dmx, dmy);

        drawStepperRow(448, 716, 860, "Тело", Math.round(bodyScale * 100) + "%",
                () -> { bodyScale = Math.max(NpcVisualGear.MIN_PART_SCALE, round2(bodyScale - 0.05F)); dirty = true; },
                () -> { bodyScale = Math.min(NpcVisualGear.MAX_PART_SCALE, round2(bodyScale + 0.05F)); dirty = true; }, dmx, dmy);
        drawStepperRow(892, 716, 1312, "Руки", Math.round(armScale * 100) + "%",
                () -> { armScale = Math.max(NpcVisualGear.MIN_PART_SCALE, round2(armScale - 0.05F)); dirty = true; },
                () -> { armScale = Math.min(NpcVisualGear.MAX_PART_SCALE, round2(armScale + 0.05F)); dirty = true; }, dmx, dmy);

        // Видимость и хитбокс
        text("Видимость модели", 428, 798, 13.0F, C_LABEL, 0.2F, false, 300);
        drawChoiceButton(428, 822, 578, 866, "Видим", visible == NpcStudioData.VISIBLE_NORMAL, dmx, dmy, () -> {
            visible = NpcStudioData.VISIBLE_NORMAL;
            dirty = true;
        });
        drawChoiceButton(588, 822, 738, 866, "Невидим", visible == NpcStudioData.VISIBLE_HIDDEN, dmx, dmy, () -> {
            visible = NpcStudioData.VISIBLE_HIDDEN;
            dirty = true;
        });
        drawChoiceButton(748, 822, 898, 866, "Призрак", visible == NpcStudioData.VISIBLE_GHOST, dmx, dmy, () -> {
            visible = NpcStudioData.VISIBLE_GHOST;
            dirty = true;
        });
        drawChoiceButton(940, 822, 1332, 866, "Хитбокс столкновений: " + (hasHitbox ? "ВКЛ" : "ВЫКЛ"), hasHitbox, dmx, dmy, () -> {
            hasHitbox = !hasHitbox;
            dirty = true;
        });

        text("Фэнтезийные расы, модели и лишние роли Custom NPCs полностью вырезаны из проекта.", 428, 900, 13.0F, C_LABEL, 0.0F, false, 900);
    }

    // --- 02. ЗДОРОВЬЕ И СМЕРТЬ ---

    private void drawSecHealth(double dmx, double dmy) {
        // Карточка 1: Здоровье
        box(428, 166, 1332, 424, C_CELL, C_CELL_EDGE);
        text("Здоровье и регенерация", 452, 184, 15.5F, C_TEXT, 0.2F, true, 400);
        drawChoiceButton(1020, 178, 1312, 220, "Бессмертный NPC: " + (invulnerable ? "ДА" : "НЕТ"), invulnerable, dmx, dmy, () -> {
            invulnerable = !invulnerable;
            dirty = true;
        });

        textMiddleLeft("Максимальное здоровье (HP)", 452, 264, 14.0F, C_LABEL, 0.0F, false, 290);
        drawFlatButton(740, 242, 804, 286, "-50", false, dmx, dmy, () -> { maxHealth = Math.max(1, maxHealth - 50); dirty = true; });
        drawFlatButton(812, 242, 872, 286, "-10", false, dmx, dmy, () -> { maxHealth = Math.max(1, maxHealth - 10); dirty = true; });
        drawFlatButton(880, 242, 932, 286, "-1", false, dmx, dmy, () -> { maxHealth = Math.max(1, maxHealth - 1); dirty = true; });
        box(942, 242, 1110, 286, C_PANEL, C_CARD_EDGE);
        textCentered(maxHealth + " HP", 1026, 255, 16.0F, C_TEXT, 0.2F, true, 160);
        drawFlatButton(1120, 242, 1172, 286, "+1", false, dmx, dmy, () -> { maxHealth = Math.min(NpcArmorProfile.MAX_HEALTH, maxHealth + 1); dirty = true; });
        drawFlatButton(1180, 242, 1240, 286, "+10", false, dmx, dmy, () -> { maxHealth = Math.min(NpcArmorProfile.MAX_HEALTH, maxHealth + 10); dirty = true; });
        drawFlatButton(1248, 242, 1312, 286, "+50", false, dmx, dmy, () -> { maxHealth = Math.min(NpcArmorProfile.MAX_HEALTH, maxHealth + 50); dirty = true; });

        drawStepperRow(452, 306, 868, "Реген вне боя (HP/с)", Integer.toString(healthRegen),
                () -> { healthRegen = Math.max(0, healthRegen - 1); dirty = true; },
                () -> { healthRegen = Math.min(100, healthRegen + 1); dirty = true; }, dmx, dmy);
        drawStepperRow(892, 306, 1312, "Реген в бою (HP/с)", Integer.toString(combatRegen),
                () -> { combatRegen = Math.max(0, combatRegen - 1); dirty = true; },
                () -> { combatRegen = Math.min(100, combatRegen + 1); dirty = true; }, dmx, dmy);

        text("При сохранении максимум здоровья сразу применяется к NPC в мире.", 452, 380, 13.0F, C_LABEL, 0.0F, false, 840);

        // Карточка 2: Правила смерти и возрождения
        box(428, 448, 1332, 774, C_CELL, C_CELL_EDGE);
        text("Поведение после смерти и возрождение", 452, 466, 15.5F, C_TEXT, 0.2F, true, 560);

        text("Тело NPC после смерти:", 452, 506, 13.5F, C_LABEL, 0.0F, false, 300);
        drawChoiceButton(452, 530, 870, 578, "Остаётся лежать на месте (по умолчанию)", deathBodyMode == NpcArmorProfile.BODY_STAY, dmx, dmy, () -> {
            deathBodyMode = NpcArmorProfile.BODY_STAY;
            dirty = true;
        });
        drawChoiceButton(890, 530, 1312, 578, "Исчезает сразу", deathBodyMode == NpcArmorProfile.BODY_HIDE, dmx, dmy, () -> {
            deathBodyMode = NpcArmorProfile.BODY_HIDE;
            dirty = true;
        });

        text("Режим возрождения:", 452, 600, 13.5F, C_LABEL, 0.0F, false, 300);
        int[] modes = {
                NpcArmorProfile.RESPAWN_TIMER,
                NpcArmorProfile.RESPAWN_AFTER_EMISSION,
                NpcArmorProfile.RESPAWN_NEVER,
                NpcArmorProfile.RESPAWN_DAY,
                NpcArmorProfile.RESPAWN_NIGHT
        };
        int mw = 164;
        for (int i = 0; i < modes.length; i++) {
            final int m = modes[i];
            int mx0 = 452 + i * (mw + 10);
            drawChoiceButton(mx0, 624, mx0 + mw, 672, NpcArmorProfile.respawnModeLabelRu(m), respawnMode == m, dmx, dmy, () -> {
                respawnMode = m;
                dirty = true;
            });
        }

        textMiddleLeft("Таймер возрождения (сек):", 452, 724, 14.0F, C_LABEL, 0.0F, false, 280);
        drawFlatButton(740, 702, 814, 746, "-60", false, dmx, dmy, () -> { respawnSeconds = Math.max(0, respawnSeconds - 60); dirty = true; });
        drawFlatButton(822, 702, 892, 746, "-10", false, dmx, dmy, () -> { respawnSeconds = Math.max(0, respawnSeconds - 10); dirty = true; });
        box(902, 702, 1146, 746, C_PANEL, C_CARD_EDGE);
        String timerStr = respawnMode == NpcArmorProfile.RESPAWN_NEVER ? "Отключено"
                : (respawnMode == NpcArmorProfile.RESPAWN_AFTER_EMISSION ? "При конце выброса" : (respawnSeconds + " с"));
        textCentered(timerStr, 1024, 715, 14.5F, C_TEXT, 0.0F, false, 230);
        drawFlatButton(1156, 702, 1226, 746, "+10", false, dmx, dmy, () -> { respawnSeconds = Math.min(86400, respawnSeconds + 10); dirty = true; });
        drawFlatButton(1234, 702, 1312, 746, "+60", false, dmx, dmy, () -> { respawnSeconds = Math.min(86400, respawnSeconds + 60); dirty = true; });

        // Заметка про рэгдолл на будущее
        box(428, 798, 1332, 910, 0xFF151515, C_PANEL_EDGE);
        text("Запланировано в дорожной карте (M6 / M7):", 452, 816, 13.5F, C_TEXT, 0.2F, true, 500);
        text("В будущих версиях после смерти NPC будет падать с рэгдолл-физикой, а через несколько секунд", 452, 844, 13.5F, C_LABEL, 0.0F, false, 860);
        text("тело будет исчезать, оставляя рюкзак с лутом (броня NPC в рюкзак не выпадает).", 452, 868, 13.5F, C_LABEL, 0.0F, false, 860);
    }

    // --- 03. БРОНЯ И 3D-СЛОТЫ ---

    private void drawSecArmor(double dmx, double dmy) {
        // Слева: список брони из items.json
        box(428, 166, 868, 608, C_CELL, C_CELL_EDGE);
        text("Броня NPC (из items.json)", 448, 182, 15.0F, C_TEXT, 0.2F, true, 380);

        int visibleRows = 6;
        int totalEntries = armorCatalog.size() + 1;
        armorScroll = Math.max(0, Math.min(armorScroll, Math.max(0, totalEntries - visibleRows)));

        int rowY = 216;
        int rowH = 48;
        for (int i = 0; i < visibleRows && (armorScroll + i) < totalEntries; i++) {
            int idx = armorScroll + i;
            String id = idx == 0 ? "" : armorCatalog.get(idx - 1).getId();
            ItemSpec spec = idx == 0 ? null : armorCatalog.get(idx - 1);
            String label = idx == 0 ? "Без брони" : armorDisplayName(id);
            boolean sel = id.equals(armorItemId);
            int y0 = rowY + i * rowH;
            int y1 = y0 + rowH - 6;
            boolean hov = inRect(dmx, dmy, 444, y0, 852, y1);
            box(444, y0, 852, y1, sel ? C_CARD : (hov ? 0xFF1F1F1F : C_PANEL), sel ? C_ACCENT : C_PANEL_EDGE);
            if (sel) {
                drawRect(444, y0, 448, y1, C_ACCENT);
            }
            int textX = 460;
            if (spec != null) {
                drawItem(spec, 1, 456, y0 + 4, 34, 34, false);
                textX = 500;
            }
            textMiddleLeft(label, textX, (y0 + y1) / 2.0F, 14.0F, sel ? C_TEXT : 0xFFC0C0C0, 0.0F, sel, 842 - textX);
            addHit(444, y0, 852, y1, () -> {
                armorItemId = id;
                dirty = true;
            });
        }

        drawStepperRow(448, 514, 852, "Улучшение брони", "+" + armorGrade,
                () -> { armorGrade = Math.max(0, armorGrade - 1); dirty = true; },
                () -> { armorGrade = Math.min(NpcArmorProfile.MAX_GRADE, armorGrade + 1); dirty = true; }, dmx, dmy);
        drawStepperRow(448, 560, 852, "Доп. защита от разрыва", extraRuptureResist + "%",
                () -> { extraRuptureResist = Math.max(0, extraRuptureResist - 5); dirty = true; },
                () -> { extraRuptureResist = Math.min(90, extraRuptureResist + 5); dirty = true; }, dmx, dmy);

        // Справа: 7 ровных полосок итоговых защит
        box(890, 166, 1332, 608, C_CELL, C_CELL_EDGE);
        text("Итоговая защита NPC", 912, 182, 15.0F, C_TEXT, 0.2F, true, 380);

        NpcArmorProfile previewProfile = buildArmorProfile();
        ItemSpec spec = armorItemId.isEmpty() || !ModItemCatalog.get().contains(armorItemId)
                ? null : ModItemCatalog.get().get(armorItemId);
        NpcArmorProfile.DefenseSummary def = previewProfile.computeDefense(spec);

        int by = 222;
        int step = 48;
        drawDefenseBar(912, by, 398, "Пулестойкость", def.getBulletResist(), 90.0, "%", C_ACCENT);
        drawDefenseBar(912, by + step, 398, "Разрыв (ближний бой)", def.getRuptureResist(), 90.0, "%", 0xFFD97C63);
        drawDefenseBar(912, by + step * 2, 398, "Радиация", def.getProtection(HazardType.RADIATION), 400.0, "", 0xFFD9C763);
        drawDefenseBar(912, by + step * 3, 398, "Химия", def.getProtection(HazardType.CHEMICAL), 400.0, "", 0xFF7EC97A);
        drawDefenseBar(912, by + step * 4, 398, "Пси-излучение", def.getProtection(HazardType.PSIONIC), 400.0, "", 0xFFA58CE0);
        drawDefenseBar(912, by + step * 5, 398, "Термическая", def.getProtection(HazardType.THERMAL), 400.0, "", 0xFFE0955A);
        drawDefenseBar(912, by + step * 6, 398, "Электричество", def.getProtection(HazardType.ELECTRIC), 400.0, "", 0xFF72C9E0);

        text("Броня NPC не изнашивается и не выпадает при смерти.", 912, 576, 12.5F, 0xFF8CC48B, 0.0F, false, 400);

        // Низ: слоты под будущие 3D-модели брони, оружия и 3D-объектов
        box(428, 632, 1332, 926, C_CELL, C_CELL_EDGE);
        text("Слоты 3D-брони, 3D-оружия и 3D-объектов (на будущее)", 448, 648, 15.0F, C_TEXT, 0.2F, true, 760);
        text("Данные сохраняются уже сейчас; клиентский 3D-рендер подключится с первыми .glb-моделями.", 448, 676, 13.0F, C_LABEL, 0.0F, false, 860);

        drawInputField(448, 708, 868, 756, "3D-костюм / броня (ID модели .glb)", editArmorModel, F_ARMOR_MODEL, dmx, dmy);
        drawInputField(892, 708, 1312, 756, "Правая рука (3D-оружие / предмет)", editRightModel, F_RIGHT_MODEL, dmx, dmy);
        drawInputField(448, 782, 868, 830, "Левая рука (ПДА / детектор / фонарь)", editLeftModel, F_LEFT_MODEL, dmx, dmy);
        drawInputField(892, 782, 1312, 830, "За спиной / на поясе (3D-объект)", editBackModel, F_BACK_MODEL, dmx, dmy);

        text("Оставьте «3D-костюм» пустым, чтобы модель бралась автоматически по выбранной броне из items.json.", 448, 870, 12.5F, C_LABEL, 0.0F, false, 860);
    }

    // --- 04. РОЛЬ И ДИАЛОГ ---

    private void drawSecRole(double dmx, double dmy) {
        text("Роль NPC в Зоне", 428, 166, 13.5F, C_LABEL, 0.2F, false, 400);
        NpcRole[] roles = NpcRole.values();
        int rw = (904 - (roles.length - 1) * 10) / roles.length;
        for (int i = 0; i < roles.length; i++) {
            final NpcRole r = roles[i];
            int rx0 = 428 + i * (rw + 10);
            int rx1 = (i == roles.length - 1) ? 1332 : (rx0 + rw);
            drawChoiceButton(rx0, 190, rx1, 242, r.getDefaultLabel(), role == r, dmx, dmy, () -> {
                role = r;
                hasProfile = true;
                if (editRoleLabel.trim().isEmpty()) {
                    editRoleLabel = r.getDefaultLabel();
                }
                dirty = true;
            });
        }

        drawInputField(428, 268, 868, 316, "Подпись роли в диалоге", editRoleLabel, F_ROLE_LABEL, dmx, dmy);
        drawInputField(892, 268, 1332, 316, "ID дерева диалога (quests.json)", editDialogId, F_DIALOG_ID, dmx, dmy);

        // Быстрый выбор диалога
        box(428, 344, 1332, 412, C_CELL, C_CELL_EDGE);
        textMiddleLeft("Выбор дерева диалога:", 448, 378, 14.0F, C_LABEL, 0.0F, false, 220);
        drawFlatButton(670, 356, 720, 400, "<", false, dmx, dmy, () -> cycleDialog(-1));
        box(730, 356, 1140, 400, C_PANEL, C_PANEL_EDGE);
        String curDlg = editDialogId.trim().isEmpty() ? "(диалог не назначен)" : editDialogId.trim();
        textCentered(curDlg, 935, 369, 14.5F, C_TEXT, 0.0F, false, 390);
        drawFlatButton(1150, 356, 1200, 400, ">", false, dmx, dmy, () -> cycleDialog(1));
        drawFlatButton(1210, 356, 1312, 400, "Снять", false, dmx, dmy, () -> {
            editDialogId = "";
            dirty = true;
        });

        // Шаблоны из traders.json
        box(428, 434, 1332, 760, C_CELL, C_CELL_EDGE);
        text("Шаблон профиля (traders.json)", 448, 452, 15.0F, C_TEXT, 0.2F, true, 500);
        text("Выбор шаблона подтягивает его роль, ассортимент и приветствие при сохранении.", 448, 480, 13.0F, C_LABEL, 0.0F, false, 860);

        int cx = 448;
        int cy = 514;
        drawChoiceButton(cx, cy, cx + 168, cy + 44, "Свой (custom)", profileId.isEmpty() || "custom".equals(profileId), dmx, dmy, () -> {
            profileId = "custom";
            hasProfile = true;
            dirty = true;
        });
        cx += 180;
        for (String pid : availableProfiles) {
            int cw = 205;
            if (cx + cw > 1314) {
                cx = 448;
                cy += 54;
            }
            if (cy + 44 > 746) {
                break;
            }
            final String chosen = pid;
            drawChoiceButton(cx, cy, cx + cw, cy + 44, chosen, chosen.equals(profileId), dmx, dmy, () -> {
                profileId = chosen;
                hasProfile = true;
                dirty = true;
            });
            cx += cw + 12;
        }

        // Большие кнопки перехода
        drawFlatButton(428, 790, 868, 850, "Открыть схему диалога ->", false, dmx, dmy, this::openQuestEditor);
        drawFlatButton(892, 790, 1332, 850, "Настроить ассортимент и цены ->", false, dmx, dmy, this::openTradeAdmin);
    }

    // --- 05. ПОВЕДЕНИЕ, ЗВУКИ, УСЛОВИЯ ВИДИМОСТИ И ИНСТРУМЕНТЫ МАППЕРА ---

    private void drawSecBehavior(double dmx, double dmy) {
        // Карточка 1: Стойка, поворот и инструменты маппера
        box(428, 166, 1332, 432, C_CELL, C_CELL_EDGE);
        text("Стойка, ориентация и инструменты маппера", 448, 182, 15.0F, C_TEXT, 0.2F, true, 600);

        drawStepperRow(448, 214, 868, "Стойка взгляда", NpcStudioData.standingLabelRu(standingType),
                () -> { standingType = (standingType + 3) % 4; dirty = true; },
                () -> { standingType = (standingType + 1) % 4; dirty = true; }, dmx, dmy);

        textMiddleLeft("Отношение:", 892, 234, 13.5F, C_LABEL, 0.0F, false, 110);
        for (int f = 0; f < 3; f++) {
            final int fid = f;
            int fx0 = 1002 + f * 105;
            drawChoiceButton(fx0, 214, fx0 + 98, 254, NpcStudioData.factionLabelRu(f), factionId == f, dmx, dmy, () -> {
                factionId = fid;
                dirty = true;
            });
        }

        // Поворот тела
        textMiddleLeft("Поворот тела:", 448, 290, 13.5F, C_LABEL, 0.0F, false, 140);
        drawFlatButton(590, 268, 654, 310, "-45°", false, dmx, dmy, () -> { orientation = (orientation + 315) % 360; dirty = true; });
        drawFlatButton(662, 268, 726, 310, "-15°", false, dmx, dmy, () -> { orientation = (orientation + 345) % 360; dirty = true; });
        box(734, 268, 860, 310, C_PANEL, C_PANEL_EDGE);
        textCentered(orientation + "°", 797, 280, 15.0F, C_TEXT, 0.0F, true, 120);
        drawFlatButton(868, 268, 932, 310, "+15°", false, dmx, dmy, () -> { orientation = (orientation + 15) % 360; dirty = true; });
        drawFlatButton(940, 268, 1004, 310, "+45°", false, dmx, dmy, () -> { orientation = (orientation + 45) % 360; dirty = true; });
        drawFlatButton(1018, 268, 1312, 310, "Повернуть как я смотрю", false, dmx, dmy, () -> {
            if (mc.player != null) {
                orientation = ((Math.round(mc.player.rotationYaw) % 360) + 360) % 360;
                dirty = true;
            }
        });

        drawChoiceButton(448, 322, 868, 362, "Возврат на точку дома: " + (returnToStart ? "ВКЛ" : "ВЫКЛ"), returnToStart, dmx, dmy, () -> {
            returnToStart = !returnToStart;
            dirty = true;
        });
        drawChoiceButton(892, 322, 1312, 362, "Останавливаться при диалоге: " + (stopOnInteract ? "ВКЛ" : "ВЫКЛ"), stopOnInteract, dmx, dmy, () -> {
            stopOnInteract = !stopOnInteract;
            dirty = true;
        });

        drawFlatButton(448, 374, 868, 418, "Точка дома = текущая позиция NPC", false, dmx, dmy, this::sendSetHome);
        drawFlatButton(892, 374, 1312, 418, "Подтянуть NPC ко мне", false, dmx, dmy, this::sendPullHere);

        // Карточка 2: Условия видимости (квестовые флаги + день/ночь)
        box(428, 452, 1332, 650, C_CELL, C_CELL_EDGE);
        text("Условия видимости NPC (индивидуально для каждого игрока)", 448, 468, 15.0F, C_TEXT, 0.2F, true, 760);

        drawInputField(448, 502, 868, 548, "Нужный флаг квеста (виден, только если ЕСТЬ)", editReqFlag, F_REQ_FLAG, dmx, dmy);
        drawInputField(892, 502, 1312, 548, "Запрещённый флаг (скрыт, если ЕСТЬ)", editForbFlag, F_FORB_FLAG, dmx, dmy);

        textMiddleLeft("Время суток:", 448, 608, 13.5F, C_LABEL, 0.0F, false, 150);
        for (int t = 0; t < 3; t++) {
            final int tw = t;
            int tx0 = 590 + t * 244;
            drawChoiceButton(tx0, 586, tx0 + 234, 630, NpcVisibilityRule.timeWindowLabelRu(t), timeWindow == t, dmx, dmy, () -> {
                timeWindow = tw;
                dirty = true;
            });
        }

        // Карточка 3: Звуки NPC
        box(428, 670, 1332, 916, C_CELL, C_CELL_EDGE);
        text("Звуки NPC (выбор пресета или свой ID из sounds.json)", 448, 686, 15.0F, C_TEXT, 0.2F, true, 700);
        drawSoundRow(448, 722, "Фон / привет:", editSoundInteract, F_SND_INTERACT, SOUND_INTERACT_PRESETS,
                v -> { editSoundInteract = v; dirty = true; }, dmx, dmy);
        drawSoundRow(448, 784, "Ранение:", editSoundHurt, F_SND_HURT, SOUND_HURT_PRESETS,
                v -> { editSoundHurt = v; dirty = true; }, dmx, dmy);
        drawSoundRow(448, 846, "Смерть:", editSoundDeath, F_SND_DEATH, SOUND_DEATH_PRESETS,
                v -> { editSoundDeath = v; dirty = true; }, dmx, dmy);
    }

    // --- 06. ПРЕСЕТЫ NPC ---

    private void drawSecPresets(double dmx, double dmy) {
        box(428, 166, 1332, 274, C_CELL, C_CELL_EDGE);
        text("Сохранить текущие настройки NPC как шаблон (пресет)", 448, 180, 15.0F, C_TEXT, 0.2F, true, 660);
        drawInputField(448, 206, 1086, 248, "Название пресета (например: Охранник Кордона)", editPresetName, F_PRESET_NAME, dmx, dmy);
        boolean hovSaveP = inRect(dmx, dmy, 1102, 226, 1312, 262);
        chamferBox(1102, 226, 1312, 262, 8, false, hovSaveP ? 0xFFE2E2E2 : C_ACCENT, C_ACCENT, C_ACCENT, 1.0F);
        textCentered("Сохранить пресет", 1207, 236, 14.0F, C_ON_ACCENT, 0.2F, true, 196);
        addHit(1102, 226, 1312, 262, this::sendSavePreset);

        box(428, 290, 1332, 916, C_CELL, C_CELL_EDGE);
        text("Сохранённые пресеты мира (" + presets.size() + ")", 448, 304, 15.0F, C_TEXT, 0.2F, true, 500);
        text("Нажмите «Применить», чтобы заполнить все вкладки этим шаблоном, затем «Сохранить изменения».", 448, 330, 13.0F, C_LABEL, 0.0F, false, 860);

        int visibleRows = 6;
        presetScroll = Math.max(0, Math.min(presetScroll, Math.max(0, presets.size() - visibleRows)));
        int startY = 364;
        int rowH = 86;
        for (int i = 0; i < visibleRows && (presetScroll + i) < presets.size(); i++) {
            NpcPreset preset = presets.get(presetScroll + i);
            int y0 = startY + i * rowH;
            int y1 = y0 + rowH - 10;
            box(448, y0, 1312, y1, C_PANEL, C_PANEL_EDGE);
            NpcStudioData t = preset.getTemplate();
            text(preset.getLabel(), 466, y0 + 13, 15.5F, C_TEXT, 0.1F, true, 520);
            String armorLabel = t.getArmor().getArmorItemId().isEmpty() ? "Без брони" : armorDisplayName(t.getArmor().getArmorItemId());
            String meta = t.getRole().getDefaultLabel()
                    + " · HP " + t.getArmor().getMaxHealth()
                    + (t.getArmor().isInvulnerable() ? " (бессм.)" : "")
                    + " · " + armorLabel
                    + " · " + NpcArmorProfile.respawnModeLabelRu(t.getArmor().getRespawnMode());
            text(meta, 466, y0 + 42, 13.0F, C_LABEL, 0.0F, false, 600);

            drawFlatButton(1066, y0 + 16, 1196, y1 - 16, "Применить", false, dmx, dmy, () -> {
                applyDataToFields(t);
                dirty = true;
                showNotice("Применён пресет «" + preset.getLabel() + "». Нажмите «Сохранить изменения».", false);
            });
            drawDangerButton(1206, y0 + 16, 1296, y1 - 16, "Удал.", false, dmx, dmy, () -> {
                ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.deletePreset(entityId, preset.getId()));
            });
        }
    }

    // --- ПРАВАЯ КОЛОНКА: 3D-ВИТРИНА, СВОДКА И ДЕЙСТВИЯ ---

    private void drawRightColumnFrames(double dmx, double dmy) {
        chamferBox(STAGE[0], STAGE[1], STAGE[2], STAGE[3], 18, false, 0xFF131313, C_PANEL_EDGE, C_ACCENT, 1.5F);
        brackets(STAGE[0] + 14, STAGE[1] + 14, STAGE[2] - 14, STAGE[3] - 74, C_CARD_EDGE);

        // Пол витрины
        drawRect(STAGE[0] + 18, 604, STAGE[2] - 18, 605, 0xFF2B2B2B);
        text("ЛКМ: вращать 360°", STAGE[0] + 24, STAGE[1] + 22, 12.5F, C_LABEL, 0.2F, false, 220);
        drawFlatButton(STAGE[2] - 72, STAGE[1] + 16, STAGE[2] - 18, STAGE[1] + 48, "0°", false, dmx, dmy, () -> previewYaw = -22.0F);

        if (findNpcEntity() == null) {
            textCentered("Превью недоступно", 1615, 360, 14.5F, C_LABEL, 0.0F, false, 340);
        }

        // Быстрый переключатель позы под 3D-превью
        drawFlatButton(1414, 678, 1464, 722, "<", false, dmx, dmy, () -> cyclePose(-1));
        box(1474, 678, 1756, 722, C_CELL, C_CELL_EDGE);
        textCentered("Поза: " + NpcStudioData.poseLabelRu(pose), 1615, 691, 14.0F, C_TEXT, 0.1F, false, 268);
        drawFlatButton(1766, 678, 1816, 722, ">", false, dmx, dmy, () -> cyclePose(1));

        // Компактная сводка
        box(SUMMARY[0], SUMMARY[1], SUMMARY[2], SUMMARY[3], C_PANEL, C_PANEL_EDGE);
        text(editName.trim().isEmpty() ? "Сталкер" : editName.trim(), 1412, 774, 16.5F, C_TEXT, 0.1F, true, 404);
        String hpLine = (invulnerable ? "Бессмертный" : ("HP " + Math.round(currentHealth) + "/" + maxHealth))
                + " · " + (armorItemId.isEmpty() ? "Без брони" : armorDisplayName(armorItemId));
        text(hpLine, 1412, 804, 13.0F, C_LABEL, 0.0F, false, 404);
        String deathLine = "Тело: " + NpcArmorProfile.deathBodyLabelRu(deathBodyMode)
                + " · " + NpcArmorProfile.respawnModeLabelRu(respawnMode);
        text(deathLine, 1412, 830, 12.5F, C_LABEL, 0.0F, false, 404);

        // Главные кнопки (Сохранить и Удалить — без клонирования)
        boolean hovSave = inRect(dmx, dmy, 1390, 882, 1840, 942);
        chamferBox(1390, 882, 1840, 942, 12, false, hovSave ? 0xFFE2E2E2 : C_ACCENT, C_ACCENT, C_ACCENT, 1.0F);
        textCentered("Сохранить изменения", 1615, 902, 16.0F, C_ON_ACCENT, 0.3F, true, 410);
        addHit(1390, 882, 1840, 942, this::sendSave);

        String delTxt = confirmDelete ? "Подтвердить удаление NPC?" : "Удалить NPC";
        drawDangerButton(1390, 956, 1840, 1012, delTxt, confirmDelete, dmx, dmy, this::handleDeleteClick);
    }

    // --- ПРИМИТИВЫ В СТИЛЕ HUD v2 (Inter) ---

    private void drawInputField(int x0, int y0, int x1, int y1, String label, String value, int fieldId, double dmx, double dmy) {
        text(label, x0, y0, 12.5F, C_LABEL, 0.1F, false, x1 - x0);
        int fy0 = y0 + 20;
        int fy1 = y1 + 14;
        boolean focused = focusedField == fieldId;
        boolean hov = inRect(dmx, dmy, x0, fy0, x1, fy1);
        box(x0, fy0, x1, fy1, focused ? 0xFF141414 : C_CELL, focused ? C_ACCENT : (hov ? C_CARD_EDGE : C_CELL_EDGE));
        String shown = value == null ? "" : value;
        if (focused && ((System.currentTimeMillis() / 480L) % 2L == 0L)) {
            shown = shown + "|";
        }
        scissor(x0 + 10, fy0 + 2, x1 - 10, fy1 - 2);
        textMiddleLeft(shown, x0 + 12, (fy0 + fy1) / 2.0F, 14.0F, C_TEXT, 0.0F, false, 0.0F);
        endScissor();
        addHit(x0, fy0, x1, fy1, () -> focusedField = fieldId);
    }

    private void drawSoundRow(int x0, int y0, String label, String val, int fieldId, String[] presetsArr,
                              java.util.function.Consumer<String> setter, double dmx, double dmy) {
        textMiddleLeft(label, x0, y0 + 22, 13.5F, C_LABEL, 0.0F, false, 135);
        int fx0 = x0 + 140;
        int fx1 = 1138;
        boolean focused = focusedField == fieldId;
        box(fx0, y0, fx1, y0 + 44, focused ? 0xFF141414 : C_PANEL, focused ? C_ACCENT : C_PANEL_EDGE);
        String shown = val == null ? "" : val;
        if (focused && ((System.currentTimeMillis() / 480L) % 2L == 0L)) {
            shown = shown + "|";
        }
        scissor(fx0 + 8, y0 + 2, fx1 - 8, y0 + 42);
        textMiddleLeft(shown.isEmpty() && !focused ? "(без звука)" : shown, fx0 + 10, y0 + 22, 13.5F,
                shown.isEmpty() && !focused ? C_DIM : C_TEXT, 0.0F, false, 0.0F);
        endScissor();
        addHit(fx0, y0, fx1, y0 + 44, () -> focusedField = fieldId);

        drawFlatButton(1148, y0, 1236, y0 + 44, "Пресет", false, dmx, dmy, () -> {
            int cur = -1;
            for (int i = 0; i < presetsArr.length; i++) {
                if (presetsArr[i].equals(val)) {
                    cur = i;
                    break;
                }
            }
            setter.accept(presetsArr[(cur + 1) % presetsArr.length]);
        });
        drawFlatButton(1244, y0, 1312, y0 + 44, "Сброс", false, dmx, dmy, () -> setter.accept(""));
    }

    private void drawStepperRow(int x0, int y0, int x1, String label, String val,
                                Runnable onDec, Runnable onInc, double dmx, double dmy) {
        textMiddleLeft(label, x0, y0 + 20, 13.5F, C_LABEL, 0.0F, false, (x1 - x0) - 196);
        int ctrlX = x1 - 190;
        drawFlatButton(ctrlX, y0, ctrlX + 40, y0 + 40, "-", false, dmx, dmy, onDec);
        box(ctrlX + 46, y0, x1 - 46, y0 + 40, C_PANEL, C_PANEL_EDGE);
        textCentered(val, (ctrlX + 46 + x1 - 46) / 2.0F, y0 + 11, 14.0F, C_TEXT, 0.0F, false, 94);
        drawFlatButton(x1 - 40, y0, x1, y0 + 40, "+", false, dmx, dmy, onInc);
    }

    private void drawDefenseBar(int x, int y, int w, String label, double val, double max, String suffix, int color) {
        text(label, x, y, 13.5F, C_LABEL, 0.0F, false, w - 70);
        String valTxt = Math.round(val) + suffix;
        textRight(valTxt, x + w, y, 13.5F, val > 0.0 ? C_TEXT : C_DIM, 0.0F, val > 0.0);
        int barY = y + 24;
        drawRect(x, barY, x + w, barY + 8, 0xFF101010);
        double ratio = max <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, val / max));
        int fill = (int) Math.round(w * ratio);
        if (fill > 0) {
            drawRect(x, barY, x + fill, barY + 8, color);
        }
    }

    private void drawChoiceButton(int x0, int y0, int x1, int y1, String label, boolean selected,
                                  double dmx, double dmy, Runnable action) {
        boolean hov = inRect(dmx, dmy, x0, y0, x1, y1);
        int fill = selected ? C_ACCENT : (hov ? 0xFF282828 : C_CARD);
        int edge = selected ? C_ACCENT : (hov ? 0xFF5A5A5A : C_CARD_EDGE);
        box(x0, y0, x1, y1, fill, edge);
        textCentered(label, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F - 8.5F, 13.5F,
                selected ? C_ON_ACCENT : C_TEXT, 0.1F, selected, (x1 - x0) - 12);
        addHit(x0, y0, x1, y1, action);
    }

    private void drawFlatButton(int x0, int y0, int x1, int y1, String label, boolean active,
                                double dmx, double dmy, Runnable action) {
        boolean hov = inRect(dmx, dmy, x0, y0, x1, y1);
        int fill = active ? C_CARD : (hov ? 0xFF282828 : C_CELL);
        int edge = active ? C_ACCENT : (hov ? 0xFF666666 : C_CARD_EDGE);
        box(x0, y0, x1, y1, fill, edge);
        textCentered(label, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F - 8.5F, 13.5F,
                active || hov ? C_TEXT : 0xFFCCCCCC, 0.1F, active, (x1 - x0) - 12);
        addHit(x0, y0, x1, y1, action);
    }

    private void drawDangerButton(int x0, int y0, int x1, int y1, String label, boolean armed,
                                  double dmx, double dmy, Runnable action) {
        boolean hov = inRect(dmx, dmy, x0, y0, x1, y1);
        int fill = armed ? C_RED : (hov ? 0xFF331B1A : 0xFF211414);
        int edge = armed ? 0xFFE5645A : (hov ? C_RED : 0xFF5A2A28);
        box(x0, y0, x1, y1, fill, edge);
        textCentered(label, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F - 8.5F, 14.0F,
                C_TEXT, 0.1F, armed, (x1 - x0) - 12);
        addHit(x0, y0, x1, y1, action);
    }

    /** Безопасная 3D-отрисовка NPC в экранных координатах через GlStateManager. */
    private void drawEntityPreview(int posX, int posY, int scalePx, float yawDeg, EntityLivingBase ent) {
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) posX, (float) posY, 80.0F);
        GlStateManager.scale((float) (-scalePx), (float) scalePx, (float) scalePx);
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);

        float prevBodyYaw = ent.renderYawOffset;
        float prevYaw = ent.rotationYaw;
        float prevPitch = ent.rotationPitch;
        float prevPrevHead = ent.prevRotationYawHead;
        float prevHead = ent.rotationYawHead;

        GlStateManager.rotate(135.0F, 0.0F, 1.0F, 0.0F);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(yawDeg, 0.0F, 1.0F, 0.0F);

        ent.renderYawOffset = 0.0F;
        ent.rotationYaw = 0.0F;
        ent.rotationPitch = 0.0F;
        ent.rotationYawHead = 0.0F;
        ent.prevRotationYawHead = 0.0F;

        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        rm.setPlayerViewY(180.0F);
        rm.setRenderShadow(false);
        rm.renderEntity(ent, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F, false);
        rm.setRenderShadow(true);

        ent.renderYawOffset = prevBodyYaw;
        ent.rotationYaw = prevYaw;
        ent.rotationPitch = prevPitch;
        ent.prevRotationYawHead = prevPrevHead;
        ent.rotationYawHead = prevHead;

        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // --- ВВОД МЫШИ И КЛАВИАТУРЫ ---

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) {
            return;
        }
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);

        focusedField = F_NONE;
        for (int i = hits.size() - 1; i >= 0; i--) {
            HitArea h = hits.get(i);
            if (h.contains(dmx, dmy)) {
                h.action.run();
                return;
            }
        }
        if (inRect(dmx, dmy, STAGE[0], STAGE[1], STAGE[2], STAGE[3] - 70)) {
            draggingPreview = true;
            dragLastX = mouseX;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        draggingPreview = false;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int delta = wheel > 0 ? -1 : 1;
            if (activeSection == SEC_ARMOR) {
                armorScroll += delta;
            } else if (activeSection == SEC_PRESETS) {
                presetScroll += delta;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (focusedField != F_NONE) {
                focusedField = F_NONE;
            } else {
                mc.displayGuiScreen(null);
            }
            return;
        }
        if (focusedField != F_NONE) {
            if (keyCode == Keyboard.KEY_RETURN) {
                focusedField = F_NONE;
                return;
            }
            if (GuiScreen.isKeyComboCtrlV(keyCode)) {
                appendToFocused(GuiScreen.getClipboardString());
                return;
            }
            if (keyCode == Keyboard.KEY_BACK) {
                backspaceFocused();
                return;
            }
            if (typedChar >= 32 && typedChar != 127) {
                appendToFocused(String.valueOf(typedChar));
            }
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN) {
            sendSave();
        }
    }

    private String getFocusedText() {
        switch (focusedField) {
            case F_NAME: return editName;
            case F_TITLE: return editTitle;
            case F_SKIN: return editSkin;
            case F_OVERLAY: return editOverlay;
            case F_ARMOR_MODEL: return editArmorModel;
            case F_RIGHT_MODEL: return editRightModel;
            case F_LEFT_MODEL: return editLeftModel;
            case F_BACK_MODEL: return editBackModel;
            case F_ROLE_LABEL: return editRoleLabel;
            case F_DIALOG_ID: return editDialogId;
            case F_REQ_FLAG: return editReqFlag;
            case F_FORB_FLAG: return editForbFlag;
            case F_SND_INTERACT: return editSoundInteract;
            case F_SND_HURT: return editSoundHurt;
            case F_SND_DEATH: return editSoundDeath;
            case F_PRESET_NAME: return editPresetName;
            default: return "";
        }
    }

    private void setFocusedText(String v) {
        String s = v == null ? "" : v;
        if (s.length() > 200) {
            s = s.substring(0, 200);
        }
        switch (focusedField) {
            case F_NAME: editName = s; break;
            case F_TITLE: editTitle = s; break;
            case F_SKIN: editSkin = s; break;
            case F_OVERLAY: editOverlay = s; break;
            case F_ARMOR_MODEL: editArmorModel = s; break;
            case F_RIGHT_MODEL: editRightModel = s; break;
            case F_LEFT_MODEL: editLeftModel = s; break;
            case F_BACK_MODEL: editBackModel = s; break;
            case F_ROLE_LABEL: editRoleLabel = s; break;
            case F_DIALOG_ID: editDialogId = s; break;
            case F_REQ_FLAG: editReqFlag = s; break;
            case F_FORB_FLAG: editForbFlag = s; break;
            case F_SND_INTERACT: editSoundInteract = s; break;
            case F_SND_HURT: editSoundHurt = s; break;
            case F_SND_DEATH: editSoundDeath = s; break;
            case F_PRESET_NAME: editPresetName = s; return;
            default: return;
        }
        dirty = true;
    }

    private void appendToFocused(String extra) {
        if (extra == null || extra.isEmpty()) {
            return;
        }
        setFocusedText(getFocusedText() + extra.replace("\r", "").replace("\n", ""));
    }

    private void backspaceFocused() {
        String cur = getFocusedText();
        if (!cur.isEmpty()) {
            setFocusedText(cur.substring(0, cur.length() - 1));
        }
    }

    // --- ЛОГИКА И ОТПРАВКА НА СЕРВЕР ---

    private void cyclePose(int dir) {
        int[] poses = NpcStudioData.ALLOWED_POSES;
        int idx = 0;
        for (int i = 0; i < poses.length; i++) {
            if (poses[i] == pose) {
                idx = i;
                break;
            }
        }
        pose = poses[(idx + dir + poses.length) % poses.length];
        dirty = true;
    }

    private void cycleDialog(int dir) {
        if (availableDialogs.isEmpty()) {
            return;
        }
        int idx = availableDialogs.indexOf(editDialogId.trim());
        int next = idx < 0 ? (dir > 0 ? 0 : availableDialogs.size() - 1) : (idx + dir);
        editDialogId = (next < 0 || next >= availableDialogs.size()) ? "" : availableDialogs.get(next);
        dirty = true;
    }

    private NpcArmorProfile buildArmorProfile() {
        return new NpcArmorProfile.Builder()
                .maxHealth(maxHealth)
                .healthRegen(healthRegen)
                .combatRegen(combatRegen)
                .respawnSeconds(respawnSeconds)
                .respawnMode(respawnMode)
                .deathBodyMode(deathBodyMode)
                .invulnerable(invulnerable)
                .armorItemId(armorItemId)
                .armorGrade(armorGrade)
                .extraRuptureResist(extraRuptureResist)
                .build();
    }

    private NpcStudioData collectStudioData() {
        NpcVisualGear vg = new NpcVisualGear.Builder()
                .overlayTexture(editOverlay)
                .tintColor(tintColor)
                .headScale(headScale)
                .bodyScale(bodyScale)
                .armScale(armScale)
                .armorModelId(editArmorModel)
                .rightHandModelId(editRightModel)
                .leftHandModelId(editLeftModel)
                .backModelId(editBackModel)
                .build();
        NpcVisibilityRule vis = new NpcVisibilityRule(editReqFlag, editForbFlag, timeWindow);
        return new NpcStudioData.Builder()
                .name(editName)
                .title(editTitle)
                .showName(showName)
                .modelKind(modelKind)
                .skinMode(skinMode)
                .skinValue(editSkin)
                .scale(scale)
                .visible(visible)
                .hasHitbox(hasHitbox)
                .pose(pose)
                .armor(buildArmorProfile())
                .visualGear(vg)
                .visibility(vis)
                .role(role)
                .profileId(profileId)
                .roleLabel(editRoleLabel)
                .dialogId(editDialogId)
                .hasProfile(hasProfile)
                .standingType(standingType)
                .orientation(orientation)
                .returnToStart(returnToStart)
                .stopOnInteract(stopOnInteract)
                .factionId(factionId)
                .interactSound(editSoundInteract)
                .hurtSound(editSoundHurt)
                .deathSound(editSoundDeath)
                .build();
    }

    private void sendSave() {
        confirmDelete = false;
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.save(entityId, collectStudioData()));
    }

    private void sendSavePreset() {
        String label = editPresetName.trim().isEmpty() ? editName.trim() : editPresetName.trim();
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.savePreset(entityId, collectStudioData(), label));
        editPresetName = "";
    }

    private void sendSetHome() {
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.setHomeHere(entityId, collectStudioData()));
    }

    private void sendPullHere() {
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.pullNpcHere(entityId, collectStudioData()));
    }

    private void openQuestEditor() {
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.openQuestEditor(entityId, collectStudioData()));
    }

    private void openTradeAdmin() {
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.openTradeAdmin(entityId, collectStudioData()));
    }

    private void handleDeleteClick() {
        if (!confirmDelete) {
            confirmDelete = true;
            return;
        }
        ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.deleteNpc(entityId));
        mc.displayGuiScreen(null);
    }

    private EntityLivingBase findNpcEntity() {
        if (mc == null || mc.world == null) {
            return null;
        }
        Entity e = mc.world.getEntityByID(entityId);
        return e instanceof EntityLivingBase && !e.isDead ? (EntityLivingBase) e : null;
    }

    private String armorDisplayName(String id) {
        String ru = ItemNames.lookup(id, "ru_ru");
        if (ru != null && !ru.isEmpty()) {
            return ru;
        }
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    private void addHit(int x0, int y0, int x1, int y1, Runnable action) {
        hits.add(new HitArea(x0, y0, x1, y1, action));
    }

    private static boolean inRect(double x, double y, int x0, int y0, int x1, int y1) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }

    private static float round2(float v) {
        return Math.round(v * 100.0F) / 100.0F;
    }
}
