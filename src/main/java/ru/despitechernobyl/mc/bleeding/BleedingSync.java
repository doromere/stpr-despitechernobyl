package ru.despitechernobyl.mc.bleeding;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketBleedingLevel;

/** Отправка уровня кровотечения клиенту (для иконки HUD и виньетки). */
public final class BleedingSync {

    private static final Map<EntityPlayerMP, Double> LAST_SENT = new WeakHashMap<>();

    private BleedingSync() {
    }

    public static void send(EntityPlayerMP player) {
        BleedingState state = PlayerBleeding.of(player);
        if (state != null) {
            LAST_SENT.put(player, state.getLevel());
            ModNetwork.CHANNEL.sendTo(new PacketBleedingLevel((float) state.getLevel()), player);
        }
    }

    public static void sendIfChanged(EntityPlayerMP player) {
        BleedingState state = PlayerBleeding.of(player);
        if (state == null) {
            return;
        }
        Double last = LAST_SENT.get(player);
        if (last == null || Math.abs(last - state.getLevel()) > 0.05) {
            send(player);
        }
    }
}
