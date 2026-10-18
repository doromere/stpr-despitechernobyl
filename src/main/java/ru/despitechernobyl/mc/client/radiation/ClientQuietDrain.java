package ru.despitechernobyl.mc.client.radiation;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;

/**
 * Гасит тряску камеры «как от удара» при тихой потере здоровья от заражения (зелёный и жёлтый уровни).
 * Сервер заранее сообщает о тихой потере, и около полсекунды клиент держит время тряски равным нулю.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ClientQuietDrain {

    private static final long QUIET_NANOS = 600_000_000L;
    private static volatile long until;

    private ClientQuietDrain() {
    }

    /** Вызывается из сетевого потока. */
    public static void mark() {
        until = System.nanoTime() + QUIET_NANOS;
    }

    private static void suppress() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && System.nanoTime() < until) {
            mc.player.hurtTime = 0;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        suppress();
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        suppress();
    }
}
