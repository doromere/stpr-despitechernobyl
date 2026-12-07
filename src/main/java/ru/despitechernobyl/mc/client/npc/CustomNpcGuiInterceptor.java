package ru.despitechernobyl.mc.client.npc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.Entity;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcStudioAction;
import ru.despitechernobyl.mc.npc.CustomNpcReflect;

/**
 * Клиентский перехватчик стандартных GUI Custom NPCs:
 * - экраны настройки NPC (Display, Stats, AI, Inventory, Advanced, Creation/фэнтези-модели) подменяются
 *   на наш переделанный редактор {@link GuiNpcStudio};
 * - вырезанные глобальные меню (стандартные диалоги, квесты, роли, банки, транспорт, рецепты) блокируются
 *   с понятной подсказкой на инструменты Despite Chernobyl.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class CustomNpcGuiInterceptor {

    private static long lastHintMs;

    private CustomNpcGuiInterceptor() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onGuiOpen(GuiOpenEvent event) {
        GuiScreen gui = event.getGui();
        if (gui == null) {
            return;
        }
        String className = gui.getClass().getName();
        CustomNpcCleanupRules.GuiInterceptAction action = CustomNpcCleanupRules.classifyGui(className);
        if (action == CustomNpcCleanupRules.GuiInterceptAction.ALLOW) {
            return;
        }
        event.setCanceled(true);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            return;
        }

        if (action == CustomNpcCleanupRules.GuiInterceptAction.OPEN_NPC_STUDIO) {
            Entity npc = CustomNpcReflect.extractNpcFromGui(gui);
            if (npc != null && !npc.isDead) {
                ModNetwork.CHANNEL.sendToServer(PacketNpcStudioAction.requestOpen(npc.getEntityId()));
                return;
            }
            sendHint(mc, "Откройте редактор NPC командой /dc npc edit или ПКМ палочкой по NPC.");
            return;
        }

        sendHint(mc, "Стандартные диалоги, квесты, роли и фэнтези-меню Custom NPCs отключены. "
                + "Используйте /dc npc edit (студия NPC) и /dc quest editor (схема диалогов и квестов).");
    }

    private static void sendHint(Minecraft mc, String message) {
        long now = System.currentTimeMillis();
        if (now - lastHintMs < 1200L) {
            return;
        }
        lastHintMs = now;
        mc.player.sendMessage(new TextComponentString(TextFormatting.GOLD + "[Despite Chernobyl] "
                + TextFormatting.GRAY + message));
    }
}
