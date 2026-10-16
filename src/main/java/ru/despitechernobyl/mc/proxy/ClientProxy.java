package ru.despitechernobyl.mc.proxy;

import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.mc.client.camera.CameraHandler;

/** Код только для клиента (модели, интерфейсы, рендер, клавиши). Сюда позже придут оружие и HUD. */
@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        // Клавиши регистрируются при загрузке мода, до чтения настроек управления игрока.
        CameraHandler.registerKeys();
    }
}
