package ru.despitechernobyl.mc.thermal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.core.radiation.ThermalEffects;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.inventory.ItemUseHandler;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuietDrain;

/**
 * Перегрев (жар) отнимает здоровье (числа в {@link ThermalEffects}): тихо до красного уровня (60%), с красного заметно, на пределе
 * игрок погибает. Естественное восстановление не работает с жёлтого уровня (30%), бинты и аптечки действуют до 90%. Лечит охлаждающий гель.
 * Силу урона можно менять в настройках (gameplay.thermal).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ThermalDamageHandler {

    /** Источник урона: броня не спасает, в сообщении о смерти «сгорел от жара». */
    public static final DamageSource SOURCE = new DamageSource("thermal").setDamageBypassesArmor();

    private static final int QUIET_PERIOD_TICKS = 20;
    private static final int HIT_PERIOD_TICKS = 40;
    private static final float QUIET_FLOOR = 0.5F;

    private ThermalDamageHandler() {
    }

    private static ThermalEffects effectsOf(EntityPlayer player) {
        RadiationState state = PlayerThermal.of(player);
        return state == null ? ThermalEffects.NONE : ThermalEffects.at(PlayerThermal.SETTINGS, state.getDose());
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % QUIET_PERIOD_TICKS != 0 || player.isSpectator() || player.isDead || player.getHealth() <= 0.0F) {
            return;
        }
        ThermalEffects effects = effectsOf(player);
        if (effects.isFatal() && GameplayConfig.thermal.deathAtMaxDose) {
            player.attackEntityFrom(SOURCE, Float.MAX_VALUE);
            return;
        }
        double perSecond = effects.getDamagePerSecond() * GameplayConfig.thermal.damageScale;
        if (!(perSecond > 0.0) || player.capabilities.disableDamage) {
            return;
        }
        if (effects.isDamageVisible()) {
            if (player.ticksExisted % HIT_PERIOD_TICKS == 0) {
                player.hurtResistantTime = 0;
                player.attackEntityFrom(SOURCE, (float) (perSecond * (HIT_PERIOD_TICKS / 20.0)));
            }
            return;
        }
        float next = player.getHealth() - (float) (perSecond * (QUIET_PERIOD_TICKS / 20.0));
        if (next > QUIET_FLOOR) {
            ModNetwork.CHANNEL.sendTo(new PacketQuietDrain(), player);
            player.setHealth(next);
        } else {
            player.hurtResistantTime = 0;
            player.attackEntityFrom(SOURCE, (float) (perSecond * (QUIET_PERIOD_TICKS / 20.0)));
        }
    }

    /** Естественное восстановление здоровья не работает с жёлтого уровня, бинты и аптечки до смертельной дозы. */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        ThermalEffects effects = effectsOf((EntityPlayerMP) event.getEntityLiving());
        boolean blocked = ItemUseHandler.isItemHealing() ? effects.blocksHealing() : effects.blocksNaturalRegen();
        if (blocked) {
            event.setCanceled(true);
        }
    }
}
