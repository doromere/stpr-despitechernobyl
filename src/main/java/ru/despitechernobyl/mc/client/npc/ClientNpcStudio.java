package ru.despitechernobyl.mc.client.npc;

import net.minecraft.client.Minecraft;
import ru.despitechernobyl.mc.network.PacketNpcStudioOpen;

/**
 * Клиентский вход для открытия и живого обновления нашей студии редактирования NPC ({@link GuiNpcStudio}).
 */
public final class ClientNpcStudio {

    private ClientNpcStudio() {
    }

    public static void handleOpen(PacketNpcStudioOpen msg) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof GuiNpcStudio) {
            GuiNpcStudio current = (GuiNpcStudio) mc.currentScreen;
            if (current.getEntityId() == msg.getEntityId()) {
                current.applyServerUpdate(msg);
                return;
            }
        }
        mc.displayGuiScreen(new GuiNpcStudio(msg));
    }
}
