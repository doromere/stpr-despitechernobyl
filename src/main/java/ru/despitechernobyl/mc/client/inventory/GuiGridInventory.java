package ru.despitechernobyl.mc.client.inventory;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.mc.client.item.ClientItemUse;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.stamina.ClientStaminaState;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.sound.ModSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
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
public class GuiGridInventory extends GuiScreen {

    // --- виртуальный холст
    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;

    // --- сетка (макет: клетка 58, шаг 64, 9 колонок, 8 видимых строк)
    private static final int GRID_X = 1005;
    private static final int GRID_Y = 236;
    private static final int STEP = 64;
    private static final int CELL = 58;
    private static final int VISIBLE_ROWS = 8;

    // --- панели
    private static final int[] PANEL_MODULES = {353, 189, 466, 696};
    private static final int[] PANEL_EQUIP = {466, 152, 930, 966};
    private static final int[] PANEL_PACK = {960, 152, 1619, 912};

    // --- цвета
    private static final int C_BG = 0xE60D0D0D;
    private static final int C_PANEL = 0xFF1B1B1B;
    private static final int C_PANEL_EDGE = 0xFF2B2B2B;
    private static final int C_CELL = 0xFF191919;
    private static final int C_CELL_EDGE = 0xFF2A2A2A;
    private static final int C_CARD = 0xFF222222;
    private static final int C_CARD_EDGE = 0xFF343434;
    private static final int C_LABEL = 0xFF7A7A7A;
    private static final int C_TEXT = 0xFFE4E4E4;
    private static final int C_DIM = 0xFF555555;
    private static final int C_RED = 0xFFB04A44;
    private static final int C_GOOD = 0x6600FF00;
    private static final int C_BAD = 0x66FF0000;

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
            int cy = 268 + 87 * i;
            SLOTS.add(new SlotView(SlotKind.DEVICE, i, 371, cy - 36, 443, cy + 36, true, null));
        }
    }

    // --- масштаб холста (в единицах GUI) и прокрутка
    private double cs = 1.0;
    private double offX;
    private double offY;
    private int sf = 1;
    private int scroll;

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
    private int heldCount;

    // --- результат попадания мыши
    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_GRID = 2;
    private static final int HIT_SLOT = 3;
    private int hitType;
    private int hitX;
    private int hitY;
    private SlotView hitSlot;

    private PlayerInventory scratchSource;
    private int scratchTx = Integer.MIN_VALUE;
    private int scratchTy;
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
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void updateCanvas() {
        sf = new ScaledResolution(mc).getScaleFactor();
        cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        offX = (width - CANVAS_W * cs) / 2.0;
        offY = (height - CANVAS_H * cs) / 2.0;
    }

    private double toDesignX(int guiX) {
        return (guiX - offX) / cs;
    }

    private double toDesignY(int guiY) {
        return (guiY - offY) / cs;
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
            hitY = (int) ((dy - GRID_Y) / STEP) + scroll;
            return;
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
                holding = false;
            } else {
                useDesign(toDesignX(mouseX), toDesignY(mouseY));
            }
            return;
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        clickDesign(toDesignX(mouseX), toDesignY(mouseY));
    }

    /** Клик левой кнопкой в координатах макета (1920×1080). Отдельный метод, чтобы его можно было проверить без мыши. */
    public void clickDesign(double dx, double dy) {
        updateHit(dx, dy);
        if (!holding) {
            pickUp();
        } else {
            putDown();
        }
    }

    /** Правый клик в координатах макета: применить предмет под курсором (антирад). Сервер сам проверит, можно ли. */
    public void useDesign(double dx, double dy) {
        updateHit(dx, dy);
        if (hitType != HIT_GRID) {
            return;
        }
        PlacedItem item = ClientInventoryState.get().getGrid().itemAt(hitX, hitY);
        if (item != null && item.getSpec().isUsable()) {
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(InventoryAction.use(item.getX(), item.getY())));
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll + (wheel > 0 ? -1 : 1)));
        }
    }

    private void pickUp() {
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
                heldCount = item.getCount();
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
                if (tx != heldX || ty != heldY) {
                    action = InventoryAction.move(heldX, heldY, tx, ty);
                }
            } else {
                action = InventoryAction.unequip(heldKind, heldIndex);
            }
        } else if (hitType == HIT_SLOT) {
            if (heldFromGrid) {
                action = InventoryAction.equip(heldX, heldY, hitSlot.kind, hitSlot.index);
            }
        } else if (hitType == HIT_NONE && heldFromGrid) {
            action = InventoryAction.drop(heldX, heldY);
        } else if (hitType == HIT_PANEL) {
            return; // клик по рамке или заголовку: предмет остаётся в руке
        }
        holding = false;
        if (action != null) {
            UiSounds.play(soundFor(action));
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(action));
        }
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
        super.keyTyped(typedChar, keyCode);
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        PlayerInventory inv = ClientInventoryState.get();
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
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
        drawPreview(inv);
        drawHeld(dmx, dmy);
        drawTooltip(inv, dmx, dmy);

        GlStateManager.popMatrix();
    }

    // --- вспомогательные рисовалки в координатах макета

    private void box(int x0, int y0, int x1, int y1, int fill, int edge) {
        drawRect(x0, y0, x1, y1, edge);
        drawRect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
    }

    private void brackets(int x0, int y0, int x1, int y1, int color) {
        int n = 8;
        drawRect(x0, y0, x0 + n, y0 + 1, color);
        drawRect(x0, y0, x0 + 1, y0 + n, color);
        drawRect(x1 - n, y1 - 1, x1, y1, color);
        drawRect(x1 - 1, y1 - n, x1, y1, color);
    }

    /** Множитель размера текста из настроек (ui.textScale). */
    private float ts() {
        return (float) ModConfig.ui.textScale;
    }

    private float textWidth(String text, float size, float spacing, boolean bold) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        return f.width(text, size * ts(), spacing);
    }

    /** Рисует текст; если не помещается в {@code maxWidth}, уменьшает размер (но не меньше 60%). Возвращает ширину. */
    private float text(String text, float x, float y, float size, int color, float spacing, boolean bold, float maxWidth) {
        UiFont f = bold ? UiFont.bold() : UiFont.regular();
        float sz = size * ts();
        float w = f.width(text, sz, spacing);
        if (maxWidth > 0 && w > maxWidth) {
            sz = Math.max(size * ts() * 0.6F, sz * maxWidth / w);
            w = f.width(text, sz, spacing);
        }
        f.draw(text, x, y, sz, color, spacing);
        return w;
    }

    private void text(String text, float x, float y, float size, int color) {
        text(text, x, y, size, color, 0.0F, false, 0.0F);
    }

    private void textRight(String text, float xRight, float y, float size, int color, float spacing, boolean bold) {
        float w = textWidth(text, size, spacing, bold);
        text(text, xRight - w, y, size, color, spacing, bold, 0.0F);
    }

    private void textCentered(String text, float xCenter, float y, float size, int color, float spacing, boolean bold, float maxWidth) {
        float w = Math.min(textWidth(text, size, spacing, bold), maxWidth > 0 ? maxWidth : Float.MAX_VALUE);
        text(text, xCenter - w / 2.0F, y, size, color, spacing, bold, maxWidth);
    }

    private String up(String key) {
        return I18n.format(key).toUpperCase(Locale.ROOT);
    }

    private void heading(int[] panel, String title, String right) {
        drawRect(panel[0] + 32, 183, panel[0] + 37, 188, C_TEXT);
        text(title, panel[0] + 46, 175, 17, C_TEXT, 2.0F, true, 0.0F);
        if (right != null) {
            textRight(right, panel[2] - 30, 177, 14, C_LABEL, 1.0F, false);
        }
    }

    // --- панель модулей

    private void drawModulesPanel(PlayerInventory inv) {
        box(PANEL_MODULES[0], PANEL_MODULES[1], PANEL_MODULES[2], PANEL_MODULES[3], C_PANEL, C_PANEL_EDGE);
        textCentered(up("ui.despitechernobyl.modules"), 410, 196, 13, C_LABEL, 2.0F, false, 100.0F);
        for (SlotView s : SLOTS) {
            if (s.kind == SlotKind.DEVICE) {
                drawCircleSlot(inv, s);
            }
        }
    }

    private void drawCircleSlot(PlayerInventory inv, SlotView s) {
        int cx = (s.x0 + s.x1) / 2;
        int cy = (s.y0 + s.y1) / 2;
        fillCircle(cx, cy, 36, 0xFF343434);
        fillCircle(cx, cy, 35, 0xFF222222);
        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec != null) {
            boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
            drawItem(spec, 1, cx - 30, cy - 30, 60, 60, dim, 44);
        }
    }

    private void fillCircle(int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y++) {
            int half = (int) Math.round(Math.sqrt((double) r * r - (double) y * y));
            drawRect(cx - half, cy + y, cx + half, cy + y + 1, color);
        }
    }

    // --- панель снаряжения

    private void drawEquipPanel(PlayerInventory inv) {
        int[] p = PANEL_EQUIP;
        box(p[0], p[1], p[2], p[3], C_PANEL, C_PANEL_EDGE);
        heading(p, up("ui.despitechernobyl.equipment"), up("ui.despitechernobyl.protection") + " " + overallProtection(inv) + "%");
        for (SlotView s : SLOTS) {
            if (s.kind != SlotKind.DEVICE) {
                drawCard(inv, s);
            }
        }
    }

    /** Общая защита: средний рейтинг по четырём опасностям от максимального (уровень 5 = 500). */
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
        box(s.x0, s.y0, s.x1, s.y1, C_CARD, C_CARD_EDGE);
        brackets(s.x0, s.y0, s.x1, s.y1, 0xFF6A6A6A);
        int innerW = s.x1 - s.x0 - 20 - (s.badge != null ? 26 : 0);
        text(slotLabel(inv, s.kind), s.x0 + 10, s.y0 + 8, 12, C_LABEL, 1.0F, false, innerW);
        if (s.badge != null) {
            drawRect(s.x1 - 28, s.y0 + 8, s.x1 - 10, s.y0 + 26, C_CARD_EDGE);
            drawRect(s.x1 - 27, s.y0 + 9, s.x1 - 11, s.y0 + 25, C_CARD);
            UiFont.bold().drawMiddle(s.badge, s.x1 - 19, s.y0 + 17, 13 * ts(), C_TEXT, 0.0F);
        }
        ItemSpec spec = inv.getLoadout().get(s.kind, s.index);
        if (spec == null) {
            return;
        }
        boolean dim = holding && !heldFromGrid && heldKind == s.kind && heldIndex == s.index;
        boolean tall = s.y1 - s.y0 >= 120;
        if (!tall) {
            drawItem(spec, 1, s.x0 + 8, s.y0 + 14, s.x1 - s.x0 - 16, s.y1 - s.y0 - 22, dim, 56);
            return; // низкие карточки (детектор, нож, граната): без подписи внизу, как в макете
        }
        boolean armor = s.kind == SlotKind.ARMOR;
        drawItem(spec, 1, s.x0 + 8, s.y0 + 24, s.x1 - s.x0 - 16, s.y1 - s.y0 - (armor ? 74 : 54), dim, 150);
        int left = s.x0 + 10;
        int right = s.x1 - 10;
        int row = s.y1 - 26;
        if (armor) {
            // два ряда по две опасности: подпись серым, значение белым
            String[] keys = {"RADIATION", "CHEMICAL", "PSIONIC", "THERMAL"};
            for (int i = 0; i < keys.length; i++) {
                int cx = left + (i % 2) * ((right - left) / 2);
                int cy = s.y1 - 48 + (i / 2) * 20;
                String label = I18n.format("ui.despitechernobyl.hazard." + keys[i]);
                String value = String.valueOf((int) inv.protectionRating(HazardType.valueOf(keys[i])));
                float w = text(label, cx, cy, 12, C_LABEL, 0.0F, false, 0.0F);
                text(value, cx + w + 8, cy, 13, C_TEXT, 0.0F, true, 0.0F);
            }
        } else if (s.kind == SlotKind.BACKPACK && spec.getSlotKind() == SlotKind.BACKPACK) {
            text(I18n.format("ui.despitechernobyl.pack.capacity", (int) spec.getCapacityBonus()), left, row, 13, C_TEXT, 0.0F, false, right - left);
        } else if (s.kind == SlotKind.BACKPACK) {
            text(up("ui.despitechernobyl.cells"), left, row, 12, C_LABEL, 1.0F, false, 0.0F);
            textRight("0 / -", right, row, 13, C_TEXT, 0.0F, true);
        } else {
            text(stackFor(spec, 1).getDisplayName().toUpperCase(Locale.ROOT), left, row, 12, C_LABEL, 0.5F, false, right - left);
        }
    }

    // --- панель рюкзака (сетка и нагрузка)

    private void drawPackPanel(PlayerInventory inv) {
        int[] p = PANEL_PACK;
        InventoryGrid grid = inv.getGrid();
        int total = grid.getWidth() * grid.getHeight();
        int used = total - grid.freeCells();
        box(p[0], p[1], p[2], p[3], C_PANEL, C_PANEL_EDGE);
        heading(p, up("ui.despitechernobyl.pack"), used + " / " + total);

        int viewW = grid.getWidth() * STEP - (STEP - CELL);
        int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
        scissor(GRID_X, GRID_Y, GRID_X + viewW, GRID_Y + viewH);
        for (int cx = 0; cx < grid.getWidth(); cx++) {
            for (int row = 0; row < VISIBLE_ROWS; row++) {
                int x = GRID_X + cx * STEP;
                int y = GRID_Y + row * STEP;
                box(x, y, x + CELL, y + CELL, C_CELL, C_CELL_EDGE);
            }
        }
        for (PlacedItem item : grid.items()) {
            int vy = item.getY() - scroll;
            if (vy + item.getHeight() <= 0 || vy >= VISIBLE_ROWS) {
                continue;
            }
            int x = GRID_X + item.getX() * STEP;
            int y = GRID_Y + vy * STEP;
            int w = item.getWidth() * STEP - (STEP - CELL);
            int h = item.getHeight() * STEP - (STEP - CELL);
            box(x, y, x + w, y + h, 0xFF222222, C_CELL_EDGE);
            boolean dim = holding && heldFromGrid && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, dim);
            boolean hovered = hitType == HIT_GRID && !holding && grid.itemAt(hitX, hitY) == item;
            if (hovered) {
                outline(x, y, x + w, y + h, C_TEXT);
            }
        }
        endScissor();
        drawScrollbar(grid);
        drawLoad(inv);
        drawUseProgress();
    }

    /** Полоска применения предмета (антирад) под шкалой веса: пока идёт таймер сервера, в окне видно, что клик сработал. */
    private void drawUseProgress() {
        if (!ClientItemUse.isActive()) {
            return;
        }
        Item item = Item.REGISTRY.getObject(new ResourceLocation(ClientItemUse.getItemId()));
        String name = item == null ? "" : item.getItemStackDisplayName(new ItemStack(item));
        int x0 = 1005;
        int x1 = 1575;
        int y = 902;
        text(up("ui.despitechernobyl.using") + ": " + name, x0, y - 26, 13, C_LABEL, 2.0F, false, 0.0F);
        drawRect(x0, y, x1, y + 6, 0xFF2A2A2A);
        drawRect(x0, y, x0 + (int) Math.round((x1 - x0) * ClientItemUse.progress()), y + 6, C_TEXT);
    }

    private void outline(int x0, int y0, int x1, int y1, int color) {
        drawRect(x0, y0, x1, y0 + 1, color);
        drawRect(x0, y1 - 1, x1, y1, color);
        drawRect(x0, y0, x0 + 1, y1, color);
        drawRect(x1 - 1, y0, x1, y1, color);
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
        int thumbY = top + (length - thumb) * scroll / max;
        drawRect(x, thumbY, x + 4, thumbY + thumb, 0xFF8A8A8A);
    }

    private void drawLoad(PlayerInventory inv) {
        double weight = inv.totalWeight();
        double capacity = inv.carryProfile().getCapacity();
        double hard = inv.hardLimit();
        double scaleMax = Math.ceil(hard / 10.0) * 10.0;
        int x0 = 1005;
        int x1 = 1575;
        double perKg = (x1 - x0) / scaleMax;
        Encumbrance state = inv.encumbrance();

        text(up("ui.despitechernobyl.load"), x0, 756, 13, C_LABEL, 2.0F, false, 0.0F);
        String cap = " / " + String.format(Locale.ROOT, "%.1f", capacity) + " " + up("ui.despitechernobyl.kg");
        float capW = textWidth(cap, 14, 0.0F, false);
        text(cap, x1 - capW, 758, 14, C_LABEL, 0.0F, false, 0.0F);
        String value = String.format(Locale.ROOT, "%.1f", weight);
        int valueColor = state.getLevel() == Encumbrance.Level.NORMAL ? C_TEXT : C_RED;
        float valueW = textWidth(value, 19, 0.0F, true);
        text(value, x1 - capW - valueW - 4, 754, 19, valueColor, 0.0F, true, 0.0F);

        int barY = 803;
        drawRect(x0, barY, x1, barY + 3, 0xFF2A2A2A);
        int capX = x0 + (int) Math.round(capacity * perKg);
        drawRect(capX, barY, x1, barY + 3, 0xFF5A2A28); // красная зона перегруза
        int fill = x0 + (int) Math.round(Math.min(weight, scaleMax) * perKg);
        drawRect(x0, barY, Math.min(fill, capX), barY + 3, C_TEXT);
        if (fill > capX) {
            drawRect(capX, barY, fill, barY + 3, C_RED);
        }
        drawRect(fill - 1, barY - 7, fill + 1, barY + 10, C_TEXT);
        drawRect(capX, barY - 4, capX + 1, barY + 7, C_RED);
        for (double kg = 0; kg <= scaleMax + 0.001; kg += 10.0) {
            String label = String.valueOf((int) kg);
            int lx = x0 + (int) Math.round(kg * perKg);
            boolean mark = Math.abs(kg - capacity) < 5.0;
            float lw = textWidth(label, 12, 0.0F, false);
            float lxText = kg == 0 ? lx : (kg >= scaleMax - 0.001 ? lx - lw : lx - lw / 2.0F);
            text(label, lxText, 814, 12, mark ? C_RED : C_DIM, 0.0F, false, 0.0F);
        }

        ItemSpec pack = inv.getLoadout().get(SlotKind.BACKPACK, 0);
        if (pack != null && pack.getSlotKind() == SlotKind.BACKPACK) {
            double staminaCap = inv.carryProfile().getMaxStamina();
            double stamina = ClientStaminaState.isKnown() ? Math.min(staminaCap, ClientStaminaState.getValue()) : staminaCap;
            text(up("ui.despitechernobyl.stamina"), x0, 846, 13, C_LABEL, 2.0F, false, 0.0F);
            String st = String.format(Locale.ROOT, "%.0f / %.0f", stamina, staminaCap);
            textRight(st, x1, 845, 14, C_TEXT, 0.0F, false);
            drawRect(x0, 872, x1, 875, 0xFF2A2A2A);
            drawRect(x0, 872, x0 + (int) Math.round((x1 - x0) * Math.max(0.0, Math.min(1.0, stamina / staminaCap))), 875, C_TEXT);
        }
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
            int vy = ty - scroll;
            int x = GRID_X + tx * STEP;
            int y = GRID_Y + vy * STEP;
            int w = heldSpec.getWidth() * STEP - (STEP - CELL);
            int h = heldSpec.getHeight() * STEP - (STEP - CELL);
            int viewW = inv.getGrid().getWidth() * STEP - (STEP - CELL);
            int viewH = VISIBLE_ROWS * STEP - (STEP - CELL);
            scissor(GRID_X, GRID_Y, GRID_X + viewW, GRID_Y + viewH);
            drawRect(x, y, x + w, y + h, ok ? C_GOOD : C_BAD);
            endScissor();
        } else if (hitType == HIT_SLOT) {
            boolean ok = heldFromGrid && heldCount == 1 && inv.getLoadout().canEquip(heldSpec, hitSlot.kind, hitSlot.index);
            if (hitSlot.round) {
                fillCircle((hitSlot.x0 + hitSlot.x1) / 2, (hitSlot.y0 + hitSlot.y1) / 2, 36, ok ? C_GOOD : C_BAD);
            } else {
                drawRect(hitSlot.x0, hitSlot.y0, hitSlot.x1, hitSlot.y1, ok ? C_GOOD : C_BAD);
            }
        }
    }

    /** Проверка «разрешит ли сервер перенос» на временной копии (предмет освобождает свои клетки). */
    private boolean previewMove(PlayerInventory inv, int tx, int ty) {
        if (scratchSource != inv || scratchTx != tx || scratchTy != ty) {
            scratchSource = inv;
            scratchTx = tx;
            scratchTy = ty;
            PlayerInventory copy = InventoryCodec.decode(InventoryCodec.encode(inv), ModItemCatalog.get()).getInventory();
            MoveResult r = copy.getGrid().move(heldX, heldY, tx, ty, false);
            scratchValid = r == MoveResult.MOVED || r == MoveResult.MERGED || r == MoveResult.PARTIAL;
        }
        return scratchValid;
    }

    private void drawHeld(double dmx, double dmy) {
        if (!holding) {
            return;
        }
        int w = heldSpec.getWidth() * STEP - (STEP - CELL);
        int h = heldSpec.getHeight() * STEP - (STEP - CELL);
        if (!heldFromGrid) {
            w = 80;
            h = 80;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        drawItem(heldSpec, heldCount, (int) dmx - heldOffX * STEP - CELL / 2, (int) dmy - heldOffY * STEP - CELL / 2, w, h, false);
        GlStateManager.popMatrix();
    }

    // --- подсказка (рисуется на холсте, тем же шрифтом)

    private void drawTooltip(PlayerInventory inv, double dmx, double dmy) {
        if (holding || hitType == HIT_NONE || hitType == HIT_PANEL) {
            return;
        }
        List<String> lines = new ArrayList<>();
        ItemSpec spec = null;
        int count = 1;
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item != null) {
                spec = item.getSpec();
                count = item.getCount();
            }
        } else {
            spec = inv.getLoadout().get(hitSlot.kind, hitSlot.index);
            if (spec == null) {
                lines.add(I18n.format("slot.despitechernobyl.full." + hitSlot.kind.name()));
            }
        }
        if (spec != null) {
            lines.add(stackFor(spec, 1).getDisplayName());
            if (count > 1) {
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.count", count));
            }
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.size", spec.getWidth(), spec.getHeight()));
            lines.add(I18n.format("gui.despitechernobyl.inventory.tip.weight", String.format(Locale.ROOT, "%.2f", spec.getWeight() * count)));
            for (HazardType t : HazardType.values()) {
                if (spec.getProtection(t) > 0.0) {
                    lines.add(I18n.format("ui.despitechernobyl.hazard." + t.name()) + " " + (int) spec.getProtection(t));
                }
            }
            if (spec.isUsable()) {
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.cure", (int) spec.getRadiationCure()));
                lines.add(I18n.format("gui.despitechernobyl.inventory.tip.use"));
            }
            if (spec.getCapacityBonus() > 0.0) {
                lines.add(I18n.format("ui.despitechernobyl.pack.capacity", (int) spec.getCapacityBonus()));
            }
            if (spec.getStaminaBonus() > 0.0) {
                lines.add(I18n.format("ui.despitechernobyl.pack.stamina", (int) spec.getStaminaBonus()));
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        float w = 0;
        for (int i = 0; i < lines.size(); i++) {
            w = Math.max(w, textWidth(lines.get(i), i == 0 ? 16 : 14, 0.0F, i == 0));
        }
        float lineH = 22 * ts();
        float h = lines.size() * lineH + 14;
        float bw = w + 24;
        float x = (float) dmx + 24;
        float y = (float) dmy + 8;
        if (x + bw > CANVAS_W - 10) {
            x = (float) dmx - bw - 12;
        }
        if (y + h > CANVAS_H - 10) {
            y = (float) CANVAS_H - 10 - h;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 400);
        box((int) x, (int) y, (int) (x + bw), (int) (y + h), 0xFF141414, 0xFF4A4A4A);
        for (int i = 0; i < lines.size(); i++) {
            text(lines.get(i), x + 12, y + 8 + i * lineH, i == 0 ? 16 : 14, i == 0 ? C_TEXT : C_LABEL, 0.0F, i == 0, 0.0F);
        }
        GlStateManager.popMatrix();
    }

    // --- предметы

    private ItemStack stackFor(ItemSpec spec, int count) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(spec.getId()));
        if (item == null) {
            item = Item.getItemFromBlock(Blocks.BARRIER);
        }
        return new ItemStack(item, Math.max(1, count));
    }

    private void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim) {
        drawItem(spec, count, x, y, w, h, dim, 110);
    }

    /** Иконка занимает около 60% меньшей стороны области, но не больше {@code maxPx} пикселей макета (как в макете: иконка не заполняет клетку). */
    private void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, int maxPx) {
        float px = Math.max(28.0F, Math.min(maxPx, 0.62F * Math.min(w, h)));
        ResourceLocation icon = iconFor(spec);
        if (icon != null) {
            drawIconTexture(icon, x + (w - px) / 2.0F, y + (h - px) / 2.0F, px, dim ? 0.35F : 1.0F);
        } else {
            drawItemModel(spec, count, x, y, w, h, dim, px);
        }
        if (count > 1) {
            String text = String.valueOf(count);
            textRight(text, x + w - 6, y + h - 17, 13, C_LABEL, 0.0F, false);
        }
    }

    private static final Map<String, ResourceLocation> ICONS = new HashMap<>();

    /** Своя гладкая иконка из textures/gui/icons/<имя>.png, если файл есть (иначе null). */
    private ResourceLocation iconFor(ItemSpec spec) {
        String id = spec.getId();
        if (ICONS.containsKey(id)) {
            return ICONS.get(id);
        }
        ResourceLocation item = new ResourceLocation(id);
        ResourceLocation loc = new ResourceLocation(item.getResourceDomain(), "textures/gui/icons/" + item.getResourcePath() + ".png");
        ResourceLocation found = null;
        try {
            mc.getResourceManager().getResource(loc).close();
            found = loc;
        } catch (IOException e) {
            // файла нет: используем обычную модель предмета
        }
        ICONS.put(id, found);
        return found;
    }

    private static final java.util.Set<ResourceLocation> SMOOTHED = new java.util.HashSet<>();

    private void drawIconTexture(ResourceLocation loc, float x, float y, float size, float alpha) {
        mc.getTextureManager().bindTexture(loc);
        if (SMOOTHED.add(loc)) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
        drawModalRectWithCustomSizedTexture((int) Math.round(x), (int) Math.round(y), 0, 0, Math.round(size), Math.round(size), size, size);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Запасной вариант: обычная модель предмета Minecraft (для предметов без своей иконки). */
    private void drawItemModel(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim, float px) {
        ItemStack stack = stackFor(spec, count);
        float s = px / 16.0F;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + (w - 16 * s) / 2.0F, y + (h - 16 * s) / 2.0F, 0);
        GlStateManager.scale(s, s, 1.0F);
        if (dim) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 0.35F);
        }
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(stack, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // --- обрезка по области (для прокрутки): координаты макета переводим в пиксели окна

    private void scissor(int x0, int y0, int x1, int y1) {
        double px0 = (offX + x0 * cs) * sf;
        double px1 = (offX + x1 * cs) * sf;
        double py0 = mc.displayHeight - (offY + y1 * cs) * sf;
        double py1 = mc.displayHeight - (offY + y0 * cs) * sf;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.floor(px0), (int) Math.floor(py0), (int) Math.ceil(px1 - px0), (int) Math.ceil(py1 - py0));
    }

    private void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }
}
