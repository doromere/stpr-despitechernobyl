package ru.despitechernobyl.mc.container;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketContainerClosed;
import ru.despitechernobyl.mc.network.PacketContainerOpen;
import ru.despitechernobyl.mc.network.PacketContainerSync;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Кто сейчас какой контейнер держит открытым. Сервер запоминает это, чтобы проверять каждое действие клиента:
 * контейнер должен быть тем же, в том же мире и не дальше 8 блоков. Если игрок отошёл, умер или вышел, окно закрывается.
 * Несколько игроков могут открыть один контейнер: после каждого изменения все получают новое содержимое.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ContainerSessions {

    /** Дальше этого расстояния (в блоках) от контейнера окно закрывается. */
    public static final double MAX_DISTANCE = 8.0;
    private static final int CHECK_PERIOD_TICKS = 10;

    private static final class Session {
        final int dimension;
        final BlockPos pos;

        Session(int dimension, BlockPos pos) {
            this.dimension = dimension;
            this.pos = pos;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private ContainerSessions() {
    }

    /** Игрок открыл контейнер: запоминаем и присылаем окну содержимое. */
    public static void open(EntityPlayerMP player, TileEntityLootContainer tile) {
        SESSIONS.put(player.getUniqueID(), new Session(player.dimension, tile.getPos()));
        ModNetwork.CHANNEL.sendTo(new PacketContainerOpen(tile.getPos(), tile.getNameKey(), tile.getGrid().getWidth(), tile.getGrid().getHeight(), GridCodec.encode(tile.getGrid())), player);
    }

    /** Окно закрыто (по просьбе клиента или просто забываем). */
    public static void close(EntityPlayerMP player) {
        SESSIONS.remove(player.getUniqueID());
    }

    public static boolean hasOpen(EntityPlayerMP player) {
        return SESSIONS.containsKey(player.getUniqueID());
    }

    /**
     * Контейнер, который игрок сейчас открыл, или null. Проверяет мир, наличие блока и расстояние;
     * если что-то не так, окно закрывается и клиент об этом узнаёт.
     */
    public static TileEntityLootContainer tileFor(EntityPlayerMP player) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null) {
            return null;
        }
        TileEntity tile = player.dimension == session.dimension ? player.world.getTileEntity(session.pos) : null;
        boolean ok = tile instanceof TileEntityLootContainer && !player.isDead && player.getHealth() > 0.0F
                && player.getDistanceSqToCenter(session.pos) <= MAX_DISTANCE * MAX_DISTANCE;
        if (!ok) {
            SESSIONS.remove(player.getUniqueID());
            ModNetwork.CHANNEL.sendTo(new PacketContainerClosed(), player);
            return null;
        }
        return (TileEntityLootContainer) tile;
    }

    /** Присылает новое содержимое всем, кто держит этот контейнер открытым. */
    public static void syncAll(TileEntityLootContainer tile) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || tile.getWorld() == null) {
            return;
        }
        byte[] data = GridCodec.encode(tile.getGrid());
        int dimension = tile.getWorld().provider.getDimension();
        for (Map.Entry<UUID, Session> e : SESSIONS.entrySet()) {
            if (e.getValue().dimension == dimension && e.getValue().pos.equals(tile.getPos())) {
                EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(e.getKey());
                if (player != null) {
                    ModNetwork.CHANNEL.sendTo(new PacketContainerSync(data), player);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % CHECK_PERIOD_TICKS == 0 && SESSIONS.containsKey(player.getUniqueID())) {
            tileFor(player); // заодно закроет окно, если игрок ушёл
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) {
            SESSIONS.remove(((EntityPlayerMP) event.getEntityLiving()).getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.player.getUniqueID());
    }

    /** Для проверок: сколько окон открыто. */
    public static int openCount() {
        Iterator<UUID> it = SESSIONS.keySet().iterator();
        int n = 0;
        while (it.hasNext()) {
            it.next();
            n++;
        }
        return n;
    }
}
