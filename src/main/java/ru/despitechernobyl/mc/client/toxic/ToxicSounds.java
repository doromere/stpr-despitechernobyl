package ru.despitechernobyl.mc.client.toxic;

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
import ru.despitechernobyl.mc.client.radiation.RadiationLoopSound;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.radiation.RadiationZones;
import ru.despitechernobyl.mc.sound.ModSounds;
import ru.despitechernobyl.mc.toxic.PlayerToxic;

/**
 * Звуки химии на клиенте: фон в токсичной зоне (запись по тону значка, громкость по глубине в зоне; после выхода тише и всплесками)
 * и сигнал, когда отравление стало тяжелее. Правила громкости общие с радиацией ({@link RadiationAmbience}).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ToxicSounds {

    private static final double TICK_SECONDS = 0.05;
    private static RadiationLoopSound active;
    private static int activeClip;
    private static RadiationLevel lastLevel = RadiationLevel.NONE;
    private static int reminderTicks;

    private ToxicSounds() {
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
                return ModSounds.BIO_LEVEL_1;
            case 2:
                return ModSounds.BIO_LEVEL_2;
            default:
                return ModSounds.BIO_LEVEL_3_DEATH;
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

        double dose = ClientToxicState.getDose();
        RadiationLevel level = PlayerToxic.SETTINGS.levelFor(dose);
        if (level.ordinal() > lastLevel.ordinal()) {
            UiSounds.play(ModSounds.RAD_LEVEL_UP, 1.0F, level.ordinal() >= RadiationLevel.HIGH.ordinal() ? 0.8F : 0.9F);
        }
        lastLevel = level;

        if (!ModConfig.ui.toxicSound) {
            stopNow();
            return;
        }
        RadiationZones.Environment env =
                RadiationZones.environmentAt(mc.world, player.posX, player.posY, player.posZ, PlayerToxic.SETTINGS, HazardType.CHEMICAL);
        PlayerInventory inv = ClientInventoryState.get();
        double rating = inv.protectionRating(HazardType.CHEMICAL);
        boolean contaminated = PlayerToxic.SETTINGS.isContaminated(dose);

        int clip;
        double target;
        double rise;
        double fall;
        if (env != null) {
            RadiationReadout r = RadiationReadout.compute(PlayerToxic.SETTINGS, env.level, env.falloff, dose, rating);
            clip = RadiationAmbience.clipFor(r.getTone());
            target = RadiationAmbience.targetVolume(r.getGaugeSegments());
            rise = 0.30;
            fall = 0.50;
            reminderTicks = 0;
        } else if (contaminated) {
            RadiationReadout r = RadiationReadout.compute(PlayerToxic.SETTINGS, 0, 0.0, dose, rating);
            clip = RadiationAmbience.clipFor(r.getTone());
            target = RadiationAmbience.reminderVolume(r.getTone(), reminderTicks * TICK_SECONDS);
            rise = 0.22;
            fall = 0.40;
            reminderTicks++;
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
