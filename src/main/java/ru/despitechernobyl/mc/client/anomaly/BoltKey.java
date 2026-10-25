package ru.despitechernobyl.mc.client.anomaly;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketThrowBolt;

/** Клавиша броска болта (по умолчанию B): болт летит по взгляду, им проверяют, где аномалии. Болты берутся из сетки инвентаря. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class BoltKey {

    public static final KeyBinding THROW = new KeyBinding("key.despitechernobyl.bolt", KeyConflictContext.IN_GAME, Keyboard.KEY_B,
            "key.categories.despitechernobyl");

    private BoltKey() {
    }

    /** Вызывается при запуске клиента (ClientProxy.init). */
    public static void init() {
        ClientRegistry.registerKeyBinding(THROW);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        while (THROW.isPressed()) {
            if (mc.currentScreen == null && mc.player != null) {
                ModNetwork.CHANNEL.sendToServer(new PacketThrowBolt());
            }
        }
    }
}
