package ru.despitechernobyl.mc.npc;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;
import ru.despitechernobyl.core.npc.NpcArmorProfile;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.core.npc.NpcVisualGear;
import ru.despitechernobyl.core.npc.TraderProfile;

/**
 * Безопасный мост через reflection к сущностям Custom NPCs ({@code EntityNPCInterface} / {@code EntityCustomNpc})
 * без компиляционной зависимости от {@code CustomNPCs.jar}.
 */
public final class CustomNpcReflect {

    private CustomNpcReflect() {
    }

    /** Извлекает поле {@code public EntityNPCInterface npc} из перехваченного экрана Custom NPCs. */
    public static Entity extractNpcFromGui(Object guiScreen) {
        if (guiScreen == null) {
            return null;
        }
        Object val = getField(guiScreen, "npc");
        return val instanceof Entity ? (Entity) val : null;
    }

    /** Санитизирует сущность Custom NPCs: только человеческая модель, без вырезанных ролей/работ, тело остаётся после смерти. */
    public static boolean sanitizeNpc(Entity npc) {
        if (!NpcTradeService.isCustomNpcEntity(npc)) {
            return false;
        }
        boolean changed = false;
        try {
            Object display = getField(npc, "display");
            if (display != null) {
                String model = asString(invoke(display, "getModel"));
                if (model != null && !model.isEmpty() && !CustomNpcCleanupRules.isAllowedHumanModel(model)) {
                    invoke(display, "setModel", new Class<?>[]{String.class}, new Object[]{null});
                    changed = true;
                }
            }
            Object advanced = getField(npc, "advanced");
            if (advanced != null) {
                int role = asInt(getField(advanced, "role"), 0);
                if (CustomNpcCleanupRules.isForbiddenRole(role)) {
                    invoke(advanced, "setRole", new Class<?>[]{int.class}, new Object[]{0});
                    changed = true;
                }
                int job = asInt(getField(advanced, "job"), 0);
                if (CustomNpcCleanupRules.isForbiddenJob(job)) {
                    invoke(advanced, "setJob", new Class<?>[]{int.class}, new Object[]{0});
                    changed = true;
                }
            }
            if (changed) {
                updateClient(npc);
            }
        } catch (Throwable t) {
            logWarn("sanitizeNpc failed", t);
        }
        return changed;
    }

    /** Считывает полное состояние NPC для Студии NPC v2. */
    public static NpcStudioData readStudioData(Entity npc, NpcTraderWorldData.Entry entry) {
        NpcStudioData.Builder b = new NpcStudioData.Builder();
        NpcArmorProfile.Builder ab = entry != null && entry.getArmorProfile() != null
                ? entry.getArmorProfile().toBuilder()
                : new NpcArmorProfile.Builder();
        NpcVisualGear.Builder vb = entry != null && entry.getVisualGear() != null
                ? entry.getVisualGear().toBuilder()
                : new NpcVisualGear.Builder();

        try {
            Object display = getField(npc, "display");
            if (display != null) {
                b.name(asString(invoke(display, "getName")));
                b.title(asString(invoke(display, "getTitle")));
                b.showName(asInt(invoke(display, "getShowName"), NpcStudioData.SHOW_NAME_ALWAYS));
                String model = CustomNpcCleanupRules.sanitizeHumanModel(asString(invoke(display, "getModel")));
                b.modelKind(CustomNpcCleanupRules.MODEL_ALEX.equals(model)
                        ? NpcStudioData.MODEL_ALEX : NpcStudioData.MODEL_STEVE);
                int skinType = asInt(getField(display, "skinType"), NpcStudioData.SKIN_TEXTURE);
                b.skinMode(skinType);
                if (skinType == NpcStudioData.SKIN_PLAYER) {
                    b.skinValue(asString(invoke(display, "getSkinPlayer")));
                } else if (skinType == NpcStudioData.SKIN_URL) {
                    b.skinValue(asString(invoke(display, "getSkinUrl")));
                } else {
                    b.skinValue(asString(invoke(display, "getSkinTexture")));
                }
                b.scale(asInt(invoke(display, "getSize"), NpcStudioData.DEFAULT_SCALE));
                b.visible(asInt(invoke(display, "getVisible"), NpcStudioData.VISIBLE_NORMAL));
                b.hasHitbox(asBool(invoke(display, "getHasHitbox"), true));

                if (entry == null || entry.getVisualGear() == null) {
                    vb.overlayTexture(asString(invoke(display, "getOverlayTexture")));
                    vb.tintColor(asInt(invoke(display, "getTint"), NpcVisualGear.DEFAULT_TINT));
                    float[] hs = asFloatArr(invoke(display, "getModelScale", new Class<?>[]{int.class}, new Object[]{0}));
                    float[] bs = asFloatArr(invoke(display, "getModelScale", new Class<?>[]{int.class}, new Object[]{1}));
                    float[] as = asFloatArr(invoke(display, "getModelScale", new Class<?>[]{int.class}, new Object[]{2}));
                    if (hs != null && hs.length >= 1) vb.headScale(hs[0]);
                    if (bs != null && bs.length >= 1) vb.bodyScale(bs[0]);
                    if (as != null && as.length >= 1) vb.armScale(as[0]);
                }
            } else {
                b.name(npc.getName());
            }

            Object stats = getField(npc, "stats");
            if (stats != null && (entry == null || entry.getArmorProfile() == null)) {
                ab.maxHealth(asInt(invoke(stats, "getMaxHealth"), NpcArmorProfile.DEFAULT_HEALTH));
                ab.healthRegen(asInt(invoke(stats, "getHealthRegen"), 1));
                ab.combatRegen(asInt(invoke(stats, "getCombatRegen"), 0));
                ab.respawnSeconds(asInt(invoke(stats, "getRespawnTime"), NpcArmorProfile.DEFAULT_RESPAWN_SECONDS));
                int cycle = asInt(getField(stats, "spawnCycle"), NpcArmorProfile.RESPAWN_TIMER);
                ab.respawnMode(Math.max(0, Math.min(3, cycle)));
                boolean hideBody = asBool(invoke(stats, "getHideDeadBody"), false);
                ab.deathBodyMode(hideBody ? NpcArmorProfile.BODY_HIDE : NpcArmorProfile.BODY_STAY);
                ab.invulnerable(npc.getIsInvulnerable());
            }

            Object ais = getField(npc, "ais");
            if (ais != null) {
                b.pose(asInt(invoke(ais, "getAnimation"), NpcStudioData.POSE_NORMAL));
                b.standingType(asInt(invoke(ais, "getStandingType"), NpcStudioData.STANDING_LOOK_PLAYER));
                b.orientation(asInt(getField(ais, "orientation"), Math.round(npc.rotationYaw)));
                b.returnToStart(asBool(invoke(ais, "getReturnsHome"), true));
                b.stopOnInteract(asBool(invoke(ais, "getStopOnInteract"), true));
            }

            Object faction = invoke(npc, "getFaction");
            if (faction != null) {
                b.factionId(asInt(getField(faction, "id"), 0));
            }

            Object advanced = getField(npc, "advanced");
            if (advanced != null) {
                b.interactSound(asString(invoke(advanced, "getSound", new Class<?>[]{int.class}, new Object[]{0})));
                b.hurtSound(asString(invoke(advanced, "getSound", new Class<?>[]{int.class}, new Object[]{2})));
                b.deathSound(asString(invoke(advanced, "getSound", new Class<?>[]{int.class}, new Object[]{3})));
            }
        } catch (Throwable t) {
            logWarn("readStudioData failed", t);
        }

        b.armor(ab.build());
        b.visualGear(vb.build());
        b.visibility(entry != null ? entry.getVisibilityRule() : NpcVisibilityRule.ALWAYS);

        if (entry != null && entry.resolveProfile() != null) {
            TraderProfile profile = entry.resolveProfile();
            b.hasProfile(true);
            b.role(profile.getRole());
            b.profileId(entry.getProfileId() != null ? entry.getProfileId() : profile.getId());
            b.roleLabel(profile.getRoleLabel());
            b.dialogId(profile.getDialogId());
        } else {
            b.hasProfile(false);
            b.role(NpcRole.QUEST_GIVER);
            b.profileId("");
            b.roleLabel("");
            b.dialogId("");
        }
        return b.build();
    }

    /** Применяет настройки {@link NpcStudioData} к сущности Custom NPCs на сервере и рассылает клиентам. */
    public static void applyStudioData(Entity npc, NpcStudioData data) {
        if (!NpcTradeService.isCustomNpcEntity(npc) || data == null) {
            return;
        }
        try {
            Object display = getField(npc, "display");
            if (display != null) {
                invoke(display, "setName", new Class<?>[]{String.class}, new Object[]{data.getName()});
                invoke(display, "setTitle", new Class<?>[]{String.class}, new Object[]{data.getTitle()});
                invoke(display, "setShowName", new Class<?>[]{int.class}, new Object[]{data.getShowName()});
                String model = data.getModelRegistryName();
                invoke(display, "setModel", new Class<?>[]{String.class},
                        new Object[]{model.isEmpty() ? null : model});
                String skin = data.getSkinValue();
                if (data.getSkinMode() == NpcStudioData.SKIN_PLAYER) {
                    invoke(display, "setSkinPlayer", new Class<?>[]{String.class}, new Object[]{skin});
                } else if (data.getSkinMode() == NpcStudioData.SKIN_URL) {
                    invoke(display, "setSkinUrl", new Class<?>[]{String.class}, new Object[]{skin});
                } else {
                    String tex = skin.isEmpty() ? NpcStudioData.DEFAULT_HUMAN_SKIN : skin;
                    invoke(display, "setSkinTexture", new Class<?>[]{String.class}, new Object[]{tex});
                }
                invoke(display, "setSize", new Class<?>[]{int.class}, new Object[]{data.getScale()});
                invoke(display, "setVisible", new Class<?>[]{int.class}, new Object[]{data.getVisible()});
                invoke(display, "setHasHitbox", new Class<?>[]{boolean.class}, new Object[]{data.isHasHitbox()});

                NpcVisualGear vg = data.getVisualGear();
                invoke(display, "setOverlayTexture", new Class<?>[]{String.class}, new Object[]{vg.getOverlayTexture()});
                invoke(display, "setTint", new Class<?>[]{int.class}, new Object[]{vg.getTintColor()});
                applyModelScaleSafe(display, 0, vg.getHeadScale());
                applyModelScaleSafe(display, 1, vg.getBodyScale());
                applyModelScaleSafe(display, 2, vg.getArmScale());
                applyModelScaleSafe(display, 3, vg.getArmScale());
            }

            applyHealthAndArmorMeta(npc, data.getArmor());

            Object ais = getField(npc, "ais");
            if (ais != null) {
                invoke(ais, "setAnimation", new Class<?>[]{int.class}, new Object[]{data.getPose()});
                invoke(npc, "setCurrentAnimation", new Class<?>[]{int.class}, new Object[]{data.getPose()});
                invoke(ais, "setStandingType", new Class<?>[]{int.class}, new Object[]{data.getStandingType()});
                setField(ais, "orientation", data.getOrientation());
                invoke(ais, "setReturnsHome", new Class<?>[]{boolean.class}, new Object[]{data.isReturnToStart()});
                invoke(ais, "setStopOnInteract", new Class<?>[]{boolean.class}, new Object[]{data.isStopOnInteract()});
                npc.rotationYaw = data.getOrientation();
                if (npc instanceof EntityLivingBase) {
                    ((EntityLivingBase) npc).rotationYawHead = data.getOrientation();
                    ((EntityLivingBase) npc).renderYawOffset = data.getOrientation();
                }
            }

            invoke(npc, "setFaction", new Class<?>[]{int.class}, new Object[]{data.getFactionId()});

            Object advanced = getField(npc, "advanced");
            if (advanced != null) {
                invoke(advanced, "setRole", new Class<?>[]{int.class}, new Object[]{0});
                int job = asInt(getField(advanced, "job"), 0);
                if (CustomNpcCleanupRules.isForbiddenJob(job)) {
                    invoke(advanced, "setJob", new Class<?>[]{int.class}, new Object[]{0});
                }
                invoke(advanced, "setSound", new Class<?>[]{int.class, String.class}, new Object[]{0, data.getInteractSound()});
                invoke(advanced, "setSound", new Class<?>[]{int.class, String.class}, new Object[]{2, data.getHurtSound()});
                invoke(advanced, "setSound", new Class<?>[]{int.class, String.class}, new Object[]{3, data.getDeathSound()});
            }

            Object inv = getField(npc, "inventory");
            if (inv != null) {
                Object dropsObj = getField(inv, "drops");
                if (dropsObj instanceof Map) {
                    ((Map<?, ?>) dropsObj).clear();
                }
            }

            updateClient(npc);
        } catch (Throwable t) {
            logWarn("applyStudioData failed", t);
        }
    }

    private static void applyModelScaleSafe(Object display, int part, float s) {
        try {
            invoke(display, "setModelScale", new Class<?>[]{int.class, float.class, float.class, float.class},
                    new Object[]{part, s, s, s});
        } catch (Throwable ignored) {
        }
    }

    /** Применяет здоровье, регенерацию, правила тела после смерти, респавн и бессмертие из {@link NpcArmorProfile}. */
    public static void applyHealthAndArmorMeta(Entity npc, NpcArmorProfile ap) {
        if (npc == null || ap == null) {
            return;
        }
        try {
            Object stats = getField(npc, "stats");
            if (stats != null) {
                invoke(stats, "setMaxHealth", new Class<?>[]{int.class}, new Object[]{ap.getMaxHealth()});
                invoke(stats, "setHealthRegen", new Class<?>[]{int.class}, new Object[]{ap.getHealthRegen()});
                invoke(stats, "setCombatRegen", new Class<?>[]{int.class}, new Object[]{ap.getCombatRegen()});
                invoke(stats, "setRespawnTime", new Class<?>[]{int.class}, new Object[]{ap.getRespawnSeconds()});
                // Если возрождение «после выброса», ставим Custom NPCs spawnCycle = 3 (не респавниться самому по таймеру)
                int cnCycle = ap.getRespawnMode() == NpcArmorProfile.RESPAWN_AFTER_EMISSION ? 3 : ap.getRespawnMode();
                invoke(stats, "setRespawnType", new Class<?>[]{int.class}, new Object[]{cnCycle});
                // По умолчанию hideKilledBody = false -> после смерти NPC остаётся лежать на месте
                invoke(stats, "setHideDeadBody", new Class<?>[]{boolean.class}, new Object[]{ap.hideBodyOnDeath()});
            }
            if (npc instanceof EntityLivingBase) {
                EntityLivingBase living = (EntityLivingBase) npc;
                IAttributeInstance maxHp = living.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
                if (maxHp != null) {
                    maxHp.setBaseValue(ap.getMaxHealth());
                }
                if (living.isEntityAlive()) {
                    living.setHealth(Math.min(living.getMaxHealth(), Math.max(1.0F, ap.getMaxHealth())));
                }
            }
            npc.setEntityInvulnerable(ap.isInvulnerable());
        } catch (Throwable t) {
            logWarn("applyHealthAndArmorMeta failed", t);
        }
    }

    /** Возрождает мёртвого NPC (используется для режима «После выброса»). */
    public static void reviveNpc(Entity npc, NpcArmorProfile ap) {
        if (npc == null) {
            return;
        }
        try {
            npc.isDead = false;
            invoke(npc, "reset");
            if (ap != null) {
                applyHealthAndArmorMeta(npc, ap);
            }
            if (npc instanceof EntityLivingBase) {
                EntityLivingBase living = (EntityLivingBase) npc;
                living.deathTime = 0;
                living.setHealth(living.getMaxHealth());
            }
            updateClient(npc);
        } catch (Throwable t) {
            logWarn("reviveNpc failed", t);
        }
    }

    /** Инструмент маппера: задаёт точку «Дом» (StartPos) для NPC. */
    public static void setHomePosition(Entity npc, BlockPos pos) {
        if (npc == null || pos == null) {
            return;
        }
        try {
            Object ais = getField(npc, "ais");
            if (ais != null) {
                invoke(ais, "setStartPos", new Class<?>[]{BlockPos.class}, new Object[]{pos});
            }
            updateClient(npc);
        } catch (Throwable t) {
            logWarn("setHomePosition failed", t);
        }
    }

    /** Инструмент маппера: подтягивает NPC прямо перед строителем, обновляет точку дома и поворот. */
    public static void pullNpcToPlayer(Entity npc, EntityPlayerMP player) {
        if (npc == null || player == null) {
            return;
        }
        Vec3d look = player.getLookVec();
        double tx = player.posX + look.x * 1.8;
        double ty = player.posY;
        double tz = player.posZ + look.z * 1.8;
        float yaw = ((player.rotationYaw + 180.0F) % 360.0F + 360.0F) % 360.0F;
        npc.setLocationAndAngles(tx, ty, tz, yaw, 0.0F);
        if (npc instanceof EntityLivingBase) {
            ((EntityLivingBase) npc).rotationYawHead = yaw;
            ((EntityLivingBase) npc).renderYawOffset = yaw;
        }
        try {
            Object ais = getField(npc, "ais");
            if (ais != null) {
                invoke(ais, "setStartPos", new Class<?>[]{BlockPos.class}, new Object[]{new BlockPos(tx, ty, tz)});
                setField(ais, "orientation", Math.round(yaw) % 360);
            }
            updateClient(npc);
        } catch (Throwable t) {
            logWarn("pullNpcToPlayer failed", t);
        }
    }

    /** Создаёт чистого человеческого NPC Custom NPCs в указанной точке мира (тело после смерти остаётся лежать). */
    public static Entity spawnHumanNpc(World world, double x, double y, double z, float yaw, String name) {
        if (world == null || world.isRemote) {
            return null;
        }
        Entity entity = EntityList.createEntityByIDFromName(new ResourceLocation(CustomNpcCleanupRules.MOD_ID, "customnpc"), world);
        if (entity == null) {
            return null;
        }
        entity.setLocationAndAngles(x, y, z, yaw, 0.0F);
        if (entity instanceof EntityLivingBase) {
            ((EntityLivingBase) entity).rotationYawHead = yaw;
            ((EntityLivingBase) entity).renderYawOffset = yaw;
        }
        if (name != null && !name.trim().isEmpty()) {
            Object display = getField(entity, "display");
            if (display != null) {
                invoke(display, "setName", new Class<?>[]{String.class}, new Object[]{name.trim()});
            }
        }
        Object ais = getField(entity, "ais");
        if (ais != null) {
            setField(ais, "orientation", ((Math.round(yaw) % 360) + 360) % 360);
            invoke(ais, "setStandingType", new Class<?>[]{int.class}, new Object[]{NpcStudioData.STANDING_LOOK_PLAYER});
            invoke(ais, "setStartPos", new Class<?>[]{BlockPos.class}, new Object[]{new BlockPos(x, y, z)});
        }
        applyHealthAndArmorMeta(entity, NpcArmorProfile.DEFAULT);
        sanitizeNpc(entity);
        world.spawnEntity(entity);
        updateClient(entity);
        return entity;
    }

    public static void updateClient(Entity npc) {
        if (npc == null) {
            return;
        }
        try {
            setField(npc, "updateClient", Boolean.TRUE);
            invoke(npc, "updateClient");
        } catch (Throwable ignored) {
        }
    }

    private static Object getField(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> cls = target.getClass();
        while (cls != null) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static void setField(Object target, String name, Object value) {
        if (target == null) {
            return;
        }
        Class<?> cls = target.getClass();
        while (cls != null) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static Object invoke(Object target, String methodName) {
        return invoke(target, methodName, new Class<?>[0], new Object[0]);
    }

    private static Object invoke(Object target, String methodName, Class<?>[] types, Object[] args) {
        if (target == null) {
            return null;
        }
        Class<?> cls = target.getClass();
        while (cls != null) {
            try {
                Method m = cls.getDeclaredMethod(methodName, types);
                m.setAccessible(true);
                return m.invoke(target, args);
            } catch (NoSuchMethodException e) {
                cls = cls.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static String asString(Object o) {
        return o == null ? "" : o.toString();
    }

    private static int asInt(Object o, int fallback) {
        return o instanceof Number ? ((Number) o).intValue() : fallback;
    }

    private static boolean asBool(Object o, boolean fallback) {
        return o instanceof Boolean ? (Boolean) o : fallback;
    }

    private static float[] asFloatArr(Object o) {
        return o instanceof float[] ? (float[]) o : null;
    }

    private static void logWarn(String msg, Throwable t) {
        if (DespiteChernobyl.logger != null) {
            DespiteChernobyl.logger.warn("CustomNpcReflect: {} ({})", msg, t.toString());
        }
    }
}
