package ru.despitechernobyl.mc.client.container;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.inventory.ContainerAction;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.GridTransfer;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.MoveResult;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.inventory.InventoryScreenHandler;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketContainerAction;
import ru.despitechernobyl.mc.network.PacketContainerClose;
import ru.despitechernobyl.mc.network.PacketInventoryAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно контейнера (ящик, шкафчик) по макету автора: слева сетка контейнера, справа рюкзак. Рисуется на «виртуальном холсте» 1920×1080,
 * как инвентарь.
 *
 * Управление: клик берёт предмет, клик по месту кладёт (в любую из двух сеток), правая кнопка отменяет. Быстрый перенос в другую сетку:
 * клавиша F над предметом или Shift + зажатая левая кнопка, ведя курсор по предметам. Клавиша R или кнопка «Взять всё» забирает всё,
 * что поместится в рюкзак. Окно ничего не меняет само: оно шлёт серверу запросы и показывает то, что сервер прислал.
 */
@SideOnly(Side.CLIENT)
public class GuiContainerGrid extends GuiCanvasScreen {

    // --- макет
    private static final int[] PANEL_CHEST = {271, 152, 930, 880};
    private static final int[] PANEL_PACK = {960, 152, 1619, 880};
    private static final int CHEST_X = 316;
    private static final int PACK_X = 1005;
    private static final int GRID_Y = 236;
    private static final int STEP = 64;
    private static final int CELL = 58;
    private static final int VISIBLE_ROWS = 8;
    private static final int[] BUTTON = {733, 766, 886, 810};
    private static final int[] SORT_CHEST = {690, 172, 820, 202};
    private static final int[] SORT_PACK = {1360, 172, 1490, 202};

    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_CHEST = 2;
    private static final int HIT_PACK = 3;
    private static final int HIT_BUTTON = 4;
    private static final int HIT_SORT_CHEST = 5;
    private static final int HIT_SORT_PACK = 6;

    private final SmoothScroll scrollChest = new SmoothScroll();
    private final SmoothScroll scrollPack = new SmoothScroll();

    // --- что игрок «держит» в руке (предмет остаётся на месте до ответа сервера)
    private boolean holding;
    private boolean heldFromChest;
    private int heldX;
    private int heldY;
    private int heldOffX;
    private int heldOffY;
    private ItemSpec heldSpec;
    private int heldCount;
    private boolean heldRotated; // предмет в руке повёрнут (R)
    private boolean heldSplit; // в руке только часть стопки (правая кнопка или Ctrl+клик)

    private int hitType;
    private int hitX;
    private int hitY;

    /** Стопки, уже отправленные быстрым переносом за это движение мыши с Shift (чтобы не слать одну и ту же дважды). */
    private final Set<Long> swept = new HashSet<>();

    private InventoryGrid scratchChest;
    private InventoryGrid scratchPack;
    private int scratchKey = Integer.MIN_VALUE;
    private boolean scratchValid;

    private boolean openSoundPlayed;

    @Override
    public void initGui() {
        updateCanvas();
        if (!openSoundPlayed) {
            openSoundPlayed = true;
            UiSounds.play(ModSounds.UI_OPEN);
        }
    }

    @Override
    public void onGuiClosed() {
        UiSounds.play(ModSounds.UI_CLOSE);
        ModNetwork.CHANNEL.sendToServer(new PacketContainerClose());
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private InventoryGrid chest() {
        return ClientContainerState.getGrid();
    }

    private InventoryGrid pack() {
        return ClientInventoryState.get().getGrid();
    }

    private int chestVisibleRows() {
        return Math.min(VISIBLE_ROWS, chest().getHeight());
    }

    private int maxScroll(InventoryGrid grid) {
        return Math.max(0, grid.getHeight() - VISIBLE_ROWS);
    }

    // ---------------------------------------------------------------- попадание

    private static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }

    private void updateHit(double dx, double dy) {
        hitType = HIT_NONE;
        InventoryGrid chest = chest();
        InventoryGrid pack = pack();
        if (dx >= CHEST_X && dy >= GRID_Y && dx < CHEST_X + chest.getWidth() * STEP && dy < GRID_Y + chestVisibleRows() * STEP) {
            hitType = HIT_CHEST;
            hitX = (int) ((dx - CHEST_X) / STEP);
            hitY = (int) Math.floor((dy - GRID_Y) / STEP + scrollChest.offset());
        } else if (dx >= PACK_X && dy >= GRID_Y && dx < PACK_X + pack.getWidth() * STEP && dy < GRID_Y + VISIBLE_ROWS * STEP) {
            hitType = HIT_PACK;
            hitX = (int) ((dx - PACK_X) / STEP);
            hitY = (int) Math.floor((dy - GRID_Y) / STEP + scrollPack.offset());
        } else if (in(dx, dy, BUTTON)) {
            hitType = HIT_BUTTON;
        } else if (in(dx, dy, SORT_CHEST)) {
            hitType = HIT_SORT_CHEST;
        } else if (in(dx, dy, SORT_PACK)) {
            hitType = HIT_SORT_PACK;
        } else if (in(dx, dy, PANEL_CHEST) || in(dx, dy, PANEL_PACK)) {
            hitType = HIT_PANEL;
        }
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        updateCanvas();
        if (mouseButton == 1) {
            if (holding) {
                holding = false; // правая кнопка с предметом в руке отменяет перенос
            } else {
                clickDesign(toDesignX(mouseX), toDesignY(mouseY), false, true); // без предмета берёт половину стопки
            }
            return;
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        clickDesign(toDesignX(mouseX), toDesignY(mouseY), isShiftKeyDown(), isCtrlKeyDown());
    }

    /** Клик левой кнопкой в координатах макета (отдельный метод, чтобы его можно было проверить без мыши). */
    public void clickDesign(double dx, double dy, boolean shift) {
        clickDesign(dx, dy, shift, false);
    }

    /** {@code split}: взять половину стопки (Ctrl+клик или правая кнопка). */
    public void clickDesign(double dx, double dy, boolean shift, boolean split) {
        updateHit(dx, dy);
        if (hitType == HIT_BUTTON) {
            takeAll();
            return;
        }
        if ((hitType == HIT_SORT_CHEST || hitType == HIT_SORT_PACK) && !holding) {
            holding = false;
            send(hitType == HIT_SORT_CHEST ? ContainerAction.sortContainer() : ContainerAction.sortPlayer());
            return;
        }
        if (shift && !holding) {
            swept.clear();
            quickTransferHovered(true);
            return;
        }
        if (!holding) {
            pickUp(split);
        } else {
            putDown();
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (clickedMouseButton == 0 && isShiftKeyDown() && !holding) {
            updateCanvas();
            updateHit(toDesignX(mouseX), toDesignY(mouseY));
            quickTransferHovered(true);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        swept.clear();
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            updateCanvas();
            double dx = toDesignX(Mouse.getEventX() * width / mc.displayWidth);
            int delta = wheel > 0 ? -1 : 1;
            if (dx >= PANEL_PACK[0]) {
                scrollPack.by(delta, maxScroll(pack()));
            } else {
                scrollChest.by(delta, maxScroll(chest()));
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == mc.gameSettings.keyBindInventory.getKeyCode() || keyCode == InventoryScreenHandler.OPEN.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_R) {
            if (holding) {
                rotateHeld(); // с предметом в руке R поворачивает его, без предмета забирает всё
            } else {
                takeAll();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_F && !holding) {
            quickTransferHovered(false);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    // ---------------------------------------------------------------- действия

    private void send(ContainerAction action) {
        UiSounds.play(ModSounds.ITEM_MOVE);
        ModNetwork.CHANNEL.sendToServer(new PacketContainerAction(action));
    }

    /** Поворачивает предмет в руке на 90 градусов (если он не квадратный и поворачиваемый); положение курсора внутри предмета пересчитывается. */
    public void rotateHeld() {
        if (!holding || !heldSpec.isRotatable() || heldSpec.getWidth() == heldSpec.getHeight()) {
            return;
        }
        int w = heldRotated ? heldSpec.getHeight() : heldSpec.getWidth();
        int h = heldRotated ? heldSpec.getWidth() : heldSpec.getHeight();
        int newOffX = h - 1 - heldOffY;
        int newOffY = heldOffX;
        heldRotated = !heldRotated;
        heldOffX = Math.max(0, Math.min(h - 1, newOffX));
        heldOffY = Math.max(0, Math.min(w - 1, newOffY));
        UiSounds.play(ModSounds.ITEM_MOVE);
    }

    private void takeAll() {
        if (chest().items().isEmpty()) {
            return;
        }
        holding = false;
        send(ContainerAction.takeAll());
    }

    /**
     * Быстрый перенос стопки под курсором в другую сетку (из контейнера в рюкзак и обратно). {@code sweep}: запоминать стопку,
     * чтобы при движении мыши с Shift она не отправлялась повторно.
     */
    private void quickTransferHovered(boolean sweep) {
        if (hitType != HIT_CHEST && hitType != HIT_PACK) {
            return;
        }
        InventoryGrid grid = hitType == HIT_CHEST ? chest() : pack();
        PlacedItem item = grid.itemAt(hitX, hitY);
        if (item == null) {
            return;
        }
        long key = (hitType == HIT_CHEST ? 0L : 1L) * 1000000L + item.getY() * 1000L + item.getX();
        if (sweep && !swept.add(key)) {
            return;
        }
        if (hitType == HIT_CHEST) {
            send(ContainerAction.toPlayer(item.getX(), item.getY(), GridTransfer.AUTO, GridTransfer.AUTO));
        } else {
            send(ContainerAction.toContainer(item.getX(), item.getY(), GridTransfer.AUTO, GridTransfer.AUTO));
        }
    }

    private void pickUp(boolean split) {
        if (hitType != HIT_CHEST && hitType != HIT_PACK) {
            return;
        }
        InventoryGrid grid = hitType == HIT_CHEST ? chest() : pack();
        PlacedItem item = grid.itemAt(hitX, hitY);
        if (item == null) {
            return;
        }
        holding = true;
        heldFromChest = hitType == HIT_CHEST;
        heldX = item.getX();
        heldY = item.getY();
        heldOffX = hitX - item.getX();
        heldOffY = hitY - item.getY();
        heldSpec = item.getSpec();
        heldRotated = item.isRotated();
        heldSplit = split && item.getCount() > 1;
        heldCount = heldSplit ? (item.getCount() + 1) / 2 : item.getCount();
    }

    /** Какое действие соответствует «положить удержанное сюда», или null, если ничего делать не нужно. */
    private Object actionFor(int targetType, int tx, int ty) {
        int count = heldSplit ? heldCount : 0;
        InventoryGrid sourceGrid = heldFromChest ? chest() : pack();
        PlacedItem source = sourceGrid.itemAt(heldX, heldY);
        boolean same = tx == heldX && ty == heldY && (source == null || source.isRotated() == heldRotated);
        if (targetType == HIT_CHEST) {
            if (heldFromChest) {
                return same || (heldSplit && tx == heldX && ty == heldY) ? null : ContainerAction.move(heldX, heldY, tx, ty, heldRotated, count);
            }
            return ContainerAction.toContainer(heldX, heldY, tx, ty, heldRotated, count);
        }
        if (targetType == HIT_PACK) {
            if (heldFromChest) {
                return ContainerAction.toPlayer(heldX, heldY, tx, ty, heldRotated, count);
            }
            return same || (heldSplit && tx == heldX && ty == heldY) ? null : InventoryAction.move(heldX, heldY, tx, ty, heldRotated, count);
        }
        return null;
    }

    private void putDown() {
        if (hitType == HIT_PANEL || hitType == HIT_BUTTON || hitType == HIT_SORT_CHEST || hitType == HIT_SORT_PACK) {
            return; // клик по рамке: предмет остаётся в руке
        }
        Object action = (hitType == HIT_CHEST || hitType == HIT_PACK) ? actionFor(hitType, hitX - heldOffX, hitY - heldOffY) : null;
        holding = false;
        if (action instanceof ContainerAction) {
            send((ContainerAction) action);
        } else if (action instanceof InventoryAction) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction((InventoryAction) action));
        }
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        scrollChest.tick(maxScroll(chest()));
        scrollPack.tick(maxScroll(pack()));
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHit(dmx, dmy);
        if (holding) {
            InventoryGrid source = heldFromChest ? chest() : pack();
            if (source.itemAt(heldX, heldY) == null) {
                holding = false; // сервер уже убрал предмет
            }
        }

        drawRect(0, 0, width, height, C_BG);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        drawChestPanel();
        drawPackPanel();
        drawArrows();
        drawPreview();
        drawHeld(dmx, dmy);
        drawTooltip(dmx, dmy);

        GlStateManager.popMatrix();
    }

    private void panelHeading(int[] panel, String title, String right) {
        drawRect(panel[0] + 45, 183, panel[0] + 50, 188, C_TEXT);
        text(title, panel[0] + 61, 175, 17, C_TEXT, 3.0F, true, 0.0F);
        textRight(right, panel[2] - 44, 177, 14, C_LABEL, 1.0F, false);
    }

    private void drawChestPanel() {
        int[] p = PANEL_CHEST;
        InventoryGrid grid = chest();
        int total = grid.getWidth() * grid.getHeight();
        box(p[0], p[1], p[2], p[3], C_PANEL, C_PANEL_EDGE);
        panelHeading(p, I18n.format(ClientContainerState.getNameKey()).toUpperCase(Locale.ROOT), (total - grid.freeCells()) + " / " + total);
        drawSmallButton(SORT_CHEST, up("ui.despitechernobyl.sort"), hitType == HIT_SORT_CHEST && !holding);
        drawGrid(grid, CHEST_X, scrollChest, chestVisibleRows(), HIT_CHEST, heldFromChest);
        drawScrollbar(grid, scrollChest, 904, chestVisibleRows());

        // вес содержимого
        // подпись, число и единица стоят на одной линии с центром кнопки справа (y = 788), размеры как на макете
        float x = CHEST_X;
        x += textMiddleLeft(up("ui.despitechernobyl.container.weight"), x, 788, 10, C_LABEL, 2.0F, false, 0.0F) + 10;
        String value = String.format(Locale.ROOT, "%.1f", grid.totalWeight());
        x += textMiddleLeft(value, x, 788, 14, C_TEXT, 0.0F, false, 0.0F) + 8;
        textMiddleLeft(up("ui.despitechernobyl.kg"), x, 788, 10, C_LABEL, 2.0F, false, 0.0F);

        drawButton();
    }

    private void drawButton() {
        boolean hover = hitType == HIT_BUTTON;
        box(BUTTON[0], BUTTON[1], BUTTON[2], BUTTON[3], hover ? 0xFF262626 : 0xFF1E1E1E, hover ? 0xFF8A8A8A : 0xFF4A4A4A);
        // надпись слева по центру кнопки, справа маленькая «клавиша» R (как на макете: тонкая рамка, серая буква)
        int midY = (BUTTON[1] + BUTTON[3]) / 2;
        textMiddleLeft(up("ui.despitechernobyl.container.take_all"), BUTTON[0] + 19, midY, 10.5F, hover ? C_TEXT : 0xFFB8B8B8, 3.0F, false, BUTTON[2] - 19 - 18 - 10 - (BUTTON[0] + 19));
        int badge = 18;
        int bx = BUTTON[2] - 19 - badge;
        box(bx, midY - badge / 2, bx + badge, midY + badge / 2, 0xFF1E1E1E, 0xFF4A4A4A);
        UiFont.regular().drawMiddle("R", bx + badge / 2.0F, midY, 10 * ts(), 0xFF8A8A8A, 0.0F);
    }

    private void drawPackPanel() {
        int[] p = PANEL_PACK;
        InventoryGrid grid = pack();
        int total = grid.getWidth() * grid.getHeight();
        box(p[0], p[1], p[2], p[3], C_PANEL, C_PANEL_EDGE);
        panelHeading(p, up("ui.despitechernobyl.pack"), (total - grid.freeCells()) + " / " + total);
        drawSmallButton(SORT_PACK, up("ui.despitechernobyl.sort"), hitType == HIT_SORT_PACK && !holding);
        drawGrid(grid, PACK_X, scrollPack, VISIBLE_ROWS, HIT_PACK, !heldFromChest);
        drawScrollbar(grid, scrollPack, 1593, VISIBLE_ROWS);
        drawLoadMeter(ClientInventoryState.get(), 1005, 1575, 782, 821);
    }

    /** Сетка: клетки, предметы, подсветка предмета под курсором. {@code dimHeld}: предмет в руке из этой сетки рисуется бледным. */
    private void drawGrid(InventoryGrid grid, int gridX, SmoothScroll scroll, int rows, int hitSide, boolean dimHeld) {
        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = rows * STEP - (STEP - CELL);
        scissor(gridX, GRID_Y, gridX + viewW, GRID_Y + viewH);
        int shift = scroll.pixels(STEP); // на сколько пикселей сетка уже прокручена
        for (int cx = 0; cx < grid.getWidth(); cx++) {
            for (int row = shift / STEP; row <= shift / STEP + rows && row < grid.getHeight(); row++) {
                int x = gridX + cx * STEP;
                int y = GRID_Y + row * STEP - shift;
                box(x, y, x + CELL, y + CELL, C_CELL, C_CELL_EDGE);
            }
        }
        for (PlacedItem item : grid.items()) {
            int y = GRID_Y + item.getY() * STEP - shift;
            if (y + item.getHeight() * STEP <= GRID_Y || y >= GRID_Y + rows * STEP) {
                continue;
            }
            int x = gridX + item.getX() * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            drawItemCell(item.getSpec(), x, y, w, h);
            boolean dim = holding && dimHeld && !heldSplit && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, dim);
            boolean hovered = hitType == hitSide && !holding && grid.itemAt(hitX, hitY) == item;
            if (hovered) {
                outline(x, y, x + w, y + h, C_TEXT);
            }
        }
        endScissor();
    }

    private void drawScrollbar(InventoryGrid grid, SmoothScroll scroll, int x, int rows) {
        int max = maxScroll(grid);
        if (max == 0) {
            return;
        }
        int length = rows * STEP - (STEP - CELL);
        drawRect(x, GRID_Y, x + 4, GRID_Y + length, 0xFF222222);
        int thumb = Math.max(24, length * rows / grid.getHeight());
        int thumbY = GRID_Y + (int) Math.round((length - thumb) * scroll.offset() / max);
        drawRect(x, thumbY, x + 4, thumbY + thumb, 0xFF8A8A8A);
    }

    /** Две маленькие стрелки между окнами (как на макете): предметы ходят в обе стороны. */
    private void drawArrows() {
        for (int i = 0; i < 4; i++) {
            drawRect(941 + i, 472 + i, 942 + i, 481 - i, 0xFF6A6A6A); // вправо
            drawRect(950 - i, 493 + i, 951 - i, 502 - i, 0xFF6A6A6A); // влево
        }
    }

    // --- подсветка места и предмет в руке

    private void drawPreview() {
        if (!holding || (hitType != HIT_CHEST && hitType != HIT_PACK)) {
            return;
        }
        int tx = hitX - heldOffX;
        int ty = hitY - heldOffY;
        boolean ok = previewOk(hitType, tx, ty);
        InventoryGrid grid = hitType == HIT_CHEST ? chest() : pack();
        int gridX = hitType == HIT_CHEST ? CHEST_X : PACK_X;
        SmoothScroll scroll = hitType == HIT_CHEST ? scrollChest : scrollPack;
        int rows = hitType == HIT_CHEST ? chestVisibleRows() : VISIBLE_ROWS;
        int x = gridX + tx * STEP;
        int y = GRID_Y + ty * STEP - scroll.pixels(STEP);
        int w = (heldRotated ? heldSpec.getHeight() : heldSpec.getWidth()) * STEP - (STEP - CELL);
        int h = (heldRotated ? heldSpec.getWidth() : heldSpec.getHeight()) * STEP - (STEP - CELL);
        scissor(gridX, GRID_Y, gridX + grid.getWidth() * STEP - (STEP - CELL), GRID_Y + rows * STEP - (STEP - CELL));
        drawRect(x, y, x + w, y + h, ok ? C_GOOD : C_BAD);
        endScissor();
    }

    /** Проверка «разрешит ли сервер положить сюда» на временных копиях обеих сеток (предмет освобождает свои клетки). */
    private boolean previewOk(int targetType, int tx, int ty) {
        InventoryGrid chest = chest();
        InventoryGrid pack = pack();
        int key = (((targetType * 31 + tx) * 131 + ty) * 7 + (heldFromChest ? 1 : 0) + heldX * 1009 + heldY * 5003) * 8 + (heldRotated ? 1 : 0) + (heldSplit ? 2 : 0) + heldCount * 4;
        if (scratchChest != chest || scratchPack != pack || scratchKey != key) {
            scratchChest = chest;
            scratchPack = pack;
            scratchKey = key;
            InventoryGrid cc = GridCodec.decode(GridCodec.encode(chest), chest.getWidth(), chest.getHeight(), ModItemCatalog.get());
            InventoryGrid cp = GridCodec.decode(GridCodec.encode(pack), pack.getWidth(), pack.getHeight(), ModItemCatalog.get());
            Object action = actionFor(targetType, tx, ty);
            if (action instanceof ContainerAction) {
                scratchValid = ((ContainerAction) action).applyTo(cp, cc);
            } else if (action instanceof InventoryAction) {
                MoveResult r = cp.moveCount(heldX, heldY, tx, ty, heldRotated, heldSplit ? heldCount : 0);
                scratchValid = r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
            } else {
                scratchValid = false;
            }
        }
        return scratchValid;
    }

    private void drawHeld(double dmx, double dmy) {
        if (!holding) {
            return;
        }
        int w = heldSpec.getWidth() * STEP - (STEP - CELL);
        int h = heldSpec.getHeight() * STEP - (STEP - CELL);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        drawItem(heldSpec, heldCount, (int) dmx - heldOffX * STEP - CELL / 2, (int) dmy - heldOffY * STEP - CELL / 2, w, h, false);
        GlStateManager.popMatrix();
    }

    private void drawTooltip(double dmx, double dmy) {
        if (holding || (hitType != HIT_CHEST && hitType != HIT_PACK)) {
            return;
        }
        PlacedItem item = (hitType == HIT_CHEST ? chest() : pack()).itemAt(hitX, hitY);
        if (item == null) {
            return;
        }
        List<String> lines = itemTooltipLines(item.getSpec(), item.getCount());
        drawTooltipLines(lines, dmx, dmy);
    }
}
