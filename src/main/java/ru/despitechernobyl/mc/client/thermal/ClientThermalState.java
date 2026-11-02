package ru.despitechernobyl.mc.client.thermal;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Доза термического заражения игрока на клиенте: только для показа, правду присылает сервер. */
@SideOnly(Side.CLIENT)
public final class ClientThermalState {

    private static volatile float dose;

    private ClientThermalState() {
    }

    public static float getDose() {
        return dose;
    }

    public static void receive(final float newDose) {
        Minecraft.getMinecraft().addScheduledTask(() -> dose = newDose);
    }
}
