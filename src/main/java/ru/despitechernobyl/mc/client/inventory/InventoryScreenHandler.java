package ru.despitechernobyl.mc.client.inventory;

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

/**
 * Открывает экран инвентаря-сетки по клавише (по умолчанию I). Обычный инвентарь Minecraft (E) пока не заменяем:
 * в нём остаются предметы, которые не описаны в items.json.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class InventoryScreenHandler {

    public static final KeyBinding OPEN = new KeyBinding(
            "key.despitechernobyl.inventory", KeyConflictContext.IN_GAME, Keyboard.KEY_I,
            "key.categories.despitechernobyl");

    private InventoryScreenHandler() {
    }

    /** Вызывается при запуске клиента (ClientProxy.init). */
    public static void init() {
        ClientRegistry.registerKeyBinding(OPEN);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // isPressed() «съедает» нажатие: while, чтобы накопившиеся нажатия не срабатывали позже.
        while (OPEN.isPressed()) {
            if (mc.currentScreen == null && mc.player != null) {
                mc.displayGuiScreen(new GuiGridInventory());
            }
        }
    }
}
