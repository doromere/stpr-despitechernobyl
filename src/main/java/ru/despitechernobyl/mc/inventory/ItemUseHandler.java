package ru.despitechernobyl.mc.inventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ItemUse;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketItemUse;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.radiation.RadiationDamageHandler;
import ru.despitechernobyl.mc.radiation.RadiationSync;

/**
 * Применение предметов из сетки (антирад) на сервере: запрос клиента запускает таймер, по его окончанию предмет
 * расходуется и действует эффект. Урон, смерть и выход из игры прерывают применение (предмет при этом не тратится).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ItemUseHandler {

    private static final double TICK_SECONDS = 1.0 / 20.0;
    private static final Map<UUID, ItemUse> ACTIVE = new HashMap<>();

    private ItemUseHandler() {
    }

    /** Запрос клиента «применить предмет из клетки». Тихо игнорируется, если применять нечего или уже идёт другое применение. */
    public static void start(EntityPlayerMP player, PlayerInventory inv, int cellX, int cellY) {
        if (ACTIVE.containsKey(player.getUniqueID()) || player.isDead || player.getHealth() <= 0.0F) {
            return;
        }
        PlacedItem placed = inv.getGrid().itemAt(cellX, cellY);
        RadiationState radiation = PlayerRadiation.of(player);
        if (placed == null || radiation == null || !ItemUse.canStart(placed.getSpec(), radiation)) {
            return;
        }
        ACTIVE.put(player.getUniqueID(), new ItemUse(placed.getSpec()));
        ModNetwork.CHANNEL.sendTo(new PacketItemUse(placed.getSpec().getId(), (float) placed.getSpec().getUseSeconds()), player);
    }

    public static boolean isUsing(EntityPlayerMP player) {
        return ACTIVE.containsKey(player.getUniqueID());
    }

    /** Прервать применение, предмет остаётся. */
    public static void cancel(EntityPlayerMP player) {
        if (ACTIVE.remove(player.getUniqueID()) != null) {
            ModNetwork.CHANNEL.sendTo(new PacketItemUse("", 0.0F), player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        ItemUse use = ACTIVE.get(player.getUniqueID());
        if (use == null || !use.advance(TICK_SECONDS)) {
            return;
        }
        ACTIVE.remove(player.getUniqueID());
        ModNetwork.CHANNEL.sendTo(new PacketItemUse("", 0.0F), player);
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        RadiationState radiation = PlayerRadiation.of(player);
        if (inv == null || radiation == null || !inv.consumeOne(use.getSpec().getId())) {
            return; // пока шло применение, предмет убрали из сетки
        }
        ItemUse.applyEffect(use.getSpec(), radiation);
        ModNetwork.syncInventory(player);
        RadiationSync.send(player);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        // урон от самой радиации не должен срывать применение антирада (им как раз лечатся от неё)
        if (event.getSource() == RadiationDamageHandler.SOURCE) {
            return;
        }
        if (event.getEntityLiving() instanceof EntityPlayerMP && event.getAmount() > 0.0F) {
            cancel((EntityPlayerMP) event.getEntityLiving());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) {
            ACTIVE.remove(((EntityPlayerMP) event.getEntityLiving()).getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.player.getUniqueID());
    }
}
