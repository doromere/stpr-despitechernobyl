package ru.despitechernobyl.mc.client.quickuse;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.QuickUse;
import ru.despitechernobyl.core.ui.RadialSelection;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuickUse;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Круговое меню быстрого применения (зажатая клавиша C). В круге все применяемые предметы из рюкзака (лечение, антирад, еда),
 * по одному на вид, в постоянном порядке. Курсор начинается в центре: уведите его к нужному сектору и отпустите клавишу
 * (или нажмите левую кнопку мыши). Отпустили в центре или нажали Esc: ничего не происходит.
 * Игра при этом не ставится на паузу.
 */
@SideOnly(Side.CLIENT)
public class GuiRadialMenu extends GuiCanvasScreen {

    private static final double CX = 960.0;
    private static final double CY = 540.0;
    private static final double R_INNER = 125.0;
    private static final double R_OUTER = 340.0;
    private static final double DEAD_ZONE = 85.0;
    private static final double GAP = Math.toRadians(1.6);

    private final boolean holdToKeep;
    private List<ItemSpec> items;
    private int sectors;
    private int hover = -1;
    private int forcedHover = Integer.MIN_VALUE;
    private int ticksOpen;
    private boolean finished;

    /** @param holdToKeep true: меню живёт, пока зажата клавиша (отпустили: выбранное применяется и меню закрывается). */
    public GuiRadialMenu(boolean holdToKeep) {
        this.holdToKeep = holdToKeep;
    }

    @Override
    public void initGui() {
        updateCanvas();
        sectors = Math.max(5, Math.min(8, ModConfig.ui.radialSlots));
        items = QuickUse.wheelItems(ClientInventoryState.get().getGrid(), sectors);
        UiSounds.play(ModSounds.UI_OPEN, 0.6F, 1.2F);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** Только для проверок: зафиксировать выбранный сектор, как будто курсор стоит над ним. */
    public void forceHover(int sector) {
        forcedHover = sector;
    }

    /** Применить выбранное в секторе {@code sector} (если там есть предмет) и закрыть меню. */
    public void activate(int sector) {
        if (finished) {
            return;
        }
        finished = true;
        if (sector >= 0 && sector < items.size()) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ModNetwork.CHANNEL.sendToServer(new PacketQuickUse(PacketQuickUse.MODE_ITEM, items.get(sector).getId()));
        }
        mc.displayGuiScreen(null);
    }

    @Override
    public void updateScreen() {
        ticksOpen++;
        // запасная проверка: если событие отпускания клавиши пропустили, смотрим на состояние самой клавиши
        if (holdToKeep && ticksOpen > 2 && !Keyboard.isKeyDown(QuickUseKey.USE.getKeyCode())) {
            activate(hover);
        }
    }

    @Override
    public void handleKeyboardInput() throws IOException {
        if (holdToKeep && !Keyboard.getEventKeyState() && Keyboard.getEventKey() == QuickUseKey.USE.getKeyCode()) {
            activate(hover);
            return;
        }
        super.handleKeyboardInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            updateCanvas();
            activate(sectorAt(toDesignX(mouseX), toDesignY(mouseY)));
        }
    }

    private int sectorAt(double dx, double dy) {
        return RadialSelection.sectorAt(dx - CX, dy - CY, sectors, DEAD_ZONE);
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        hover = forcedHover != Integer.MIN_VALUE ? forcedHover : sectorAt(dmx, dmy);

        drawRect(0, 0, width, height, 0x99000000);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        for (int i = 0; i < sectors; i++) {
            boolean has = i < items.size();
            if (i == hover && has) {
                wedge(i, R_INNER - 3, R_OUTER + 3, 0xFFB8B8B8); // светлая окантовка выбранного сектора
            }
            int color = !has ? 0xE0141414 : (i == hover ? 0xF0303030 : 0xEC1D1D1D);
            wedge(i, R_INNER, R_OUTER, color);
        }
        for (int i = 0; i < items.size(); i++) {
            double a = RadialSelection.centerAngle(i, sectors);
            double r = (R_INNER + R_OUTER) / 2.0;
            int ix = (int) Math.round(CX + Math.sin(a) * r);
            int iy = (int) Math.round(CY - Math.cos(a) * r);
            int size = 150;
            int total = ClientInventoryState.get().getGrid().totalCount(items.get(i).getId());
            drawItem(items.get(i), total, ix - size / 2, iy - size / 2, size, size, false, 112);
        }
        disc(R_INNER - 16, 0xFA121212); // центр: тёмный диск для подписи
        drawCenter();

        GlStateManager.popMatrix();
    }

    private void drawCenter() {
        if (items.isEmpty()) {
            textCentered(up("ui.despitechernobyl.radial.empty"), (float) CX, (float) CY - 12, 17, C_LABEL, 3.0F, true, 200.0F);
            return;
        }
        if (hover >= 0 && hover < items.size()) {
            ItemSpec spec = items.get(hover);
            String name = stackFor(spec, 1).getDisplayName().toUpperCase(Locale.ROOT);
            textCentered(name, (float) CX, (float) CY - 40, 17, C_TEXT, 2.0F, true, 230.0F);
            int line = 0;
            if (spec.getHeal() > 0.0) {
                textCentered(I18n.format("ui.despitechernobyl.radial.heal", (int) Math.round(spec.getHeal() / 20.0 * 100.0)), (float) CX,
                        (float) CY - 8 + 22 * line++, 14, C_LABEL, 0.0F, false, 230.0F);
            }
            if (spec.getRadiationCure() > 0.0) {
                textCentered(I18n.format("ui.despitechernobyl.radial.cure", (int) spec.getRadiationCure()), (float) CX,
                        (float) CY - 8 + 22 * line++, 14, C_LABEL, 0.0F, false, 230.0F);
            }
            if (spec.getUse().getFoodHunger() > 0.0) {
                textCentered(I18n.format("ui.despitechernobyl.radial.food", (int) spec.getUse().getFoodHunger()), (float) CX,
                        (float) CY - 8 + 22 * line, 14, C_LABEL, 0.0F, false, 230.0F);
            }
        } else {
            textCentered(up("ui.despitechernobyl.radial.hint"), (float) CX, (float) CY - 10, 13, C_LABEL, 3.0F, false, 220.0F);
        }
    }

    /** Заливает кольцевой сектор между радиусами; сектор {@code index} из {@link #sectors}, по бокам небольшой зазор. */
    private void wedge(int index, double r0, double r1, int argb) {
        double center = RadialSelection.centerAngle(index, sectors);
        double half = Math.PI / sectors - GAP;
        int steps = Math.max(2, (int) Math.ceil(half * 2.0 / Math.toRadians(2.0)));
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int s = 0; s <= steps; s++) {
            double t = center - half + (half * 2.0) * s / steps;
            buf.pos(CX + Math.sin(t) * r1, CY - Math.cos(t) * r1, 0.0).color(r, g, b, a).endVertex();
            buf.pos(CX + Math.sin(t) * r0, CY - Math.cos(t) * r0, 0.0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    /** Круг с центром в середине экрана. */
    private void disc(double radius, int argb) {
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buf.pos(CX, CY, 0.0).color(r, g, b, a).endVertex();
        for (int s = 0; s <= 72; s++) {
            double t = Math.PI * 2.0 * s / 72;
            buf.pos(CX + Math.sin(t) * radius, CY - Math.cos(t) * radius, 0.0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }
}
