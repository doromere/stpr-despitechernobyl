package ru.despitechernobyl.mc.client.crafting;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.crafting.Crafting;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.crafting.Recipe;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.inventory.InventoryScreenHandler;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.crafting.CraftingService;
import ru.despitechernobyl.mc.crafting.ModRecipeCatalog;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketWorkbench;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно верстака в стиле игры (холст 1920×1080). Вкладка «Создание»: слева список рецептов (известные и те, чей чертёж лежит в рюкзаке),
 * справа что получится, сколько секунд и какие нужны компоненты (есть / нужно), кнопка «Создать», полоска времени и «Отмена».
 * Вкладки «Ремонт» и «Улучшение» ждут системы состояния предметов (docs/22-crafting-design.md).
 * Окно без верстака (клавиша крафта) показывает только простые рецепты. Окно ничего не решает само: шлёт запросы серверу и показывает ответ.
 */
@SideOnly(Side.CLIENT)
public class GuiWorkbench extends GuiCanvasScreen {

    private static final int[] PANEL = {360, 140, 1560, 940};
    private static final int LIST_X = 400;
    private static final int LIST_Y = 296;
    private static final int ROW_H = 84;
    private static final int ROW_W = 480;
    private static final int VISIBLE_ROWS = 7;
    private static final int DETAIL_X = 930;
    private static final int[] BTN_MAIN = {930, 830, 1230, 886};
    private static final int[] BTN_CANCEL = {1250, 830, 1520, 886};
    private static final int[][] TABS = {{400, 228, 640, 268}, {652, 228, 892, 268}, {904, 228, 1144, 268}};

    private final BlockPos station; // null: без верстака
    private final SmoothScroll scroll = new SmoothScroll();
    private String selectedId;
    private int hoverRow = -1;
    private int hoverTab = -1;
    private boolean hoverMain;
    private boolean hoverCancel;
    private boolean soundPlayed;
    private int tabNotice; // нажали заблокированную вкладку: показываем «скоро»
    private long tabNoticeAt;

    public GuiWorkbench(BlockPos station) {
        this.station = station;
    }

    @Override
    public void initGui() {
        updateCanvas();
        if (!soundPlayed) {
            soundPlayed = true;
            UiSounds.play(station == null ? ModSounds.UI_OPEN : ModSounds.WORKBENCH_OPEN);
        }
        ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.REFRESH, "", station));
    }

    @Override
    public void onGuiClosed() {
        UiSounds.play(ModSounds.UI_CLOSE);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // ---------------------------------------------------------------- данные

    private InventoryGrid pack() {
        return ClientInventoryState.get().getGrid();
    }

    /** Рецепты в списке: известные, затем те, чертёж которых лежит в рюкзаке (без верстака только простые известные). */
    private List<Recipe> listed() {
        List<Recipe> known = new ArrayList<>();
        List<Recipe> learnable = new ArrayList<>();
        for (Recipe r : ModRecipeCatalog.get().all()) {
            if (station == null && !r.isSimple()) {
                continue;
            }
            if (ClientCraftingState.knows(r)) {
                known.add(r);
            } else if (station != null && r.getBlueprint() != null && pack().totalCount(r.getBlueprint()) > 0) {
                learnable.add(r);
            }
        }
        known.addAll(learnable);
        return known;
    }

    private Recipe selected(List<Recipe> list) {
        for (Recipe r : list) {
            if (r.getId().equals(selectedId)) {
                return r;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    private int maxScroll(List<Recipe> list) {
        return Math.max(0, list.size() - VISIBLE_ROWS);
    }

    private static ItemSpec spec(String id) {
        return ModItemCatalog.get().get(id);
    }

    private String nameOf(String itemId) {
        return stackFor(spec(itemId), 1).getDisplayName();
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        updateCanvas();
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        clickDesign(toDesignX(mouseX), toDesignY(mouseY));
    }

    /** Клик в координатах макета (отдельный метод, чтобы его можно было проверить без мыши). */
    public void clickDesign(double dx, double dy) {
        List<Recipe> list = listed();
        updateHover(dx, dy, list);
        if (hoverTab > 0) {
            tabNotice = 1;
            tabNoticeAt = System.nanoTime();
            return;
        }
        if (hoverRow >= 0) {
            int index = (int) Math.round(scroll.target()) + hoverRow;
            if (index < list.size()) {
                selectedId = list.get(index).getId();
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }
        Recipe recipe = selected(list);
        if (recipe == null) {
            return;
        }
        if (hoverCancel && ClientCraftingState.isCrafting(null)) {
            ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.CANCEL, "", station));
            return;
        }
        if (hoverMain) {
            mainAction(recipe);
        }
    }

    private void mainAction(Recipe recipe) {
        if (ClientCraftingState.isCrafting(null)) {
            return;
        }
        if (!ClientCraftingState.knows(recipe)) {
            ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.LEARN, recipe.getId(), station));
        } else {
            ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.START, recipe.getId(), station));
        }
        // звук старта и изучения приходит от сервера, когда действие действительно выполнено
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll.by(wheel > 0 ? -1 : 1, maxScroll(listed()));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == mc.gameSettings.keyBindInventory.getKeyCode() || keyCode == InventoryScreenHandler.OPEN.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            Recipe r = selected(listed());
            if (r != null) {
                mainAction(r);
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void updateHover(double dx, double dy, List<Recipe> list) {
        hoverRow = -1;
        hoverTab = -1;
        hoverMain = false;
        hoverCancel = false;
        for (int i = 0; i < TABS.length; i++) {
            if (inside(TABS[i], dx, dy)) {
                hoverTab = i;
            }
        }
        if (dx >= LIST_X && dx < LIST_X + ROW_W && dy >= LIST_Y && dy < LIST_Y + VISIBLE_ROWS * ROW_H) {
            hoverRow = (int) ((dy - LIST_Y) / ROW_H);
            if ((int) Math.round(scroll.target()) + hoverRow >= list.size()) {
                hoverRow = -1;
            }
        }
        hoverMain = inside(BTN_MAIN, dx, dy);
        hoverCancel = inside(BTN_CANCEL, dx, dy);
    }

    private static boolean inside(int[] r, double x, double y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        List<Recipe> list = listed();
        scroll.tick(maxScroll(list));
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, list);
        Recipe recipe = selected(list);

        drawRect(0, 0, width, height, C_BG);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        box(PANEL[0], PANEL[1], PANEL[2], PANEL[3], C_PANEL, C_PANEL_EDGE);
        brackets(PANEL[0], PANEL[1], PANEL[2], PANEL[3], 0xFF6A6A6A);
        heading(PANEL, up(station == null ? "ui.despitechernobyl.workbench.title_portable" : "ui.despitechernobyl.workbench.title"),
                String.valueOf(list.size()));
        drawTabs();
        drawList(list, dmx, dmy);
        List<String> tooltip = new ArrayList<>();
        if (recipe != null) {
            drawDetails(recipe, dmx, dmy, tooltip);
        } else {
            textCentered(I18n.format("ui.despitechernobyl.workbench.empty"), (float) (DETAIL_X + 295), 540, 16, C_LABEL, 0.0F, false, 560);
        }
        drawKeyHints("ui.despitechernobyl.hint.workbench");
        if (!tooltip.isEmpty()) {
            drawTooltipLines(tooltip, dmx, dmy);
        }
        GlStateManager.popMatrix();
    }

    private void drawTabs() {
        String[] keys = {"ui.despitechernobyl.workbench.tab_craft", "ui.despitechernobyl.workbench.tab_repair", "ui.despitechernobyl.workbench.tab_upgrade"};
        for (int i = 0; i < TABS.length; i++) {
            int[] t = TABS[i];
            boolean active = i == 0;
            boolean hover = hoverTab == i;
            box(t[0], t[1], t[2], t[3], active ? 0xFF2A2A2A : 0xFF1E1E1E, active ? 0xFF8A8A8A : hover ? 0xFF4A4A4A : 0xFF303030);
            textMiddleLeft(up(keys[i]), t[0] + 22, (t[1] + t[3]) / 2, 12, active ? C_TEXT : C_DIM, 2.5F, false, t[2] - t[0] - 30);
        }
        if (tabNotice != 0 && (System.nanoTime() - tabNoticeAt) / 1.0e9 < 2.5) {
            text(I18n.format("ui.despitechernobyl.workbench.soon"), TABS[2][2] + 24, 240, 14, C_LABEL, 0.0F, false, 0.0F);
        }
    }

    private void drawList(List<Recipe> list, double dmx, double dmy) {
        int shift = scroll.pixels(ROW_H);
        scissor(LIST_X, LIST_Y, LIST_X + ROW_W, LIST_Y + VISIBLE_ROWS * ROW_H - 8);
        Recipe sel = selected(list);
        for (int i = 0; i < list.size(); i++) {
            int y = LIST_Y + i * ROW_H - shift;
            if (y + ROW_H < LIST_Y || y > LIST_Y + VISIBLE_ROWS * ROW_H) {
                continue;
            }
            Recipe r = list.get(i);
            boolean known = ClientCraftingState.knows(r);
            boolean can = known && Crafting.hasIngredients(pack(), r);
            boolean isSel = r == sel;
            boolean hover = hoverRow >= 0 && (int) Math.round(scroll.target()) + hoverRow == i;
            box(LIST_X, y, LIST_X + ROW_W, y + ROW_H - 8, isSel ? 0xFF2A2A2A : C_CARD, isSel ? 0xFF8A8A8A : hover ? 0xFF555555 : C_CARD_EDGE);
            ItemSpec resultSpec = spec(r.getResult().getItemId());
            drawItemCell(resultSpec, LIST_X + 8, y + 8, 60, 60);
            drawItem(resultSpec, 1, LIST_X + 8, y + 8, 60, 60, !known, 44);
            int color = !known ? 0xFFC9A646 : can ? C_TEXT : C_DIM;
            text(nameOf(r.getResult().getItemId()) + (r.getResult().getCount() > 1 ? " x" + r.getResult().getCount() : ""), LIST_X + 84, y + 12, 17, color, 0.0F, true, ROW_W - 100);
            String status = !known ? I18n.format("ui.despitechernobyl.workbench.blueprint_ready") : can ? I18n.format("ui.despitechernobyl.workbench.can") : I18n.format("ui.despitechernobyl.workbench.missing");
            text(status, LIST_X + 84, y + 40, 13, !known ? 0xFFC9A646 : can ? 0xFF7FB77E : C_LABEL, 0.0F, false, ROW_W - 100);
        }
        endScissor();
        // полоса прокрутки
        if (maxScroll(list) > 0) {
            int trackH = VISIBLE_ROWS * ROW_H - 8;
            drawRect(LIST_X + ROW_W + 8, LIST_Y, LIST_X + ROW_W + 12, LIST_Y + trackH, 0xFF262626);
            int thumbH = Math.max(40, trackH * VISIBLE_ROWS / list.size());
            int thumbY = LIST_Y + (int) ((trackH - thumbH) * (scroll.offset() / maxScroll(list)));
            drawRect(LIST_X + ROW_W + 8, thumbY, LIST_X + ROW_W + 12, thumbY + thumbH, 0xFF8A8A8A);
        }
    }

    private void drawDetails(Recipe recipe, double dmx, double dmy, List<String> tooltip) {
        boolean known = ClientCraftingState.knows(recipe);
        ItemSpec resultSpec = spec(recipe.getResult().getItemId());
        // что получится
        drawItemCell(resultSpec, DETAIL_X, 296, 130, 130);
        drawItem(resultSpec, recipe.getResult().getCount(), DETAIL_X, 296, 130, 130, false, 90);
        text(nameOf(recipe.getResult().getItemId()), DETAIL_X + 154, 304, 24, C_TEXT, 0.0F, true, 440);
        text(I18n.format("ui.despitechernobyl.workbench.result", recipe.getResult().getCount()), DETAIL_X + 154, 348, 14, C_LABEL, 0.0F, false, 440);
        text(I18n.format("ui.despitechernobyl.workbench.time", String.format(Locale.ROOT, "%.1f", recipe.getSeconds())), DETAIL_X + 154, 376, 14, C_LABEL, 0.0F, false, 440);
        if (dmx >= DETAIL_X && dmx < DETAIL_X + 130 && dmy >= 296 && dmy < 426) {
            tooltip.addAll(itemTooltipLines(resultSpec, recipe.getResult().getCount()));
        }

        // компоненты
        text(up("ui.despitechernobyl.workbench.ingredients"), DETAIL_X, 456, 13, C_LABEL, 3.0F, false, 0.0F);
        drawRect(DETAIL_X, 482, DETAIL_X + 590, 483, 0xFF2A2A2A);
        int y = 496;
        for (Ingredient in : recipe.getIngredients()) {
            ItemSpec s = spec(in.getItemId());
            int have = pack().totalCount(in.getItemId());
            boolean enough = have >= in.getCount();
            drawItemCell(s, DETAIL_X, y, 56, 56);
            drawItem(s, 1, DETAIL_X, y, 56, 56, false, 40);
            text(nameOf(in.getItemId()), DETAIL_X + 72, y + 8, 16, C_TEXT, 0.0F, false, 380);
            String amount = have + " / " + in.getCount();
            textRight(amount, DETAIL_X + 590, y + 8, 18, enough ? 0xFF7FB77E : C_RED, 0.0F, true);
            if (dmx >= DETAIL_X && dmx < DETAIL_X + 590 && dmy >= y && dmy < y + 56 && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(s, have));
            }
            y += 66;
        }
        if (!known) {
            String blueprint = recipe.getBlueprint();
            text(I18n.format("ui.despitechernobyl.workbench.blueprint_hint", nameOf(blueprint)), DETAIL_X, y + 8, 14, 0xFFC9A646, 0.0F, false, 590);
        }

        // состояние крафта
        boolean crafting = ClientCraftingState.isCrafting(null);
        boolean thisCrafting = ClientCraftingState.isCrafting(recipe.getId());
        if (crafting) {
            String working = ClientCraftingState.jobRecipe();
            Recipe job = ModRecipeCatalog.get().get(working);
            String label = job == null ? "" : nameOf(job.getResult().getItemId());
            text(I18n.format("ui.despitechernobyl.workbench.crafting", label), DETAIL_X, 764, 14, C_TEXT, 0.0F, false, 590);
            drawRect(DETAIL_X, 790, DETAIL_X + 590, 804, 0xFF262626);
            int w = (int) (590 * ClientCraftingState.smoothProgress());
            drawRect(DETAIL_X, 790, DETAIL_X + w, 804, C_TEXT);
            if (w > 3) {
                drawRect(DETAIL_X + w - 3, 790, DETAIL_X + w, 804, 0xFFFFFFFF); // яркая кромка: видно, что полоска движется
            }
        } else {
            if (ClientCraftingState.justFinished()) {
                text(I18n.format("ui.despitechernobyl.workbench.done"), DETAIL_X, 764, 14, 0xFF7FB77E, 0.0F, false, 590);
                drawRect(DETAIL_X, 790, DETAIL_X + 590, 804, 0xFF7FB77E);
            }
            drawNotice();
        }

        // кнопки
        boolean can = known && Crafting.hasIngredients(pack(), recipe);
        boolean enabled = !crafting && (known ? can : true);
        String label = known ? I18n.format("ui.despitechernobyl.workbench.craft") : I18n.format("ui.despitechernobyl.workbench.learn");
        drawActionButton(BTN_MAIN, label.toUpperCase(Locale.ROOT), enabled, hoverMain && enabled);
        if (crafting) {
            drawActionButton(BTN_CANCEL, up("ui.despitechernobyl.workbench.cancel"), true, hoverCancel);
        }
    }

    private void drawActionButton(int[] r, String label, boolean enabled, boolean hover) {
        box(r[0], r[1], r[2], r[3], hover ? 0xFF2A2A2A : 0xFF1E1E1E, enabled ? (hover ? 0xFFB8B8B8 : 0xFF6A6A6A) : 0xFF303030);
        float w = Math.min(r[2] - r[0] - 24, textWidth(label, 13, 3.0F, true));
        textMiddleLeft(label, r[0] + (r[2] - r[0] - w) / 2.0F, (r[1] + r[3]) / 2, 13, enabled ? (hover ? C_TEXT : 0xFFB8B8B8) : C_DIM, 3.0F, true, r[2] - r[0] - 24);
    }

    private void drawNotice() {
        int code = ClientCraftingState.recentNotice(4.0);
        String key = null;
        switch (code) {
            case CraftingService.NOTICE_MISSING:
                key = "ui.despitechernobyl.workbench.notice.missing";
                break;
            case CraftingService.NOTICE_UNKNOWN:
                key = "ui.despitechernobyl.workbench.notice.unknown";
                break;
            case CraftingService.NOTICE_FAR:
                key = "ui.despitechernobyl.workbench.notice.far";
                break;
            case CraftingService.NOTICE_DROPPED:
                key = "ui.despitechernobyl.workbench.notice.dropped";
                break;
            case CraftingService.NOTICE_LEARNED:
                key = "ui.despitechernobyl.workbench.notice.learned";
                break;
            case CraftingService.NOTICE_CANCELLED:
                key = "ui.despitechernobyl.workbench.notice.cancelled";
                break;
            default:
                break;
        }
        if (key != null) {
            text(I18n.format(key), DETAIL_X, 808, 14, code == CraftingService.NOTICE_LEARNED ? 0xFF7FB77E : 0xFFC9A646, 0.0F, false, 590);
        }
    }
}
