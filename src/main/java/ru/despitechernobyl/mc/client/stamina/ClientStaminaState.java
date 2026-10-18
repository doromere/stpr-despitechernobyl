package ru.despitechernobyl.mc.client.stamina;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Выносливость игрока на клиенте: только для показа и запрета бега, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientStaminaState {

    private static volatile boolean known;
    private static volatile float value;
    private static volatile float max;
    private static volatile float capacity;
    private static volatile boolean exhausted;

    private ClientStaminaState() {
    }

    /** Вызывается из сетевого потока: переносим работу в главный поток клиента. */
    public static void receive(final float newValue, final float newMax, final float newCapacity, final boolean newExhausted) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            value = newValue;
            max = newMax;
            capacity = Math.max(1.0F, newCapacity);
            exhausted = newExhausted;
            known = true;
        });
    }

    /** Пришли ли уже данные с сервера (до этого на экране полная шкала). */
    public static boolean isKnown() {
        return known;
    }

    public static float getValue() {
        return known ? value : 100.0F;
    }

    /** Предел сейчас (уменьшается болезнью). */
    public static float getMax() {
        return known ? max : 100.0F;
    }

    /** Полный запас (тело плюс рюкзак). */
    public static float getCapacity() {
        return known ? capacity : 100.0F;
    }

    public static boolean isExhausted() {
        return known && exhausted;
    }

    /** При выходе из мира забываем состояние. */
    public static void clear() {
        known = false;
    }
}
