package ru.despitechernobyl.mc.client.radiation;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketRadiationZoneEdit;
import ru.despitechernobyl.mc.radiation.TileEntityRadiationZone;

/**
 * Окно настройки маркера зоны радиации (правый клик по маркеру в творческом режиме).
 * Каждое нажатие сразу отправляется на сервер, сфера вокруг маркера меняется на глазах.
 * Простой вид на стандартных кнопках: оформим под стиль игры позже.
 */
@SideOnly(Side.CLIENT)
public class GuiRadiationZone extends GuiScreen {

    private static final int[] RADIUS_STEPS = {-10, -1, 1, 10};
    private static final int ID_LEVEL = 10;
    private static final int ID_TYPE = 20;
    private static final int ID_CLOSE = 99;

    private final BlockPos pos;
    private int radius = 10;
    private int level = 1;
    private int kind; // 0 радиация, 1 химия, 2 пси-излучение, 3 жар
    private GuiButton typeButton;

    public GuiRadiationZone(BlockPos pos) {
        this.pos = pos;
        TileEntity tile = client().world.getTileEntity(pos);
        if (tile instanceof TileEntityRadiationZone) {
            radius = ((TileEntityRadiationZone) tile).getRadius();
            level = ((TileEntityRadiationZone) tile).getLevel();
            ru.despitechernobyl.core.radiation.HazardType hazard = ((TileEntityRadiationZone) tile).getHazard();
            kind = hazard == ru.despitechernobyl.core.radiation.HazardType.CHEMICAL ? 1 : hazard == ru.despitechernobyl.core.radiation.HazardType.PSIONIC ? 2
                    : hazard == ru.despitechernobyl.core.radiation.HazardType.THERMAL ? 3 : 0;
        }
    }

    private static net.minecraft.client.Minecraft client() {
        return net.minecraft.client.Minecraft.getMinecraft();
    }

    @Override
    public void initGui() {
        int cx = width / 2;
        int top = height / 2 - 50;
        for (int i = 0; i < RADIUS_STEPS.length; i++) {
            String label = (RADIUS_STEPS[i] > 0 ? "+" : "") + RADIUS_STEPS[i];
            buttonList.add(new GuiButton(i, cx - 100 + i * 52, top + 20, 48, 20, label));
        }
        for (int l = 1; l <= 5; l++) {
            buttonList.add(new GuiButton(ID_LEVEL + l, cx - 100 + (l - 1) * 42, top + 66, 38, 20, String.valueOf(l)));
        }
        typeButton = new GuiButton(ID_TYPE, cx - 100, top + 92, 200, 20, typeLabel());
        buttonList.add(typeButton);
        buttonList.add(new GuiButton(ID_CLOSE, cx - 50, top + 124, 100, 20, I18n.format("gui.done")));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_CLOSE) {
            mc.displayGuiScreen(null);
            return;
        }
        if (button.id == ID_TYPE) {
            kind = (kind + 1) % 4;
            typeButton.displayString = typeLabel();
        } else if (button.id >= ID_LEVEL && button.id <= ID_LEVEL + 5) {
            level = button.id - ID_LEVEL;
        } else if (button.id >= 0 && button.id < RADIUS_STEPS.length) {
            radius = Math.max(TileEntityRadiationZone.MIN_RADIUS, Math.min(TileEntityRadiationZone.MAX_RADIUS, radius + RADIUS_STEPS[button.id]));
        }
        ModNetwork.CHANNEL.sendToServer(new PacketRadiationZoneEdit(pos, radius, level, kind));
    }

    private String typeLabel() {
        return I18n.format(kind == 1 ? "ui.despitechernobyl.zone.type.chemical" : kind == 2 ? "ui.despitechernobyl.zone.type.psi"
                : kind == 3 ? "ui.despitechernobyl.zone.type.thermal" : "ui.despitechernobyl.zone.type.radiation");
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = height / 2 - 50;
        drawCenteredString(fontRenderer, I18n.format("ui.despitechernobyl.zone.title"), cx, top - 10, 0xFFFFFF);
        drawCenteredString(fontRenderer, I18n.format("ui.despitechernobyl.zone.radius", radius), cx, top + 8, 0xCCCCCC);
        drawCenteredString(fontRenderer, I18n.format("ui.despitechernobyl.zone.level", level), cx, top + 54, 0xCCCCCC);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
