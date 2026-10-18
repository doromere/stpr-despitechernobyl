package ru.despitechernobyl.mc.radiation;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Смертельная доза (с 90%): здоровье убывает, естественное восстановление не работает, а на пределе (100%) игрок погибает.
 * Цифры считает ядро ({@link RadiationEffects}), силу урона можно менять в настройках (gameplay.radiation).
 * Лечит антирад: он снижает дозу, и урон прекращается.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class RadiationDamageHandler {

    /** Источник урона радиации: броня не спасает, в сообщении о смерти «умер от лучевой болезни». */
    public static final DamageSource SOURCE = new DamageSource("radiation").setDamageBypassesArmor();

    private static final int PERIOD_TICKS = 40; // урон раз в 2 секунды: реже мигает экран и звучит удар

    private RadiationDamageHandler() {
    }

    private static RadiationEffects effectsOf(net.minecraft.entity.player.EntityPlayer player) {
        RadiationState state = PlayerRadiation.of(player);
        return state == null ? RadiationEffects.NONE : RadiationEffects.at(PlayerRadiation.SETTINGS, state.getDose());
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
        RadiationEffects effects = effectsOf(player);
        if (effects.isFatal() && GameplayConfig.radiation.deathAtMaxDose) {
            player.attackEntityFrom(SOURCE, Float.MAX_VALUE);
            return;
        }
        double amount = effects.getDamagePerSecond() * (PERIOD_TICKS / 20.0) * GameplayConfig.radiation.damageScale;
        if (amount > 0.0) {
            player.hurtResistantTime = 0; // чужой недавний удар не должен «съедать» урон радиации
            player.attackEntityFrom(SOURCE, (float) amount);
        }
    }

    /** С порога смертельной дозы здоровье само не восстанавливается (ни от еды, ни от других лечений), пока не принят антирад. */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP && effectsOf((EntityPlayerMP) event.getEntityLiving()).blocksHealing()) {
            event.setCanceled(true);
        }
    }
}
