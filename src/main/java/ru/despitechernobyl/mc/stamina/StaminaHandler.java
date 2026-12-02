package ru.despitechernobyl.mc.stamina;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.core.radiation.PsiEffects;
import ru.despitechernobyl.core.radiation.ThermalEffects;
import ru.despitechernobyl.core.radiation.ToxicEffects;
import ru.despitechernobyl.mc.psi.PlayerPsi;
import ru.despitechernobyl.mc.thermal.PlayerThermal;
import ru.despitechernobyl.mc.toxic.PlayerToxic;
import ru.despitechernobyl.core.stamina.Stamina;
import ru.despitechernobyl.core.stamina.StaminaSettings;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketStamina;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;

/**
 * Выносливость на сервере: бег и прыжки тратят её, в покое она возвращается. Запас берётся из экипировки (тело плюс рюкзак),
 * а лучевая болезнь уменьшает предел и замедляет восстановление ({@link RadiationEffects}). Состояние не сохраняется между входами:
 * после входа или смерти запас полный. Клиенту состояние отправляется по мере изменения (шкала и запрет бега при истощении).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class StaminaHandler {

    private static final double TICK_SECONDS = 1.0 / 20.0;
    private static final double JUMP_WALK_SHARE = 0.35; // прыжок без бега стоит меньше

    private static final class Tracked {
        final Stamina stamina;
        float sentValue = Float.NaN;
        float sentMax = Float.NaN;
        float sentCapacity = Float.NaN;
        boolean sentExhausted;
        int ticksSinceSend;

        Tracked(Stamina stamina) {
            this.stamina = stamina;
        }
    }

    private static final Map<UUID, Tracked> STATE = new HashMap<>();

    private StaminaHandler() {
    }

    /** Числа баланса из настроек (gameplay.stamina); если там что-то недопустимое, берутся значения по умолчанию. */
    private static StaminaSettings settings() {
        GameplayConfig.Stamina c = GameplayConfig.stamina;
        try {
            return new StaminaSettings(c.drainPerSecond, c.regenPerSecond, c.regenDelaySeconds, c.recoverShare, c.jumpCost);
        } catch (IllegalArgumentException e) {
            return StaminaSettings.defaults();
        }
    }

    private static double capacityOf(EntityPlayerMP player) {
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        return inv == null ? 100.0 : inv.carryProfile().getMaxStamina();
    }

    private static RadiationEffects effectsOf(EntityPlayerMP player) {
        RadiationState rad = PlayerRadiation.of(player);
        return rad == null ? RadiationEffects.NONE : RadiationEffects.at(PlayerRadiation.SETTINGS, rad.getDose());
    }

    private static ToxicEffects toxicEffectsOf(EntityPlayerMP player) {
        RadiationState tox = PlayerToxic.of(player);
        return tox == null ? ToxicEffects.NONE : ToxicEffects.at(ToxicEffects.settings(), tox.getDose());
    }

    private static PsiEffects psiEffectsOf(EntityPlayerMP player) {
        RadiationState psi = PlayerPsi.of(player);
        return psi == null ? PsiEffects.NONE : PsiEffects.at(PsiEffects.settings(), psi.getDose());
    }

    private static ThermalEffects thermalEffectsOf(EntityPlayerMP player) {
        RadiationState thermal = PlayerThermal.of(player);
        return thermal == null ? ThermalEffects.NONE : ThermalEffects.at(ThermalEffects.settings(), thermal.getDose());
    }

    private static Tracked tracked(EntityPlayerMP player, double max) {
        Tracked t = STATE.get(player.getUniqueID());
        if (t == null) {
            t = new Tracked(new Stamina(settings(), max));
            STATE.put(player.getUniqueID(), t);
        }
        return t;
    }

    /** Текущий запас игрока (для команд и проверок). */
    public static double valueOf(EntityPlayerMP player) {
        Tracked t = STATE.get(player.getUniqueID());
        return t == null ? capacityOf(player) : t.stamina.getValue();
    }

    /** Тратится или восстанавливается ли сейчас выносливость (для износа артефактов на стамину). */
    public static boolean isActive(EntityPlayerMP player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        if (player.isSprinting() && !player.capabilities.isFlying && !player.isRiding()) {
            return true;
        }
        Tracked t = STATE.get(player.getUniqueID());
        return t != null && !Float.isNaN(t.sentMax) && t.stamina.getValue() < t.sentMax - 0.5;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.isSpectator()) {
            return;
        }
        double capacity = capacityOf(player);
        RadiationEffects effects = effectsOf(player);
        ToxicEffects toxic = toxicEffectsOf(player);
        PsiEffects psi = psiEffectsOf(player);
        ThermalEffects thermal = thermalEffectsOf(player);
        double max = capacity * effects.getStaminaMaxMultiplier() * toxic.getStaminaMaxMultiplier() * psi.getStaminaMaxMultiplier()
                * thermal.getStaminaMaxMultiplier();
        Tracked t = tracked(player, max);
        boolean sprinting = player.isSprinting() && !player.capabilities.isFlying && !player.isRiding();
        t.stamina.setSettings(settings());
        t.stamina.tick(TICK_SECONDS, sprinting, max, effects.getStaminaRegenMultiplier() * toxic.getStaminaRegenMultiplier()
                * psi.getStaminaRegenMultiplier() * thermal.getStaminaRegenMultiplier());
        if (!t.stamina.canSprint() && player.isSprinting()) {
            player.setSprinting(false);
        }
        send(player, t, (float) max, (float) capacity);
    }

    private static void send(EntityPlayerMP player, Tracked t, float max, float capacity) {
        float value = (float) t.stamina.getValue();
        boolean exhausted = t.stamina.isExhausted();
        t.ticksSinceSend++;
        boolean flipped = exhausted != t.sentExhausted || Float.isNaN(t.sentValue);
        boolean limitsChanged = Math.abs(max - t.sentMax) > 0.01F || Math.abs(capacity - t.sentCapacity) > 0.01F || Float.isNaN(t.sentMax);
        boolean moved = Math.abs(value - t.sentValue) > 0.05F && t.ticksSinceSend >= 2;
        if (flipped || limitsChanged || moved) {
            ModNetwork.CHANNEL.sendTo(new PacketStamina(value, max, capacity, exhausted), player);
            t.sentValue = value;
            t.sentMax = max;
            t.sentCapacity = capacity;
            t.sentExhausted = exhausted;
            t.ticksSinceSend = 0;
        }
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        if (player.isSpectator()) {
            return;
        }
        Tracked t = STATE.get(player.getUniqueID());
        if (t != null) {
            t.stamina.spend(settings().getJumpCost() * (player.isSprinting() ? 1.0 : JUMP_WALK_SHARE));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        STATE.remove(event.player.getUniqueID()); // после смерти запас полный; первый тик отправит его клиенту
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATE.remove(event.player.getUniqueID());
    }
}
