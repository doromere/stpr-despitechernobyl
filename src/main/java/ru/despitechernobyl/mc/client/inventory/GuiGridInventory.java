package ru.despitechernobyl.mc.client.inventory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.stamina.ClientStaminaState;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.sound.ModSounds;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.MoveResult;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketInventoryAction;

/**
 * Экран инвентаря по макету автора (art/ui/inventory-mockup-v1.png). Рисуется на «виртуальном холсте» 1920×1080:
 * все координаты ниже это пиксели макета, а экран сам масштабирует холст под окно.
 *
 * Управление: клик по предмету берёт его, клик по месту кладёт, правая кнопка отменяет, клик вне панелей выбрасывает стопку,
 * колесо мыши прокручивает сетку. Экран ничего не меняет сам: он шлёт серверу запросы и показывает то, что сервер прислал.
 */
@SideOnly(Side.CLIENT)
public class GuiGridInventory extends GuiCanvasScreen {

    // --- сетка (макет: клетка 58, шаг 64, 9 колонок, 8 видимых строк)
    private static final int GRID_X = 1005;
    private static final int GRID_Y = 236;
    private static final int STEP = 64;
    private static final int CELL = 58;
    private static final int VISIBLE_ROWS = 8;

    // --- панели
    private static final int[] PANEL_MODULES = {353, 189, 466, 683};
    private static final int[] PANEL_EQUIP = {466, 152, 930, 966};
    private static final int[] PANEL_PACK = {960, 152, 1619, 912};

    /** Слот экипировки на экране. */
    private static final class SlotView {
        final SlotKind kind;
        final int index;
        final int x0;
        final int y0;
        final int x1;
        final int y1;
        final boolean round;
        final String badge;

        SlotView(SlotKind kind, int index, int x0, int y0, int x1, int y1, boolean round, String badge) {
            this.kind = kind;
            this.index = index;
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.round = round;
            this.badge = badge;
        }

        boolean contains(double dx, double dy) {
            if (round) {
                double cx = (x0 + x1) / 2.0;
                double cy = (y0 + y1) / 2.0;
                double r = (x1 - x0) / 2.0;
                return (dx - cx) * (dx - cx) + (dy - cy) * (dy - cy) <= r * r;
            }
            return dx >= x0 && dx < x1 && dy >= y0 && dy < y1;
        }
    }

    private static final List<SlotView> SLOTS = new ArrayList<>();

    static {
        SLOTS.add(new SlotView(SlotKind.NIGHT_VISION, 0, 495, 216, 638, 356, false, null));
        SLOTS.add(new SlotView(SlotKind.BACKPACK, 0, 495, 376, 638, 566, false, null));
        SLOTS.add(new SlotView(SlotKind.ARMOR, 0, 666, 216, 888, 566, false, null));
        SLOTS.add(new SlotView(SlotKind.DETECTOR, 0, 495, 594, 638, 684, false, null));
        SLOTS.add(new SlotView(SlotKind.SIDEARM, 0, 666, 594, 888, 684, false, "1"));
        SLOTS.add(new SlotView(SlotKind.KNIFE, 0, 495, 698, 638, 768, false, null));
        SLOTS.add(new SlotView(SlotKind.GRENADE, 0, 666, 698, 888, 768, false, null));
        SLOTS.add(new SlotView(SlotKind.PRIMARY_WEAPON, 0, 495, 782, 888, 940, false, "2"));
        for (int i = 0; i < 5; i++) {
            int cy = 254 + 87 * i;
            SLOTS.add(new SlotView(SlotKind.DEVICE, i, 371, cy - 36, 443, cy + 36, true, null));
        }
    }

    /**
     * Ячейки артефактов: рисуются внутри карточки рюкзака, когда в ней надет контейнер артефактов (макета на это у автора нет, сделано внутри
     * уже нарисованного слота). Две колонки по три ряда, сколько ячеек активно, решает контейнер ({@code activeArtifactSlots}).
     * В SLOTS они не входят: попадание проверяется раньше, чем в карточку рюкзака.
     */
    private static final int ARTIFACT_CELL = 46;
    private static final int ARTIFACT_GAP = 6;
    private static final SlotView[] ARTIFACT_CELLS = new SlotView[ru.despitechernobyl.core.artifact.ArtifactCatalog.MAX_CONTAINER_SLOTS];

    static {
        int left = 495 + (143 - (2 * ARTIFACT_CELL + ARTIFACT_GAP)) / 2;
        int top = 376 + 32;
        for (int i = 0; i < ARTIFACT_CELLS.length; i++) {
            int x = left + (i % 2) * (ARTIFACT_CELL + ARTIFACT_GAP);
            int y = top + (i / 2) * (ARTIFACT_CELL + ARTIFACT_GAP);
            ARTIFACT_CELLS[i] = new SlotView(SlotKind.ARTIFACT, i, x, y, x + ARTIFACT_CELL, y + ARTIFACT_CELL, false, null);
        }
    }

    /** Сколько ячеек артефактов сейчас на экране (0, если контейнер не надет). */
    private static int artifactCells(PlayerInventory inv) {
        return Math.min(ARTIFACT_CELLS.length, inv.getLoadout().activeArtifactSlots());
    }

    // --- прокрутка сетки
    private final SmoothScroll scroll = new SmoothScroll();

    // --- что игрок «держит» в руке (предмет остаётся на месте до ответа сервера)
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
    private boolean heldRotated; // предмет в руке повёрнут (R)
    private boolean heldSplit; // в руке только часть стопки (правая кнопка или Ctrl+клик)

    private static final int[] SORT_BUTTON = {1365, 172, 1495, 202};

    // --- результат попадания мыши
    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_GRID = 2;
    private static final int HIT_SLOT = 3;
    private static final int HIT_BUTTON = 4;
    private int hitType;
    private int hitX;
    private int hitY;
    private SlotView hitSlot;

    private PlayerInventory scratchSource;
    private int scratchTx = Integer.MIN_VALUE;
    private int scratchTy;
    private boolean scratchValid;
    private int scratchTurn;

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
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private int maxScroll() {
        return Math.max(0, ClientInventoryState.get().getGrid().getHeight() - VISIBLE_ROWS);
    }

    // ---------------------------------------------------------------- попадание

    private static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }

    private void updateHit(double dx, double dy) {
        hitType = HIT_NONE;
        hitSlot = null;
        InventoryGrid grid = ClientInventoryState.get().getGrid();
        int viewW = grid.getWidth() * STEP;
        if (dx >= GRID_X && dy >= GRID_Y && dx < GRID_X + viewW && dy < GRID_Y + VISIBLE_ROWS * STEP) {
            hitType = HIT_GRID;
            hitX = (int) ((dx - GRID_X) / STEP);
            hitY = (int) Math.floor((dy - GRID_Y) / STEP + scroll.offset());
            return;
        }
        if (in(dx, dy, SORT_BUTTON)) {
            hitType = HIT_BUTTON;
            return;
        }
        int cells = artifactCells(ClientInventoryState.get());
        for (int i = 0; i < cells; i++) {
            if (ARTIFACT_CELLS[i].contains(dx, dy)) {
                hitType = HIT_SLOT;
                hitSlot = ARTIFACT_CELLS[i];
                return;
            }
        }
        for (SlotView s : SLOTS) {
            if (s.contains(dx, dy)) {
                hitType = HIT_SLOT;
                hitSlot = s;
                return;
            }
        }
        if (in(dx, dy, PANEL_MODULES) || in(dx, dy, PANEL_EQUIP) || in(dx, dy, PANEL_PACK)) {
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
                clickDesign(toDesignX(mouseX), toDesignY(mouseY), true); // без предмета берёт половину стопки
            }
            return;
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        clickDesign(toDesignX(mouseX), toDesignY(mouseY), isCtrlKeyDown());
    }

    /** Клик левой кнопкой в координатах макета (1920×1080). Отдельный метод, чтобы его можно было проверить без мыши. */
    public void clickDesign(double dx, double dy) {
        clickDesign(dx, dy, false);
    }

    /** {@code split}: взять половину стопки (Ctrl+клик или правая кнопка). */
    public void clickDesign(double dx, double dy, boolean split) {
        updateHit(dx, dy);
        if (hitType == HIT_BUTTON) {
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
            scroll.by(wheel > 0 ? -1 : 1, maxScroll());
        }
    }

    private void pickUp(boolean split) {
        PlayerInventory inv = ClientInventoryState.get();
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item != null) {
                holding = true;
                heldFromGrid = true;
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

    private void putDown() {
        InventoryAction action = null;
        if (hitType == HIT_GRID) {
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
                    // артефакт отпущен на карточку контейнера (не на ячейку): кладём в первую свободную ячейку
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
        } else if (hitType == HIT_PANEL || hitType == HIT_BUTTON) {
            return; // клик по рамке, заголовку или кнопке: предмет остаётся в руке
        }
        holding = false;
        if (action != null) {
            UiSounds.play(soundFor(action));
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(action));
        }
    }

    /** Номер первой пустой активной ячейки артефактов или -1. */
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
                return ModSounds.ITEM_EQUIP;
            case UNEQUIP:
                return ModSounds.ITEM_UNEQUIP;
            case DROP:
                return ModSounds.ITEM_DROP;
            default:
                return ModSounds.ITEM_MOVE;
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

    /** Поворачивает предмет в руке на 90 градусов (если он не квадратный и поворачиваемый); положение курсора внутри предмета пересчитывается. */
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

    /** R над предметом без «руки»: повернуть его на месте (сервер проверит, хватает ли места). */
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

    /**
     * Быстрый выброс предмета под курсором (клавиша выброса, обычно Q): одна штука, с Ctrl вся стопка.
     * Работает, только если предмет не взят в руку. Отдельный метод, чтобы проверять без клавиатуры.
     */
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
        scroll.tick(maxScroll());
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHit(dmx, dmy);
        if (holding && heldFromGrid && inv.getGrid().itemAt(heldX, heldY) == null) {
            holding = false; // сервер уже убрал предмет
        }

        drawRect(0, 0, width, height, C_BG);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        drawModulesPanel(inv);
        drawEquipPanel(inv);
        drawPackPanel(inv);
        drawKeyHints("ui.despitechernobyl.hint.inventory", 940, 944);
        drawPreview(inv);
        drawHeld(dmx, dmy);
        drawTooltip(inv, dmx, dmy);

        GlStateManager.popMatrix();
    }

    // --- панель модулей

    private void drawModulesPanel(PlayerInventory inv) {
        box(PANEL_MODULES[0], PANEL_MODULES[1], PANEL_MODULES[2], PANEL_MODULES[3], C_PANEL, C_PANEL_EDGE);
        String modules = up("ui.despitechernobyl.modules");
        textMiddleLeft(modules, 358 + (104 - Math.min(104, textWidth(modules, 12F, 1.2F, true))) / 2.0F, 203, 12F, C_LABEL, 1.2F, true, 104.0F);
        for (SlotView s : SLOTS) {
            if (s.kind == SlotKind.DEVICE) {
                drawCircleSlot(inv, s);
            }
        }
    }

    private void drawCircleSlot(PlayerInventory inv, SlotView s) {
        int cx = (s.x0 + s.x1) / 2;
        int cy = (s.y0 + s.y1) / 2;
        float ring = Math.max(1.8F, 2.2F * pixelSize()); // рамка не тоньше двух пикселей экрана
        fillCircleSmooth(cx, cy, 36.0F, 0xFF444444);
        fillCircleSmooth(cx, cy, 36.0F - ring, 0xFF222222);
        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec != null) {
            boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
            drawItem(spec, 1, cx - 30, cy - 30, 60, 60, dim, 44);
        }
    }

    /** Состояние надетого в карточке слота: ступень «+3» сразу после подписи слота, износ справа в углу (левее значка номера, если он есть). */
    private void drawCardState(ItemSpec spec, ItemState state, SlotView s) {
        String label = slotLabel(ClientInventoryState.get(), s.kind);
        int labelEnd = s.x0 + 12 + Math.round(textWidth(label, 12, 0.5F, true));
        drawItemGrade(spec, state, labelEnd + 10, s.y0 + 8, 12.0F);
        drawItemCondition(spec, state, s.badge != null ? s.x1 - 34 : s.x1 - 10, s.y0 + 8, 12.0F);
    }

    // --- панель снаряжения

    private void drawEquipPanel(PlayerInventory inv) {
        int[] p = PANEL_EQUIP;
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, 29, "01", up("ui.despitechernobyl.equipment"), up("ui.despitechernobyl.protection") + " " + overallProtection(inv) + "%");
        for (SlotView s : SLOTS) {
            if (s.kind != SlotKind.DEVICE) {
                drawCard(inv, s);
            }
        }
    }

    /** Общая защита: средний рейтинг по всем опасностям от максимального (уровень 5 = 500). */
    private int overallProtection(PlayerInventory inv) {
        double sum = 0.0;
        for (HazardType t : HazardType.values()) {
            sum += Math.min(500.0, inv.protectionRating(t)) / 500.0;
        }
        return (int) Math.round(sum / HazardType.values().length * 100.0);
    }

    private String slotLabel(PlayerInventory inv, SlotKind kind) {
        if (kind == SlotKind.BACKPACK) {
            ItemSpec spec = inv.getLoadout().get(SlotKind.BACKPACK, 0);
            if (spec != null && spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER) {
                return up("slot.despitechernobyl.label.ARTIFACT_CONTAINER");
            }
            if (spec != null) {
                return up("slot.despitechernobyl.label.BACKPACK");
            }
            return up("slot.despitechernobyl.label.BACKPACK_EMPTY");
        }
        return up("slot.despitechernobyl.label." + kind.name());
    }

    private void drawCard(PlayerInventory inv, SlotView s) {
        chamferBox(s.x0, s.y0, s.x1, s.y1, 11, false, C_CARD, C_CARD_EDGE, 0xFF6A6A6A, 1.0F);
        drawRect(s.x0, s.y0, s.x0 + 3, s.y0 + 17, 0xFF8A8A8A); // чёрточка слева от подписи слота (макет v2)
        int innerW = s.x1 - s.x0 - 26 - (s.badge != null ? 26 : 0);
        text(slotLabel(inv, s.kind), s.x0 + 12, s.y0 + 7, 12, C_LABEL, 0.5F, true, innerW);
        if (s.badge != null) {
            accentBadge(s.x1 - 28, s.y0 + 8, s.x1 - 10, s.y0 + 26, s.badge);
        }
        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec == null) {
            return;
        }
        if (s.kind == SlotKind.BACKPACK && spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER && artifactCells(inv) > 0) {
            drawArtifactCells(inv, s);
            return;
        }
        boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
        boolean tall = s.y1 - s.y0 >= 120;
        if (!tall) {
            drawItem(spec, 1, s.x0 + 8, s.y0 + 14, s.x1 - s.x0 - 16, s.y1 - s.y0 - 22, dim, 56);
            drawCardState(spec, inv.getLoadout().getState(s.kind, s.index), s);
            return; // низкие карточки (детектор, нож, граната): без подписи внизу, как в макете
        }
        boolean armor = s.kind == SlotKind.ARMOR;
        drawItem(spec, 1, s.x0 + 8, s.y0 + 24, s.x1 - s.x0 - 16, s.y1 - s.y0 - (armor ? 94 : 54), dim, 150);
        drawCardState(spec, inv.getLoadout().getState(s.kind, s.index), s);
        int left = s.x0 + 10;
        int right = s.x1 - 10;
        int row = s.y1 - 26;
        if (armor) {
            // два ряда по две опасности: подпись серым, значение белым
            String[] keys = {"RADIATION", "CHEMICAL", "PSIONIC", "THERMAL"};
            for (int i = 0; i < keys.length; i++) {
                int cx = left + (i % 2) * ((right - left) / 2);
                int cy = s.y1 - 48 + (i / 2) * 20;
                String label = sentenceCase(I18n.format("ui.despitechernobyl.hazard." + keys[i]));
                String value = String.valueOf((int) inv.protectionRating(HazardType.valueOf(keys[i])));
                float w = text(label, cx, cy, 12, C_LABEL, 0.0F, false, 0.0F);
                text(value, cx + w + 8, cy, 13, C_TEXT, 0.0F, true, 0.0F);
            }
            // пулестойкость (ступень улучшения и модификации) отдельной строкой над опасностями
            float bw = text(sentenceCase(I18n.format("ui.despitechernobyl.hazard.BULLET")), left, s.y1 - 68, 12, C_LABEL, 0.0F, false, 0.0F);
            text(Math.round(inv.bulletResistance()) + "%", left + bw + 8, s.y1 - 68, 13, C_TEXT, 0.0F, true, 0.0F);
            // электрозащита справа от пулестойкости (пятая опасность, места в двух рядах по две больше нет)
            int ex = left + (right - left) / 2;
            float ew = text(sentenceCase(I18n.format("ui.despitechernobyl.hazard.ELECTRIC")), ex, s.y1 - 68, 12, C_LABEL, 0.0F, false, 0.0F);
            text(String.valueOf((int) inv.protectionRating(HazardType.ELECTRIC)), ex + ew + 8, s.y1 - 68, 13, C_TEXT, 0.0F, true, 0.0F);
        } else if (s.kind == SlotKind.BACKPACK && spec.getSlotKind() == SlotKind.BACKPACK) {
            text(I18n.format("ui.despitechernobyl.pack.capacity", (int) spec.getCapacityBonus()), left, row, 13, C_TEXT, 0.0F, false, right - left);
        } else if (s.kind == SlotKind.BACKPACK) {
            text(up("ui.despitechernobyl.cells"), left, row, 12, C_LABEL, 0.5F, false, 0.0F);
            textRight("0 / -", right, row, 13, C_TEXT, 0.0F, true);
        } else {
            text(stackFor(spec, 1).getDisplayName(), left, row, 12, C_LABEL, 0.5F, false, right - left);
        }
    }

    /** Ячейки артефактов внутри карточки контейнера: рамка, артефакт (если есть) и подсветка под курсором. */
    private void drawArtifactCells(PlayerInventory inv, SlotView card) {
        int cells = artifactCells(inv);
        int filled = 0;
        for (int i = 0; i < cells; i++) {
            SlotView c = ARTIFACT_CELLS[i];
            box(c.x0, c.y0, c.x1, c.y1, C_CELL, C_CELL_EDGE);
            ItemSpec artifact = inv.getLoadout().get(SlotKind.ARTIFACT, i);
            if (artifact != null) {
                filled++;
                boolean dim = holding && !heldFromGrid && heldKind == SlotKind.ARTIFACT && heldIndex == i;
                drawItem(artifact, 1, c.x0 + 3, c.y0 + 3, ARTIFACT_CELL - 6, ARTIFACT_CELL - 6, dim, 40);
                drawItemCondition(artifact, inv.getLoadout().getState(SlotKind.ARTIFACT, i), c.x0 + ARTIFACT_CELL - 3, c.y0 + 3, 10.5F);
            }
            if (hitType == HIT_SLOT && hitSlot == c && !holding) {
                selectBox(c.x0, c.y0, c.x1, c.y1);
            }
        }
        textRight(filled + " / " + cells, card.x1 - 10, card.y0 + 8, 12, C_LABEL, 0.0F, true);
    }

    // --- панель рюкзака (сетка и нагрузка)

    private void drawPackPanel(PlayerInventory inv) {
        int[] p = PANEL_PACK;
        InventoryGrid grid = inv.getGrid();
        int total = grid.getWidth() * grid.getHeight();
        int used = total - grid.freeCells();
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, 45, "02", up("ui.despitechernobyl.pack"), used + " / " + total);
        drawSmallButton(SORT_BUTTON, up("ui.despitechernobyl.sort"), hitType == HIT_BUTTON && !holding);

        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
        scissor(GRID_X, GRID_Y, GRID_X + viewW, GRID_Y + viewH);
        int shift = scroll.pixels(STEP); // на сколько пикселей сетка уже прокручена
        for (int cx = 0; cx < grid.getWidth(); cx++) {
            for (int row = shift / STEP; row <= shift / STEP + VISIBLE_ROWS && row < grid.getHeight(); row++) {
                int x = GRID_X + cx * STEP;
                int y = GRID_Y + row * STEP - shift;
                box(x, y, x + CELL, y + CELL, C_CELL, C_CELL_EDGE);
            }
        }
        for (PlacedItem item : grid.items()) {
            int y = GRID_Y + item.getY() * STEP - shift;
            if (y + item.getHeight() * STEP <= GRID_Y || y >= GRID_Y + VISIBLE_ROWS * STEP) {
                continue;
            }
            int x = GRID_X + item.getX() * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            drawItemCell(item.getSpec(), x, y, w, h);
            boolean dim = holding && heldFromGrid && !heldSplit && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, dim, item.isRotated());
            drawItemState(item.getSpec(), item.getState(), x, y, w);
            boolean hovered = hitType == HIT_GRID && !holding && grid.itemAt(hitX, hitY) == item;
            if (hovered) {
                selectBox(x, y, x + w, y + h);
            }
        }
        endScissor();
        drawScrollbar(grid);
        drawLoad(inv);
    }

    private void drawScrollbar(InventoryGrid grid) {
        int max = maxScroll();
        if (max == 0) {
            return;
        }
        int x = 1593;
        int top = GRID_Y;
        int length = VISIBLE_ROWS * STEP - (STEP - CELL);
        drawRect(x, top, x + 4, top + length, 0xFF222222);
        int thumb = Math.max(24, length * VISIBLE_ROWS / grid.getHeight());
        int thumbY = top + (int) Math.round((length - thumb) * scroll.offset() / max);
        drawRect(x, thumbY, x + 4, thumbY + thumb, 0xFF8A8A8A);
    }

    private void drawLoad(PlayerInventory inv) {
        int x0 = 1005;
        int x1 = 1575;
        drawLoadMeter(inv, x0, x1, 770, 816);

        // выносливость: запас тела и рюкзака (рюкзаки прибавляют к нему), текущее значение и полоска; показывается всегда
        double staminaCap = inv.carryProfile().getMaxStamina();
        double stamina = ClientStaminaState.isKnown() ? Math.min(staminaCap, ClientStaminaState.getValue()) : staminaCap;
        text(up("ui.despitechernobyl.stamina"), x0, 846, 13, C_LABEL, 0.8F, true, 0.0F);
        String st = String.format(Locale.ROOT, "%.0f / %.0f", stamina, staminaCap);
        textRight(st, x1, 845, 14, C_TEXT, 0.0F, false);
        drawRect(x0, 872, x1, 875, 0xFF2A2A2A);
        drawRect(x0, 872, x0 + (int) Math.round((x1 - x0) * Math.max(0.0, Math.min(1.0, stamina / staminaCap))), 875, C_TEXT);
    }

    // --- подсветка места и предмет в руке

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
                ok = firstFreeArtifactCell(inv) >= 0; // артефакт над карточкой контейнера уйдёт в свободную ячейку
            }
            if (hitSlot.round) {
                fillCircleSmooth((hitSlot.x0 + hitSlot.x1) / 2.0F, (hitSlot.y0 + hitSlot.y1) / 2.0F, 36.0F, ok ? C_GOOD : C_BAD);
            } else {
                drawRect(hitSlot.x0, hitSlot.y0, hitSlot.x1, hitSlot.y1, ok ? C_GOOD : C_BAD);
            }
        }
    }

    /** Проверка «разрешит ли сервер перенос» на временной копии (предмет освобождает свои клетки). */
    private boolean previewMove(PlayerInventory inv, int tx, int ty) {
        int turnKey = (heldRotated ? 1 : 0) + (heldSplit ? 2 : 0) + heldCount * 4;
        if (scratchSource != inv || scratchTx != tx || scratchTy != ty || scratchTurn != turnKey) {
            scratchSource = inv;
            scratchTx = tx;
            scratchTy = ty;
            scratchTurn = turnKey;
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
            w = 80;
            h = 80;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        int hx = (int) dmx - heldOffX * STEP - CELL / 2;
        int hy = (int) dmy - heldOffY * STEP - CELL / 2;
        drawItem(heldSpec, heldCount, hx, hy, w, h, false, heldRotated);
        drawItemState(heldSpec, heldState, hx, hy, w);
        GlStateManager.popMatrix();
    }

    // --- подсказка (рисуется на холсте, тем же шрифтом)

    private void drawTooltip(PlayerInventory inv, double dmx, double dmy) {
        if (holding || hitType == HIT_NONE || hitType == HIT_PANEL || hitType == HIT_BUTTON) {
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
        } else {
            spec = inv.getLoadout().get(hitSlot.kind, hitSlot.index);
            state = inv.getLoadout().getState(hitSlot.kind, hitSlot.index);
            if (spec == null) {
                lines.add(I18n.format("slot.despitechernobyl.full." + hitSlot.kind.name()));
            }
        }
        if (spec != null) {
            lines.addAll(itemTooltipLines(spec, count, state));
        }
        drawTooltipLines(lines, dmx, dmy);
    }
}
