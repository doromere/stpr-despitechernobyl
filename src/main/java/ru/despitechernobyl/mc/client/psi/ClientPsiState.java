package ru.despitechernobyl.mc.client.psi;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Доза пси-излучения игрока на клиенте: только для показа, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientPsiState {

    private static volatile float dose;

    private ClientPsiState() {
    }

    public static float getDose() {
        return dose;
    }

    public static void receive(final float newDose) {
        Minecraft.getMinecraft().addScheduledTask(() -> dose = newDose);
    }
}
