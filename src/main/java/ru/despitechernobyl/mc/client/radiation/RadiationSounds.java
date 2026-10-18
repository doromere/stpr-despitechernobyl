package ru.despitechernobyl.mc.client.radiation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.core.radiation.RadiationAmbience;
import ru.despitechernobyl.core.radiation.RadiationLevel;
import ru.despitechernobyl.core.radiation.RadiationReadout;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.radiation.RadiationZones;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Звуки радиации на клиенте: фоновый треск счётчика в зоне (запись по цвету значка, громкость по глубине в зоне)
 * и предупреждение, когда болезнь стала тяжелее.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class RadiationSounds {

    private static RadiationLoopSound active;
    private static int activeClip;
    private static RadiationLevel lastLevel = RadiationLevel.NONE;

    private RadiationSounds() {
    }

    /** Номер играющей записи (0, если тишина). Для проверок. */
    public static int getActiveClip() {
        return active == null ? 0 : activeClip;
    }

    /** Текущая громкость фона (0..1 до общей настройки). Для проверок. */
    public static double getActiveLevel() {
        return active == null ? 0.0 : active.getLevel();
    }

    private static SoundEvent eventFor(int clip) {
        switch (clip) {
            case 1:
                return ModSounds.RADIATION_LEVEL_1;
            case 2:
                return ModSounds.RADIATION_LEVEL_2;
            default:
                return ModSounds.RADIATION_LEVEL_3_DEATH;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            stopNow();
            lastLevel = RadiationLevel.NONE;
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }

        double dose = ClientRadiationState.getDose();
        RadiationLevel level = PlayerRadiation.SETTINGS.levelFor(dose);
        if (level.ordinal() > lastLevel.ordinal()) {
            UiSounds.play(ModSounds.RAD_LEVEL_UP, 1.0F, level.ordinal() >= RadiationLevel.HIGH.ordinal() ? 1.25F : 1.0F);
        }
        lastLevel = level;

        RadiationZones.Environment env = ModConfig.ui.geigerSound
                ? RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerRadiation.SETTINGS) : null;
        if (env == null) {
            if (active != null) {
                active.fadeOutAndStop();
                active = null;
            }
            return;
        }
        PlayerInventory inv = ClientInventoryState.get();
        RadiationReadout r = RadiationReadout.compute(PlayerRadiation.SETTINGS, env.level, env.falloff, dose, inv.protectionRating(HazardType.RADIATION));
        int clip = RadiationAmbience.clipFor(r.getTone());
        double target = RadiationAmbience.targetVolume(r.getGaugeSegments());
        if (active != null && activeClip != clip) {
            active.fadeOutAndStop(); // запись сменилась: старая затихает, новая нарастает
            active = null;
        }
        if (active == null) {
            active = new RadiationLoopSound(eventFor(clip), target);
            activeClip = clip;
            mc.getSoundHandler().playSound(active);
        } else {
            active.setTarget(target);
        }
    }

    private static void stopNow() {
        if (active != null) {
            active.fadeOutAndStop();
            active = null;
        }
    }
}
