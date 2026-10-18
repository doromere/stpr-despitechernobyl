package ru.despitechernobyl.mc.client.quickuse;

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
import ru.despitechernobyl.mc.network.PacketQuickUse;

/**
 * Клавиша быстрого лечения (по умолчанию C). Короткое нажатие: применить лучшую аптечку из рюкзака (сервер сам выбирает, чем лечить).
 * Если клавишу держать дольше четверти секунды, открывается круговое меню применяемых предметов: ведёте мышь к предмету и отпускаете клавишу.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class QuickUseKey {

    public static final KeyBinding USE = new KeyBinding(
            "key.despitechernobyl.quick_use", KeyConflictContext.IN_GAME, Keyboard.KEY_C,
            "key.categories.despitechernobyl");

    /** Сколько тиков держать клавишу, чтобы открылось круговое меню (5 тиков = 0.25 с). */
    private static final int HOLD_TICKS = 5;

    private static boolean wasDown;
    private static boolean wheelOpened;
    private static int heldTicks;

    private QuickUseKey() {
    }

    /** Вызывается при запуске клиента (ClientProxy.init). */
    public static void init() {
        ClientRegistry.registerKeyBinding(USE);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.currentScreen != null) {
            wasDown = false;
            return;
        }
        boolean down = USE.isKeyDown();
        if (down && !wasDown) {
            heldTicks = 0;
            wheelOpened = false;
        }
        if (down) {
            heldTicks++;
            if (!wheelOpened && heldTicks >= HOLD_TICKS) {
                wheelOpened = true;
                mc.displayGuiScreen(new GuiRadialMenu(true));
            }
        } else if (wasDown && !wheelOpened) {
            ModNetwork.CHANNEL.sendToServer(new PacketQuickUse(PacketQuickUse.MODE_HEAL, ""));
        }
        wasDown = down && !wheelOpened;
    }
}
