package ru.despitechernobyl.mc.client.quest;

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
 * Клавиша открытия журнала заданий (по умолчанию J).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class QuestKey {

    public static final KeyBinding OPEN_JOURNAL = new KeyBinding(
            "key.despitechernobyl.quests", KeyConflictContext.IN_GAME, Keyboard.KEY_J,
            "key.categories.despitechernobyl");

    private QuestKey() {
    }

    public static void init() {
        ClientRegistry.registerKeyBinding(OPEN_JOURNAL);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        while (OPEN_JOURNAL.isPressed()) {
            if (mc.currentScreen == null && mc.player != null) {
                mc.displayGuiScreen(new GuiQuestJournal());
            }
        }
    }
}
