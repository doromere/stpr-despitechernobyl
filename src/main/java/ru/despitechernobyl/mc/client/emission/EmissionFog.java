package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.StormRules;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Красный туман выброса: чем выше сила бури, тем ближе вплотную подступает туман (на третьей стадии видно примерно на три четверти от обычного
 * в два с половиной раза меньше). Цвет тумана задаёт {@code SkyHandler} (красный, к третьей стадии кровавый). Меняет только туман в воздухе
 * главного мира: под водой и в лаве, в других измерениях, при выключенных эффектах ({@code ui.emissionFlash}) ничего не трогает.
 * Числа: {@link StormRules#fogEndScale}, {@link StormRules#fogStartScale}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionFog {

    private EmissionFog() {
    }

    @SubscribeEvent
    public static void onRenderFog(EntityViewRenderEvent.RenderFogEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        double intensity = EmissionStorm.intensity();
        if (mc.world == null || mc.world.provider.getDimension() != 0 || !ModConfig.ui.emissionFlash || intensity < 0.05
                || event.getState().getMaterial().isLiquid()) {
            return;
        }
        float far = event.getFarPlaneDistance();
        float end = (float) (far * StormRules.fogEndScale(intensity));
        GlStateManager.setFog(GlStateManager.FogMode.LINEAR);
        GlStateManager.setFogStart((float) (end * StormRules.fogStartScale(intensity)));
        GlStateManager.setFogEnd(end);
    }
}
