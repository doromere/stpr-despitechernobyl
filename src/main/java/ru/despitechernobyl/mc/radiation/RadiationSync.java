package ru.despitechernobyl.mc.radiation;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketRadiationDose;

/** Отправка дозы игроку для показа на экране (клиент сам считает зону и защиту, ему нужна только доза). */
public final class RadiationSync {

    private static final Map<EntityPlayerMP, Double> LAST_SENT = new WeakHashMap<>();

    private RadiationSync() {
    }

    /** Отправляет дозу всегда (вход в игру, респавн, команды). */
    public static void send(EntityPlayerMP player) {
        RadiationState state = PlayerRadiation.of(player);
        if (state != null) {
            LAST_SENT.put(player, state.getDose());
            ModNetwork.CHANNEL.sendTo(new PacketRadiationDose((float) state.getDose()), player);
        }
    }

    /** Отправляет дозу, только если она изменилась с прошлой отправки. */
    public static void sendIfChanged(EntityPlayerMP player) {
        RadiationState state = PlayerRadiation.of(player);
        if (state == null) {
            return;
        }
        Double last = LAST_SENT.get(player);
        if (last == null || Math.abs(last - state.getDose()) > 0.001) {
            send(player);
        }
    }
}
