package ru.despitechernobyl.mc.client.item;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Идёт ли у игрока применение предмета (по сообщению сервера). Здесь только показ: время и эффект решает сервер.
 * Анимацию применения потом нужно запускать из {@link #receive}.
 */
@SideOnly(Side.CLIENT)
public final class ClientItemUse {

    private static volatile String itemId;
    private static volatile long startNanos;
    private static volatile double seconds;

    private ClientItemUse() {
    }

    /** Вызывается из сетевого потока: переносим работу в главный поток клиента. */
    public static void receive(final String id, final float duration) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            if (duration > 0.0F) {
                itemId = id;
                seconds = duration;
                startNanos = System.nanoTime();
            } else {
                itemId = null;
            }
        });
    }

    public static boolean isActive() {
        return itemId != null && progress() < 1.0;
    }

    public static String getItemId() {
        return itemId;
    }

    public static double getSeconds() {
        return seconds;
    }

    /** Доля выполненного 0..1 по часам клиента. */
    public static double progress() {
        if (itemId == null || seconds <= 0.0) {
            return 1.0;
        }
        return Math.min(1.0, (System.nanoTime() - startNanos) / 1.0e9 / seconds);
    }
}
