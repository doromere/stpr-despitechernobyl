package ru.despitechernobyl.mc.client.quickuse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.ui.RadialSelection;
import ru.despitechernobyl.core.ui.RadialWheelModel;
import ru.despitechernobyl.core.ui.RadialWheelModel.SectorEntry;
import ru.despitechernobyl.core.ui.RadialWheelModel.SectorType;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketQuickUse;
import ru.despitechernobyl.mc.network.PacketThrowBolt;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Круговое меню быстрого применения HUD v3 по макету автора (art/ui/new_circle.png):
 * - 8 фиксированных секторов: 1 Бинт, 2 Аптечка, 3 Антирад/препарат, 4 Еда, 5 Вода, 6 Граната, 7 Болт, 8 Пусто (+).
 * - Тонкое внешнее кольцо с 8 рисками, яркая белая дуга подсветки выбранного сектора,
 *   тёмный центральный диск с названием, количеством, характеристиками и подсказкой «[ЛКМ] Использовать».
 * - Применение работает и по клику ЛКМ, и при отпускании клавиши C (плюс клавиши 1..7).
 */
@SideOnly(Side.CLIENT)
public class GuiRadialMenu extends GuiCanvasScreen {

    private static final double CX = 960.0;
    private static final double CY = 540.0;

    // Пропорции строго по art/ui/new_circle.png (480x480), масштаб ~1.28 на холсте 1920x1080
    private static final double R_DISC = 136.0;
    private static final double R_DISC_INNER_RING = 128.0;
    private static final double DEAD_ZONE = 118.0;
    private static final double R_INNER = 148.0;
    private static final double R_OUTER = 274.0;
    private static final double R_HI_INNER = 281.0;
    private static final double R_HI_OUTER = 285.5;
    private static final double R_RING = 294.0;
    private static final double GAP = Math.toRadians(2.1);

    private static final int SECTORS = RadialWheelModel.SECTOR_COUNT;

    private final boolean holdToKeep;
    private List<SectorEntry> entries = new ArrayList<>();
    private int hover = -1;
    private int forcedHover = Integer.MIN_VALUE;
    private int ticksOpen;
    private boolean finished;

    /** @param holdToKeep true: меню открыто, пока зажата клавиша C (отпустили или нажали ЛКМ — применение и закрытие). */
    public GuiRadialMenu(boolean holdToKeep) {
        this.holdToKeep = holdToKeep;
    }

    @Override
    public void initGui() {
        updateCanvas();
        entries = RadialWheelModel.resolve(ClientInventoryState.get().getGrid());
        UiSounds.play(ModSounds.UI_OPEN, 0.6F, 1.2F);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** Только для проверок: зафиксировать выбранный сектор. */
    public void forceHover(int sector) {
        forcedHover = sector;
    }

    /** Применить выбранное в секторе {@code sector} и закрыть меню. */
    public void activate(int sector) {
        if (finished) {
            return;
        }
        finished = true;
        if (sector >= 0 && sector < entries.size()) {
            SectorEntry entry = entries.get(sector);
            boolean creativeBolt = entry.getType() == SectorType.BOLT && mc.player != null && mc.player.isCreative();
            if (entry.hasItem() || creativeBolt) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                if (entry.getType() == SectorType.BOLT) {
                    ModNetwork.CHANNEL.sendToServer(new PacketThrowBolt());
                } else if (entry.getItem().isUsable()) {
                    ModNetwork.CHANNEL.sendToServer(new PacketQuickUse(PacketQuickUse.MODE_ITEM, entry.getItem().getId()));
                }
            }
        }
        mc.displayGuiScreen(null);
    }

    @Override
    public void updateScreen() {
        ticksOpen++;
        // Обновляем количества на лету, если инвентарь синхронизировался
        entries = RadialWheelModel.resolve(ClientInventoryState.get().getGrid());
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
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
            int key = Keyboard.getEventKey();
            if (key >= Keyboard.KEY_1 && key <= Keyboard.KEY_8) {
                activate(key - Keyboard.KEY_1);
                return;
            }
        }
        super.handleKeyboardInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            updateCanvas();
            int sec = sectorAt(toDesignX(mouseX), toDesignY(mouseY));
            if (sec >= 0) {
                activate(sec);
            } else {
                finished = true;
                mc.displayGuiScreen(null);
            }
        } else if (mouseButton == 1) {
            finished = true;
            mc.displayGuiScreen(null);
        }
    }

    private int sectorAt(double dx, double dy) {
        return RadialSelection.sectorAt(dx - CX, dy - CY, SECTORS, DEAD_ZONE);
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        hover = forcedHover != Integer.MIN_VALUE ? forcedHover : sectorAt(dmx, dmy);

        drawRect(0, 0, width, height, 0x80000000);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();

        // 1. Тонкое внешнее кольцо с 8 короткими радиальными рисками между секторами
        ring(R_RING - 0.8, R_RING + 0.8, 0x55EAEAEA);
        drawOuterTicks();

        UiFont regular = UiFont.regular();
        UiFont bold = UiFont.bold();

        // 2. 8 секторов
        for (int i = 0; i < SECTORS; i++) {
            SectorEntry entry = i < entries.size() ? entries.get(i) : new SectorEntry(i, SectorType.EMPTY, null, 0);
            boolean emptySlot = entry.isEmptySlot();
            boolean creativeBolt = entry.getType() == SectorType.BOLT && mc.player != null && mc.player.isCreative();
            boolean has = entry.hasItem() || creativeBolt;
            boolean hovered = i == hover && !emptySlot;

            int fill;
            int edge;
            if (emptySlot) {
                fill = 0x7A2E2E2E;
                edge = 0x50686868;
            } else if (hovered) {
                fill = 0xEE2B2B2B;
                edge = 0xD8EAEAEA;
            } else if (has) {
                fill = HudV3Draw.C_BG; // 0xE01E1E1E — единый графит HUD v3
                edge = 0x70686868;
            } else {
                fill = 0xB8181818;
                edge = 0x48585858;
            }

            wedge(i, R_INNER, R_OUTER, fill);
            wedgeOutline(i, R_INNER, R_OUTER, edge);

            // Яркая белая внешняя дуга подсветки выбранного сектора (как на секторе 2 в new_circle.png)
            if (hovered) {
                wedge(i, R_HI_INNER, R_HI_OUTER, 0xFFEAEAEA);
            }

            double center = RadialSelection.centerAngle(i, SECTORS);
            // Номер сектора у ВНУТРЕННЕГО края (строго по new_circle.png)
            double rNum = R_INNER + 17.5;
            float nx = (float) (CX + Math.sin(center) * rNum);
            float ny = (float) (CY - Math.cos(center) * rNum);
            int numCol = hovered ? 0xFFFFFFFF : (emptySlot ? 0xFF555555 : 0xFF727272);
            (hovered ? bold : regular).drawMiddle(String.valueOf(i + 1), nx, ny, 11.5F, numCol, 0.0F);

            double rMid = (R_INNER + R_OUTER) * 0.5 + 8.0;
            float ix = (float) (CX + Math.sin(center) * rMid);
            float iy = (float) (CY - Math.cos(center) * rMid);

            if (emptySlot) {
                regular.drawMiddle("+", ix, iy, 22.0F, 0x557A7A7A, 0.0F);
            } else {
                ItemSpec displaySpec = entry.getItem();
                if (displaySpec == null && creativeBolt) {
                    displaySpec = ru.despitechernobyl.mc.inventory.ModItemCatalog.get().get("despitechernobyl:bolt");
                }
                if (displaySpec != null && has) {
                    // Показываем настоящую иконку предмета из игры (не заглушку!)
                    int itemSize = 54;
                    drawItem(displaySpec, 1, Math.round(ix - itemSize * 0.5F), Math.round(iy - itemSize * 0.5F), itemSize, itemSize, false, 48);
                } else {
                    // Если предмета нет в рюкзаке (или предмет ещё не добавлен в игру, как вода/граната) — тусклый силуэт-подсказка
                    ResourceLocation icon = iconFor(entry.getType());
                    boolean keepColor = entry.getType() == SectorType.MEDKIT;
                    int iconCol = keepColor ? 0x55FFFFFF : 0x55AAAAAA;
                    float iconSize = 32.0F;
                    HudV3Draw.drawIcon(icon, ix - iconSize * 0.5F, iy - iconSize * 0.5F, iconSize, iconSize, iconCol);
                }

                if (has) {
                    String cnt = (creativeBolt && !entry.hasItem()) ? "\u221e" : String.valueOf(entry.getCount());
                    regular.drawMiddle(cnt, ix + 22.0F + (cnt.length() - 1) * 3.5F, iy + 18.0F, 13.0F,
                            hovered ? 0xFFFFFFFF : 0xFFD0D0D0, 0.0F);
                }
            }
        }

        // 3. Центральный тёмный диск с двойным тонким контуром
        disc(R_DISC + 1.2, 0x99707070);
        disc(R_DISC, 0xF0181818);
        ring(R_DISC_INNER_RING - 0.6, R_DISC_INNER_RING + 0.6, 0x26EAEAEA);

        drawCenter(regular, bold);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawCenter(UiFont regular, UiFont bold) {
        // Короткая белая акцентная полоска сверху центрального диска (как на new_circle.png)
        drawRect((int) (CX - 15), (int) (CY - 98), (int) (CX + 15), (int) (CY - 96), 0xFFEAEAEA);

        if (hover < 0 || hover >= entries.size() || entries.get(hover).isEmptySlot()) {
            bold.drawCentered("БЫСТРОЕ МЕНЮ", (float) CX, (float) CY - 24.0F, 16.0F, 0xFFEAEAEA, 0.8F);
            regular.drawCentered("Наведите на сектор", (float) CX, (float) CY + 4.0F, 12.0F, 0xFF8A8A8A, 0.2F);
            regular.drawCentered("Отпустите C или ЛКМ", (float) CX, (float) CY + 24.0F, 11.0F, 0xFF6E6E6E, 0.2F);
            return;
        }

        SectorEntry entry = entries.get(hover);
        boolean creativeBolt = entry.getType() == SectorType.BOLT && mc.player != null && mc.player.isCreative();
        boolean available = entry.hasItem() || creativeBolt;
        String title = titleFor(entry).toUpperCase(Locale.ROOT);
        bold.drawCentered(title, (float) CX, (float) CY - 62.0F, 21.0F, 0xFFFFFFFF, 0.6F);

        String countLine = (creativeBolt && !entry.hasItem()) ? "\u221e" : ("\u00d7" + entry.getCount());
        regular.drawCentered(countLine, (float) CX, (float) CY - 32.0F, 15.0F,
                available ? 0xFFB8B8B8 : 0xFF686868, 0.2F);

        // Тонкий горизонтальный разделитель
        drawRect((int) (CX - 58), (int) (CY - 8), (int) (CX + 58), (int) (CY - 7), 0x38EAEAEA);

        // Строки характеристик
        List<StatRow> rows = statsFor(entry);
        for (int i = 0; i < Math.min(2, rows.size()); i++) {
            StatRow row = rows.get(i);
            float y = (float) CY + 8.0F + i * 21.0F;
            if (row.value.isEmpty()) {
                regular.drawCentered(row.label, (float) CX, y, 12.0F, row.valColor, 0.3F);
            } else {
                float lw = regular.width(row.label, 12.0F, 0.4F);
                float vw = bold.width(row.value, 13.0F, 0.2F);
                float x = (float) CX - (lw + 8.0F + vw) * 0.5F;
                regular.draw(row.label, x, y, 12.0F, 0xFF8A8A8A, 0.4F);
                bold.draw(row.value, x + lw + 8.0F, y - 0.5F, 13.0F, row.valColor, 0.2F);
            }
        }

        // Нижняя подсказка: рамка [ЛКМ] + Использовать
        if (available) {
            String keyStr = "ЛКМ";
            String useStr = entry.getType() == SectorType.BOLT ? "Бросить" : "Использовать";
            float kw = Math.max(44.0F, bold.width(keyStr, 11.5F, 0.4F) + 16.0F);
            float uw = regular.width(useStr, 12.5F, 0.2F);
            float gx = (float) CX - (kw + 10.0F + uw) * 0.5F;
            int hy = (int) (CY + 72.0F);
            int bx0 = Math.round(gx);
            int bx1 = Math.round(gx + kw);
            int by0 = hy - 12;
            int by1 = hy + 12;
            drawRect(bx0, by0, bx1, by1, 0xB0161616);
            drawRect(bx0, by0, bx1, by0 + 1, 0xAAAEAEAE);
            drawRect(bx0, by1 - 1, bx1, by1, 0xAAAEAEAE);
            drawRect(bx0, by0, bx0 + 1, by1, 0xAAAEAEAE);
            drawRect(bx1 - 1, by0, bx1, by1, 0xAAAEAEAE);
            bold.drawMiddle(keyStr, (bx0 + bx1) * 0.5F, hy, 11.5F, 0xFFEAEAEA, 0.4F);
            regular.draw(useStr, bx1 + 10.0F, hy - 6.0F, 12.5F, 0xFFD0D0D0, 0.2F);
        } else {
            regular.drawCentered("Нет в рюкзаке", (float) CX, (float) CY + 66.0F, 12.0F, 0xFF707070, 0.2F);
        }
    }

    private static final class StatRow {
        final String label;
        final String value;
        final int valColor;

        StatRow(String label, String value, int valColor) {
            this.label = label;
            this.value = value;
            this.valColor = valColor;
        }
    }

    private List<StatRow> statsFor(SectorEntry entry) {
        List<StatRow> list = new ArrayList<>();
        if (entry.getType() == SectorType.BOLT) {
            list.add(new StatRow("ПРОВЕРКА АНОМАЛИЙ", "", 0xFFB0B0B0));
            return list;
        }
        if (entry.getType() == SectorType.WATER && !entry.hasItem()) {
            list.add(new StatRow("СКОРО В ИГРЕ", "", 0xFF707070));
            return list;
        }
        if (entry.getType() == SectorType.GRENADE && !entry.hasItem()) {
            list.add(new StatRow("СКОРО В ИГРЕ", "", 0xFF707070));
            return list;
        }
        ItemSpec spec = entry.getItem();
        if (spec == null) {
            return list;
        }
        if (spec.getHeal() > 0.0) {
            int hpPct = (int) Math.round(spec.getHeal() / 20.0 * 100.0);
            list.add(new StatRow("ЗДОРОВЬЕ", "+" + hpPct, HudV3Draw.C_STATUS_GREEN));
        }
        if (spec.getBleedCure() > 0.0) {
            list.add(new StatRow("КРОВОТЕЧЕНИЕ", "-" + (int) Math.round(spec.getBleedCure()) + "%", 0xFFEAEAEA));
        }
        if (spec.getRadiationCure() > 0.0) {
            list.add(new StatRow("РАДИАЦИЯ", "-" + (int) Math.round(spec.getRadiationCure()), HudV3Draw.C_STATUS_GREEN));
        }
        if (spec.getToxicCure() > 0.0) {
            list.add(new StatRow("ХИМИЯ", "-" + (int) Math.round(spec.getToxicCure()), HudV3Draw.C_STATUS_GREEN));
        }
        if (spec.getPsiCure() > 0.0) {
            list.add(new StatRow("ПСИ-ПОЛЕ", "-" + (int) Math.round(spec.getPsiCure()), HudV3Draw.C_STATUS_GREEN));
        }
        if (spec.getThermalCure() > 0.0) {
            list.add(new StatRow("ЖАР", "-" + (int) Math.round(spec.getThermalCure()), HudV3Draw.C_STATUS_GREEN));
        }
        if (spec.getUse().getFoodHunger() > 0.0) {
            list.add(new StatRow("СЫТОСТЬ", "+" + (int) Math.round(spec.getUse().getFoodHunger()), HudV3Draw.C_STATUS_GREEN));
        }
        return list;
    }

    private String titleFor(SectorEntry entry) {
        if (entry.getItem() != null) {
            return stackFor(entry.getItem(), 1).getDisplayName();
        }
        switch (entry.getType()) {
            case BANDAGE: return "Бинт";
            case MEDKIT: return "Аптечка";
            case ANTIRAD: return "Антирад";
            case FOOD: return "Еда";
            case WATER: return "Вода";
            case GRENADE: return "Граната";
            case BOLT: return "Болт";
            default: return "";
        }
    }

    private static ResourceLocation iconFor(SectorType type) {
        switch (type) {
            case BANDAGE: return HudV3Draw.ICON_SLOT_BANDAGE;
            case MEDKIT: return HudV3Draw.ICON_SLOT_MEDKIT;
            case ANTIRAD: return HudV3Draw.ICON_SLOT_ANTIRAD;
            case FOOD: return HudV3Draw.ICON_SLOT_FOOD;
            case WATER: return HudV3Draw.ICON_RADIAL_WATER;
            case GRENADE: return HudV3Draw.ICON_RADIAL_GRENADE;
            case BOLT: return HudV3Draw.ICON_RADIAL_BOLT;
            default: return HudV3Draw.ICON_SLOT_BANDAGE;
        }
    }

    // ---------------------------------------------------------------- GL-геометрия

    private void drawOuterTicks() {
        GlStateManager.disableTexture2D();
        GL11.glLineWidth(1.2F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < SECTORS; i++) {
            double ang = (i + 0.5) * Math.PI * 2.0 / SECTORS;
            double sx = Math.sin(ang);
            double cy = -Math.cos(ang);
            buf.pos(CX + sx * (R_RING - 7.0), CY + cy * (R_RING - 7.0), 0.0).color(0.85F, 0.85F, 0.85F, 0.55F).endVertex();
            buf.pos(CX + sx * R_RING, CY + cy * R_RING, 0.0).color(0.85F, 0.85F, 0.85F, 0.55F).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    private void ring(double r0, double r1, int argb) {
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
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

    private void wedge(int index, double r0, double r1, int argb) {
        double center = RadialSelection.centerAngle(index, SECTORS);
        double half = Math.PI / SECTORS - GAP;
        int steps = Math.max(2, (int) Math.ceil(half * 2.0 / Math.toRadians(2.0)));
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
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

    private void wedgeOutline(int index, double r0, double r1, int argb) {
        double center = RadialSelection.centerAngle(index, SECTORS);
        double half = Math.PI / SECTORS - GAP;
        int steps = Math.max(2, (int) Math.ceil(half * 2.0 / Math.toRadians(2.5)));
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        GlStateManager.disableTexture2D();
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        for (int s = 0; s <= steps; s++) {
            double t = center - half + (half * 2.0) * s / steps;
            buf.pos(CX + Math.sin(t) * r1, CY - Math.cos(t) * r1, 0.0).color(r, g, b, a).endVertex();
        }
        for (int s = steps; s >= 0; s--) {
            double t = center - half + (half * 2.0) * s / steps;
            buf.pos(CX + Math.sin(t) * r0, CY - Math.cos(t) * r0, 0.0).color(r, g, b, a).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
    }

    private void disc(double radius, int argb) {
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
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
