package ru.despitechernobyl.mc.bleeding;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.bleeding.BleedingSettings;
import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuietDrain;
import ru.despitechernobyl.mc.psi.PsiDamageHandler;
import ru.despitechernobyl.mc.radiation.RadiationDamageHandler;
import ru.despitechernobyl.mc.thermal.ThermalDamageHandler;
import ru.despitechernobyl.mc.toxic.ToxicDamageHandler;

/**
 * Серверная логика кровотечения:
 * - физические удары (мобы, NPC, игроки, стрелы, падение, физические аномалии) с шансом вызывают/усиливают кровь;
 * - защита брони от кровотечения снижает шанс и силу раны, артефакты (например «Дикобраз») повышают шанс;
 * - раз в секунду: постепенное заживление по ступени и потеря здоровья пропорционально уровню кровотечения.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class BleedingHandler {

    /** Источник урона: броня не блокирует потерю крови, сообщение о смерти «истёк кровью». */
    public static final DamageSource SOURCE = new DamageSource("bleeding").setDamageBypassesArmor();

    private static final ResourceLocation KEY = new ResourceLocation(Reference.MOD_ID, "player_bleeding");
    private static final int PERIOD_TICKS = 20;
    private static final float QUIET_FLOOR = 0.5F;

    private BleedingHandler() {
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(KEY, new PlayerBleeding());
        }
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            return; // после смерти кровотечение сбрасывается в 0
        }
        BleedingState from = PlayerBleeding.of(event.getOriginal());
        PlayerBleeding to = PlayerBleeding.holder(event.getEntityPlayer());
        if (from != null && to != null) {
            to.setState(new BleedingState(from.getLevel()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPhysicalHit(LivingHurtEvent event) {
        if (!GameplayConfig.bleeding.enabled || event.isCanceled() || event.getAmount() <= 0.0F) {
            return;
        }
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        if (player.capabilities.disableDamage || player.isSpectator() || !isPhysicalSource(event.getSource())) {
            return;
        }
        BleedingState state = PlayerBleeding.of(player);
        if (state == null) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double armorProt = inv == null ? 0.0 : inv.bleedProtection();
        double artifactChance = inv == null ? 0.0 : inv.getLoadout().artifactBleedChance();
        BleedingSettings settings = PlayerBleeding.currentSettings();

        double chance = settings.computeHitChance(event.getAmount(), armorProt, artifactChance);
        if (chance > 0.0 && player.world.rand.nextDouble() < chance) {
            double add = settings.computeHitAmount(event.getAmount(), armorProt);
            if (state.add(add) > 0.0) {
                BleedingSync.send(player);
            }
        }
    }

    private static boolean isPhysicalSource(DamageSource src) {
        if (src == null) {
            return false;
        }
        if (src == SOURCE || src == RadiationDamageHandler.SOURCE || src == ToxicDamageHandler.SOURCE
                || src == PsiDamageHandler.SOURCE || src == ThermalDamageHandler.SOURCE) {
            return false;
        }
        if (src.isFireDamage() || src.isMagicDamage() || src == DamageSource.DROWN || src == DamageSource.STARVE
                || src == DamageSource.OUT_OF_WORLD || src == DamageSource.WITHER || src == DamageSource.IN_WALL) {
            return false;
        }
        String t = src.getDamageType();
        if ("anomaly_electra".equals(t) || "anomaly_fry".equals(t) || "anomaly_kissel".equals(t)
                || "emission".equals(t)) {
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % PERIOD_TICKS != 0 || player.isSpectator() || player.isDead || player.getHealth() <= 0.0F) {
            return;
        }
        BleedingState state = PlayerBleeding.of(player);
        if (state == null || !state.isBleeding()) {
            return;
        }
        if (!GameplayConfig.bleeding.enabled) {
            state.clear();
            BleedingSync.sendIfChanged(player);
            return;
        }
        BleedingSettings settings = PlayerBleeding.currentSettings();
        double dmgPerSec = state.damagePerSecond(settings) * GameplayConfig.bleeding.damageScale;
        if (dmgPerSec > 0.0 && !player.capabilities.disableDamage) {
            float dmg = (float) (dmgPerSec * (PERIOD_TICKS / 20.0));
            float next = player.getHealth() - dmg;
            if (next > QUIET_FLOOR) {
                ModNetwork.CHANNEL.sendTo(new PacketQuietDrain(), player);
                player.setHealth(next);
            } else {
                player.hurtResistantTime = 0;
                player.attackEntityFrom(SOURCE, Math.max(1.0F, dmg));
            }
        }
        state.tick(PERIOD_TICKS / 20.0, settings);
        BleedingSync.sendIfChanged(player);
    }

    @SubscribeEvent
    public static void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            BleedingSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            BleedingSync.send((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onDimension(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            BleedingSync.send((EntityPlayerMP) event.player);
        }
    }
}
