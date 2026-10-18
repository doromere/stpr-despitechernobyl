package ru.despitechernobyl.mc.radiation;

import net.minecraft.entity.player.EntityPlayer;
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
import ru.despitechernobyl.mc.inventory.ItemUseHandler;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuietDrain;

/**
 * Заражение отнимает здоровье, и тем сильнее, чем выше доза (числа в {@link RadiationEffects}):
 * зелёный уровень (с 10%) едва заметно, жёлтый (с 30%) потихоньку, красный (с 60%) заметно, с 90% быстро, на пределе игрок погибает.
 * Зелёный и жёлтый уровни отнимают здоровье тихо (шкала просто убывает), красный бьёт с миганием и звуком, чтобы было видно,
 * что персонаж умирает. С первого уровня здоровье само не восстанавливается, аптечки работают до смертельной дозы.
 * Силу урона можно менять в настройках (gameplay.radiation), лечит антирад.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class RadiationDamageHandler {

    /** Источник урона радиации: броня не спасает, в сообщении о смерти «умер от лучевой болезни». */
    public static final DamageSource SOURCE = new DamageSource("radiation").setDamageBypassesArmor();

    private static final int QUIET_PERIOD_TICKS = 20; // тихая потеря: каждую секунду
    private static final int HIT_PERIOD_TICKS = 40; // заметный урон: раз в 2 секунды
    private static final float QUIET_FLOOR = 0.5F; // тихая потеря никогда не убивает: у последней половинки здоровье бьёт обычным уроном

    private RadiationDamageHandler() {
    }

    private static RadiationEffects effectsOf(EntityPlayer player) {
        RadiationState state = PlayerRadiation.of(player);
        return state == null ? RadiationEffects.NONE : RadiationEffects.at(PlayerRadiation.SETTINGS, state.getDose());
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
        RadiationEffects effects = effectsOf(player);
        if (effects.isFatal() && GameplayConfig.radiation.deathAtMaxDose) {
            player.attackEntityFrom(SOURCE, Float.MAX_VALUE);
            return;
        }
        double perSecond = effects.getDamagePerSecond() * GameplayConfig.radiation.damageScale;
        if (!(perSecond > 0.0) || player.capabilities.disableDamage) {
            return; // творческий режим урон не получает
        }
        if (effects.isDamageVisible()) {
            if (player.ticksExisted % HIT_PERIOD_TICKS == 0) {
                player.hurtResistantTime = 0; // чужой недавний удар не должен «съедать» урон радиации
                player.attackEntityFrom(SOURCE, (float) (perSecond * (HIT_PERIOD_TICKS / 20.0)));
            }
            return;
        }
        float next = player.getHealth() - (float) (perSecond * (QUIET_PERIOD_TICKS / 20.0));
        if (next > QUIET_FLOOR) {
            ModNetwork.CHANNEL.sendTo(new PacketQuietDrain(), player); // клиент погасит тряску камеры «как от удара»
            player.setHealth(next); // без мигания и звука: шкала здоровья просто потихоньку убывает
        } else {
            player.hurtResistantTime = 0;
            player.attackEntityFrom(SOURCE, (float) (perSecond * (QUIET_PERIOD_TICKS / 20.0)));
        }
    }

    /**
     * Восстановление здоровья. Естественное (от еды и прочие, не от наших предметов) не работает с первого уровня заражения.
     * Бинты и аптечки действуют, пока доза ниже смертельной.
     */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        RadiationEffects effects = effectsOf((EntityPlayerMP) event.getEntityLiving());
        boolean blocked = ItemUseHandler.isItemHealing() ? effects.blocksHealing() : effects.blocksNaturalRegen();
        if (blocked) {
            event.setCanceled(true);
        }
    }
}
