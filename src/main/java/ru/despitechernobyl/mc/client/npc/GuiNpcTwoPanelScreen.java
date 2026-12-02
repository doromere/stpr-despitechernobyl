package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;

/**
 * Общая двухпанельная основа v2 для экранов покупки ({@link GuiNpcTrade}) и скупки ({@link GuiNpcBuyback}):
 * слева список и блок сделки, справа живой рюкзак игрока с нагрузкой и скроллом.
 */
@SideOnly(Side.CLIENT)
abstract class GuiNpcTwoPanelScreen extends GuiCanvasScreen {

    protected static final int[] PANEL_LEFT = {271, 152, 930, 880};
    protected static final int[] PANEL_PACK = {960, 152, 1619, 880};
    protected static final int PAD = 45;

    protected static final int TAB_X0 = 316;
    protected static final int TAB_Y0 = 222;
    protected static final int TAB_H = 34;
    protected static final int TAB_W = 108;
    protected static final int TAB_GAP = 8;

    protected static final int LIST_X = 316;
    protected static final int LIST_W = 556;
    protected static final int LIST_Y = 268;
    protected static final int ROW_H = 74;
    protected static final int CARD_H = 66;
    protected static final int VISIBLE_ROWS_LIST = 6;
    protected static final int LIST_SCROLL_X = 884;

    protected static final int[] BTN_BACK = {754, 796, 886, 846};

    protected static final int PACK_X = 1005;
    protected static final int GRID_Y = 236;
    protected static final int STEP = 64;
    protected static final int CELL = 58;
    protected static final int VISIBLE_PACK_ROWS = 8;

    protected static final int C_OK = 0xFF7FB77E;
    protected static final int C_ERR = 0xFFE5645A;

    protected final SmoothScroll scrollList = new SmoothScroll();
    protected final SmoothScroll scrollPack = new SmoothScroll();

    protected int hoveredRow = -1;
    protected int hoveredTab = -1;
    protected int hoveredPackX = -1;
    protected int hoveredPackY = -1;
    protected boolean overPack;
    protected boolean overBack;

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** Должен ли предмет в рюкзаке выглядеть затемнённым (например, неподходящим для скупки). */
    protected boolean isPackItemDimmed(PlacedItem item) {
        return false;
    }

    /** Выделен ли конкретный предмет в рюкзаке активной рамкой (например, выбран для продажи). */
    protected boolean isPackItemSelected(PlacedItem item) {
        return false;
    }

    protected void drawCategoryTabs(String[] labels, int activeTab) {
        for (int i = 0; i < labels.length; i++) {
            int x0 = TAB_X0 + i * (TAB_W + TAB_GAP);
            int x1 = x0 + TAB_W;
            boolean active = i == activeTab;
            boolean hover = hoveredTab == i;
            box(x0, TAB_Y0, x1, TAB_Y0 + TAB_H,
                    active ? C_ACCENT : (hover ? 0xFF282828 : C_CELL),
                    active ? C_ACCENT : (hover ? 0xFF6A6A6A : C_CELL_EDGE));
            textCentered(labels[i], (x0 + x1) / 2.0F, TAB_Y0 + 9, 11.5F,
                    active ? C_ON_ACCENT : C_TEXT, 0.2F, active, TAB_W - 10);
        }
    }

    protected void drawListScrollbar(int count, int viewH) {
        int max = maxListScroll(count);
        if (max == 0) {
            return;
        }
        drawRect(LIST_SCROLL_X, LIST_Y, LIST_SCROLL_X + 4, LIST_Y + viewH, 0xFF222222);
        int thumb = Math.max(24, viewH * VISIBLE_ROWS_LIST / count);
        int thumbY = LIST_Y + (int) Math.round((viewH - thumb) * scrollList.offset() / max);
        drawRect(LIST_SCROLL_X, thumbY, LIST_SCROLL_X + 4, thumbY + thumb, 0xFF8A8A8A);
    }

    protected void drawPackPanel(InventoryGrid grid) {
        int[] p = PANEL_PACK;
        int total = grid.getWidth() * grid.getHeight();
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, PAD, "02", up("ui.despitechernobyl.pack"),
                up("ui.despitechernobyl.cells"), (total - grid.freeCells()) + " / " + total);

        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = VISIBLE_PACK_ROWS * STEP - (STEP - CELL);
        scissor(PACK_X, GRID_Y, PACK_X + viewW, GRID_Y + viewH);
        int shift = scrollPack.pixels(STEP);
        for (int cx = 0; cx < grid.getWidth(); cx++) {
            for (int row = shift / STEP; row <= shift / STEP + VISIBLE_PACK_ROWS && row < grid.getHeight(); row++) {
                int x = PACK_X + cx * STEP;
                int y = GRID_Y + row * STEP - shift;
                box(x, y, x + CELL, y + CELL, C_CELL, C_CELL_EDGE);
            }
        }
        for (PlacedItem item : grid.items()) {
            int y = GRID_Y + item.getY() * STEP - shift;
            if (y + item.getHeight() * STEP <= GRID_Y || y >= GRID_Y + VISIBLE_PACK_ROWS * STEP) {
                continue;
            }
            int x = PACK_X + item.getX() * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            boolean dimmed = isPackItemDimmed(item);
            drawItemCell(item.getSpec(), x, y, w, h);
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, dimmed, item.isRotated());
            drawItemState(item.getSpec(), item.getState(), x, y, w);
            if (isPackItemSelected(item) || (overPack && grid.itemAt(hoveredPackX, hoveredPackY) == item)) {
                selectBox(x, y, x + w, y + h);
            }
        }
        endScissor();

        int max = maxPackScroll(grid);
        if (max > 0) {
            drawRect(1593, GRID_Y, 1597, GRID_Y + viewH, 0xFF222222);
            int thumb = Math.max(24, viewH * VISIBLE_PACK_ROWS / grid.getHeight());
            int thumbY = GRID_Y + (int) Math.round((viewH - thumb) * scrollPack.offset() / max);
            drawRect(1593, thumbY, 1597, thumbY + thumb, 0xFF8A8A8A);
        }
        drawLoadMeter(ClientInventoryState.get(), 1005, 1575, 782, 828);
    }

    protected void updateCommonHover(double dx, double dy, int tabCount, int visibleListSize, InventoryGrid pack) {
        hoveredTab = -1;
        for (int i = 0; i < tabCount; i++) {
            int x0 = TAB_X0 + i * (TAB_W + TAB_GAP);
            if (dx >= x0 && dx < x0 + TAB_W && dy >= TAB_Y0 && dy < TAB_Y0 + TAB_H) {
                hoveredTab = i;
                break;
            }
        }
        hoveredRow = -1;
        int listViewH = VISIBLE_ROWS_LIST * ROW_H - (ROW_H - CARD_H);
        if (dx >= LIST_X && dx < LIST_X + LIST_W && dy >= LIST_Y && dy < LIST_Y + listViewH) {
            int row = (int) Math.floor((dy - LIST_Y + scrollList.pixels(ROW_H)) / ROW_H);
            int localY = (int) (dy - LIST_Y + scrollList.pixels(ROW_H)) - row * ROW_H;
            if (row >= 0 && row < visibleListSize && localY <= CARD_H) {
                hoveredRow = row;
            }
        }
        overBack = in(dx, dy, BTN_BACK);

        overPack = dx >= PACK_X && dy >= GRID_Y
                && dx < PACK_X + pack.getWidth() * STEP
                && dy < GRID_Y + VISIBLE_PACK_ROWS * STEP;
        if (overPack) {
            hoveredPackX = (int) ((dx - PACK_X) / STEP);
            hoveredPackY = (int) Math.floor((dy - GRID_Y) / STEP + scrollPack.offset());
        } else {
            hoveredPackX = -1;
            hoveredPackY = -1;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_BACK) {
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_DIALOG));
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    protected String displayName(ItemSpec spec) {
        if (spec == null) {
            return "?";
        }
        String lang = mc.gameSettings.language;
        String fromJson = ItemNames.lookup(spec.getId(), lang);
        return fromJson != null && !fromJson.isEmpty() ? fromJson : stackFor(spec, 1).getDisplayName();
    }

    protected static int maxListScroll(int count) {
        return Math.max(0, count - VISIBLE_ROWS_LIST);
    }

    protected static int maxPackScroll(InventoryGrid grid) {
        return Math.max(0, grid.getHeight() - VISIBLE_PACK_ROWS);
    }

    protected static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }
}
