package ru.despitechernobyl.mc.quest;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.quest.QuestCodec;

/**
 * Подключает состояние квестов к игроку и обрабатывает вход, клонирование, тики, убийства и смерть.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class QuestEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_quests");

    private QuestEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerQuestHolder());
        }
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        PlayerQuestHolder from = PlayerQuestHolder.holder(event.getOriginal());
        PlayerQuestHolder to = PlayerQuestHolder.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setData(QuestCodec.decode(QuestCodec.encode(from.getData())));
        }
    }

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        if (!event.getWorld().isRemote && event.getWorld().provider.getDimension() == 0) {
            QuestService.installWorldCatalog(event.getWorld());
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP mp = (EntityPlayerMP) event.player;
            QuestService.syncCatalogToClient(mp, false, "");
            QuestService.syncToClient(mp);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            QuestService.syncToClient((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            QuestService.syncToClient((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) event.player;
        if (!mp.world.isRemote && (mp.ticksExisted % 20 == 0)) {
            QuestService.onSecondTick(mp);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled() || event.getEntity().world.isRemote) {
            return;
        }
        if (event.getEntityLiving() instanceof EntityPlayerMP) {
            QuestService.onPlayerDeath((EntityPlayerMP) event.getEntityLiving());
            return;
        }
        Entity attacker = event.getSource() != null ? event.getSource().getTrueSource() : null;
        if (attacker instanceof EntityPlayerMP) {
            ResourceLocation key = EntityList.getKey(event.getEntity());
            if (key != null) {
                QuestService.onEntityKilled((EntityPlayerMP) attacker, key.toString());
            }
        }
    }
}
