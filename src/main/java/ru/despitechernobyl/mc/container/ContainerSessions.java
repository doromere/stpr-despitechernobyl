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
import ru.despitechernobyl.core.inventory.ContainerAction;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.init.ModBlocks;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketContainerClosed;
import ru.despitechernobyl.mc.network.PacketContainerOpen;
import ru.despitechernobyl.mc.network.PacketContainerSync;
import ru.despitechernobyl.mc.stash.PlayerStashHolder;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Кто сейчас какой контейнер (ящик с лутом или официальный личный схрон) держит открытым.
 * Сервер запоминает сессию и проверяет мир, блок и расстояние; при выходе/смерти/отходе окно закрывается.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ContainerSessions {

    /** Дальше этого расстояния (в блоках) от контейнера окно закрывается. */
    public static final double MAX_DISTANCE = 8.0;
    private static final int CHECK_PERIOD_TICKS = 10;

    private static final class Session {
        final int dimension;
        final BlockPos pos;
        final boolean stash;

        Session(int dimension, BlockPos pos, boolean stash) {
            this.dimension = dimension;
            this.pos = pos;
            this.stash = stash;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private ContainerSessions() {
    }

    /** Игрок открыл контейнер с лутом: запоминаем и присылаем окну содержимое. */
    public static void open(EntityPlayerMP player, TileEntityLootContainer tile) {
        SESSIONS.put(player.getUniqueID(), new Session(player.dimension, tile.getPos(), false));
        ModNetwork.CHANNEL.sendTo(new PacketContainerOpen(
                tile.getPos(), tile.getNameKey(),
                tile.getGrid().getWidth(), tile.getGrid().getHeight(),
                tile.getGrid().getMaxWeight(), GridCodec.encode(tile.getGrid())), player);
    }

    /** Игрок открыл официальный личный схрон на базе. */
    public static void openStash(EntityPlayerMP player, BlockPos pos, InventoryGrid stash) {
        SESSIONS.put(player.getUniqueID(), new Session(player.dimension, pos, true));
        ModNetwork.CHANNEL.sendTo(new PacketContainerOpen(
                pos, "container.despitechernobyl.official_stash",
                stash.getWidth(), stash.getHeight(),
                stash.getMaxWeight(), GridCodec.encode(stash)), player);
    }

    /** Окно закрыто (по просьбе клиента или просто забываем). */
    public static void close(EntityPlayerMP player) {
        SESSIONS.remove(player.getUniqueID());
    }

    public static boolean hasOpen(EntityPlayerMP player) {
        return SESSIONS.containsKey(player.getUniqueID());
    }

    /** Проверяет открытую сессию (ящик или схрон); если игрок отошёл или блок исчез — закрывает окно. */
    public static boolean validateOpen(EntityPlayerMP player) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null) {
            return false;
        }
        boolean baseOk = player.dimension == session.dimension
                && !player.isDead && player.getHealth() > 0.0F
                && player.getDistanceSqToCenter(session.pos) <= MAX_DISTANCE * MAX_DISTANCE;
        boolean targetOk = false;
        if (baseOk) {
            if (session.stash) {
                targetOk = player.world.getBlockState(session.pos).getBlock() == ModBlocks.OFFICIAL_STASH
                        && PlayerStashHolder.of(player) != null;
            } else {
                targetOk = player.world.getTileEntity(session.pos) instanceof TileEntityLootContainer;
            }
        }
        if (!targetOk) {
            SESSIONS.remove(player.getUniqueID());
            ModNetwork.CHANNEL.sendTo(new PacketContainerClosed(), player);
            return false;
        }
        return true;
    }

    /** Контейнер с лутом, который игрок сейчас открыл, или null (для схрона тоже вернёт null). */
    public static TileEntityLootContainer tileFor(EntityPlayerMP player) {
        if (!validateOpen(player)) {
            return null;
        }
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null || session.stash) {
            return null;
        }
        TileEntity tile = player.world.getTileEntity(session.pos);
        return tile instanceof TileEntityLootContainer ? (TileEntityLootContainer) tile : null;
    }

    /** Выполняет перенос предметов в открытом контейнере или личном схроне и синхронизирует обе сетки. */
    public static void handleAction(EntityPlayerMP player, ContainerAction action) {
        if (!validateOpen(player) || action == null) {
            return;
        }
        Session session = SESSIONS.get(player.getUniqueID());
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (session == null || inv == null) {
            return;
        }
        if (session.stash) {
            InventoryGrid stash = PlayerStashHolder.of(player);
            if (stash == null) {
                return;
            }
            action.applyTo(inv.getGrid(), stash);
            ModNetwork.syncInventory(player);
            ModNetwork.CHANNEL.sendTo(new PacketContainerSync(GridCodec.encode(stash)), player);
            return;
        }
        TileEntity tile = player.world.getTileEntity(session.pos);
        if (!(tile instanceof TileEntityLootContainer)) {
            return;
        }
        TileEntityLootContainer crate = (TileEntityLootContainer) tile;
        if (action.applyTo(inv.getGrid(), crate.getGrid())) {
            crate.markDirty();
        }
        ModNetwork.syncInventory(player);
        syncAll(crate);
    }

    /** Присылает новое содержимое всем, кто держит этот ящик с лутом открытым. */
    public static void syncAll(TileEntityLootContainer tile) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || tile.getWorld() == null) {
            return;
        }
        byte[] data = GridCodec.encode(tile.getGrid());
        int dimension = tile.getWorld().provider.getDimension();
        for (Map.Entry<UUID, Session> e : SESSIONS.entrySet()) {
            Session s = e.getValue();
            if (!s.stash && s.dimension == dimension && s.pos.equals(tile.getPos())) {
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
            validateOpen(player);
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
