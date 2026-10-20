package ru.despitechernobyl.mc.client.psi;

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
import ru.despitechernobyl.core.radiation.PsiAmbience;
import ru.despitechernobyl.core.radiation.RadiationAmbience;
import ru.despitechernobyl.core.radiation.RadiationReadout;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.radiation.RadiationLoopSound;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.RadiationZones;
import ru.despitechernobyl.mc.sound.ModSounds;
import ru.despitechernobyl.mc.psi.PlayerPsi;

/**
 * Звуки пси-излучения на клиенте: в пси-зоне играет фон (запись по тону значка, громкость по глубине в зоне). После выхода из зоны
 * звучит тот же фон, но сплошной (громкость по уровню дозы, {@link PsiAmbience}), пока игрок заражён; когда доза спадает, затихает.
 * Предупреждающего сигнала о смене уровня нет: только записи автора.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PsiSounds {

    private static RadiationLoopSound active;
    private static int activeClip;

    private PsiSounds() {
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
                return ModSounds.PSI_LEVEL_1;
            case 2:
                return ModSounds.PSI_LEVEL_2;
            default:
                return ModSounds.PSI_LEVEL_3_DEATH;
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
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }

        double dose = ClientPsiState.getDose();

        if (!ModConfig.ui.psiSound) {
            stopNow();
            return;
        }
        RadiationZones.Environment env =
                RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerPsi.SETTINGS, HazardType.PSIONIC);
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.PSIONIC);
        boolean contaminated = PlayerPsi.SETTINGS.isContaminated(dose);

        int clip;
        double target;
        double rise;
        double fall;
        if (env != null) {
            RadiationReadout r = RadiationReadout.compute(PlayerPsi.SETTINGS, env.level, env.falloff, dose, rating);
            clip = RadiationAmbience.clipFor(r.getTone());
            target = RadiationAmbience.targetVolume(r.getGaugeSegments());
            rise = 0.30;
            fall = 0.50;
        } else if (contaminated) {
            RadiationReadout r = RadiationReadout.compute(PlayerPsi.SETTINGS, 0, 0.0, dose, rating);
            clip = RadiationAmbience.clipFor(r.getTone());
            target = PsiAmbience.steadyVolume(r.getTone()); // тот же фон, что в зоне, сплошной, пока игрок заражён
            rise = 0.30;
            fall = 0.80;
        } else {
            stopNow();
            return;
        }

        if (active != null && activeClip != clip) {
            active.fadeOutAndStop();
            active = null;
        }
        if (active == null) {
            active = new RadiationLoopSound(eventFor(clip), target);
            activeClip = clip;
            mc.getSoundHandler().playSound(active);
        }
        active.setFade(rise, fall);
        active.setTarget(target);
    }

    private static void stopNow() {
        if (active != null) {
            active.fadeOutAndStop();
            active = null;
        }
    }
}
