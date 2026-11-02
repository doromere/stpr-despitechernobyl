package ru.despitechernobyl.mc.radiation;

import java.util.UUID;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.RadiationEffects;
import ru.despitechernobyl.core.radiation.RadiationState;

/**
 * Влияние лучевой болезни на движение: с 60% дозы бег медленнее. Ходьба не меняется: модификатор скорости стоит только пока игрок бежит.
 * Скорость игрока синхронизируется клиенту самим Minecraft (как и перегруз).
 * Выносливость (медленнее восстанавливается, меньше запас) подключится, когда появится сама система выносливости.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class RadiationEffectsHandler {

    private static final UUID MODIFIER_ID = UUID.fromString("a41c7d52-3b0e-4f6a-8d19-6e2b5c90f7a3");
    private static final String MODIFIER_NAME = "despitechernobyl.radiation_sprint";

    private RadiationEffectsHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        RadiationState state = PlayerRadiation.of(player);
        double multiplier = state == null ? 1.0 : RadiationEffects.at(PlayerRadiation.SETTINGS, state.getDose()).getSprintSpeedMultiplier();
        RadiationState toxic = ru.despitechernobyl.mc.toxic.PlayerToxic.of(player);
        if (toxic != null) { // радиация и яд замедляют бег вместе (множители перемножаются)
            multiplier *= ru.despitechernobyl.core.radiation.ToxicEffects.at(ru.despitechernobyl.core.radiation.ToxicEffects.settings(), toxic.getDose()).getSprintSpeedMultiplier();
        }
        RadiationState psi = ru.despitechernobyl.mc.psi.PlayerPsi.of(player);
        if (psi != null) {
            multiplier *= ru.despitechernobyl.core.radiation.PsiEffects.at(ru.despitechernobyl.core.radiation.PsiEffects.settings(), psi.getDose()).getSprintSpeedMultiplier();
        }
        RadiationState thermal = ru.despitechernobyl.mc.thermal.PlayerThermal.of(player);
        if (thermal != null) {
            multiplier *= ru.despitechernobyl.core.radiation.ThermalEffects.at(ru.despitechernobyl.core.radiation.ThermalEffects.settings(), thermal.getDose()).getSprintSpeedMultiplier();
        }
        double amount = player.isSprinting() ? multiplier - 1.0 : 0.0;
        apply(player.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED), amount);
    }

    private static void apply(IAttributeInstance speed, double amount) {
        AttributeModifier old = speed.getModifier(MODIFIER_ID);
        if (amount >= 0.0) {
            if (old != null) {
                speed.removeModifier(MODIFIER_ID);
            }
            return;
        }
        if (old != null && Math.abs(old.getAmount() - amount) < 1.0e-3) {
            return; // уже стоит нужное значение: не дёргаем сеть
        }
        if (old != null) {
            speed.removeModifier(MODIFIER_ID);
        }
        speed.applyModifier(new AttributeModifier(MODIFIER_ID, MODIFIER_NAME, amount, 2).setSaved(false));
    }
}
