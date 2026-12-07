package ru.despitechernobyl.mc.client.inventory;

import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.artifact.ArtifactBuild;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.InventoryFilter;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.MoveResult;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.client.bleeding.ClientBleedingState;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.hud.HudV3Draw;
import ru.despitechernobyl.mc.client.hud.QuickSlotsHud;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketInventoryAction;
import ru.despitechernobyl.mc.network.PacketQuickUse;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Экран инвентаря HUD v3 строго в масштабе 1:1 по макету автора (art/ui/new_invent.png, 1200×673 по центру холста 1920×1080):
 * - Единая цветовая палитра HUD v3 (HudV3Draw.C_BG = 0xE01E1E1E, C_EDGE = 0xE1727272, глубокие ячейки 0xCC121212).
 * - Сохранены реальные размеры предметов в клетках из items.json (1×1, 2×1, 2×2, 3×3, 4×4 и т.д.) и поворот на клавишу R.
 * - Слева: имя, баланс, 4-секционная шкала нагрузки, слоты ПНВ/Костюм/Рюкзак+артефакты/Детектор/Доп. оружие/Нож/Граната/Основное оружие и 6 модулей.
 * - По центру: прокручиваемая таблица живых характеристик персонажа.
 * - Справа сверху: рюкзак 8×10 (80 клеток, 6 видимых строк, клетка 58×58, шаг 68), 5 фильтров и сортировка.
 * - Справа снизу: 5 пользовательских быстрых слотов F1..F5 (перетаскивание из рюкзака, ПКМ очищает слот).
 */
@SideOnly(Side.CLIENT)
public class GuiGridInventory extends GuiCanvasScreen {

    // --- Базовый сдвиг макета 1200×673 ровно по центру 1920×1080 и комфортный масштаб окна
    private static final int OX = 360;
    private static final int OY = 204;
    private static final double UI_SCALE = 1.22;

    // --- Единая палитра HUD v3 (в тон основному HUD)
    private static final int C_SLOT_BG = 0xCC121212;
    private static final int C_SLOT_EDGE = 0x99565656;
    private static final int C_SLOT_HOV = 0xFFEAEAEA;
    private static final int C_BTN_BG = 0xCC161616;
    private static final int C_BTN_ACTIVE = 0xDD282828;

    // --- 4 панели (точные 1:1 координаты из art/ui/new_invent.png)
    private static final int[] PANEL_EQUIP = {OX,       OY,       OX + 364,  OY + 632};
    private static final int[] PANEL_STATS = {OX + 378, OY,       OX + 602,  OY + 632};
    private static final int[] PANEL_PACK  = {OX + 616, OY,       OX + 1200, OY + 504};
    private static final int[] PANEL_QUICK = {OX + 616, OY + 518, OX + 982,  OY + 632};

    // --- таблица характеристик (центр)
    private static final int[] STATS_BOX = {OX + 394, OY + 48, OX + 586, OY + 612};
    private static final int STAT_ROW_H = 34;
    private static final int STAT_VISIBLE_ROWS = 16;

    // --- рюкзак 8×10 (видимо 8×6 со скроллом; клетка 58×58, шаг 68 — точно как в new_invent.png)
    private static final int GRID_X = OX + 635;
    private static final int GRID_Y = OY + 87;
    private static final int CELL = 58;
    private static final int STEP = 68;
    private static final int VISIBLE_ROWS = 6;
    private static final int[] SORT_BUTTON = {OX + 1054, OY + 45, OX + 1170, OY + 71};

    // --- 5 вкладок-фильтров
    private static final int FILTER_Y0 = OY + 45;
    private static final int FILTER_Y1 = OY + 71;
    private static final int[][] FILTER_RECTS = {
            {OX + 635, FILTER_Y0, OX + 676, FILTER_Y1}, // ВСЕ
            {OX + 682, FILTER_Y0, OX + 744, FILTER_Y1}, // ОРУЖИЕ
            {OX + 750, FILTER_Y0, OX + 826, FILTER_Y1}, // МЕДИЦИНА
            {OX + 832, FILTER_Y0, OX + 914, FILTER_Y1}, // АРТЕФАКТЫ
            {OX + 920, FILTER_Y0, OX + 984, FILTER_Y1}  // ПРОЧЕЕ
    };

    // --- 5 быстрых слотов F1..F5 (58×58, шаг 68 — точно под первыми 5 колонками рюкзака)
    private static final int QUICK_X0 = OX + 635;
    private static final int QUICK_Y0 = OY + 558;
    private static final int QUICK_SIZE = 58;
    private static final int QUICK_GAP = 10;

    /** Слот экипировки на экране. */
    private static final class SlotView {
        final SlotKind kind;
        final int index;
        final int x0;
        final int y0;
        final int x1;
        final int y1;
        final String labelOverride;

        SlotView(SlotKind kind, int index, int x0, int y0, int x1, int y1, String labelOverride) {
            this.kind = kind;
            this.index = index;
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.labelOverride = labelOverride;
        }

        boolean contains(double dx, double dy) {
            return dx >= x0 && dx < x1 && dy >= y0 && dy < y1;
        }
    }

    private static final List<SlotView> SLOTS = new ArrayList<>();

    static {
        // Левая колонка: ПНВ, Рюкзак, Детектор, Нож
        SLOTS.add(new SlotView(SlotKind.NIGHT_VISION, 0, OX + 19,  OY + 79,  OX + 131, OY + 191, "ПНВ"));
        SLOTS.add(new SlotView(SlotKind.BACKPACK,     0, OX + 19,  OY + 201, OX + 131, OY + 313, null));
        SLOTS.add(new SlotView(SlotKind.DETECTOR,     0, OX + 19,  OY + 325, OX + 131, OY + 383, "ДЕТЕКТОР"));
        SLOTS.add(new SlotView(SlotKind.KNIFE,        0, OX + 19,  OY + 393, OX + 131, OY + 441, "НОЖ"));
        // Правая колонка: Костюм, Доп. оружие, Граната
        SLOTS.add(new SlotView(SlotKind.ARMOR,        0, OX + 143, OY + 79,  OX + 345, OY + 313, "КОСТЮМ"));
        SLOTS.add(new SlotView(SlotKind.SIDEARM,      0, OX + 143, OY + 325, OX + 345, OY + 383, "ДОП. ОРУЖИЕ"));
        SLOTS.add(new SlotView(SlotKind.GRENADE,      0, OX + 143, OY + 393, OX + 345, OY + 441, "ГРАНАТА"));
        // Основное оружие на всю ширину
        SLOTS.add(new SlotView(SlotKind.PRIMARY_WEAPON, 0, OX + 19, OY + 451, OX + 345, OY + 537, "ОСНОВНОЕ ОРУЖИЕ"));
        // 6 модулей в один ряд внизу (6×46 + 5×10 = 326 — точно OX+19..OX+345)
        for (int i = 0; i < 6; i++) {
            int mx = OX + 19 + i * 56;
            SLOTS.add(new SlotView(SlotKind.DEVICE, i, mx, OY + 565, mx + 46, OY + 611, ""));
        }
    }

    // Ячейки артефактов внутри слота РЮКЗАК, когда надет контейнер артефактов (2 колонки × 3 ряда)
    private static final int ART_CELL = 28;
    private static final int ART_GAP = 4;
    private static final SlotView[] ARTIFACT_CELLS = new SlotView[ArtifactCatalog.MAX_CONTAINER_SLOTS];

    static {
        int left = OX + 19 + (112 - (2 * ART_CELL + ART_GAP)) / 2;
        int top = OY + 201 + 18;
        for (int i = 0; i < ARTIFACT_CELLS.length; i++) {
            int x = left + (i % 2) * (ART_CELL + ART_GAP);
            int y = top + (i / 2) * (ART_CELL + ART_GAP);
            ARTIFACT_CELLS[i] = new SlotView(SlotKind.ARTIFACT, i, x, y, x + ART_CELL, y + ART_CELL, "");
        }
    }

    private static int artifactCells(PlayerInventory inv) {
        return Math.min(ARTIFACT_CELLS.length, inv.getLoadout().activeArtifactSlots());
    }

    // --- состояние интерфейса
    private final SmoothScroll scroll = new SmoothScroll();
    private final SmoothScroll statsScroll = new SmoothScroll();
    private InventoryFilter activeFilter = InventoryFilter.ALL;

    // --- предмет в руке (с поддержкой многоклеточных размеров и поворота R)
    private boolean holding;
    private boolean heldFromGrid;
    private int heldX;
    private int heldY;
    private int heldOffX;
    private int heldOffY;
    private SlotKind heldKind;
    private int heldIndex;
    private ItemSpec heldSpec;
    private ItemState heldState = ItemState.NEW;
    private int heldCount;
    private boolean heldRotated;
    private boolean heldSplit;

    // --- попадание мыши
    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_GRID = 2;
    private static final int HIT_SLOT = 3;
    private static final int HIT_SORT = 4;
    private static final int HIT_FILTER = 5;
    private static final int HIT_QUICK = 6;
    private int hitType;
    private int hitX;
    private int hitY;
    private int hitIndex;
    private SlotView hitSlot;
    private int hoveredStatRow = -1;

    private PlayerInventory scratchSource;
    private int scratchTx = Integer.MIN_VALUE;
    private int scratchTy;
    private boolean scratchValid;
    private int scratchKey;
    private boolean openSoundPlayed;

    private static final DecimalFormat MONEY_FMT;

    static {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.ROOT);
        sym.setGroupingSeparator(' ');
        MONEY_FMT = new DecimalFormat("#,###", sym);
    }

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
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private int maxPackScroll(InventoryGrid grid) {
        return Math.max(0, grid.getHeight() - VISIBLE_ROWS);
    }

    // ---------------------------------------------------------------- попадание мыши

    private static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }

    private void updateHit(double dx, double dy) {
        hitType = HIT_NONE;
        hitSlot = null;
        hitIndex = -1;
        hoveredStatRow = -1;

        PlayerInventory inv = ClientInventoryState.get();
        InventoryGrid grid = inv.getGrid();

        // Сетка рюкзака
        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
        if (dx >= GRID_X && dy >= GRID_Y && dx < GRID_X + viewW && dy < GRID_Y + viewH) {
            int col = (int) ((dx - GRID_X) / STEP);
            int row = (int) Math.floor((dy - GRID_Y) / STEP + scroll.offset());
            if (col >= 0 && col < grid.getWidth() && row >= 0 && row < grid.getHeight()) {
                hitType = HIT_GRID;
                hitX = col;
                hitY = row;
                return;
            }
        }

        // Кнопка сортировки
        if (in(dx, dy, SORT_BUTTON)) {
            hitType = HIT_SORT;
            return;
        }

        // Вкладки-фильтры
        for (int i = 0; i < FILTER_RECTS.length; i++) {
            if (in(dx, dy, FILTER_RECTS[i])) {
                hitType = HIT_FILTER;
                hitIndex = i;
                return;
            }
        }

        // 5 быстрых слотов F1..F5
        for (int i = 0; i < PlayerInventory.QUICK_SLOT_COUNT; i++) {
            int qx = QUICK_X0 + i * (QUICK_SIZE + QUICK_GAP);
            if (dx >= qx && dx < qx + QUICK_SIZE && dy >= QUICK_Y0 && dy < QUICK_Y0 + QUICK_SIZE) {
                hitType = HIT_QUICK;
                hitIndex = i;
                return;
            }
        }

        // Ячейки артефактов (приоритет выше карточки рюкзака)
        int artCount = artifactCells(inv);
        for (int i = 0; i < artCount; i++) {
            if (ARTIFACT_CELLS[i].contains(dx, dy)) {
                hitType = HIT_SLOT;
                hitSlot = ARTIFACT_CELLS[i];
                return;
            }
        }

        // Слоты экипировки и модулей
        for (SlotView s : SLOTS) {
            if (s.contains(dx, dy)) {
                hitType = HIT_SLOT;
                hitSlot = s;
                return;
            }
        }

        // Строки характеристик
        if (in(dx, dy, STATS_BOX)) {
            int shift = statsScroll.pixels(STAT_ROW_H);
            int r = (int) Math.floor((dy - (STATS_BOX[1] + 4) + shift) / STAT_ROW_H);
            hoveredStatRow = r;
            hitType = HIT_PANEL;
            return;
        }

        if (in(dx, dy, PANEL_EQUIP) || in(dx, dy, PANEL_STATS) || in(dx, dy, PANEL_PACK) || in(dx, dy, PANEL_QUICK)) {
            hitType = HIT_PANEL;
        }
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        updateCanvas();
        double dx = toDesignX(mouseX);
        double dy = toDesignY(mouseY);
        PlayerInventory inv = ClientInventoryState.get();
        updateHit(dx, dy);

        if (mouseButton == 1) {
            if (holding) {
                holding = false;
                return;
            }
            if (hitType == HIT_QUICK) {
                if (inv.getQuickSlot(hitIndex) != null) {
                    UiSounds.play(ModSounds.ITEM_UNEQUIP);
                    ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(InventoryAction.clearQuickSlot(hitIndex)));
                }
                return;
            }
            if (hitType == HIT_GRID) {
                PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
                if (item != null) {
                    if (item.getSpec().isUsable()) {
                        UiSounds.play(ModSounds.ITEM_MOVE);
                        ModNetwork.CHANNEL.sendToServer(new PacketQuickUse(PacketQuickUse.MODE_ITEM, item.getSpec().getId()));
                    } else if (item.getCount() > 1) {
                        pickUpFromItem(item, true);
                    }
                }
                return;
            }
            return;
        }

        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }

        if (!holding && isShiftKeyDown()) {
            if (quickTransfer(inv)) {
                return;
            }
        }
        clickDesign(dx, dy, isCtrlKeyDown());
    }

    /** Shift+ЛКМ: быстро надеть из рюкзака или быстро снять из слота экипировки. */
    private boolean quickTransfer(PlayerInventory inv) {
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item == null || item.getCount() != 1) {
                return false;
            }
            SlotKind itemKind = item.getSpec().getSlotKind();
            if (itemKind == null) {
                return false;
            }
            SlotKind targetKind = EquipmentLoadout.slotFor(itemKind);
            int slots = inv.getLoadout().activeSlotCount(targetKind);
            for (int i = 0; i < slots; i++) {
                if (inv.getLoadout().canEquip(item.getSpec(), targetKind, i)) {
                    UiSounds.play(ModSounds.ITEM_EQUIP);
                    ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(
                            InventoryAction.equip(item.getX(), item.getY(), targetKind, i)));
                    return true;
                }
            }
            return false;
        }
        if (hitType == HIT_SLOT) {
            if (inv.getLoadout().get(hitSlot.kind, hitSlot.index) != null) {
                UiSounds.play(ModSounds.ITEM_UNEQUIP);
                ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(
                        InventoryAction.unequip(hitSlot.kind, hitSlot.index)));
                return true;
            }
        }
        return false;
    }

    /** Клик левой кнопкой в координатах макета (1920×1080). */
    public void clickDesign(double dx, double dy) {
        clickDesign(dx, dy, false);
    }

    public void clickDesign(double dx, double dy, boolean split) {
        updateHit(dx, dy);

        if (hitType == HIT_FILTER && !holding) {
            InventoryFilter[] vals = InventoryFilter.values();
            if (hitIndex >= 0 && hitIndex < vals.length) {
                activeFilter = vals[hitIndex];
                UiSounds.play(ModSounds.ITEM_MOVE, 0.5F, 1.15F);
            }
            return;
        }
        if (hitType == HIT_SORT) {
            if (!holding) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(InventoryAction.sort()));
            }
            return;
        }
        if (!holding) {
            pickUp(split);
        } else {
            putDown();
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            updateCanvas();
            double dmx = toDesignX(Mouse.getEventX() * width / Math.max(1, mc.displayWidth));
            double dmy = toDesignY(height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1);
            int dir = wheel > 0 ? -1 : 1;
            if (in(dmx, dmy, PANEL_STATS)) {
                int statMax = Math.max(0, buildStats(ClientInventoryState.get()).size() - STAT_VISIBLE_ROWS);
                statsScroll.by(dir, statMax);
            } else {
                scroll.by(dir, maxPackScroll(ClientInventoryState.get().getGrid()));
            }
        }
    }

    private void pickUp(boolean split) {
        PlayerInventory inv = ClientInventoryState.get();
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item != null) {
                pickUpFromItem(item, split);
            }
        } else if (hitType == HIT_SLOT) {
            ItemSpec spec = inv.getLoadout().get(hitSlot.kind, hitSlot.index);
            if (spec != null) {
                holding = true;
                heldFromGrid = false;
                heldKind = hitSlot.kind;
                heldIndex = hitSlot.index;
                heldOffX = 0;
                heldOffY = 0;
                heldSpec = spec;
                heldState = inv.getLoadout().getState(hitSlot.kind, hitSlot.index);
                heldRotated = false;
                heldSplit = false;
                heldCount = 1;
            }
        }
    }

    private void pickUpFromItem(PlacedItem item, boolean split) {
        holding = true;
        heldFromGrid = true;
        heldX = item.getX();
        heldY = item.getY();
        heldOffX = Math.max(0, hitX - item.getX());
        heldOffY = Math.max(0, hitY - item.getY());
        heldSpec = item.getSpec();
        heldState = item.getState();
        heldRotated = item.isRotated();
        heldSplit = split && item.getCount() > 1;
        heldCount = heldSplit ? (item.getCount() + 1) / 2 : item.getCount();
    }

    private void putDown() {
        InventoryAction action = null;
        if (hitType == HIT_QUICK) {
            if (heldFromGrid && heldSpec != null && heldSpec.isUsable()) {
                action = InventoryAction.setQuickSlot(heldX, heldY, hitIndex);
            } else {
                holding = false;
                return;
            }
        } else if (hitType == HIT_GRID) {
            if (heldFromGrid) {
                int tx = hitX - heldOffX;
                int ty = hitY - heldOffY;
                PlacedItem source = ClientInventoryState.get().getGrid().itemAt(heldX, heldY);
                boolean turned = source != null && source.isRotated() != heldRotated;
                if (tx != heldX || ty != heldY || turned) {
                    if (!(heldSplit && tx == heldX && ty == heldY)) {
                        action = InventoryAction.move(heldX, heldY, tx, ty, heldRotated, heldSplit ? heldCount : 0);
                    }
                }
            } else {
                action = InventoryAction.unequip(heldKind, heldIndex);
            }
        } else if (hitType == HIT_SLOT) {
            if (heldFromGrid && !heldSplit) {
                SlotKind kind = hitSlot.kind;
                int index = hitSlot.index;
                if (kind == SlotKind.BACKPACK && heldSpec.getSlotKind() == SlotKind.ARTIFACT) {
                    int free = firstFreeArtifactCell(ClientInventoryState.get());
                    if (free < 0) {
                        return;
                    }
                    kind = SlotKind.ARTIFACT;
                    index = free;
                }
                action = InventoryAction.equip(heldX, heldY, kind, index);
            }
        } else if (hitType == HIT_NONE && heldFromGrid) {
            action = InventoryAction.drop(heldX, heldY, heldSplit ? heldCount : 0);
        } else if (hitType == HIT_PANEL || hitType == HIT_SORT || hitType == HIT_FILTER) {
            return;
        }
        holding = false;
        if (action != null) {
            UiSounds.play(soundFor(action));
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(action));
        }
    }

    private static int firstFreeArtifactCell(PlayerInventory inv) {
        int cells = artifactCells(inv);
        for (int i = 0; i < cells; i++) {
            if (inv.getLoadout().get(SlotKind.ARTIFACT, i) == null) {
                return i;
            }
        }
        return -1;
    }

    private static net.minecraft.util.SoundEvent soundFor(InventoryAction action) {
        switch (action.getType()) {
            case EQUIP:
            case SET_QUICK_SLOT:
                return ModSounds.ITEM_EQUIP;
            case UNEQUIP:
            case CLEAR_QUICK_SLOT:
                return ModSounds.ITEM_UNEQUIP;
            case DROP:
                return ModSounds.ITEM_DROP;
            default:
                return ModSounds.ITEM_MOVE;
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
                rotateHovered();
            }
            return;
        }
        if (keyCode == mc.gameSettings.keyBindDrop.getKeyCode()) {
            quickDrop(GuiScreen.isCtrlKeyDown());
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    /** Поворачивает многоклеточный предмет в руке на 90° (клавиша R). */
    public void rotateHeld() {
        if (!holding || !heldFromGrid || !heldSpec.isRotatable() || heldSpec.getWidth() == heldSpec.getHeight()) {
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

    /** Поворачивает предмет под курсором на месте (клавиша R). */
    public void rotateHovered() {
        if (holding || hitType != HIT_GRID) {
            return;
        }
        PlacedItem item = ClientInventoryState.get().getGrid().itemAt(hitX, hitY);
        if (item == null || !item.getSpec().isRotatable() || item.getSpec().getWidth() == item.getSpec().getHeight()) {
            return;
        }
        UiSounds.play(ModSounds.ITEM_MOVE);
        ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(InventoryAction.rotate(item.getX(), item.getY())));
    }

    public void quickDrop(boolean wholeStack) {
        if (holding || hitType != HIT_GRID) {
            return;
        }
        PlacedItem item = ClientInventoryState.get().getGrid().itemAt(hitX, hitY);
        if (item == null) {
            return;
        }
        InventoryAction action = InventoryAction.drop(item.getX(), item.getY(), wholeStack ? 0 : 1);
        UiSounds.play(ModSounds.ITEM_DROP);
        ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(action));
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        PlayerInventory inv = ClientInventoryState.get();
        scroll.tick(maxPackScroll(inv.getGrid()));
        List<StatEntry> stats = buildStats(inv);
        statsScroll.tick(Math.max(0, stats.size() - STAT_VISIBLE_ROWS));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHit(dmx, dmy);
        if (holding && heldFromGrid && inv.getGrid().itemAt(heldX, heldY) == null) {
            holding = false;
        }

        // Мягкое затемнение мира, чтобы полупрозрачные панели HUD v3 выглядели как остальные элементы HUD
        drawRect(0, 0, width, height, 0x66000000);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();

        drawEquipPanel(inv);
        drawStatsPanel(stats);
        drawPackPanel(inv);
        drawQuickSlotsPanel(inv);
        drawBottomHints();
        drawPreview(inv);
        drawHeld(dmx, dmy);
        drawTooltip(inv, dmx, dmy);

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    // --- 1. Левая панель: Имя, деньги, нагрузка, экипировка и 6 модулей

    private void drawEquipPanel(PlayerInventory inv) {
        int[] p = PANEL_EQUIP;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, true, true, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();

        // Шапка: | ИМЯ ИГРОКА     4 250 ₽
        drawRect(p[0] + 19, p[1] + 17, p[0] + 21, p[1] + 30, 0xFFEAEAEA);
        String name = mc.player != null ? mc.player.getName().toUpperCase(Locale.ROOT) : "СТАЛКЕР";
        bold.draw(name, p[0] + 28, p[1] + 17, 12.0F, HudV3Draw.C_TEXT, 0.4F);

        String money = MONEY_FMT.format(ClientBalanceState.getBalance()) + " \u20bd";
        float mw = bold.width(money, 11.5F, 0.2F);
        bold.draw(money, p[2] - 19 - mw, p[1] + 17.5F, 11.5F, HudV3Draw.C_TEXT, 0.2F);

        // Шкала нагрузки (4-секционная как в new_invent.png)
        double weight = inv.totalWeight();
        double cap = inv.carryProfile().getCapacity();
        Encumbrance.Level lvl = inv.encumbrance().getLevel();
        int barCol = lvl == Encumbrance.Level.IMMOBILE ? HudV3Draw.C_LVL_3
                : (lvl == Encumbrance.Level.HEAVY ? HudV3Draw.C_LVL_2 : 0xFFD8D8D8);

        regular.draw("НАГРУЗКА", p[0] + 19, p[1] + 43, 9.0F, HudV3Draw.C_MUTED, 0.5F);
        String loadStr = String.format(Locale.ROOT, "%.1f / %.1f кг", weight, cap);
        float lw = regular.width(loadStr, 9.5F, 0.2F);
        regular.draw(loadStr, p[2] - 19 - lw, p[1] + 42.5F, 9.5F, HudV3Draw.C_TEXT, 0.2F);
        HudV3Draw.drawQuadBar(p[0] + 19, p[1] + 58, (p[2] - p[0]) - 38, 4,
                cap > 0.0 ? weight / cap : 0.0, 0.0, 1.0, barCol, barCol, 1.0);

        int equippedModules = 0;
        for (SlotView s : SLOTS) {
            if (s.kind == SlotKind.DEVICE) {
                if (inv.getLoadout().get(s.kind, s.index) != null) {
                    equippedModules++;
                }
            } else {
                drawEquipCard(inv, s, regular);
            }
        }

        // МОДУЛИ (N/6)
        regular.draw("МОДУЛИ (" + equippedModules + "/6)", p[0] + 19, OY + 547, 9.5F, HudV3Draw.C_MUTED, 0.5F);
        for (SlotView s : SLOTS) {
            if (s.kind == SlotKind.DEVICE) {
                drawModuleCell(inv, s);
            }
        }
    }

    private void drawEquipCard(PlayerInventory inv, SlotView s, UiFont regular) {
        boolean hov = !holding && hitType == HIT_SLOT && hitSlot == s;
        box(s.x0, s.y0, s.x1, s.y1, C_SLOT_BG, hov ? C_SLOT_HOV : C_SLOT_EDGE);

        String lbl = s.labelOverride != null ? s.labelOverride : slotLabel(inv, s.kind);
        regular.draw(lbl, s.x0 + 7, s.y0 + 6, 8.5F, HudV3Draw.C_MUTED, 0.4F);

        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec == null) {
            return;
        }
        if (s.kind == SlotKind.BACKPACK && spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER && artifactCells(inv) > 0) {
            drawArtifactCells(inv, s, regular);
            return;
        }
        boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
        int h = s.y1 - s.y0;
        int padTop = h >= 100 ? 20 : 14;
        int padBot = h >= 100 ? 16 : 6;
        int capPx = s.kind == SlotKind.ARMOR ? 186 : 96;
        int maxPx = Math.min(capPx, Math.min(s.x1 - s.x0 - 12, h - padTop - padBot));
        drawItem(spec, 1, s.x0 + 6, s.y0 + padTop, s.x1 - s.x0 - 12, h - padTop - padBot, dim, Math.max(28, maxPx));

        ItemState state = inv.getLoadout().getState(s.kind, s.index);
        drawItemCondition(spec, state, s.x1 - 6, s.y0 + 6, 9.0F);
        if (h >= 100) {
            String itemName = stackFor(spec, 1).getDisplayName();
            text(itemName, s.x0 + 7, s.y1 - 15, 9.0F, 0xFFB8B8B8, 0.2F, false, s.x1 - s.x0 - 14);
        }
    }

    private void drawArtifactCells(PlayerInventory inv, SlotView card, UiFont regular) {
        int cells = artifactCells(inv);
        int filled = 0;
        for (int i = 0; i < cells; i++) {
            SlotView c = ARTIFACT_CELLS[i];
            boolean hov = !holding && hitType == HIT_SLOT && hitSlot == c;
            box(c.x0, c.y0, c.x1, c.y1, 0xD80D0D0D, hov ? C_SLOT_HOV : C_SLOT_EDGE);
            ItemSpec art = inv.getLoadout().get(SlotKind.ARTIFACT, i);
            if (art != null) {
                filled++;
                boolean dim = holding && !heldFromGrid && heldKind == SlotKind.ARTIFACT && heldIndex == i;
                drawItem(art, 1, c.x0 + 2, c.y0 + 2, ART_CELL - 4, ART_CELL - 4, dim, 24);
                drawItemCondition(art, inv.getLoadout().getState(SlotKind.ARTIFACT, i), c.x1 - 2, c.y0 + 2, 8.0F);
            }
        }
        String cnt = filled + "/" + cells;
        float cw = regular.width(cnt, 8.5F, 0.2F);
        regular.draw(cnt, card.x1 - 6 - cw, card.y0 + 6, 8.5F, HudV3Draw.C_MUTED, 0.2F);
    }

    private void drawModuleCell(PlayerInventory inv, SlotView s) {
        boolean hov = !holding && hitType == HIT_SLOT && hitSlot == s;
        box(s.x0, s.y0, s.x1, s.y1, C_SLOT_BG, hov ? C_SLOT_HOV : C_SLOT_EDGE);
        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec != null) {
            boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
            drawItem(spec, 1, s.x0 + 4, s.y0 + 4, 38, 38, dim, 34);
        }
    }

    private String slotLabel(PlayerInventory inv, SlotKind kind) {
        if (kind == SlotKind.BACKPACK) {
            ItemSpec spec = inv.getLoadout().get(SlotKind.BACKPACK, 0);
            if (spec != null && spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER) {
                return "КОНТЕЙНЕР";
            }
            return "РЮКЗАК";
        }
        return up("slot.despitechernobyl.label." + kind.name());
    }

    // --- 2. Центральная панель: Характеристики

    private static final class StatEntry {
        final String label;
        final String value;
        final int valueColor;

        StatEntry(String label, String value, int valueColor) {
            this.label = label;
            this.value = value;
            this.valueColor = valueColor;
        }
    }

    private List<StatEntry> buildStats(PlayerInventory inv) {
        List<StatEntry> out = new ArrayList<>();
        ArtifactBuild arts = inv.getLoadout().artifactBuild();
        Encumbrance.Level loadLvl = inv.encumbrance().getLevel();
        double baseSpeed = loadLvl == Encumbrance.Level.IMMOBILE ? 0.0 : (loadLvl == Encumbrance.Level.HEAVY ? 0.70 : 1.0);
        int speedPct = (int) Math.round(baseSpeed * arts.speedMultiplier() * 100.0);
        int staminaPct = (int) Math.round(inv.carryProfile().getMaxStamina());
        int bulletPct = (int) Math.round(inv.bulletResistance());
        int rupturePct = (int) Math.round(arts.ruptureResist());
        double regen = arts.regenPerSecond();
        int bleedProtPct = (int) Math.round(inv.bleedProtection());
        int bleedNow = (int) Math.round(ClientBleedingState.getLevel());

        out.add(new StatEntry("Скорость", speedPct + "%",
                speedPct > 100 ? HudV3Draw.C_STATUS_GREEN : (speedPct < 100 ? HudV3Draw.C_LVL_2 : HudV3Draw.C_TEXT)));
        out.add(new StatEntry("Выносливость", staminaPct + "%", staminaPct > 100 ? HudV3Draw.C_STATUS_GREEN : HudV3Draw.C_TEXT));
        out.add(new StatEntry("Пулестойкость", bulletPct + "%", bulletPct > 0 ? HudV3Draw.C_TEXT : HudV3Draw.C_MUTED));
        out.add(new StatEntry("Рад. защита", formatRating(inv.protectionRating(HazardType.RADIATION)), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Хим. защита", formatRating(inv.protectionRating(HazardType.CHEMICAL)), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Терм. защита", formatRating(inv.protectionRating(HazardType.THERMAL)), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Пси-защита", formatRating(inv.protectionRating(HazardType.PSIONIC)), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Электрозащита", formatRating(inv.protectionRating(HazardType.ELECTRIC)), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Защита от кровот.", bleedProtPct + "%", bleedProtPct > 0 ? HudV3Draw.C_TEXT : HudV3Draw.C_MUTED));
        out.add(new StatEntry("Кровотечение", bleedNow + "%", bleedNow > 0 ? HudV3Draw.C_LVL_3 : HudV3Draw.C_MUTED));
        out.add(new StatEntry("Макс. вес", String.format(Locale.ROOT, "%.1f кг", inv.carryProfile().getCapacity()), HudV3Draw.C_TEXT));
        out.add(new StatEntry("Разрыв", rupturePct + "%", rupturePct > 0 ? HudV3Draw.C_TEXT : HudV3Draw.C_MUTED));
        out.add(new StatEntry("Регенерация", String.format(Locale.ROOT, "%.1f /с", regen), regen > 0.0 ? HudV3Draw.C_STATUS_GREEN : HudV3Draw.C_MUTED));
        out.add(new StatEntry("Защита от удара", "0%", HudV3Draw.C_MUTED));
        out.add(new StatEntry("Взрыв", "0%", HudV3Draw.C_MUTED));
        out.add(new StatEntry("Шанс клина", "0%", HudV3Draw.C_MUTED));
        out.add(new StatEntry("Заметность", "0%", HudV3Draw.C_MUTED));
        return out;
    }

    private static String formatRating(double rating) {
        return String.valueOf(Math.round(rating));
    }

    private void drawStatsPanel(List<StatEntry> stats) {
        int[] p = PANEL_STATS;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, true, false, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        drawRect(p[0] + 16, p[1] + 17, p[0] + 18, p[1] + 30, 0xFFEAEAEA);
        bold.draw("ХАРАКТЕРИСТИКИ", p[0] + 25, p[1] + 17, 11.5F, HudV3Draw.C_TEXT, 0.4F);

        box(STATS_BOX[0], STATS_BOX[1], STATS_BOX[2], STATS_BOX[3], C_SLOT_BG, C_SLOT_EDGE);

        int shift = statsScroll.pixels(STAT_ROW_H);
        scissor(STATS_BOX[0] + 2, STATS_BOX[1] + 2, STATS_BOX[2] - 8, STATS_BOX[3] - 2);
        for (int i = 0; i < stats.size(); i++) {
            int ry0 = STATS_BOX[1] + 4 + i * STAT_ROW_H - shift;
            int ry1 = ry0 + STAT_ROW_H;
            if (ry1 < STATS_BOX[1] || ry0 > STATS_BOX[3]) {
                continue;
            }
            StatEntry e = stats.get(i);
            boolean active = (i == hoveredStatRow) || (hoveredStatRow < 0 && i == 0);
            if (active) {
                drawRect(STATS_BOX[0] + 3, ry0 + 2, STATS_BOX[2] - 10, ry1 - 2, 0xCC242424);
                drawRect(STATS_BOX[0] + 3, ry0 + 6, STATS_BOX[0] + 5, ry1 - 6, 0xFFEAEAEA);
            }
            drawRect(STATS_BOX[0] + 10, ry1 - 1, STATS_BOX[2] - 12, ry1, 0x20FFFFFF);

            regular.draw(e.label, STATS_BOX[0] + 12, ry0 + 11.5F, 10.0F, active ? 0xFFEAEAEA : 0xFFA4A4A4, 0.1F);
            float vw = bold.width(e.value, 10.5F, 0.1F);
            bold.draw(e.value, STATS_BOX[2] - 14 - vw, ry0 + 11.0F, 10.5F, e.valueColor, 0.1F);
        }
        endScissor();

        int max = Math.max(0, stats.size() - STAT_VISIBLE_ROWS);
        if (max > 0) {
            int sx = STATS_BOX[2] - 5;
            int sy0 = STATS_BOX[1] + 6;
            int len = STATS_BOX[3] - STATS_BOX[1] - 12;
            drawRect(sx, sy0, sx + 2, sy0 + len, 0x88222222);
            int thumb = Math.max(28, len * STAT_VISIBLE_ROWS / stats.size());
            int ty = sy0 + (int) Math.round((len - thumb) * statsScroll.offset() / max);
            drawRect(sx, ty, sx + 2, ty + thumb, 0xFF8A8A8A);
        }
    }

    // --- 3. Правая верхняя панель: Рюкзак 8×10 с реальными размерами предметов (w×h) и фильтрами

    private void drawPackPanel(PlayerInventory inv) {
        int[] p = PANEL_PACK;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, true, false, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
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
        boolean hovSort = !holding && hitType == HIT_SORT;
        box(SORT_BUTTON[0], SORT_BUTTON[1], SORT_BUTTON[2], SORT_BUTTON[3],
                hovSort ? C_BTN_ACTIVE : C_BTN_BG, hovSort ? C_SLOT_HOV : C_SLOT_EDGE);
        regular.drawMiddle("\u2191\u2193 СОРТИРОВКА",
                (SORT_BUTTON[0] + SORT_BUTTON[2]) * 0.5F, (SORT_BUTTON[1] + SORT_BUTTON[3]) * 0.5F,
                9.0F, hovSort ? 0xFFFFFFFF : 0xFFCCCCCC, 0.3F);

        // Сетка 8×6 видимых клеток (скролл до 10 строк = 80 клеток)
        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
        scissor(GRID_X - 2, GRID_Y - 2, GRID_X + viewW + 2, GRID_Y + viewH + 2);
        int shift = scroll.pixels(STEP);

        // 1) Фон всех пустых клеток
        for (int row = Math.max(0, shift / STEP); row <= shift / STEP + VISIBLE_ROWS && row < grid.getHeight(); row++) {
            for (int col = 0; col < grid.getWidth(); col++) {
                int x = GRID_X + col * STEP;
                int y = GRID_Y + row * STEP - shift;
                box(x, y, x + CELL, y + CELL, C_SLOT_BG, C_SLOT_EDGE);
            }
        }

        // 2) Предметы с реальным многоклеточным размером (item.getWidth() × item.getHeight()) и поворотом
        for (PlacedItem item : grid.items()) {
            int y = GRID_Y + item.getY() * STEP - shift;
            if (y + item.getHeight() * STEP <= GRID_Y || y >= GRID_Y + VISIBLE_ROWS * STEP) {
                continue;
            }
            int x = GRID_X + item.getX() * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            boolean matchesFilter = activeFilter.matches(item.getSpec());
            drawItemCell(item.getSpec(), x, y, w, h);
            boolean heldDim = holding && heldFromGrid && !heldSplit && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, heldDim || !matchesFilter, item.isRotated());
            drawItemState(item.getSpec(), item.getState(), x, y, w);
            if (!matchesFilter) {
                drawRect(x, y, x + w, y + h, 0x99121212);
            }
            boolean hovered = hitType == HIT_GRID && !holding && grid.itemAt(hitX, hitY) == item;
            if (hovered) {
                selectBox(x, y, x + w, y + h);
            }
        }
        endScissor();

        // Скроллбар рюкзака
        int max = maxPackScroll(grid);
        if (max > 0) {
            int sx = GRID_X + viewW + 10;
            drawRect(sx, GRID_Y, sx + 3, GRID_Y + viewH, 0x88202020);
            int thumb = Math.max(28, viewH * VISIBLE_ROWS / grid.getHeight());
            int ty = GRID_Y + (int) Math.round((viewH - thumb) * scroll.offset() / max);
            drawRect(sx, ty, sx + 3, ty + thumb, 0xFF8A8A8A);
        }
    }

    // --- 4. Правая нижняя панель: Быстрые слоты F1..F5

    private void drawQuickSlotsPanel(PlayerInventory inv) {
        int[] p = PANEL_QUICK;
        HudV3Draw.drawPanelFrame(p[0], p[1], p[2], p[3], true, true, false, 1.0);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();
        drawRect(p[0] + 19, p[1] + 14, p[0] + 21, p[1] + 27, 0xFFEAEAEA);
        bold.draw("БЫСТРЫЕ СЛОТЫ", p[0] + 28, p[1] + 14.5F, 11.5F, HudV3Draw.C_TEXT, 0.4F);

        for (int i = 0; i < PlayerInventory.QUICK_SLOT_COUNT; i++) {
            int qx = QUICK_X0 + i * (QUICK_SIZE + QUICK_GAP);
            int qy = QUICK_Y0;
            boolean hov = hitType == HIT_QUICK && hitIndex == i;
            box(qx, qy, qx + QUICK_SIZE, qy + QUICK_SIZE, C_SLOT_BG, hov ? C_SLOT_HOV : C_SLOT_EDGE);

            String keyLbl = QuickSlotsHud.slotKeyLabel(i);
            regular.draw(keyLbl, qx + 5, qy + 4, 8.5F, 0xFF7C7C7C, 0.2F);

            String itemId = inv.getQuickSlot(i);
            if (itemId != null && !itemId.isEmpty()) {
                int count = inv.countInGrid(itemId);
                QuickSlotsHud.drawAssignedItemIcon(mc, itemId, qx + 9, qy + 9, 40, count > 0);
                String cnt = String.valueOf(count);
                float cw = bold.width(cnt, 10.5F, 0.0F);
                float cx = qx + QUICK_SIZE - 5.0F - cw;
                float cy = qy + QUICK_SIZE - 14.5F;
                bold.draw(cnt, cx + 0.8F, cy + 0.8F, 10.5F, 0xCC000000, 0.0F);
                bold.draw(cnt, cx, cy, 10.5F, count > 0 ? HudV3Draw.C_TEXT : HudV3Draw.C_DIM, 0.0F);
            }
        }
    }

    // --- Нижняя строка подсказок клавиш (1:1 по new_invent.png)

    private void drawBottomHints() {
        String[][] hints = {
                {"ЛКМ", "Выбор / Переместить"},
                {"ПКМ", "Использовать / Очистить"},
                {"R", "Повернуть"},
                {"SHIFT + ЛКМ", "Быстрый перенос"},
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
        int yMid = OY + 656;
        for (int i = 0; i < hints.length; i++) {
            int bx0 = Math.round(x);
            int bx1 = Math.round(x + badgeW[i]);
            box(bx0, yMid - 10, bx1, yMid + 10, HudV3Draw.C_BG, HudV3Draw.C_EDGE);
            bold.drawMiddle(hints[i][0], (bx0 + bx1) * 0.5F, yMid, 9.0F, 0xFFEAEAEA, 0.3F);
            regular.draw(hints[i][1], bx1 + 6.0F, yMid - 5.0F, 10.0F, 0xFF9E9E9E, 0.2F);
            x = bx1 + 6.0F + labelW[i] + 20.0F;
        }
    }

    // --- подсветка многоклеточного места, предмет в руке и тултип

    private void drawPreview(PlayerInventory inv) {
        if (!holding) {
            return;
        }
        if (hitType == HIT_GRID) {
            int tx = hitX - heldOffX;
            int ty = hitY - heldOffY;
            boolean ok = heldFromGrid ? previewMove(inv, tx, ty) : inv.getGrid().canPlace(heldSpec, tx, ty, false);
            int heldW = heldRotated ? heldSpec.getHeight() : heldSpec.getWidth();
            int heldH = heldRotated ? heldSpec.getWidth() : heldSpec.getHeight();
            int x = GRID_X + tx * STEP;
            int y = GRID_Y + ty * STEP - scroll.pixels(STEP);
            int w = heldW * STEP - (STEP - CELL);
            int h = heldH * STEP - (STEP - CELL);
            int viewW = inv.getGrid().getWidth() * STEP - (STEP - CELL);
            int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
            scissor(GRID_X, GRID_Y, GRID_X + viewW, GRID_Y + viewH);
            drawRect(x, y, x + w, y + h, ok ? C_GOOD : C_BAD);
            endScissor();
        } else if (hitType == HIT_SLOT) {
            boolean ok = heldFromGrid && !heldSplit && heldCount == 1 && inv.getLoadout().canEquip(heldSpec, hitSlot.kind, hitSlot.index);
            if (!ok && heldFromGrid && !heldSplit && heldCount == 1 && hitSlot.kind == SlotKind.BACKPACK && heldSpec.getSlotKind() == SlotKind.ARTIFACT) {
                ok = firstFreeArtifactCell(inv) >= 0;
            }
            drawRect(hitSlot.x0, hitSlot.y0, hitSlot.x1, hitSlot.y1, ok ? C_GOOD : C_BAD);
        } else if (hitType == HIT_QUICK) {
            boolean ok = heldFromGrid && heldSpec != null && heldSpec.isUsable();
            int qx = QUICK_X0 + hitIndex * (QUICK_SIZE + QUICK_GAP);
            drawRect(qx, QUICK_Y0, qx + QUICK_SIZE, QUICK_Y0 + QUICK_SIZE, ok ? C_GOOD : C_BAD);
        }
    }

    private boolean previewMove(PlayerInventory inv, int tx, int ty) {
        int key = (heldRotated ? 1 : 0) + (heldSplit ? 2 : 0) + heldCount * 4;
        if (scratchSource != inv || scratchTx != tx || scratchTy != ty || scratchKey != key) {
            scratchSource = inv;
            scratchTx = tx;
            scratchTy = ty;
            scratchKey = key;
            PlayerInventory copy = InventoryCodec.decode(InventoryCodec.encode(inv), ModItemCatalog.get()).getInventory();
            MoveResult r = copy.getGrid().moveCount(heldX, heldY, tx, ty, heldRotated, heldSplit ? heldCount : 0);
            scratchValid = r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
        }
        return scratchValid;
    }

    private void drawHeld(double dmx, double dmy) {
        if (!holding) {
            return;
        }
        int w = (heldRotated ? heldSpec.getHeight() : heldSpec.getWidth()) * STEP - (STEP - CELL);
        int h = (heldRotated ? heldSpec.getWidth() : heldSpec.getHeight()) * STEP - (STEP - CELL);
        if (!heldFromGrid) {
            w = CELL;
            h = CELL;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        int hx = (int) dmx - heldOffX * STEP - CELL / 2;
        int hy = (int) dmy - heldOffY * STEP - CELL / 2;
        drawItem(heldSpec, heldCount, hx, hy, w, h, false, heldRotated);
        drawItemState(heldSpec, heldState, hx, hy, w);
        GlStateManager.popMatrix();
    }

    private void drawTooltip(PlayerInventory inv, double dmx, double dmy) {
        if (holding || hitType == HIT_NONE || hitType == HIT_PANEL || hitType == HIT_SORT || hitType == HIT_FILTER) {
            return;
        }
        List<String> lines = new ArrayList<>();
        ItemSpec spec = null;
        int count = 1;
        ItemState state = ItemState.NEW;
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item != null) {
                spec = item.getSpec();
                count = item.getCount();
                state = item.getState();
            }
        } else if (hitType == HIT_QUICK) {
            String qid = inv.getQuickSlot(hitIndex);
            if (qid != null && !qid.isEmpty()) {
                spec = ModItemCatalog.get().get(qid);
                count = inv.countInGrid(qid);
            } else {
                lines.add("Быстрый слот " + QuickSlotsHud.slotKeyLabel(hitIndex));
                lines.add("Перетащите сюда аптечку, бинт, антирад или еду");
            }
        } else if (hitType == HIT_SLOT) {
            spec = inv.getLoadout().get(hitSlot.kind, hitSlot.index);
            state = inv.getLoadout().getState(hitSlot.kind, hitSlot.index);
            if (spec == null) {
                lines.add(I18n.format("slot.despitechernobyl.full." + hitSlot.kind.name()));
            }
        }
        if (spec != null) {
            lines.addAll(itemTooltipLines(spec, count, state));
            if (hitType == HIT_QUICK) {
                lines.add("ПКМ — убрать из быстрого слота");
            }
        }
        if (!lines.isEmpty()) {
            drawTooltipLines(lines, dmx, dmy);
        }
    }
}
