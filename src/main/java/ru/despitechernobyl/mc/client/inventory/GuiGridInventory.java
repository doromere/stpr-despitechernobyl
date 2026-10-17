package ru.despitechernobyl.mc.client.inventory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.inventory.Encumbrance;
import ru.despitechernobyl.core.inventory.InventoryAction;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.MoveResult;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketInventoryAction;

/**
 * Экран инвентаря-сетки: слева экипировка, справа сетка. Управление: клик по предмету берёт его, клик по месту кладёт,
 * правая кнопка отменяет, клик вне окна выбрасывает. Экран ничего не меняет сам: он шлёт серверу запросы
 * и показывает то, что сервер прислал (ClientInventoryState).
 */
@SideOnly(Side.CLIENT)
public class GuiGridInventory extends GuiScreen {

    static final int CELL = 20;
    private static final int SLOT = 34;
    private static final int GAP = 4;
    private static final int PAD = 8;
    private static final int TITLE_H = 12;
    private static final int BAR_H = 8;

    /** Слоты экипировки на экране: вид, номер, колонка, строка. */
    private static final Object[][] SLOT_LAYOUT = {
            {SlotKind.DETECTOR, 0, 0, 0}, {SlotKind.NIGHT_VISION, 0, 1, 0}, {SlotKind.KNIFE, 0, 2, 0},
            {SlotKind.PRIMARY_WEAPON, 0, 0, 1}, {SlotKind.SIDEARM, 0, 1, 1}, {SlotKind.GRENADE, 0, 2, 1},
            {SlotKind.ARMOR, 0, 0, 2}, {SlotKind.BACKPACK, 0, 1, 2},
            {SlotKind.DEVICE, 0, 0, 3}, {SlotKind.DEVICE, 1, 1, 3}, {SlotKind.DEVICE, 2, 2, 3},
    };

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int eqX;
    private int gridX;
    private int bodyY;

    // что игрок «держит» в руке (предмет остаётся на месте до ответа сервера)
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

    private PlayerInventory scratchSource;
    private int scratchTx = Integer.MIN_VALUE;
    private int scratchTy;
    private boolean scratchValid;

    @Override
    public void initGui() {
        int eqW = 3 * SLOT + 2 * GAP;
        int gridW = ClientInventoryState.get().getGrid().getWidth() * CELL;
        int gridH = ClientInventoryState.get().getGrid().getHeight() * CELL;
        int eqH = 4 * SLOT + 3 * GAP;
        panelW = PAD + eqW + 14 + gridW + PAD;
        int bodyH = Math.max(eqH, gridH);
        panelH = PAD + TITLE_H + bodyH + PAD + BAR_H + 12 + PAD;
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        eqX = panelX + PAD;
        gridX = eqX + eqW + 14;
        bodyY = panelY + PAD + TITLE_H;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // ---------------------------------------------------------------- раскладка и попадание

    private int slotX(int col) {
        return eqX + col * (SLOT + GAP);
    }

    private int slotY(int row) {
        return bodyY + row * (SLOT + GAP);
    }

    private static final int HIT_NONE = 0;
    private static final int HIT_PANEL = 1;
    private static final int HIT_GRID = 2;
    private static final int HIT_SLOT = 3;

    private int hitType;
    private int hitX;
    private int hitY;
    private SlotKind hitKind;
    private int hitIndex;

    private void updateHit(int mx, int my) {
        hitType = HIT_NONE;
        InventoryGrid grid = ClientInventoryState.get().getGrid();
        int gw = grid.getWidth() * CELL;
        int gh = grid.getHeight() * CELL;
        if (mx >= gridX && my >= bodyY && mx < gridX + gw && my < bodyY + gh) {
            hitType = HIT_GRID;
            hitX = (mx - gridX) / CELL;
            hitY = (my - bodyY) / CELL;
            return;
        }
        for (Object[] s : SLOT_LAYOUT) {
            int sx = slotX((Integer) s[2]);
            int sy = slotY((Integer) s[3]);
            if (mx >= sx && my >= sy && mx < sx + SLOT && my < sy + SLOT) {
                hitType = HIT_SLOT;
                hitKind = (SlotKind) s[0];
                hitIndex = (Integer) s[1];
                return;
            }
        }
        if (mx >= panelX && my >= panelY && mx < panelX + panelW && my < panelY + panelH) {
            hitType = HIT_PANEL;
        }
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 1) {
            holding = false;
            return;
        }
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        updateHit(mouseX, mouseY);
        if (!holding) {
            pickUp();
        } else {
            putDown();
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
            ItemSpec spec = inv.getLoadout().get(hitKind, hitIndex);
            if (spec != null) {
                holding = true;
                heldFromGrid = false;
                heldKind = hitKind;
                heldIndex = hitIndex;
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
                action = InventoryAction.equip(heldX, heldY, hitKind, hitIndex);
            }
        } else if (hitType == HIT_NONE && heldFromGrid) {
            action = InventoryAction.drop(heldX, heldY);
        } else if (hitType == HIT_PANEL) {
            return; // клик по рамке окна: ничего не делаем, предмет остаётся в руке
        }
        holding = false;
        if (action != null) {
            ModNetwork.CHANNEL.sendToServer(new PacketInventoryAction(action));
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
        drawDefaultBackground();
        updateHit(mouseX, mouseY);
        PlayerInventory inv = ClientInventoryState.get();
        if (holding && heldFromGrid && inv.getGrid().itemAt(heldX, heldY) == null) {
            holding = false; // сервер уже убрал предмет (например, подобран другим действием)
        }

        drawRect(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, 0xFF000000);
        drawRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF0222222);

        fontRenderer.drawString(I18n.format("gui.despitechernobyl.inventory.equipment"), eqX, panelY + PAD, 0xCCCCCC);
        fontRenderer.drawString(I18n.format("gui.despitechernobyl.inventory.grid"), gridX, panelY + PAD, 0xCCCCCC);

        drawEquipment(inv);
        drawGrid(inv);
        drawPreview(inv);
        drawWeight(inv);
        drawTooltip(inv, mouseX, mouseY);
        drawHeld(mouseX, mouseY);
    }

    private void drawEquipment(PlayerInventory inv) {
        for (Object[] s : SLOT_LAYOUT) {
            SlotKind kind = (SlotKind) s[0];
            int index = (Integer) s[1];
            int sx = slotX((Integer) s[2]);
            int sy = slotY((Integer) s[3]);
            drawRect(sx, sy, sx + SLOT, sy + SLOT, 0xFF555555);
            drawRect(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xFF2E2E2E);
            ItemSpec spec = inv.getLoadout().get(kind, index);
            if (spec != null) {
                boolean dim = holding && !heldFromGrid && heldKind == kind && heldIndex == index;
                drawItem(spec, 1, sx + 1, sy + 1, SLOT - 2, SLOT - 2, dim);
            } else {
                String label = I18n.format("slot.despitechernobyl." + kind.name());
                fontRenderer.drawString(label, sx + (SLOT - fontRenderer.getStringWidth(label)) / 2, sy + (SLOT - 8) / 2, 0x777777);
            }
        }
    }

    private void drawGrid(PlayerInventory inv) {
        InventoryGrid grid = inv.getGrid();
        for (int cx = 0; cx < grid.getWidth(); cx++) {
            for (int cy = 0; cy < grid.getHeight(); cy++) {
                int x = gridX + cx * CELL;
                int y = bodyY + cy * CELL;
                drawRect(x, y, x + CELL, y + CELL, 0xFF555555);
                drawRect(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF2E2E2E);
            }
        }
        for (PlacedItem item : grid.items()) {
            int x = gridX + item.getX() * CELL;
            int y = bodyY + item.getY() * CELL;
            int w = item.getWidth() * CELL;
            int h = item.getHeight() * CELL;
            drawRect(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF3C3C3C);
            boolean dim = holding && heldFromGrid && item.getX() == heldX && item.getY() == heldY;
            drawItem(item.getSpec(), item.getCount(), x, y, w, h, dim);
        }
    }

    /** Подсветка места, куда ляжет предмет из руки: зелёная, если сервер разрешит, красная, если нет. */
    private void drawPreview(PlayerInventory inv) {
        if (!holding) {
            return;
        }
        if (hitType == HIT_GRID) {
            int tx = hitX - heldOffX;
            int ty = hitY - heldOffY;
            boolean ok;
            int w = heldSpec.getWidth();
            int h = heldSpec.getHeight();
            if (heldFromGrid) {
                ok = previewMove(inv, tx, ty);
            } else {
                ok = inv.getGrid().canPlace(heldSpec, tx, ty, false);
            }
            int x = gridX + tx * CELL;
            int y = bodyY + ty * CELL;
            int color = ok ? 0x6600FF00 : 0x66FF0000;
            drawRect(Math.max(x, gridX), Math.max(y, bodyY), Math.min(x + w * CELL, gridX + inv.getGrid().getWidth() * CELL),
                    Math.min(y + h * CELL, bodyY + inv.getGrid().getHeight() * CELL), color);
        } else if (hitType == HIT_SLOT) {
            boolean ok = heldFromGrid && heldCount == 1 && inv.getLoadout().canEquip(heldSpec, hitKind, hitIndex);
            for (Object[] s : SLOT_LAYOUT) {
                if (s[0] == hitKind && (Integer) s[1] == hitIndex) {
                    int sx = slotX((Integer) s[2]);
                    int sy = slotY((Integer) s[3]);
                    drawRect(sx, sy, sx + SLOT, sy + SLOT, ok ? 0x6600FF00 : 0x66FF0000);
                }
            }
        }
    }

    /** Проверка «разрешит ли сервер перенос» на временной копии сетки (с учётом того, что предмет освобождает свои клетки). */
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

    private void drawWeight(PlayerInventory inv) {
        double weight = inv.totalWeight();
        double capacity = inv.carryProfile().getCapacity();
        Encumbrance state = inv.encumbrance();
        int barX = eqX;
        int barW = panelW - 2 * PAD;
        int barY = panelY + panelH - PAD - BAR_H - 12;
        drawRect(barX - 1, barY - 1, barX + barW + 1, barY + BAR_H + 1, 0xFF000000);
        drawRect(barX, barY, barX + barW, barY + BAR_H, 0xFF333333);
        double shown = 1.25; // шкала до предела перегруза
        int fill = (int) Math.round(Math.min(1.0, weight / (capacity * shown)) * barW);
        int color = state.getLevel() == Encumbrance.Level.NORMAL ? 0xFF4CAF50
                : state.getLevel() == Encumbrance.Level.HEAVY ? 0xFFE0A030 : 0xFFD04040;
        drawRect(barX, barY, barX + fill, barY + BAR_H, color);
        int mark = barX + (int) Math.round(barW / shown);
        drawRect(mark, barY - 2, mark + 1, barY + BAR_H + 2, 0xFFFFFFFF);
        String text = I18n.format("gui.despitechernobyl.inventory.weight", String.format("%.1f", weight), String.format("%.0f", capacity))
                + "  " + I18n.format("gui.despitechernobyl.inventory.state." + state.getLevel().name());
        fontRenderer.drawString(text, barX, barY + BAR_H + 3, 0xCCCCCC);
    }

    private void drawTooltip(PlayerInventory inv, int mouseX, int mouseY) {
        if (holding) {
            return;
        }
        List<String> lines = new ArrayList<>();
        if (hitType == HIT_GRID) {
            PlacedItem item = inv.getGrid().itemAt(hitX, hitY);
            if (item != null) {
                lines.add(stackFor(item.getSpec(), 1).getDisplayName());
                lines.add("§7" + I18n.format("gui.despitechernobyl.inventory.tip.count", item.getCount()));
                lines.add("§7" + I18n.format("gui.despitechernobyl.inventory.tip.size", item.getSpec().getWidth(), item.getSpec().getHeight()));
                lines.add("§7" + I18n.format("gui.despitechernobyl.inventory.tip.weight",
                        String.format("%.2f", item.getSpec().getWeight() * item.getCount())));
            }
        } else if (hitType == HIT_SLOT) {
            ItemSpec spec = inv.getLoadout().get(hitKind, hitIndex);
            if (spec != null) {
                lines.add(stackFor(spec, 1).getDisplayName());
                lines.add("§7" + I18n.format("gui.despitechernobyl.inventory.tip.weight", String.format("%.2f", spec.getWeight())));
            } else {
                lines.add(I18n.format("slot.despitechernobyl.full." + hitKind.name()));
            }
        }
        if (!lines.isEmpty()) {
            drawHoveringText(lines, mouseX, mouseY);
            RenderHelper.disableStandardItemLighting();
        }
    }

    private void drawHeld(int mouseX, int mouseY) {
        if (!holding) {
            return;
        }
        int w = heldSpec.getWidth() * CELL;
        int h = heldSpec.getHeight() * CELL;
        if (!heldFromGrid) {
            w = SLOT;
            h = SLOT;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        drawItem(heldSpec, heldCount, mouseX - heldOffX * CELL - CELL / 2, mouseY - heldOffY * CELL - CELL / 2, w, h, false);
        GlStateManager.popMatrix();
    }

    private ItemStack stackFor(ItemSpec spec, int count) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(spec.getId()));
        if (item == null) {
            item = Item.getItemFromBlock(Blocks.BARRIER);
        }
        return new ItemStack(item, Math.max(1, count));
    }

    private void drawItem(ItemSpec spec, int count, int x, int y, int w, int h, boolean dim) {
        ItemStack stack = stackFor(spec, count);
        float s = (Math.min(w, h) - 4) / 16.0F;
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
        if (count > 1) {
            String text = String.valueOf(count);
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            fontRenderer.drawStringWithShadow(text, x + w - 2 - fontRenderer.getStringWidth(text), y + h - 9, 0xFFFFFF);
            GlStateManager.enableDepth();
        }
    }
}
