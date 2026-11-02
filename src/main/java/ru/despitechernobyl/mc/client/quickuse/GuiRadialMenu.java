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
import ru.despitechernobyl.mc.client.ui.UiFont;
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
    // геометрия макета v2 (520 на 520) в масштабе 1.5: сектора от 168 до 342, диск 150, тонкое кольцо снаружи
    private static final double R_INNER = 168.0;
    private static final double R_OUTER = 342.0;
    private static final double R_DISC = 150.0;
    private static final double R_RING = 368.0;
    private static final double DEAD_ZONE = 110.0;
    private static final double GAP = Math.toRadians(1.7);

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

        ring(R_RING - 1.5, R_RING + 1.5, 0xFF8C8C8C); // тонкое кольцо снаружи
        UiFont regular = UiFont.regular();
        UiFont bold = UiFont.bold();
        for (int i = 0; i < sectors; i++) {
            boolean has = i < items.size();
            boolean on = i == hover && has;
            if (on) {
                wedge(i, R_RING - 3.0, R_RING + 3.0, C_ACCENT); // выбранный сектор подсвечивает дугу на кольце
            }
            wedge(i, R_INNER, R_OUTER, on ? C_ACCENT : (has ? 0xF0262626 : 0xE01C1C1C));
            double center = RadialSelection.centerAngle(i, sectors);
            // номер сектора у внешнего края со стороны начала
            double na = center - (Math.PI / sectors - GAP) * 0.62;
            regular.drawMiddle(String.valueOf(i + 1), (float) (CX + Math.sin(na) * (R_OUTER - 26)), (float) (CY - Math.cos(na) * (R_OUTER - 26)), 13 * ts(),
                    on ? C_ON_ACCENT : 0xFF6A6A6A, 0.0F);
            double r = (R_INNER + R_OUTER) / 2.0 + 4.0;
            int ix = (int) Math.round(CX + Math.sin(center) * r);
            int iy = (int) Math.round(CY - Math.cos(center) * r);
            if (has) {
                int size = 120;
                drawItem(items.get(i), 1, ix - size / 2, iy - size / 2, size, size, false, 104);
                String total = String.valueOf(ClientInventoryState.get().getGrid().totalCount(items.get(i).getId()));
                bold.drawMiddle(total, ix + 44 + (float) (total.length() - 1) * 4, iy + 36, 17 * ts(), on ? C_ON_ACCENT : C_TEXT, 0.0F);
            } else {
                bold.drawMiddle("+", ix, iy, 26 * ts(), 0xFF454545, 0.0F);
            }
        }
        disc(R_DISC + 1.5, 0xFF2E2E2E); // диск в центре с тонкой кромкой
        disc(R_DISC, 0xFF1B1B1B);
        drawCenter();

        GlStateManager.popMatrix();
    }

    /** Центр: название, число в рюкзаке, действие предмета и подсказка, что делать. */
    private void drawCenter() {
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        if (items.isEmpty()) {
            textCentered(up("ui.despitechernobyl.radial.empty"), (float) CX, (float) CY - 12, 17, C_LABEL, 0.0F, true, 230.0F);
            return;
        }
        if (hover < 0 || hover >= items.size()) {
            textCentered(up("ui.despitechernobyl.radial.hint"), (float) CX, (float) CY - 10, 15, C_LABEL, 0.5F, false, 230.0F);
            return;
        }
        ItemSpec spec = items.get(hover);
        String name = stackFor(spec, 1).getDisplayName();
        textCentered(name, (float) CX, (float) CY - 78, 30, C_TEXT, 0.0F, true, 250.0F);
        int total = ClientInventoryState.get().getGrid().totalCount(spec.getId());
        textCentered("\u00d7" + total, (float) CX, (float) CY - 40, 22, C_ACCENT, 0.0F, true, 0.0F);
        List<String[]> stats = new java.util.ArrayList<>();
        if (spec.getHeal() > 0.0) {
            stats.add(new String[] {"heal", "+" + (int) Math.round(spec.getHeal() / 20.0 * 100.0) + "%"});
        }
        if (spec.getRadiationCure() > 0.0) {
            stats.add(new String[] {"cure", "\u2212" + (int) spec.getRadiationCure()});
        }
        if (spec.getToxicCure() > 0.0) {
            stats.add(new String[] {"toxic", "\u2212" + (int) spec.getToxicCure()});
        }
        if (spec.getPsiCure() > 0.0) {
            stats.add(new String[] {"psi", "\u2212" + (int) spec.getPsiCure()});
        }
        if (spec.getThermalCure() > 0.0) {
            stats.add(new String[] {"thermal", "\u2212" + (int) spec.getThermalCure()});
        }
        if (spec.getUse().getFoodHunger() > 0.0) {
            stats.add(new String[] {"food", "+" + (int) spec.getUse().getFoodHunger()});
        }
        int line = 0;
        for (String[] st : stats) {
            if (line >= 3) {
                break;
            }
            String label = up("ui.despitechernobyl.radial.stat." + st[0]);
            float lw = textWidth(label, 14, 0.5F, false);
            float vw = textWidth(st[1], 15, 0.0F, true);
            float x = (float) CX - (lw + 12 + vw) / 2.0F;
            float y = (float) CY - 4 + 26 * line++;
            textMiddleLeft(label, x, y, 14, C_LABEL, 0.5F, false, 0.0F);
            textMiddleLeft(st[1], x + lw + 12, y, 15, C_TEXT, 0.0F, true, 0.0F);
        }
        // подсказка: клавиша на белой плашке и подпись
        String key = up("ui.despitechernobyl.radial.key");
        String use = up("ui.despitechernobyl.radial.use").toLowerCase(Locale.ROOT);
        float kw = Math.max(40.0F, textWidth(key, 12, 0.5F, true) + 18);
        float uw = textWidth(use, 13, 0.5F, false);
        float gx = (float) CX - (kw + 10 + uw) / 2.0F;
        int hy = (int) CY + 70;
        drawRect(Math.round(gx), hy - 12, Math.round(gx + kw), hy + 12, C_ACCENT);
        bold.drawMiddle(key, gx + kw / 2.0F, hy, 12 * ts(), C_ON_ACCENT, 0.5F);
        textMiddleLeft(use, gx + kw + 10, hy, 13, C_LABEL, 0.5F, false, 0.0F);
    }

    /** Полное кольцо между радиусами. */
    private void ring(double r0, double r1, int argb) {
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull(); // порядок обхода вершин у кругов и секторов не важен
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int s = 0; s <= 144; s++) {
            double t = Math.PI * 2.0 * s / 144;
            buf.pos(CX + Math.sin(t) * r1, CY - Math.cos(t) * r1, 0.0).color(r, g, b, a).endVertex();
            buf.pos(CX + Math.sin(t) * r0, CY - Math.cos(t) * r0, 0.0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
        if (cull) {
            GlStateManager.enableCull();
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
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull(); // порядок обхода вершин у кругов и секторов не важен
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
        if (cull) {
            GlStateManager.enableCull();
        }
    }

    /** Круг с центром в середине экрана. */
    private void disc(double radius, int argb) {
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull(); // порядок обхода вершин у кругов и секторов не важен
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
        if (cull) {
            GlStateManager.enableCull();
        }
    }
}
