package ru.despitechernobyl.mc.client.bleeding;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.bleeding.BleedingLevel;
import ru.despitechernobyl.core.bleeding.BleedingSettings;

/** Текущий уровень кровотечения на клиенте (приходит с сервера пакетом PacketBleedingLevel). */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ClientBleedingState {

    private static double level = 0.0;

    private ClientBleedingState() {
    }

    public static double getLevel() {
        return level;
    }

    public static boolean isBleeding() {
        return level > 0.05;
    }

    public static BleedingLevel getKind() {
        return BleedingSettings.DEFAULT.levelOf(level);
    }

    public static void setLevel(double value) {
        if (Double.isNaN(value) || value <= 0.0) {
            level = 0.0;
        } else {
            level = Math.min(BleedingSettings.MAX_LEVEL, value);
        }
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        level = 0.0;
    }
}
