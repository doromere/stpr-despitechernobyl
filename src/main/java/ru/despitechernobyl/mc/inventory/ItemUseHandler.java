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
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemUse;
import ru.despitechernobyl.core.inventory.PlayerNeeds;
import ru.despitechernobyl.core.inventory.UseProfile;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketItemUse;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.radiation.RadiationDamageHandler;
import ru.despitechernobyl.mc.radiation.RadiationSync;
import ru.despitechernobyl.mc.psi.PlayerPsi;
import ru.despitechernobyl.mc.psi.PsiDamageHandler;
import ru.despitechernobyl.mc.psi.PsiSync;
import ru.despitechernobyl.mc.thermal.PlayerThermal;
import ru.despitechernobyl.mc.thermal.ThermalDamageHandler;
import ru.despitechernobyl.mc.thermal.ThermalSync;
import ru.despitechernobyl.mc.toxic.PlayerToxic;
import ru.despitechernobyl.mc.toxic.ToxicDamageHandler;
import ru.despitechernobyl.mc.toxic.ToxicSync;

/**
 * Применение предметов из сетки (антирад) на сервере: запрос клиента запускает таймер, по его окончанию предмет
 * расходуется и действует эффект. Урон, смерть и выход из игры прерывают применение (предмет при этом не тратится).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ItemUseHandler {

    private static final double TICK_SECONDS = 1.0 / 20.0;
    private static final Map<UUID, ItemUse> ACTIVE = new HashMap<>();
    private static boolean ITEM_HEALING; // сервер однопоточный: пока true, идёт лечение нашим предметом

    /** Идёт ли сейчас лечение нашим предметом (бинт, аптечка), а не естественное восстановление. */
    public static boolean isItemHealing() {
        return ITEM_HEALING;
    }

    private ItemUseHandler() {
    }

    /** Самочувствие игрока сейчас: доза, здоровье, сытость (по ним решаем, нужен ли предмет). */
    public static PlayerNeeds needsOf(EntityPlayerMP player) {
        RadiationState radiation = PlayerRadiation.of(player);
        RadiationState toxic = PlayerToxic.of(player);
        RadiationState psi = PlayerPsi.of(player);
        RadiationState thermal = PlayerThermal.of(player);
        ru.despitechernobyl.core.bleeding.BleedingState bleeding = ru.despitechernobyl.mc.bleeding.PlayerBleeding.of(player);
        return new PlayerNeeds(radiation == null ? 0.0 : radiation.getDose(), toxic == null ? 0.0 : toxic.getDose(),
                psi == null ? 0.0 : psi.getDose(), thermal == null ? 0.0 : thermal.getDose(),
                bleeding == null ? 0.0 : bleeding.getLevel(),
                player.getHealth(), player.getMaxHealth(), player.getFoodStats().getFoodLevel());
    }

    /** Начать применение предмета {@code spec} (он должен лежать в рюкзаке). Тихо игнорируется, если нечего лечить или уже идёт другое применение. */
    public static boolean startFor(EntityPlayerMP player, ItemSpec spec) {
        if (ACTIVE.containsKey(player.getUniqueID()) || player.isDead || player.getHealth() <= 0.0F) {
            return false;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null || inv.getGrid().totalCount(spec.getId()) < 1 || !ItemUse.canStart(spec, needsOf(player))) {
            return false;
        }
        ACTIVE.put(player.getUniqueID(), new ItemUse(spec));
        ModNetwork.CHANNEL.sendTo(new PacketItemUse(spec.getId(), (float) spec.getUseSeconds()), player);
        return true;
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
        UseProfile profile = use.getSpec().getUse();
        if (profile.getRadiationCure() > 0.0) {
            ItemUse.applyEffect(use.getSpec(), radiation);
        }
        RadiationState toxic = PlayerToxic.of(player);
        if (profile.getToxicCure() > 0.0 && toxic != null) {
            ItemUse.applyToxicEffect(use.getSpec(), toxic);
        }
        RadiationState psi = PlayerPsi.of(player);
        if (profile.getPsiCure() > 0.0 && psi != null) {
            ItemUse.applyPsiEffect(use.getSpec(), psi);
        }
        RadiationState thermal = PlayerThermal.of(player);
        if (profile.getThermalCure() > 0.0 && thermal != null) {
            ItemUse.applyThermalEffect(use.getSpec(), thermal);
        }
        ru.despitechernobyl.core.bleeding.BleedingState bleeding = ru.despitechernobyl.mc.bleeding.PlayerBleeding.of(player);
        if (profile.getBleedCure() > 0.0 && bleeding != null) {
            ItemUse.applyBleedingEffect(use.getSpec(), bleeding);
        }
        if (profile.getHeal() > 0.0) {
            ITEM_HEALING = true;
            try {
                player.heal((float) profile.getHeal()); // при смертельной дозе восстановление не работает (RadiationDamageHandler)
            } finally {
                ITEM_HEALING = false;
            }
        }
        if (profile.getFoodHunger() > 0.0) {
            player.getFoodStats().addStats((int) Math.round(profile.getFoodHunger()), (float) profile.getFoodSaturation());
        }
        ModNetwork.syncInventory(player);
        RadiationSync.send(player);
        ToxicSync.send(player);
        PsiSync.send(player);
        ThermalSync.send(player);
        ru.despitechernobyl.mc.bleeding.BleedingSync.send(player);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        // урон от самой радиации и кровотечения не должен срывать применение антирада или бинта
        if (event.getSource() == RadiationDamageHandler.SOURCE || event.getSource() == ToxicDamageHandler.SOURCE
                || event.getSource() == PsiDamageHandler.SOURCE || event.getSource() == ThermalDamageHandler.SOURCE
                || event.getSource() == ru.despitechernobyl.mc.bleeding.BleedingHandler.SOURCE) {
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
