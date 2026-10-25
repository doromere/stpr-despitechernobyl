package ru.despitechernobyl.mc.inventory;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketPickupFeed;
import ru.despitechernobyl.mc.sound.ModSounds;

/** Подключает инвентарь-сетку к игрокам: создание, перенос при респавне, отправка клиенту. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class InventoryEvents {

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_inventory");

    private static final java.util.Map<java.util.UUID, Integer> NO_SPACE_TICK = new java.util.HashMap<>();

    private InventoryEvents() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerInventoryHolder());
        }
    }

    /**
     * Новый объект игрока (смерть, возврат из Края): переносим инвентарь.
     * При смерти к этому моменту {@link DeathHandler} уже убрал расходуемое, переносится только личное и надетое.
     */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        PlayerInventoryHolder from = PlayerInventoryHolder.holder(event.getOriginal());
        PlayerInventoryHolder to = PlayerInventoryHolder.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setInventory(InventoryCodec.decode(InventoryCodec.encode(from.getInventory()), ModItemCatalog.get()).getInventory());
        }
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        NO_SPACE_TICK.remove(event.player.getUniqueID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerLoggedInEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerRespawnEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerChangedDimensionEvent event) {
        sync(event.player);
    }

    /**
     * Предметы мода, описанные в items.json, подбираются сразу в сетку (а не в обычный инвентарь Minecraft).
     * Не поместилось: предмет остаётся лежать на земле. Остальные предметы подбираются как раньше.
     */
    @SubscribeEvent
    public static void onPickup(EntityItemPickupEvent event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        EntityItem entity = event.getItem();
        ItemStack stack = entity.getItem();
        if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return;
        }
        String id = stack.getItem().getRegistryName().toString();
        if (!ModItemCatalog.get().contains(id)) {
            return;
        }
        event.setCanceled(true); // дальше подбираем сами
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null || entity.cannotPickup()) {
            return;
        }
        int count = stack.getCount();
        int left = inv.getGrid().add(ModItemCatalog.get().get(id), count, ItemCondition.readState(stack));
        int added = count - left;
        if (added <= 0) {
            // предмет лежит рядом и подбирается каждый тик: сообщение «Нет места» не чаще раза в секунду
            Integer last = NO_SPACE_TICK.get(player.getUniqueID());
            if (last == null || player.ticksExisted - last >= 20 || player.ticksExisted < last) {
                NO_SPACE_TICK.put(player.getUniqueID(), player.ticksExisted);
                ModNetwork.CHANNEL.sendTo(new PacketPickupFeed("", 0), player);
            }
            return;
        }
        ModNetwork.CHANNEL.sendTo(new PacketPickupFeed(id, added), player);
        stack.shrink(added);
        player.onItemPickup(entity, added);
        player.world.playSound(null, player.posX, player.posY, player.posZ, ModSounds.ITEM_PICKUP,
                SoundCategory.PLAYERS, 0.6F, 0.92F + player.getRNG().nextFloat() * 0.16F);
        if (stack.isEmpty()) {
            entity.setDead();
        }
        ModNetwork.syncInventory(player);
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ModNetwork.syncInventory((EntityPlayerMP) player);
        }
    }
}
