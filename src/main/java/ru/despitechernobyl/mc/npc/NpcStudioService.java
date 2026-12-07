package ru.despitechernobyl.mc.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.despitechernobyl.core.npc.NpcPreset;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.DialogTree;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcStudioAction;
import ru.despitechernobyl.mc.network.PacketNpcStudioOpen;
import ru.despitechernobyl.mc.network.PacketNpcVisibilitySync;
import ru.despitechernobyl.mc.quest.QuestService;

/**
 * Серверная служба Студии NPC v2:
 * открывает студию, сохраняет настройки (включая смерть/респавн, 3D-слоты, видимость),
 * управляет пресетами мира, инструментами маппера и синхронизацией видимости.
 */
public final class NpcStudioService {

    private NpcStudioService() {
    }

    public static boolean canEdit(EntityPlayerMP player) {
        return player != null && player.canUseCommand(2, "");
    }

    public static void syncVisibilityToPlayer(EntityPlayerMP player) {
        if (player == null || player.world == null) {
            return;
        }
        NpcTraderWorldData data = NpcTraderWorldData.get(player.world);
        ModNetwork.CHANNEL.sendTo(new PacketNpcVisibilitySync(data.collectVisibilityRules()), player);
    }

    public static void syncVisibilityToAll(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        MinecraftServer server = world.getMinecraftServer();
        if (server == null) {
            return;
        }
        NpcTraderWorldData data = NpcTraderWorldData.get(world);
        ModNetwork.CHANNEL.sendToAll(new PacketNpcVisibilitySync(data.collectVisibilityRules()));
    }

    public static void openStudio(EntityPlayerMP player, Entity npc) {
        openStudio(player, npc, "", false);
    }

    public static void openStudio(EntityPlayerMP player, Entity npc, String notice, boolean noticeError) {
        if (!canEdit(player) || !NpcTradeService.isCustomNpcEntity(npc) || npc.isDead) {
            return;
        }
        CustomNpcReflect.sanitizeNpc(npc);
        NpcTraderWorldData worldData = NpcTraderWorldData.get(player.world);
        NpcTraderWorldData.Entry entry = worldData.getEntry(npc.getUniqueID());
        NpcStudioData data = CustomNpcReflect.readStudioData(npc, entry);
        float hp = npc instanceof EntityLivingBase ? ((EntityLivingBase) npc).getHealth() : data.getArmor().getMaxHealth();

        List<String> profiles = new ArrayList<>();
        for (TraderProfile p : TraderCatalog.current().all()) {
            profiles.add(p.getId());
        }
        List<String> dialogs = new ArrayList<>();
        for (DialogTree d : QuestCatalog.current().allDialogs()) {
            dialogs.add(d.getId());
        }
        List<NpcPreset> presets = worldData.listPresets();
        ModNetwork.CHANNEL.sendTo(
                new PacketNpcStudioOpen(npc.getEntityId(), data, hp, profiles, dialogs, presets, notice, noticeError),
                player);
    }

    public static void handleAction(EntityPlayerMP player, PacketNpcStudioAction msg) {
        if (!canEdit(player)) {
            return;
        }
        Entity npc = player.world.getEntityByID(msg.getEntityId());
        if (!NpcTradeService.isCustomNpcEntity(npc) || npc.isDead) {
            return;
        }
        switch (msg.getAction()) {
            case PacketNpcStudioAction.ACTION_REQUEST_OPEN:
                openStudio(player, npc);
                return;
            case PacketNpcStudioAction.ACTION_SAVE: {
                if (msg.getData() == null) {
                    return;
                }
                applyAndSave(player, npc, msg.getData());
                openStudio(player, npc, "Настройки NPC сохранены", false);
                return;
            }
            case PacketNpcStudioAction.ACTION_OPEN_TRADE_ADMIN: {
                if (msg.getData() != null) {
                    applyAndSave(player, npc, msg.getData());
                }
                NpcTradeService.openAdmin(player, npc);
                return;
            }
            case PacketNpcStudioAction.ACTION_OPEN_QUEST_EDITOR: {
                String dialogId = "";
                if (msg.getData() != null) {
                    applyAndSave(player, npc, msg.getData());
                    dialogId = msg.getData().getDialogId();
                } else {
                    NpcTraderWorldData.Entry entry = NpcTraderWorldData.get(player.world).getEntry(npc.getUniqueID());
                    if (entry != null && entry.resolveProfile() != null) {
                        dialogId = entry.resolveProfile().getDialogId();
                    }
                }
                QuestService.openEditorFor(player, dialogId);
                return;
            }
            case PacketNpcStudioAction.ACTION_DELETE_NPC: {
                NpcTraderWorldData.get(player.world).removeEntry(npc.getUniqueID());
                npc.setDead();
                syncVisibilityToAll(player.world);
                return;
            }
            case PacketNpcStudioAction.ACTION_SAVE_PRESET: {
                if (msg.getData() == null) {
                    return;
                }
                String label = msg.getTextArg() == null ? "" : msg.getTextArg().trim();
                if (label.isEmpty()) {
                    label = msg.getData().getName();
                }
                String id = NpcPreset.sanitizeId(label);
                NpcPreset preset = new NpcPreset(id, label, msg.getData());
                NpcTraderWorldData.get(player.world).savePreset(preset);
                openStudio(player, npc, "Пресет сохранён: " + preset.getLabel(), false);
                return;
            }
            case PacketNpcStudioAction.ACTION_DELETE_PRESET: {
                String id = msg.getTextArg();
                boolean ok = NpcTraderWorldData.get(player.world).deletePreset(id);
                openStudio(player, npc, ok ? "Пресет удалён" : "Пресет не найден", !ok);
                return;
            }
            case PacketNpcStudioAction.ACTION_MAPPER_SET_HOME: {
                if (msg.getData() != null) {
                    applyAndSave(player, npc, msg.getData());
                }
                BlockPos here = new BlockPos(npc.posX, npc.posY, npc.posZ);
                CustomNpcReflect.setHomePosition(npc, here);
                openStudio(player, npc, "Точка дома обновлена: " + here.getX() + ", " + here.getY() + ", " + here.getZ(), false);
                return;
            }
            case PacketNpcStudioAction.ACTION_MAPPER_PULL_HERE: {
                if (msg.getData() != null) {
                    applyAndSave(player, npc, msg.getData());
                }
                CustomNpcReflect.pullNpcToPlayer(npc, player);
                openStudio(player, npc, "NPC подтянут к вам и точка дома обновлена", false);
                return;
            }
            default:
                break;
        }
    }

    private static void applyAndSave(EntityPlayerMP player, Entity npc, NpcStudioData data) {
        CustomNpcReflect.applyStudioData(npc, data);
        NpcTraderWorldData worldData = NpcTraderWorldData.get(player.world);
        worldData.setArmorProfile(npc.getUniqueID(), data.getArmor());
        worldData.setVisualGear(npc.getUniqueID(), data.getVisualGear());
        worldData.setVisibilityRule(npc.getUniqueID(), data.getVisibility());

        if (data.isHasProfile() || !data.getDialogId().isEmpty() || !data.getProfileId().isEmpty()) {
            NpcTraderWorldData.Entry entry = worldData.getOrCreateEntry(npc.getUniqueID());
            TraderProfile existing = entry.resolveProfile();
            TraderProfile template = data.getProfileId().isEmpty() ? null : TraderCatalog.current().get(data.getProfileId());
            boolean switchedTemplate = template != null
                    && (existing == null || !template.getId().equals(entry.getProfileId()));

            TraderProfile base;
            if (switchedTemplate) {
                base = template;
            } else if (existing != null) {
                base = existing;
            } else {
                NpcRole role = data.getRole() != null ? data.getRole() : NpcRole.QUEST_GIVER;
                base = new TraderProfile.Builder("custom")
                        .role(role)
                        .displayName(data.getName())
                        .roleLabel(role.getDefaultLabel())
                        .greeting("Слушаю, сталкер.")
                        .build();
            }

            NpcRole finalRole = switchedTemplate ? base.getRole() : data.getRole();
            String finalRoleLabel = data.getRoleLabel().isEmpty()
                    ? (switchedTemplate ? base.getRoleLabel() : finalRole.getDefaultLabel())
                    : data.getRoleLabel();
            String finalDialogId = switchedTemplate && data.getDialogId().isEmpty()
                    ? base.getDialogId()
                    : data.getDialogId();

            TraderProfile updated = base.toBuilder()
                    .role(finalRole)
                    .displayName(data.getName())
                    .roleLabel(finalRoleLabel)
                    .dialogId(finalDialogId)
                    .build();
            worldData.setCustomProfile(npc.getUniqueID(), updated, player.world.getTotalWorldTime(), switchedTemplate);
        }
        syncVisibilityToAll(player.world);
    }
}
