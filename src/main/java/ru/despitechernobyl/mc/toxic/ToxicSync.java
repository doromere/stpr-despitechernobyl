package ru.despitechernobyl.mc.toxic;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import ru.despitechernobyl.core.radiation.RadiationState;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketToxicDose;

/** Отправка дозы отравления игроку для показа на экране (зону и защиту клиент считает сам, ему нужна только доза). */
public final class ToxicSync {

    private static final Map<EntityPlayerMP, Double> LAST_SENT = new WeakHashMap<>();

    private ToxicSync() {
    }

    public static void send(EntityPlayerMP player) {
        RadiationState state = PlayerToxic.of(player);
        if (state != null) {
            LAST_SENT.put(player, state.getDose());
            ModNetwork.CHANNEL.sendTo(new PacketToxicDose((float) state.getDose()), player);
        }
    }

    public static void sendIfChanged(EntityPlayerMP player) {
        RadiationState state = PlayerToxic.of(player);
        if (state == null) {
            return;
        }
        Double last = LAST_SENT.get(player);
        if (last == null || Math.abs(last - state.getDose()) > 0.001) {
            send(player);
        }
    }
}
