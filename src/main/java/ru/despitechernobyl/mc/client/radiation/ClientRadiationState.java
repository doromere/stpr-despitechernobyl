package ru.despitechernobyl.mc.client.radiation;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Доза игрока на клиенте: только для показа, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientRadiationState {

    private static volatile float dose;

    private ClientRadiationState() {
    }

    public static float getDose() {
        return dose;
    }

    /** Вызывается из сетевого потока: переносим работу в главный поток клиента. */
    public static void receive(final float newDose) {
        Minecraft.getMinecraft().addScheduledTask(() -> dose = newDose);
    }
}
