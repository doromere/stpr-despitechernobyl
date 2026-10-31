package ru.despitechernobyl.mc.client.sky;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.sky.SkyLook;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Включает своё небо ({@link SkySphere}) в обычном мире: ставит его вместо ванильного рисовальщика неба и убирает ванильные облака (они белые коробки
 * и не подходят к фотографиям туч). Туман вдали красится в цвет горизонта неба, чтобы не было шва. Если небо в настройках выключено или нет
 * файлов, возвращает ванильное.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class SkyHandler {

    private static final SkySphere SKY = new SkySphere();
    private static final IRenderHandler NO_CLOUDS = new IRenderHandler() {
        @Override
        public void render(float partialTicks, WorldClient world, Minecraft mc) {
            // ванильные облака не рисуем
        }
    };

    private SkyHandler() {
    }

    private static boolean installedOn(WorldProvider provider) {
        return provider.getSkyRenderer() == SKY;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) {
            return;
        }
        WorldProvider provider = world.provider;
        boolean want = provider.getDimension() == 0 && ModConfig.sky.enabled && SkyState.get().update();
        if (want) {
            if (!installedOn(provider)) {
                provider.setSkyRenderer(SKY);
                provider.setCloudRenderer(NO_CLOUDS);
            }
        } else if (installedOn(provider)) {
            provider.setSkyRenderer(null);
            provider.setCloudRenderer(null);
        }
    }

    /** Цвет тумана вдали: цвет горизонта неба, с той же яркостью и оттенком, что и само небо (под водой и лавой туман не трогаем). */
    @SubscribeEvent
    public static void onFogColor(EntityViewRenderEvent.FogColors event) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null || !ModConfig.sky.fogFromSky || !installedOn(world.provider) || event.getState().getMaterial().isLiquid()) {
            return;
        }
        SkyState state = SkyState.get();
        if (state.current() == null) {
            return;
        }
        double fade = state.fade();
        float[] now = SkySphere.horizon(state.current());
        float[] old = state.previous() == null ? now : SkySphere.horizon(state.previous());
        double sun = world.getSunBrightnessFactor((float) event.getRenderPartialTicks());
        double bright = SkyLook.brightness(sun, ModConfig.sky.nightBrightness, ModConfig.sky.brightness);
        double[] tint = SkyLook.tint(sun);
        event.setRed((float) ((old[0] + (now[0] - old[0]) * fade) * bright * tint[0]));
        event.setGreen((float) ((old[1] + (now[1] - old[1]) * fade) * bright * tint[1]));
        event.setBlue((float) ((old[2] + (now[2] - old[2]) * fade) * bright * tint[2]));
    }
}
