package ru.despitechernobyl.mc.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.mc.config.ModConfig;

/** Проигрывание звуков интерфейса (не привязаны к месту в мире). Общая громкость: настройка ui.soundVolume. */
@SideOnly(Side.CLIENT)
public final class UiSounds {

    private UiSounds() {
    }

    public static void play(SoundEvent sound, float volume, float pitch) {
        float v = (float) (volume * ModConfig.ui.soundVolume);
        if (v <= 0.0F) {
            return;
        }
        // событие без звукового файла (его нет в sounds.json) молчит, а не пишет предупреждение в журнал
        if (Minecraft.getMinecraft().getSoundHandler().getAccessor(sound.getSoundName()) == null) {
            return;
        }
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getRecord(sound, pitch, v));
    }

    public static void play(SoundEvent sound) {
        play(sound, 1.0F, 1.0F);
    }
}
