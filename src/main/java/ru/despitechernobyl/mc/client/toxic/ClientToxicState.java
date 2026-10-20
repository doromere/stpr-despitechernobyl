package ru.despitechernobyl.mc.client.toxic;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Доза отравления игрока на клиенте: только для показа, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientToxicState {

    private static volatile float dose;

    private ClientToxicState() {
    }

    public static float getDose() {
        return dose;
    }

    public static void receive(final float newDose) {
        Minecraft.getMinecraft().addScheduledTask(() -> dose = newDose);
    }
}
