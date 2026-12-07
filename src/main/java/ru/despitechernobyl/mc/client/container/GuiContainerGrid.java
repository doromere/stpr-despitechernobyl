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
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.GridCodec;
import ru.despitechernobyl.core.inventory.GridTransfer;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryFilter;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.MoveResult;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.inventory.InventoryScreenHandler;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketContainerAction;
import ru.despitechernobyl.mc.network.PacketContainerClose;
import ru.despitechernobyl.mc.network.PacketInventoryAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно облутывания ящика / контейнера / личного схрона HUD v3 по макету автора (art/ui/new_loot.png, 1200×597):
 * - Масштаб 1.22× по центру 1920×1080 и единая палитра HUD v3 (HudV3Draw.C_BG / C_EDGE / глубокие ячейки 0xCC121212).
 * - Слева: ящик / контейнер (8 колонок × до 6 видимых строк со скроллом), сортировка, вес и кнопка «ВЗЯТЬ ВСЁ [R]».
 * - Справа: рюкзак игрока (8×10, 6 видимых строк), 5 вкладок-фильтров, сортировка и 4-секционная шкала нагрузки.
 * - Поддерживает многоклеточные размеры предметов, поворот R, Shift+ЛКМ (в т.ч. ведение мышью), F и Ctrl+ЛКМ / ПКМ разделение.
 */
@SideOnly(Side.CLIENT)
public class GuiContainerGrid extends GuiCanvasScreen {

    // --- Базовый сдвиг макета 1200×597 по центру 1920×1080 и единый масштаб 1.22× с инвентарём
    private static final int OX = 360;
    private static final int OY = 242;
    private static final double UI_SCALE = 1.22;

    // --- Единая палитра HUD v3
    private static final int C_SLOT_BG = 0xCC121212;
    private static final int C_SLOT_EDGE = 0x99565656;
    private static final int C_SLOT_HOV = 0xFFEAEAEA;
    private static final int C_BTN_BG = 0xCC161616;
    private static final int C_BTN_ACTIVE = 0xDD282828;

    // --- 2 симметричные панели 584×556 (точные координаты из art/ui/new_loot.png)
    private static final int[] PANEL_CHEST = {OX,       OY, OX + 584,  OY + 556};
    private static final int[] PANEL_PACK  = {OX + 616, OY, OX + 1200, OY + 556};

    private static final int CHEST_X = OX + 19;
    private static final int PACK_X  = OX + 635;
    private static final int GRID_Y  = OY + 87;
    private static final int CELL = 58;
    private static final int STEP = 68;
    private static final int VISIBLE_ROWS = 6;

    // --- Кнопки и фильтры
    private static final int[] BTN_SORT_CHEST = {OX + 438, OY + 45, OX + 554, OY + 71};
    private static final int[] BTN_TAKE_ALL   = {OX + 422, OY + 506, OX + 554, OY + 536};
    private static final int[] BTN_SORT_PACK  = {OX + 1054, OY + 45, OX + 1170, OY + 71};

    private static final int FILTER_Y0 = OY + 45;
    private static final int FILTER_Y1 = OY + 71;
    private static final int[][] FILTER_RECTS = {
            {OX + 635, FILTER_Y0, OX + 676, FILTER_Y1}, // ВСЕ
            {OX + 682, FILTER_Y0, OX + 744, FILTER_Y1}, // ОРУЖИЕ
            {OX + 750, FILTER_Y0, OX + 826, FILTER_Y1}, // МЕДИЦИНА
            {OX + 832, FILTER_Y0, OX + 914, FILTER_Y1}, // АРТЕФАКТЫ
            {OX + 920, FILTER_Y0, OX + 984, FILTER_Y1}  // ПРОЧЕЕ
    };

    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_CHEST = 2;
    private static final int HIT_PACK = 3;
    private static final int HIT_TAKE_ALL = 4;
    private static final int HIT_SORT_CHEST = 5;
    private static final int HIT_SORT_PACK = 6;
    private static final int HIT_FILTER = 7;

    private final SmoothScroll scrollChest = new SmoothScroll();
    private final SmoothScroll scrollPack = new SmoothScroll();
    private InventoryFilter activeFilter = InventoryFilter.ALL;

    // --- предмет в руке
    private boolean holding;
    private boolean heldFromChest;
    private int heldX;
    private int heldY;
    private int heldOffX;
    private int heldOffY;
    private ItemSpec heldSpec;
    private ItemState heldState = ItemState.NEW;
    private int heldCount;
    private boolean heldRotated;
    private boolean heldSplit;

    private int hitType;
    private int hitX;
    private int hitY;
    private int hitIndex;

    /** Стопки, уже отправленные быстрым переносом за это движение мыши с Shift. */
    private final Set<Long> swept = new HashSet<>();

    private InventoryGrid scratchChest;
    private InventoryGrid scratchPack;
    private int scratchKey = Integer.MIN_VALUE;
    private boolean scratchValid;

    private boolean openSoundPlayed;

    @Override
    protected void updateCanvas() {
        super.updateCanvas();
        cs *= UI_SCALE;
        offX = (width - CANVAS_W * cs) / 2.0;
        offY = (height - CANVAS_H * cs) / 2.0;
        UiFont.setPixelSnap(this, (float) (cs * sf), (float) (offX * sf), (float) (offY * sf));
    }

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
        hitIndex = -1;
        InventoryGrid chest = chest();
        InventoryGrid pack = pack();

        int chestViewW = chest.getWidth() * STEP - (STEP - CELL);
        int chestViewH = chestVisibleRows() * STEP - (STEP - CELL);
        if (dx >= CHEST_X && dy >= GRID_Y && dx < CHEST_X + chestViewW && dy < GRID_Y + chestViewH) {
            int cx = (int) ((dx - CHEST_X) / STEP);
            int cy = (int) Math.floor((dy - GRID_Y) / STEP + scrollChest.offset());
            if (cx >= 0 && cx < chest.getWidth() && cy >= 0 && cy < chest.getHeight()) {
                hitType = HIT_CHEST;
                hitX = cx;
                hitY = cy;
                return;
            }
        }

        int packViewW = pack.getWidth() * STEP - (STEP - CELL);
        int packViewH = VISIBLE_ROWS * STEP - (STEP - CELL);
        if (dx >= PACK_X && dy >= GRID_Y && dx < PACK_X + packViewW && dy < GRID_Y + packViewH) {
            int px = (int) ((dx - PACK_X) / STEP);
            int py = (int) Math.floor((dy - GRID_Y) / STEP + scrollPack.offset());
            if (px >= 0 && px < pack.getWidth() && py >= 0 && py < pack.getHeight()) {
                hitType = HIT_PACK;
                hitX = px;
                hitY = py;
                return;
            }
        }

        if (in(dx, dy, BTN_TAKE_ALL)) {
            hitType = HIT_TAKE_ALL;
            return;
        }
        if (in(dx, dy, BTN_SORT_CHEST)) {
            hitType = HIT_SORT_CHEST;
            return;
        }
        if (in(dx, dy, BTN_SORT_PACK)) {
            hitType = HIT_SORT_PACK;
            return;
        }
        for (int i = 0; i < FILTER_RECTS.length; i++) {
            if (in(dx, dy, FILTER_RECTS[i])) {
                hitType = HIT_FILTER;
                hitIndex = i;
                return;
            }
        }
        if (in(dx, dy, PANEL_CHEST) || in(dx, dy, PANEL_PACK)) {
            hitType = HIT_PANEL;
        }
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        updateCanvas();
        if (mouseButton == 1) {
            if (holding) {
                holding = false;
            } else {
                clickDesign(toDesignX(mouseX), toDesignY(mouseY), false, true);
            }
            return;
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        clickDesign(toDesignX(mouseX), toDesignY(mouseY), isShiftKeyDown(), isCtrlKeyDown());
    }

    public void clickDesign(double dx, double dy, boolean shift) {
        clickDesign(dx, dy, shift, false);
    }

    public void clickDesign(double dx, double dy, boolean shift, boolean split) {
        updateHit(dx, dy);
        if (hitType == HIT_TAKE_ALL) {
            takeAll();
            return;
        }
        if (hitType == HIT_SORT_CHEST) {
            if (!holding) {
                send(ContainerAction.sortContainer());
            }
            return;
        }
        if (hitType == HIT_SORT_PACK) {
            if (!holding) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(InventoryAction.sort()));
            }
            return;
        }
        if (hitType == HIT_FILTER && !holding) {
            InventoryFilter[] vals = InventoryFilter.values();
            if (hitIndex >= 0 && hitIndex < vals.length) {
                activeFilter = vals[hitIndex];
                UiSounds.play(ModSounds.ITEM_MOVE, 0.5F, 1.15F);
            }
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
            double dx = toDesignX(Mouse.getEventX() * width / Math.max(1, mc.displayWidth));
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
        if (keyCode == mc.gameSettings.keyBindInventory.getKeyCode()
                || keyCode == InventoryScreenHandler.OPEN.getKeyCode()
                || keyCode == Keyboard.KEY_TAB) {
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_R) {
            if (holding) {
                rotateHeld();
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
        heldState = item.getState();
        heldRotated = item.isRotated();
        heldSplit = split && item.getCount() > 1;
        heldCount = heldSplit ? (item.getCount() + 1) / 2 : item.getCount();
    }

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
        if (hitType == HIT_PANEL || hitType == HIT_TAKE_ALL || hitType == HIT_SORT_CHEST
                || hitType == HIT_SORT_PACK || hitType == HIT_FILTER) {
            return;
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
                holding = false;
            }
        }

        drawRect(0, 0, width, height, 0x66000000);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();

        drawChestPanel();
        drawPackPanel();
        drawTransferArrows();
        drawBottomHints();
        drawPreview();
        drawHeld(dmx, dmy);
        drawTooltip(dmx, dmy);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawChestPanel() {
        int[] p = PANEL_CHEST;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, false, true, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        InventoryGrid grid = chest();
        int total = grid.getWidth() * grid.getHeight();
        int used = total - grid.freeCells();

        // Шапка: | ЯЩИК     ЯЧЕЕК: N / 48
        drawRect(p[0] + 19, p[1] + 17, p[0] + 21, p[1] + 30, 0xFFEAEAEA);
        String title = I18n.format(ClientContainerState.getNameKey()).toUpperCase(Locale.ROOT);
        bold.draw(title, p[0] + 28, p[1] + 17, 12.0F, HudV3Draw.C_TEXT, 0.4F);
        String capStr = "ЯЧЕЕК: " + used + " / " + total;
        float cw = regular.width(capStr, 9.5F, 0.3F);
        regular.draw(capStr, p[2] - 19 - cw, p[1] + 18, 9.5F, HudV3Draw.C_MUTED, 0.3F);

        // Кнопка ↑↓ СОРТИРОВКА
        boolean hovSort = !holding && hitType == HIT_SORT_CHEST;
        box(BTN_SORT_CHEST[0], BTN_SORT_CHEST[1], BTN_SORT_CHEST[2], BTN_SORT_CHEST[3],
                hovSort ? C_BTN_ACTIVE : C_BTN_BG, hovSort ? C_SLOT_HOV : C_SLOT_EDGE);
        regular.drawMiddle("\u2191\u2193 СОРТИРОВКА",
                (BTN_SORT_CHEST[0] + BTN_SORT_CHEST[2]) * 0.5F, (BTN_SORT_CHEST[1] + BTN_SORT_CHEST[3]) * 0.5F,
                9.0F, hovSort ? 0xFFFFFFFF : 0xFFCCCCCC, 0.3F);

        // Сетка ящика (до 6 видимых строк)
        drawGrid(grid, CHEST_X, scrollChest, chestVisibleRows(), HIT_CHEST, heldFromChest, false);
        drawScrollbar(grid, scrollChest, CHEST_X + grid.getWidth() * STEP - (STEP - CELL) + 10, chestVisibleRows());

        // Низ слева: ВЕС 0.0 кг (или 0.0 / 450 кг для официального схрона)
        int midY = (BTN_TAKE_ALL[1] + BTN_TAKE_ALL[3]) / 2;
        double weight = grid.totalWeight();
        boolean fullWeight = grid.hasWeightLimit() && weight >= grid.getMaxWeight() - 0.01;
        regular.draw("ВЕС", CHEST_X, midY - 5.0F, 9.5F, HudV3Draw.C_MUTED, 0.5F);
        String wVal;
        if (grid.hasWeightLimit()) {
            wVal = String.format(Locale.ROOT, "%.1f / %.0f кг", weight, grid.getMaxWeight());
        } else {
            wVal = String.format(Locale.ROOT, "%.1f кг", weight);
        }
        bold.draw(wVal, CHEST_X + 32, midY - 5.5F, 11.0F, fullWeight ? HudV3Draw.C_LVL_3 : HudV3Draw.C_TEXT, 0.2F);

        // Низ справа: кнопка ВЗЯТЬ ВСЁ [R]
        boolean empty = grid.items().isEmpty();
        boolean hovTake = !empty && !holding && hitType == HIT_TAKE_ALL;
        box(BTN_TAKE_ALL[0], BTN_TAKE_ALL[1], BTN_TAKE_ALL[2], BTN_TAKE_ALL[3],
                hovTake ? C_BTN_ACTIVE : C_BTN_BG,
                empty ? 0x55444444 : (hovTake ? C_SLOT_HOV : C_SLOT_EDGE));
        String takeLbl = "ВЗЯТЬ ВСЁ";
        int lblCol = empty ? 0xFF555555 : (hovTake ? 0xFFFFFFFF : 0xFFD8D8D8);
        bold.draw(takeLbl, BTN_TAKE_ALL[0] + 18, midY - 5.0F, 9.5F, lblCol, 0.4F);
        // Мини-значок [R] справа внутри кнопки
        int rx0 = BTN_TAKE_ALL[2] - 26;
        int rx1 = BTN_TAKE_ALL[2] - 10;
        box(rx0, midY - 8, rx1, midY + 8, 0xCC121212, empty ? 0x55444444 : 0xAA7A7A7A);
        regular.drawMiddle("R", (rx0 + rx1) * 0.5F, midY, 8.5F, lblCol, 0.0F);
    }

    private void drawPackPanel() {
        int[] p = PANEL_PACK;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, true, false, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        PlayerInventory inv = ClientInventoryState.get();
        InventoryGrid grid = inv.getGrid();
        int total = grid.getWidth() * grid.getHeight();
        int used = total - grid.freeCells();

        // Шапка: | РЮКЗАК     ЯЧЕЕК: N / 80
        drawRect(p[0] + 19, p[1] + 17, p[0] + 21, p[1] + 30, 0xFFEAEAEA);
        bold.draw("РЮКЗАК", p[0] + 28, p[1] + 17, 12.0F, HudV3Draw.C_TEXT, 0.4F);
        String capStr = "ЯЧЕЕК: " + used + " / " + total;
        float cw = regular.width(capStr, 9.5F, 0.3F);
        regular.draw(capStr, p[2] - 19 - cw, p[1] + 18, 9.5F, HudV3Draw.C_MUTED, 0.3F);

        // 5 вкладок-фильтров
        InventoryFilter[] filters = InventoryFilter.values();
        for (int i = 0; i < filters.length; i++) {
            int[] r = FILTER_RECTS[i];
            boolean sel = filters[i] == activeFilter;
            boolean hov = !holding && hitType == HIT_FILTER && hitIndex == i;
            box(r[0], r[1], r[2], r[3],
                    sel ? C_BTN_ACTIVE : (hov ? 0xCC222222 : C_BTN_BG),
                    sel ? C_SLOT_HOV : (hov ? 0xAA888888 : C_SLOT_EDGE));
            (sel ? bold : regular).drawMiddle(filters[i].getLabelRu(),
                    (r[0] + r[2]) * 0.5F, (r[1] + r[3]) * 0.5F, 9.0F,
                    sel ? 0xFFFFFFFF : 0xFF969696, 0.3F);
        }

        // Кнопка ↑↓ СОРТИРОВКА
        boolean hovSort = !holding && hitType == HIT_SORT_PACK;
        box(BTN_SORT_PACK[0], BTN_SORT_PACK[1], BTN_SORT_PACK[2], BTN_SORT_PACK[3],
                hovSort ? C_BTN_ACTIVE : C_BTN_BG, hovSort ? C_SLOT_HOV : C_SLOT_EDGE);
        regular.drawMiddle("\u2191\u2193 СОРТИРОВКА",
                (BTN_SORT_PACK[0] + BTN_SORT_PACK[2]) * 0.5F, (BTN_SORT_PACK[1] + BTN_SORT_PACK[3]) * 0.5F,
                9.0F, hovSort ? 0xFFFFFFFF : 0xFFCCCCCC, 0.3F);

        // Сетка рюкзака (8×6 видимых, скролл до 80)
        drawGrid(grid, PACK_X, scrollPack, VISIBLE_ROWS, HIT_PACK, !heldFromChest, true);
        drawScrollbar(grid, scrollPack, PACK_X + grid.getWidth() * STEP - (STEP - CELL) + 10, VISIBLE_ROWS);

        // Низ: 4-секционная шкала НАГРУЗКА (как в new_loot.png)
        double weight = inv.totalWeight();
        double cap = inv.carryProfile().getCapacity();
        Encumbrance.Level lvl = inv.encumbrance().getLevel();
        int barCol = lvl == Encumbrance.Level.IMMOBILE ? HudV3Draw.C_LVL_3
                : (lvl == Encumbrance.Level.HEAVY ? HudV3Draw.C_LVL_2 : 0xFFD8D8D8);

        int barX = PACK_X;
        int barW = grid.getWidth() * STEP - (STEP - CELL);
        regular.draw("НАГРУЗКА", barX, OY + 506, 9.0F, HudV3Draw.C_MUTED, 0.5F);
        String loadStr = String.format(Locale.ROOT, "%.1f / %.1f кг", weight, cap);
        float lw = regular.width(loadStr, 9.5F, 0.2F);
        regular.draw(loadStr, barX + barW - lw, OY + 505.5F, 9.5F, HudV3Draw.C_TEXT, 0.2F);
        HudV3Draw.drawQuadBar(barX, OY + 523, barW, 4,
                cap > 0.0 ? weight / cap : 0.0, 0.0, 1.0, barCol, barCol, 1.0);
    }

    private void drawGrid(InventoryGrid grid, int baseX, SmoothScroll scroll, int visRows, int myHit, boolean heldFromHere, boolean applyFilter) {
        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = visRows * STEP - (STEP - CELL);
        scissor(baseX - 2, GRID_Y - 2, baseX + viewW + 2, GRID_Y + viewH + 2);
        int shift = scroll.pixels(STEP);

        for (int row = Math.max(0, shift / STEP); row <= shift / STEP + visRows && row < grid.getHeight(); row++) {
            for (int col = 0; col < grid.getWidth(); col++) {
                int x = baseX + col * STEP;
                int y = GRID_Y + row * STEP - shift;
                box(x, y, x + CELL, y + CELL, C_SLOT_BG, C_SLOT_EDGE);
            }
        }

        for (PlacedItem item : grid.items()) {
            int y = GRID_Y + item.getY() * STEP - shift;
            if (y + item.getHeight() * STEP <= GRID_Y || y >= GRID_Y + visRows * STEP) {
                continue;
            }
            int x = baseX + item.getX() * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            boolean matches = !applyFilter || activeFilter.matches(item.getSpec());
            drawItemCell(item.getSpec(), x, y, w, h);
            boolean heldDim = holding && heldFromHere && !heldSplit && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, heldDim || !matches, item.isRotated());
            drawItemState(item.getSpec(), item.getState(), x, y, w);
            if (!matches) {
                drawRect(x, y, x + w, y + h, 0x99121212);
            }
            if (hitType == myHit && !holding && grid.itemAt(hitX, hitY) == item) {
                selectBox(x, y, x + w, y + h);
            }
        }
        endScissor();
    }

    private void drawScrollbar(InventoryGrid grid, SmoothScroll scroll, int x, int visRows) {
        int max = maxScroll(grid);
        if (max == 0) {
            return;
        }
        int length = visRows * STEP - (STEP - CELL);
        drawRect(x, GRID_Y, x + 3, GRID_Y + length, 0x88202020);
        int thumb = Math.max(28, length * visRows / grid.getHeight());
        int thumbY = GRID_Y + (int) Math.round((length - thumb) * scroll.offset() / max);
        drawRect(x, thumbY, x + 3, thumbY + thumb, 0xFF8A8A8A);
    }

    /** Два маленьких треугольника переноса ▷ ◁ между панелями (как в new_loot.png). */
    private void drawTransferArrows() {
        float cx = OX + 600.0F;
        float cy = OY + 278.0F;
        int col = 0xAA9A9A9A;
        UiDraw.polygon(col, cx - 3.5F, cy - 11.0F, cx + 4.0F, cy - 6.5F, cx - 3.5F, cy - 2.0F);
        UiDraw.polygon(col, cx + 3.5F, cy + 2.0F, cx - 4.0F, cy + 6.5F, cx + 3.5F, cy + 11.0F);
    }

    private void drawBottomHints() {
        String[][] hints = {
                {"ЛКМ", "Выбор / Переместить"},
                {"ПКМ", "Разделить"},
                {"SHIFT + ЛКМ", "Быстрый перенос"},
                {"R", "Взять всё"},
                {"TAB / ESC", "Закрыть"}
        };
        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        float totalW = 0.0F;
        float[] badgeW = new float[hints.length];
        float[] labelW = new float[hints.length];
        for (int i = 0; i < hints.length; i++) {
            badgeW[i] = bold.width(hints[i][0], 9.0F, 0.3F) + 14.0F;
            labelW[i] = regular.width(hints[i][1], 10.0F, 0.2F);
            totalW += badgeW[i] + 6.0F + labelW[i] + (i < hints.length - 1 ? 20.0F : 0.0F);
        }
        float x = (1920.0F - totalW) * 0.5F;
        int yMid = OY + 580;
        for (int i = 0; i < hints.length; i++) {
            int bx0 = Math.round(x);
            int bx1 = Math.round(x + badgeW[i]);
            box(bx0, yMid - 10, bx1, yMid + 10, HudV3Draw.C_BG, HudV3Draw.C_EDGE);
            bold.drawMiddle(hints[i][0], (bx0 + bx1) * 0.5F, yMid, 9.0F, 0xFFEAEAEA, 0.3F);
            regular.draw(hints[i][1], bx1 + 6.0F, yMid - 5.0F, 10.0F, 0xFF9E9E9E, 0.2F);
            x = bx1 + 6.0F + labelW[i] + 20.0F;
        }
    }

    // --- предпросмотр, предмет в руке, подсказка

    private void drawPreview() {
        if (!holding || (hitType != HIT_CHEST && hitType != HIT_PACK)) {
            return;
        }
        int tx = hitX - heldOffX;
        int ty = hitY - heldOffY;
        boolean toChest = hitType == HIT_CHEST;
        boolean ok = previewAction(hitType, tx, ty);
        InventoryGrid target = toChest ? chest() : pack();
        int baseX = toChest ? CHEST_X : PACK_X;
        SmoothScroll sc = toChest ? scrollChest : scrollPack;
        int visRows = toChest ? chestVisibleRows() : VISIBLE_ROWS;

        int heldW = heldRotated ? heldSpec.getHeight() : heldSpec.getWidth();
        int heldH = heldRotated ? heldSpec.getWidth() : heldSpec.getHeight();
        int x = baseX + tx * STEP;
        int y = GRID_Y + ty * STEP - sc.pixels(STEP);
        int w = heldW * STEP - (STEP - CELL);
        int h = heldH * STEP - (STEP - CELL);
        int viewW = target.getWidth() * STEP - (STEP - CELL);
        int viewH = visRows * STEP - (STEP - CELL);
        scissor(baseX, GRID_Y, baseX + viewW, GRID_Y + viewH);
        drawRect(x, y, x + w, y + h, ok ? C_GOOD : C_BAD);
        endScissor();
    }

    private boolean previewAction(int targetType, int tx, int ty) {
        int key = targetType + tx * 31 + ty * 997 + (heldRotated ? 1 : 0) * 100000 + (heldSplit ? 1 : 0) * 200000 + heldCount * 400000;
        InventoryGrid c = chest();
        InventoryGrid p = pack();
        if (scratchChest != c || scratchPack != p || scratchKey != key) {
            scratchChest = c;
            scratchPack = p;
            scratchKey = key;
            Object action = actionFor(targetType, tx, ty);
            if (action == null) {
                scratchValid = true;
            } else {
                InventoryGrid cc = GridCodec.decode(GridCodec.encode(c), c.getWidth(), c.getHeight(), c.getMaxWeight(), ModItemCatalog.get());
                InventoryGrid pc = GridCodec.decode(GridCodec.encode(p), p.getWidth(), p.getHeight(), ModItemCatalog.get());
                if (action instanceof ContainerAction) {
                    scratchValid = ((ContainerAction) action).applyTo(pc, cc);
                } else {
                    MoveResult r = pc.moveCount(heldX, heldY, tx, ty, heldRotated, heldSplit ? heldCount : 0);
                    scratchValid = r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
                }
            }
        }
        return scratchValid;
    }

    private void drawHeld(double dmx, double dmy) {
        if (!holding) {
            return;
        }
        int w = (heldRotated ? heldSpec.getHeight() : heldSpec.getWidth()) * STEP - (STEP - CELL);
        int h = (heldRotated ? heldSpec.getWidth() : heldSpec.getHeight()) * STEP - (STEP - CELL);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        int hx = (int) dmx - heldOffX * STEP - CELL / 2;
        int hy = (int) dmy - heldOffY * STEP - CELL / 2;
        drawItem(heldSpec, heldCount, hx, hy, w, h, false, heldRotated);
        drawItemState(heldSpec, heldState, hx, hy, w);
        GlStateManager.popMatrix();
    }

    private void drawTooltip(double dmx, double dmy) {
        if (holding || (hitType != HIT_CHEST && hitType != HIT_PACK)) {
            return;
        }
        InventoryGrid grid = hitType == HIT_CHEST ? chest() : pack();
        PlacedItem item = grid.itemAt(hitX, hitY);
        if (item == null) {
            return;
        }
        List<String> lines = itemTooltipLines(item.getSpec(), item.getCount(), item.getState());
        drawTooltipLines(lines, dmx, dmy);
    }
}
