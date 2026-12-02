package ru.despitechernobyl.mc.client;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;

/**
 * Окно настроек (Mods > Config) само ничего не сохраняет: оно только сообщает об изменениях.
 * Здесь мы применяем изменения к полям конфига и записываем файл.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ClientConfigSync {

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (Reference.MOD_ID.equals(event.getModID())) {
            ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
            ru.despitechernobyl.mc.client.branding.DiscordPresence.requestRefresh();
        }
    }

    private ClientConfigSync() {
    }
}
