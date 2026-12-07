package ru.despitechernobyl.mc.scene;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.core.scene.SceneMode;
import ru.despitechernobyl.core.scene.SceneShot;
import ru.despitechernobyl.core.scene.SceneShotType;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketScenePlay;
import ru.despitechernobyl.mc.npc.NpcTradeService;
import ru.despitechernobyl.mc.npc.NpcTraderWorldData;

/**
 * Серверное управление скриптовыми сценами (мини-катсценами):
 * - запускает сцену индивидуально для конкретного игрока (безопасно для мультиплеера);
 * - обеспечивает полную неуязвимость игрока на время сцены с защитным таймером;
 * - по окончании сцены возвращает диалог, если сцена запускалась из ветки диалога.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class SceneServerService {

    private static final class ActiveScene {
        final String sceneId;
        final long expiresAtMs;
        final int dialogNpcEntityId;
        final String returnNodeId;
        final SceneMode mode;

        ActiveScene(String sceneId, long expiresAtMs, int dialogNpcEntityId, String returnNodeId, SceneMode mode) {
            this.sceneId = sceneId;
            this.expiresAtMs = expiresAtMs;
            this.dialogNpcEntityId = dialogNpcEntityId;
            this.returnNodeId = returnNodeId == null ? "" : returnNodeId;
            this.mode = mode;
        }
    }

    private static final Map<UUID, ActiveScene> ACTIVE = new ConcurrentHashMap<>();

    private SceneServerService() {
    }

    public static boolean isInScene(EntityPlayerMP player) {
        if (player == null) {
            return false;
        }
        ActiveScene act = ACTIVE.get(player.getUniqueID());
        if (act == null) {
            return false;
        }
        if (System.currentTimeMillis() > act.expiresAtMs) {
            ACTIVE.remove(player.getUniqueID());
            return false;
        }
        return true;
    }

    /**
     * Запускает сцену из текущего каталога для одного игрока.
     *
     * @return {@code true}, если сцена найдена и содержит хотя бы 1 кадр.
     */
    public static boolean startScene(EntityPlayerMP player, String sceneId, int dialogNpcEntityId, String returnNodeId) {
        if (player == null || sceneId == null || sceneId.trim().isEmpty()) {
            return false;
        }
        SceneDefinition scene = QuestCatalog.current().scene(sceneId.trim());
        return startSceneDefinition(player, scene, dialogNpcEntityId, returnNodeId);
    }

    public static boolean startSceneDefinition(EntityPlayerMP player, SceneDefinition scene,
                                               int dialogNpcEntityId, String returnNodeId) {
        if (player == null || scene == null || scene.getShots().isEmpty()) {
            return false;
        }
        int[] resolvedNpcIds = resolveShotNpcEntities(player, scene.getShots());
        long durationMs = Math.max(1500L, (long) Math.ceil(scene.totalDurationSeconds() * 1000.0)) + 5000L;
        ACTIVE.put(player.getUniqueID(), new ActiveScene(
                scene.getId(), System.currentTimeMillis() + durationMs,
                dialogNpcEntityId, returnNodeId, scene.getMode()));
        ModNetwork.CHANNEL.sendTo(new PacketScenePlay(scene, dialogNpcEntityId, returnNodeId, resolvedNpcIds), player);
        return true;
    }

    public static void onClientFinished(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        ActiveScene act = ACTIVE.remove(player.getUniqueID());
        if (act == null) {
            return;
        }
        // Если полноэкранная сцена запускалась из диалога и нужно вернуться в узел диалога — открываем его
        if (act.mode == SceneMode.FULLSCREEN && act.dialogNpcEntityId > 0
                && !act.returnNodeId.isEmpty() && !"close".equals(act.returnNodeId)) {
            Entity npc = player.world.getEntityByID(act.dialogNpcEntityId);
            if (NpcTradeService.isCustomNpcEntity(npc) && !npc.isDead) {
                NpcTradeService.openDialogAtNode(player, npc, act.returnNodeId);
            }
        }
    }

    private static int[] resolveShotNpcEntities(EntityPlayerMP player, List<SceneShot> shots) {
        int[] ids = new int[shots.size()];
        NpcTraderWorldData worldData = NpcTraderWorldData.get(player.world);
        for (int i = 0; i < shots.size(); i++) {
            ids[i] = -1;
            SceneShot sh = shots.get(i);
            if (sh.getType() != SceneShotType.LOOK_AT_NPC || sh.getTargetNpcId().isEmpty()) {
                continue;
            }
            String wanted = sh.getTargetNpcId().trim();
            Entity best = null;
            double bestDistSq = Double.MAX_VALUE;
            for (Entity e : player.world.loadedEntityList) {
                if (!NpcTradeService.isCustomNpcEntity(e) || e.isDead) {
                    continue;
                }
                boolean match = wanted.equalsIgnoreCase(e.getName());
                if (!match) {
                    NpcTraderWorldData.Entry entry = worldData.getEntry(e.getUniqueID());
                    if (entry != null) {
                        if (wanted.equalsIgnoreCase(entry.getProfileId())) {
                            match = true;
                        } else {
                            TraderProfile prof = entry.resolveProfile();
                            if (prof != null && (wanted.equalsIgnoreCase(prof.getId())
                                    || wanted.equalsIgnoreCase(prof.getDisplayName()))) {
                                match = true;
                            }
                        }
                    }
                }
                if (match) {
                    double d2 = player.getDistanceSq(e);
                    if (d2 < bestDistSq) {
                        bestDistSq = d2;
                        best = e;
                    }
                }
            }
            if (best != null) {
                ids[i] = best.getEntityId();
            }
        }
        return ids;
    }

    /** Игрок полностью неуязвим во время скриптовой сцены. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerAttacked(LivingAttackEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP && isInScene((EntityPlayerMP) event.getEntityLiving())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP && isInScene((EntityPlayerMP) event.getEntityLiving())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player != null) {
            ACTIVE.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onPlayerDimChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player != null) {
            ACTIVE.remove(event.player.getUniqueID());
        }
    }
}
