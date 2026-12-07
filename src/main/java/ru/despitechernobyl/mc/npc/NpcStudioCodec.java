package ru.despitechernobyl.mc.npc;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import ru.despitechernobyl.core.npc.NpcArmorProfile;
import ru.despitechernobyl.core.npc.NpcPreset;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.core.npc.NpcVisualGear;

/**
 * Единый кодек сериализации данных Студии NPC ({@link NpcStudioData}, {@link NpcArmorProfile},
 * {@link NpcVisualGear}, {@link NpcVisibilityRule}, {@link NpcPreset}) для сети (ByteBuf) и сохранения в мире (NBT).
 */
public final class NpcStudioCodec {

    private NpcStudioCodec() {
    }

    // --- ByteBuf ---

    public static void writeStudioData(ByteBuf buf, NpcStudioData d) {
        if (d == null) {
            d = new NpcStudioData.Builder().build();
        }
        ByteBufUtils.writeUTF8String(buf, d.getName());
        ByteBufUtils.writeUTF8String(buf, d.getTitle());
        buf.writeByte(d.getShowName());
        buf.writeByte(d.getModelKind());
        buf.writeByte(d.getSkinMode());
        ByteBufUtils.writeUTF8String(buf, d.getSkinValue());
        buf.writeByte(d.getScale());
        buf.writeByte(d.getVisible());
        buf.writeBoolean(d.isHasHitbox());
        buf.writeByte(d.getPose());

        writeArmor(buf, d.getArmor());
        writeVisualGear(buf, d.getVisualGear());
        writeVisibility(buf, d.getVisibility());

        ByteBufUtils.writeUTF8String(buf, d.getRole().getId());
        ByteBufUtils.writeUTF8String(buf, d.getProfileId());
        ByteBufUtils.writeUTF8String(buf, d.getRoleLabel());
        ByteBufUtils.writeUTF8String(buf, d.getDialogId());
        buf.writeBoolean(d.isHasProfile());

        buf.writeByte(d.getStandingType());
        buf.writeShort(d.getOrientation());
        buf.writeBoolean(d.isReturnToStart());
        buf.writeBoolean(d.isStopOnInteract());
        buf.writeByte(d.getFactionId());
        ByteBufUtils.writeUTF8String(buf, d.getInteractSound());
        ByteBufUtils.writeUTF8String(buf, d.getHurtSound());
        ByteBufUtils.writeUTF8String(buf, d.getDeathSound());
    }

    public static NpcStudioData readStudioData(ByteBuf buf) {
        NpcStudioData.Builder b = new NpcStudioData.Builder();
        b.name(ByteBufUtils.readUTF8String(buf));
        b.title(ByteBufUtils.readUTF8String(buf));
        b.showName(buf.readUnsignedByte());
        b.modelKind(buf.readUnsignedByte());
        b.skinMode(buf.readUnsignedByte());
        b.skinValue(ByteBufUtils.readUTF8String(buf));
        b.scale(buf.readUnsignedByte());
        b.visible(buf.readUnsignedByte());
        b.hasHitbox(buf.readBoolean());
        b.pose(buf.readUnsignedByte());

        b.armor(readArmor(buf));
        b.visualGear(readVisualGear(buf));
        b.visibility(readVisibility(buf));

        b.role(NpcRole.fromId(ByteBufUtils.readUTF8String(buf)));
        b.profileId(ByteBufUtils.readUTF8String(buf));
        b.roleLabel(ByteBufUtils.readUTF8String(buf));
        b.dialogId(ByteBufUtils.readUTF8String(buf));
        b.hasProfile(buf.readBoolean());

        b.standingType(buf.readUnsignedByte());
        b.orientation(buf.readUnsignedShort());
        b.returnToStart(buf.readBoolean());
        b.stopOnInteract(buf.readBoolean());
        b.factionId(buf.readUnsignedByte());
        b.interactSound(ByteBufUtils.readUTF8String(buf));
        b.hurtSound(ByteBufUtils.readUTF8String(buf));
        b.deathSound(ByteBufUtils.readUTF8String(buf));
        return b.build();
    }

    private static void writeArmor(ByteBuf buf, NpcArmorProfile a) {
        buf.writeInt(a.getMaxHealth());
        buf.writeShort(a.getHealthRegen());
        buf.writeShort(a.getCombatRegen());
        buf.writeInt(a.getRespawnSeconds());
        buf.writeByte(a.getRespawnMode());
        buf.writeByte(a.getDeathBodyMode());
        buf.writeBoolean(a.isInvulnerable());
        ByteBufUtils.writeUTF8String(buf, a.getArmorItemId());
        buf.writeByte(a.getArmorGrade());
        buf.writeDouble(a.getExtraRuptureResist());
    }

    private static NpcArmorProfile readArmor(ByteBuf buf) {
        return new NpcArmorProfile.Builder()
                .maxHealth(buf.readInt())
                .healthRegen(buf.readUnsignedShort())
                .combatRegen(buf.readUnsignedShort())
                .respawnSeconds(buf.readInt())
                .respawnMode(buf.readUnsignedByte())
                .deathBodyMode(buf.readUnsignedByte())
                .invulnerable(buf.readBoolean())
                .armorItemId(ByteBufUtils.readUTF8String(buf))
                .armorGrade(buf.readUnsignedByte())
                .extraRuptureResist(buf.readDouble())
                .build();
    }

    private static void writeVisualGear(ByteBuf buf, NpcVisualGear g) {
        ByteBufUtils.writeUTF8String(buf, g.getOverlayTexture());
        buf.writeInt(g.getTintColor());
        buf.writeFloat(g.getHeadScale());
        buf.writeFloat(g.getBodyScale());
        buf.writeFloat(g.getArmScale());
        ByteBufUtils.writeUTF8String(buf, g.getArmorModelId());
        ByteBufUtils.writeUTF8String(buf, g.getRightHandModelId());
        ByteBufUtils.writeUTF8String(buf, g.getLeftHandModelId());
        ByteBufUtils.writeUTF8String(buf, g.getBackModelId());
    }

    private static NpcVisualGear readVisualGear(ByteBuf buf) {
        return new NpcVisualGear.Builder()
                .overlayTexture(ByteBufUtils.readUTF8String(buf))
                .tintColor(buf.readInt())
                .headScale(buf.readFloat())
                .bodyScale(buf.readFloat())
                .armScale(buf.readFloat())
                .armorModelId(ByteBufUtils.readUTF8String(buf))
                .rightHandModelId(ByteBufUtils.readUTF8String(buf))
                .leftHandModelId(ByteBufUtils.readUTF8String(buf))
                .backModelId(ByteBufUtils.readUTF8String(buf))
                .build();
    }

    public static void writeVisibility(ByteBuf buf, NpcVisibilityRule v) {
        if (v == null) {
            v = NpcVisibilityRule.ALWAYS;
        }
        ByteBufUtils.writeUTF8String(buf, v.getRequiredFlag());
        ByteBufUtils.writeUTF8String(buf, v.getForbiddenFlag());
        buf.writeByte(v.getTimeWindow());
    }

    public static NpcVisibilityRule readVisibility(ByteBuf buf) {
        return new NpcVisibilityRule(
                ByteBufUtils.readUTF8String(buf),
                ByteBufUtils.readUTF8String(buf),
                buf.readUnsignedByte());
    }

    public static void writePreset(ByteBuf buf, NpcPreset preset) {
        ByteBufUtils.writeUTF8String(buf, preset.getId());
        ByteBufUtils.writeUTF8String(buf, preset.getLabel());
        writeStudioData(buf, preset.getTemplate());
    }

    public static NpcPreset readPreset(ByteBuf buf) {
        String id = ByteBufUtils.readUTF8String(buf);
        String label = ByteBufUtils.readUTF8String(buf);
        NpcStudioData tpl = readStudioData(buf);
        return new NpcPreset(id, label, tpl);
    }

    // --- NBT ---

    public static NBTTagCompound armorToNbt(NpcArmorProfile ap) {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("maxHealth", ap.getMaxHealth());
        t.setInteger("healthRegen", ap.getHealthRegen());
        t.setInteger("combatRegen", ap.getCombatRegen());
        t.setInteger("respawnSeconds", ap.getRespawnSeconds());
        t.setInteger("respawnMode", ap.getRespawnMode());
        t.setInteger("deathBodyMode", ap.getDeathBodyMode());
        t.setBoolean("invulnerable", ap.isInvulnerable());
        t.setString("armorItemId", ap.getArmorItemId());
        t.setInteger("armorGrade", ap.getArmorGrade());
        t.setDouble("extraRuptureResist", ap.getExtraRuptureResist());
        return t;
    }

    public static NpcArmorProfile armorFromNbt(NBTTagCompound t) {
        return new NpcArmorProfile.Builder()
                .maxHealth(t.hasKey("maxHealth") ? t.getInteger("maxHealth") : NpcArmorProfile.DEFAULT_HEALTH)
                .healthRegen(t.getInteger("healthRegen"))
                .combatRegen(t.getInteger("combatRegen"))
                .respawnSeconds(t.hasKey("respawnSeconds") ? t.getInteger("respawnSeconds") : NpcArmorProfile.DEFAULT_RESPAWN_SECONDS)
                .respawnMode(t.getInteger("respawnMode"))
                .deathBodyMode(t.getInteger("deathBodyMode"))
                .invulnerable(t.getBoolean("invulnerable"))
                .armorItemId(t.getString("armorItemId"))
                .armorGrade(t.getInteger("armorGrade"))
                .extraRuptureResist(t.getDouble("extraRuptureResist"))
                .build();
    }

    public static NBTTagCompound visualGearToNbt(NpcVisualGear g) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("overlay", g.getOverlayTexture());
        t.setInteger("tint", g.getTintColor());
        t.setFloat("headScale", g.getHeadScale());
        t.setFloat("bodyScale", g.getBodyScale());
        t.setFloat("armScale", g.getArmScale());
        t.setString("armorModel", g.getArmorModelId());
        t.setString("rightHandModel", g.getRightHandModelId());
        t.setString("leftHandModel", g.getLeftHandModelId());
        t.setString("backModel", g.getBackModelId());
        return t;
    }

    public static NpcVisualGear visualGearFromNbt(NBTTagCompound t) {
        return new NpcVisualGear.Builder()
                .overlayTexture(t.getString("overlay"))
                .tintColor(t.hasKey("tint") ? t.getInteger("tint") : NpcVisualGear.DEFAULT_TINT)
                .headScale(t.hasKey("headScale") ? t.getFloat("headScale") : 1.0F)
                .bodyScale(t.hasKey("bodyScale") ? t.getFloat("bodyScale") : 1.0F)
                .armScale(t.hasKey("armScale") ? t.getFloat("armScale") : 1.0F)
                .armorModelId(t.getString("armorModel"))
                .rightHandModelId(t.getString("rightHandModel"))
                .leftHandModelId(t.getString("leftHandModel"))
                .backModelId(t.getString("backModel"))
                .build();
    }

    public static NBTTagCompound visibilityToNbt(NpcVisibilityRule v) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("reqFlag", v.getRequiredFlag());
        t.setString("forbFlag", v.getForbiddenFlag());
        t.setInteger("time", v.getTimeWindow());
        return t;
    }

    public static NpcVisibilityRule visibilityFromNbt(NBTTagCompound t) {
        return new NpcVisibilityRule(
                t.getString("reqFlag"),
                t.getString("forbFlag"),
                t.getInteger("time"));
    }

    public static NBTTagCompound presetToNbt(NpcPreset preset) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("id", preset.getId());
        t.setString("label", preset.getLabel());
        NpcStudioData d = preset.getTemplate();
        t.setString("name", d.getName());
        t.setString("title", d.getTitle());
        t.setInteger("showName", d.getShowName());
        t.setInteger("modelKind", d.getModelKind());
        t.setInteger("skinMode", d.getSkinMode());
        t.setString("skinValue", d.getSkinValue());
        t.setInteger("scale", d.getScale());
        t.setInteger("visible", d.getVisible());
        t.setBoolean("hasHitbox", d.isHasHitbox());
        t.setInteger("pose", d.getPose());
        t.setTag("armor", armorToNbt(d.getArmor()));
        t.setTag("visual", visualGearToNbt(d.getVisualGear()));
        t.setTag("visibility", visibilityToNbt(d.getVisibility()));
        t.setString("role", d.getRole().getId());
        t.setString("profileId", d.getProfileId());
        t.setString("roleLabel", d.getRoleLabel());
        t.setString("dialogId", d.getDialogId());
        t.setBoolean("hasProfile", d.isHasProfile());
        t.setInteger("standing", d.getStandingType());
        t.setInteger("orientation", d.getOrientation());
        t.setBoolean("returnToStart", d.isReturnToStart());
        t.setBoolean("stopOnInteract", d.isStopOnInteract());
        t.setInteger("factionId", d.getFactionId());
        t.setString("sndInteract", d.getInteractSound());
        t.setString("sndHurt", d.getHurtSound());
        t.setString("sndDeath", d.getDeathSound());
        return t;
    }

    public static NpcPreset presetFromNbt(NBTTagCompound t) {
        NpcStudioData.Builder b = new NpcStudioData.Builder()
                .name(t.getString("name"))
                .title(t.getString("title"))
                .showName(t.getInteger("showName"))
                .modelKind(t.getInteger("modelKind"))
                .skinMode(t.getInteger("skinMode"))
                .skinValue(t.getString("skinValue"))
                .scale(t.hasKey("scale") ? t.getInteger("scale") : NpcStudioData.DEFAULT_SCALE)
                .visible(t.getInteger("visible"))
                .hasHitbox(!t.hasKey("hasHitbox") || t.getBoolean("hasHitbox"))
                .pose(t.getInteger("pose"))
                .armor(t.hasKey("armor") ? armorFromNbt(t.getCompoundTag("armor")) : NpcArmorProfile.DEFAULT)
                .visualGear(t.hasKey("visual") ? visualGearFromNbt(t.getCompoundTag("visual")) : NpcVisualGear.DEFAULT)
                .visibility(t.hasKey("visibility") ? visibilityFromNbt(t.getCompoundTag("visibility")) : NpcVisibilityRule.ALWAYS)
                .role(NpcRole.fromId(t.getString("role")))
                .profileId(t.getString("profileId"))
                .roleLabel(t.getString("roleLabel"))
                .dialogId(t.getString("dialogId"))
                .hasProfile(t.getBoolean("hasProfile"))
                .standingType(t.getInteger("standing"))
                .orientation(t.getInteger("orientation"))
                .returnToStart(!t.hasKey("returnToStart") || t.getBoolean("returnToStart"))
                .stopOnInteract(!t.hasKey("stopOnInteract") || t.getBoolean("stopOnInteract"))
                .factionId(t.getInteger("factionId"))
                .interactSound(t.getString("sndInteract"))
                .hurtSound(t.getString("sndHurt"))
                .deathSound(t.getString("sndDeath"));
        return new NpcPreset(t.getString("id"), t.getString("label"), b.build());
    }
}
