package ru.despitechernobyl.mc.emission;

import net.minecraft.util.DamageSource;

/** Источник урона выброса: броня и эффекты не спасают, в сообщении о смерти «не пережил выброс». */
public final class EmissionDamageSource {

    public static final DamageSource SOURCE = new DamageSource("emission").setDamageBypassesArmor().setDamageIsAbsolute();

    private EmissionDamageSource() {
    }
}
