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
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.crafting.Upgrade;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.upgrade.ArmorStats;
import ru.despitechernobyl.core.upgrade.UpgradeRules;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.PlacedItem;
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
    private static final int MOD_ROWS = 3;
    private static final int MOD_ROW_Y = 604;
    private static final int MOD_ROW_H = 40;
    private static final int[] BTN_CANCEL = {1250, 830, 1520, 886};
    private static final int[][] TABS = {{400, 228, 640, 268}, {652, 228, 892, 268}, {904, 228, 1144, 268}, {1156, 228, 1396, 268}};

    private final BlockPos station; // null: без верстака
    private SmoothScroll scroll = new SmoothScroll();
    private int tab; // 0 создание, 1 ремонт, 2 улучшение, 3 модификации
    private String selectedId;
    private String selectedRepair;
    private int hoverRow = -1;
    private int hoverTab = -1;
    private boolean hoverMain;
    private boolean hoverCancel;
    private boolean soundPlayed;
    private String selectedUpgrade;
    private String selectedMod;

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

    private int maxScroll(List<?> list) {
        return Math.max(0, list.size() - VISIBLE_ROWS);
    }

    /** Строк в списке открытой вкладки. */
    private int rowCount() {
        return tab == 1 ? repairList().size() : tab >= 2 ? upgradeList().size() : listed().size();
    }

    private void switchTab(int newTab) {
        if (tab != newTab) {
            tab = newTab;
            scroll = new SmoothScroll();
        }
    }

    // ---------------------------------------------------------------- ремонт

    /** Предметы, которые можно чинить (надетое и рюкзак): сначала повреждённые, самые изношенные выше, потом целые. */
    private List<Repair.Candidate> repairList() {
        List<Repair.Candidate> all = new ArrayList<>(Repair.candidates(ClientInventoryState.get()));
        java.util.Collections.sort(all, new java.util.Comparator<Repair.Candidate>() {
            @Override
            public int compare(Repair.Candidate a, Repair.Candidate b) {
                boolean fa = a.getCondition() >= Condition.MAX;
                boolean fb = b.getCondition() >= Condition.MAX;
                return fa != fb ? (fa ? 1 : -1) : Float.compare(a.getCondition(), b.getCondition());
            }
        });
        return all;
    }

    private static String keyOf(Repair.Candidate c) {
        Repair.Target t = c.getTarget();
        return t.isEquipped() ? "e:" + t.getKind().name() + ":" + t.getIndex() : "g:" + t.getX() + ":" + t.getY();
    }

    private Repair.Candidate selectedRepair(List<Repair.Candidate> list) {
        for (Repair.Candidate c : list) {
            if (keyOf(c).equals(selectedRepair)) {
                return c;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    /** Как называется ремнабор этого класса (первый подходящий предмет справочника), для подсказки «нужен такой-то». */
    private String kitNameFor(ItemSpec gear) {
        for (ItemSpec s : ModItemCatalog.get().all()) {
            if (Repair.kitFits(gear, s)) {
                return nameOf(s.getId());
            }
        }
        return I18n.format("ui.despitechernobyl.repair.class." + gear.getRepairClass());
    }

    private void repairAction(Repair.Candidate c) {
        if (c == null || ClientCraftingState.isCrafting(null) || c.getCondition() >= Condition.MAX || station == null
                || !Repair.hasKit(ClientInventoryState.get(), c.getSpec())) {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.REPAIR, keyOf(c), station));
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
        updateHover(dx, dy, rowCount());
        if (hoverTab >= 0 && hoverTab != tab) {
            switchTab(hoverTab);
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (tab == 1) {
            clickRepair();
            return;
        }
        if (tab == 2 || tab == 3) {
            clickUpgrade(dx, dy);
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

    private void clickRepair() {
        List<Repair.Candidate> list = repairList();
        if (hoverRow >= 0) {
            int index = (int) Math.round(scroll.target()) + hoverRow;
            if (index < list.size()) {
                selectedRepair = keyOf(list.get(index));
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }
        if (hoverCancel && ClientCraftingState.isCrafting(null)) {
            ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.CANCEL, "", station));
            return;
        }
        if (hoverMain) {
            repairAction(selectedRepair(list));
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
            scroll.by(wheel > 0 ? -1 : 1, Math.max(0, rowCount() - VISIBLE_ROWS));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == mc.gameSettings.keyBindInventory.getKeyCode() || keyCode == InventoryScreenHandler.OPEN.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if (tab == 1) {
                repairAction(selectedRepair(repairList()));
                return;
            }
            if (tab == 2) {
                upgradeAction(selectedUpgrade(upgradeList()));
                return;
            }
            if (tab == 3) {
                installAction(selectedUpgrade(upgradeList()));
                return;
            }
            Recipe r = selected(listed());
            if (r != null) {
                mainAction(r);
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void updateHover(double dx, double dy, int rows) {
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
            if ((int) Math.round(scroll.target()) + hoverRow >= rows) {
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
        List<Repair.Candidate> repairs = repairList();
        List<Repair.Candidate> upgrades = upgradeList();
        int rows = tab == 1 ? repairs.size() : tab >= 2 ? upgrades.size() : list.size();
        scroll.tick(Math.max(0, rows - VISIBLE_ROWS));
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, rows);
        Recipe recipe = selected(list);

        drawRect(0, 0, width, height, C_BG);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        box(PANEL[0], PANEL[1], PANEL[2], PANEL[3], C_PANEL, C_PANEL_EDGE);
        brackets(PANEL[0], PANEL[1], PANEL[2], PANEL[3], 0xFF6A6A6A);
        heading(PANEL, up(station == null ? "ui.despitechernobyl.workbench.title_portable" : "ui.despitechernobyl.workbench.title"),
                String.valueOf(rows));
        drawTabs();
        List<String> tooltip = new ArrayList<>();
        if (tab == 1) {
            drawRepairList(repairs);
            Repair.Candidate chosen = selectedRepair(repairs);
            if (chosen != null) {
                drawRepairDetails(chosen, dmx, dmy, tooltip);
            } else {
                textCentered(I18n.format("ui.despitechernobyl.workbench.repair_empty"), (float) (DETAIL_X + 295), 540, 16, C_LABEL, 0.0F, false, 560);
                drawJobWhenListEmpty();
            }
        } else if (tab >= 2) {
            drawUpgradeList(upgrades);
            Repair.Candidate chosen = selectedUpgrade(upgrades);
            if (chosen != null) {
                if (tab == 2) {
                    drawUpgradeDetails(chosen, dmx, dmy, tooltip);
                } else {
                    drawModsDetails(chosen, dmx, dmy, tooltip);
                }
            } else {
                textCentered(I18n.format("ui.despitechernobyl.workbench.upgrade_empty"), (float) (DETAIL_X + 295), 540, 16, C_LABEL, 0.0F, false, 560);
                drawJobWhenListEmpty();
            }
        } else if (recipe != null) {
            drawList(list, dmx, dmy);
            drawDetails(recipe, dmx, dmy, tooltip);
        } else {
            drawList(list, dmx, dmy);
            textCentered(I18n.format("ui.despitechernobyl.workbench.empty"), (float) (DETAIL_X + 295), 540, 16, C_LABEL, 0.0F, false, 560);
        }
        drawKeyHints("ui.despitechernobyl.hint.workbench");
        if (!tooltip.isEmpty()) {
            drawTooltipLines(tooltip, dmx, dmy);
        }
        GlStateManager.popMatrix();
    }

    /** Если в списке не осталось предметов (единственный ушёл на верстак), полоска работы и «Отмена» всё равно видны. */
    private void drawJobWhenListEmpty() {
        if (drawJobStatus()) {
            drawActionButton(BTN_CANCEL, up("ui.despitechernobyl.workbench.cancel"), true, hoverCancel);
        }
    }

    private void drawTabs() {
        String[] keys = {"ui.despitechernobyl.workbench.tab_craft", "ui.despitechernobyl.workbench.tab_repair", "ui.despitechernobyl.workbench.tab_upgrade",
                "ui.despitechernobyl.workbench.tab_mods"};
        for (int i = 0; i < TABS.length; i++) {
            int[] t = TABS[i];
            boolean active = i == tab;
            boolean hover = hoverTab == i;
            box(t[0], t[1], t[2], t[3], active ? 0xFF2A2A2A : 0xFF1E1E1E, active ? 0xFF8A8A8A : hover ? 0xFF4A4A4A : 0xFF303030);
            String tabLabel = up(keys[i]);
            float tabW = Math.min(t[2] - t[0] - 24, textWidth(tabLabel, 12, 2.5F, false));
            textMiddleLeft(tabLabel, (t[0] + t[2]) / 2.0F - tabW / 2.0F, (t[1] + t[3]) / 2, 12, active ? C_TEXT : C_DIM, 2.5F, false, t[2] - t[0] - 24);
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
            drawItemFill(resultSpec, 1, LIST_X + 8, y + 8, 60, 60, !known, 4);
            int color = !known ? 0xFFC9A646 : can ? C_TEXT : C_DIM;
            textMiddleLeft(nameOf(r.getResult().getItemId()) + (r.getResult().getCount() > 1 ? " x" + r.getResult().getCount() : ""), LIST_X + 84, y + 26, 17, color, 0.0F, true, ROW_W - 100);
            String status = !known ? I18n.format("ui.despitechernobyl.workbench.blueprint_ready") : can ? I18n.format("ui.despitechernobyl.workbench.can") : I18n.format("ui.despitechernobyl.workbench.missing");
            textMiddleLeft(status, LIST_X + 84, y + 50, 13, !known ? 0xFFC9A646 : can ? 0xFF7FB77E : C_LABEL, 0.0F, false, ROW_W - 100);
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
        drawItemFill(resultSpec, recipe.getResult().getCount(), DETAIL_X, 296, 130, 130, false, 6);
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
            drawItemFill(s, 1, DETAIL_X, y, 56, 56, false, 4);
            textMiddleLeft(nameOf(in.getItemId()), DETAIL_X + 72, y + 28, 16, C_TEXT, 0.0F, false, 380);
            String amount = have + " / " + in.getCount();
            textMiddleRight(amount, DETAIL_X + 590, y + 28, 18, enough ? 0xFF7FB77E : C_RED, 0.0F, true, 0.0F);
            if (dmx >= DETAIL_X && dmx < DETAIL_X + 590 && dmy >= y && dmy < y + 56 && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(s, have));
            }
            y += 66;
        }
        if (!known) {
            String blueprint = recipe.getBlueprint();
            text(I18n.format("ui.despitechernobyl.workbench.blueprint_hint", nameOf(blueprint)), DETAIL_X, y + 8, 14, 0xFFC9A646, 0.0F, false, 590);
        }

        boolean crafting = drawJobStatus();

        // кнопки
        boolean can = known && Crafting.hasIngredients(pack(), recipe);
        boolean enabled = !crafting && (known ? can : true);
        String label = known ? I18n.format("ui.despitechernobyl.workbench.craft") : I18n.format("ui.despitechernobyl.workbench.learn");
        drawActionButton(BTN_MAIN, label.toUpperCase(Locale.ROOT), enabled, hoverMain && enabled);
        if (crafting) {
            drawActionButton(BTN_CANCEL, up("ui.despitechernobyl.workbench.cancel"), true, hoverCancel);
        }
    }

    // ---------------------------------------------------------------- улучшение и модификации

    /** Броня, которую можно улучшать (надетая, потом рюкзак). */
    private List<Repair.Candidate> upgradeList() {
        return Upgrade.candidates(ClientInventoryState.get());
    }

    private Repair.Candidate selectedUpgrade(List<Repair.Candidate> list) {
        for (Repair.Candidate c : list) {
            if (keyOf(c).equals(selectedUpgrade)) {
                return c;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    private void clickUpgrade(double dx, double dy) {
        List<Repair.Candidate> list = upgradeList();
        if (hoverRow >= 0) {
            int index = (int) Math.round(scroll.target()) + hoverRow;
            if (index < list.size()) {
                selectedUpgrade = keyOf(list.get(index));
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }
        if (hoverCancel && ClientCraftingState.isCrafting(null)) {
            ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.CANCEL, "", station));
            return;
        }
        Repair.Candidate chosen = selectedUpgrade(list);
        if (tab == 3) {
            List<UpgradeRules.ModDef> mods = Upgrade.modsInPack(ClientInventoryState.get(), UpgradeRules.current());
            for (int i = 0; i < Math.min(MOD_ROWS, mods.size()); i++) {
                int y = MOD_ROW_Y + i * MOD_ROW_H;
                if (dx >= DETAIL_X && dx < DETAIL_X + 590 && dy >= y && dy < y + MOD_ROW_H - 4) {
                    selectedMod = mods.get(i).getId();
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    return;
                }
            }
        }
        if (hoverMain) {
            if (tab == 2) {
                upgradeAction(chosen);
            } else {
                installAction(chosen);
            }
        }
    }

    private void upgradeAction(Repair.Candidate c) {
        if (c == null || station == null || ClientCraftingState.isCrafting(null)
                || Upgrade.gradeProblem(ClientInventoryState.get(), c.getSpec(), c.getState(), UpgradeRules.current()) != null) {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.UPGRADE, keyOf(c), station));
    }

    /** Выбранная модификация из рюкзака (или первая, если выбранной нет в рюкзаке). */
    private UpgradeRules.ModDef chosenMod() {
        List<UpgradeRules.ModDef> mods = Upgrade.modsInPack(ClientInventoryState.get(), UpgradeRules.current());
        for (UpgradeRules.ModDef m : mods) {
            if (m.getId().equals(selectedMod)) {
                return m;
            }
        }
        return mods.isEmpty() ? null : mods.get(0);
    }

    private void installAction(Repair.Candidate c) {
        UpgradeRules.ModDef mod = chosenMod();
        if (c == null || mod == null || station == null || ClientCraftingState.isCrafting(null)
                || Upgrade.modProblem(ClientInventoryState.get(), c.getSpec(), c.getState(), mod, UpgradeRules.current()) != null) {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new PacketWorkbench(PacketWorkbench.INSTALL_MOD, keyOf(c) + "|" + mod.getId(), station));
    }

    private String gradeStatus(Repair.Candidate c) {
        Upgrade.Failure f = Upgrade.gradeProblem(ClientInventoryState.get(), c.getSpec(), c.getState(), UpgradeRules.current());
        if (f == null) {
            return I18n.format("ui.despitechernobyl.workbench.upgrade_status_ready");
        }
        switch (f) {
            case NEEDS_REPAIR:
                return I18n.format("ui.despitechernobyl.workbench.upgrade_status_repair");
            case MAX_GRADE:
                return I18n.format("ui.despitechernobyl.workbench.upgrade_status_max");
            default:
                return I18n.format("ui.despitechernobyl.workbench.upgrade_status_materials");
        }
    }

    private void drawUpgradeList(List<Repair.Candidate> list) {
        int shift = scroll.pixels(ROW_H);
        scissor(LIST_X, LIST_Y, LIST_X + ROW_W, LIST_Y + VISIBLE_ROWS * ROW_H - 8);
        Repair.Candidate sel = selectedUpgrade(list);
        for (int i = 0; i < list.size(); i++) {
            int y = LIST_Y + i * ROW_H - shift;
            if (y + ROW_H < LIST_Y || y > LIST_Y + VISIBLE_ROWS * ROW_H) {
                continue;
            }
            Repair.Candidate c = list.get(i);
            ItemSpec s = c.getSpec();
            boolean isSel = c == sel;
            boolean hover = hoverRow >= 0 && (int) Math.round(scroll.target()) + hoverRow == i;
            box(LIST_X, y, LIST_X + ROW_W, y + ROW_H - 8, isSel ? 0xFF2A2A2A : C_CARD, isSel ? 0xFF8A8A8A : hover ? 0xFF555555 : C_CARD_EDGE);
            drawItemCell(s, LIST_X + 8, y + 8, 60, 60);
            drawItemFill(s, 1, LIST_X + 8, y + 8, 60, 60, false, 4);
            textMiddleLeft(nameOf(s.getId()), LIST_X + 84, y + 26, 17, C_TEXT, 0.0F, true, ROW_W - 190);
            String where = I18n.format(c.getTarget().isEquipped() ? "ui.despitechernobyl.workbench.repair_equipped" : "ui.despitechernobyl.workbench.repair_pack");
            String status = tab == 2 ? gradeStatus(c) : I18n.format("ui.despitechernobyl.workbench.mods_slots", c.getState().getMods().size(), slotsOf(s));
            textMiddleLeft(where + "  ·  " + status, LIST_X + 84, y + 50, 13, C_LABEL, 0.0F, false, ROW_W - 100);
            drawRowState(s, c.getState(), y);
        }
        endScissor();
        if (list.size() > VISIBLE_ROWS) {
            int trackH = VISIBLE_ROWS * ROW_H - 8;
            drawRect(LIST_X + ROW_W + 8, LIST_Y, LIST_X + ROW_W + 12, LIST_Y + trackH, 0xFF262626);
            int thumbH = Math.max(40, trackH * VISIBLE_ROWS / list.size());
            int thumbY = LIST_Y + (int) ((trackH - thumbH) * (scroll.offset() / Math.max(1, list.size() - VISIBLE_ROWS)));
            drawRect(LIST_X + ROW_W + 8, thumbY, LIST_X + ROW_W + 12, thumbY + thumbH, 0xFF8A8A8A);
        }
    }

    /** Состояние в строке списка: ступень «+3» и износ «45%» справа, по центру той же линии, что и название. */
    private void drawRowState(ItemSpec spec, ItemState state, int rowY) {
        String grade = gradeLabel(spec, state);
        String cond = conditionLabel(spec, state);
        int right = LIST_X + ROW_W - 14;
        if (cond != null) {
            drawItemConditionMiddle(spec, state, right, rowY + 26, 13.0F);
            right -= Math.round(textWidth(cond, 13.0F, 0.5F, false)) + 14;
        }
        if (grade != null) {
            textMiddleRight(grade, right, rowY + 26, 13.0F, C_TEXT, 0.5F, false, 0.0F);
        }
    }

    private static int slotsOf(ItemSpec spec) {
        UpgradeRules.ClassDef def = UpgradeRules.current().classDef(spec.getRepairClass());
        return def == null ? 0 : def.getSlots();
    }

    /** Шапка справа: большая ячейка предмета с состоянием, название, класс. */
    private void drawUpgradeHeader(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        drawItemCell(s, DETAIL_X, 296, 130, 130);
        drawItemFill(s, 1, DETAIL_X, 296, 130, 130, false, 6);
        drawItemState(s, c.getState(), DETAIL_X, 296, 130);
        text(nameOf(s.getId()), DETAIL_X + 154, 304, 24, C_TEXT, 0.0F, true, 440);
        if (dmx >= DETAIL_X && dmx < DETAIL_X + 130 && dmy >= 296 && dmy < 426) {
            tooltip.addAll(itemTooltipLines(s, 1, c.getState()));
        }
    }

    private void drawUpgradeDetails(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        ItemState st = c.getState();
        UpgradeRules rules = UpgradeRules.current();
        PlayerInventory inv = ClientInventoryState.get();
        drawUpgradeHeader(c, dmx, dmy, tooltip);
        boolean maxed = st.getGrade() >= rules.getMaxGrade();
        int next = st.getGrade() + 1;
        if (maxed) {
            text(I18n.format("ui.despitechernobyl.workbench.upgrade_maxed"), DETAIL_X + 154, 348, 14, C_TEXT, 0.0F, false, 440);
        } else {
            text(I18n.format("ui.despitechernobyl.workbench.upgrade_grade", st.getGrade(), next), DETAIL_X + 154, 348, 14, C_TEXT, 0.0F, false, 440);
            ItemState after = st.withGrade(next);
            text(I18n.format("ui.despitechernobyl.workbench.upgrade_bullet", Math.round(ArmorStats.bulletResist(s, st.withCondition(Condition.MAX))) + "%",
                    Math.round(ArmorStats.bulletResist(s, after.withCondition(Condition.MAX))) + "%"), DETAIL_X + 154, 372, 14, C_TEXT, 0.0F, false, 440);
            text(I18n.format("ui.despitechernobyl.workbench.upgrade_chance", Math.round((1.0 - rules.failChance(next)) * 100.0) + "%"),
                    DETAIL_X + 154, 396, 14, C_TEXT, 0.0F, false, 440);
        }
        // материалы: набор класса и материалы ступени
        text(up("ui.despitechernobyl.workbench.upgrade_materials"), DETAIL_X, 456, 13, C_LABEL, 3.0F, false, 0.0F);
        drawRect(DETAIL_X, 482, DETAIL_X + 590, 483, 0xFF2A2A2A);
        int y = 496;
        if (!maxed) {
            for (Ingredient in : rules.gradeCost(s.getRepairClass(), next)) {
                ItemSpec is = spec(in.getItemId());
                int have = inv.getGrid().totalCount(in.getItemId());
                boolean enough = have >= in.getCount();
                drawItemCell(is, DETAIL_X, y, 56, 56);
                drawItemFill(is, 1, DETAIL_X, y, 56, 56, false, 4);
                text(nameOf(in.getItemId()), DETAIL_X + 72, y + 8, 16, C_TEXT, 0.0F, false, 380);
                textRight(have + " / " + in.getCount(), DETAIL_X + 590, y + 8, 18, enough ? 0xFF7FB77E : C_RED, 0.0F, true);
                if (dmx >= DETAIL_X && dmx < DETAIL_X + 590 && dmy >= y && dmy < y + 56 && tooltip.isEmpty()) {
                    tooltip.addAll(itemTooltipLines(is, have));
                }
                y += 66;
            }
            String hint = st.getCondition() < Condition.MAX ? I18n.format("ui.despitechernobyl.workbench.upgrade_hint_repair")
                    : I18n.format("ui.despitechernobyl.workbench.upgrade_hint_fail");
            text(hint, DETAIL_X, y + 4, 13, C_LABEL, 0.0F, false, 590);
        }
        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && !maxed && Upgrade.gradeProblem(inv, s, st, rules) == null;
        drawActionButton(BTN_MAIN, up("ui.despitechernobyl.workbench.upgrade_button"), enabled, hoverMain && enabled);
        if (crafting) {
            drawActionButton(BTN_CANCEL, up("ui.despitechernobyl.workbench.cancel"), true, hoverCancel);
        }
    }

    private String modStatus(Upgrade.Failure f) {
        if (f == null) {
            return I18n.format("ui.despitechernobyl.workbench.mod_ok");
        }
        switch (f) {
            case NO_SLOT:
                return I18n.format("ui.despitechernobyl.workbench.mod_noslot");
            case DUPLICATE:
                return I18n.format("ui.despitechernobyl.workbench.mod_dup");
            case NEEDS_REPAIR:
                return I18n.format("ui.despitechernobyl.workbench.mod_repair");
            default:
                return I18n.format("ui.despitechernobyl.workbench.mod_notallowed");
        }
    }

    private void drawModsDetails(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        ItemState st = c.getState();
        UpgradeRules rules = UpgradeRules.current();
        PlayerInventory inv = ClientInventoryState.get();
        drawUpgradeHeader(c, dmx, dmy, tooltip);
        text(I18n.format("ui.despitechernobyl.workbench.mods_slots", st.getMods().size(), slotsOf(s)), DETAIL_X + 154, 348, 14, C_TEXT, 0.0F, false, 440);
        text(I18n.format("ui.despitechernobyl.workbench.mods_time", String.format(Locale.ROOT, "%.1f", rules.getModSeconds())), DETAIL_X + 154, 372, 14, C_LABEL, 0.0F, false, 440);

        // что уже установлено
        text(up("ui.despitechernobyl.workbench.mods_installed"), DETAIL_X, 446, 13, C_LABEL, 3.0F, false, 0.0F);
        drawRect(DETAIL_X, 470, DETAIL_X + 590, 471, 0xFF2A2A2A);
        if (st.getMods().isEmpty()) {
            text(I18n.format("ui.despitechernobyl.workbench.mods_none"), DETAIL_X, 484, 14, C_DIM, 0.0F, false, 590);
        }
        int y = 482;
        for (String id : st.getMods()) {
            UpgradeRules.ModDef mod = rules.mod(id);
            if (mod == null || y > 545) {
                continue;
            }
            List<String> effect = modEffectLines(mod);
            textMiddleLeft(nameOf(mod.getItemId()), DETAIL_X, y + 9, 15, C_TEXT, 0.0F, false, 330);
            if (!effect.isEmpty()) {
                textMiddleRight(effect.get(0), DETAIL_X + 590, y + 9, 13, C_LABEL, 0.0F, false, 0.0F);
            }
            y += 20;
        }

        // модификации в рюкзаке
        text(up("ui.despitechernobyl.workbench.mods_pack"), DETAIL_X, MOD_ROW_Y - 36, 13, C_LABEL, 3.0F, false, 0.0F);
        drawRect(DETAIL_X, MOD_ROW_Y - 12, DETAIL_X + 590, MOD_ROW_Y - 11, 0xFF2A2A2A);
        List<UpgradeRules.ModDef> mods = Upgrade.modsInPack(inv, rules);
        if (mods.isEmpty()) {
            text(I18n.format("ui.despitechernobyl.workbench.mods_pack_empty"), DETAIL_X, MOD_ROW_Y, 14, C_DIM, 0.0F, false, 590);
        }
        UpgradeRules.ModDef chosen = chosenMod();
        for (int i = 0; i < Math.min(MOD_ROWS, mods.size()); i++) {
            UpgradeRules.ModDef mod = mods.get(i);
            int ry = MOD_ROW_Y + i * MOD_ROW_H;
            ItemSpec ms = spec(mod.getItemId());
            boolean sel = chosen != null && chosen.getId().equals(mod.getId());
            boolean hover = dmx >= DETAIL_X && dmx < DETAIL_X + 590 && dmy >= ry && dmy < ry + MOD_ROW_H - 4;
            Upgrade.Failure problem = Upgrade.modProblem(inv, s, st, mod, rules);
            box(DETAIL_X, ry, DETAIL_X + 590, ry + MOD_ROW_H - 4, sel ? 0xFF2A2A2A : C_CARD, sel ? 0xFF8A8A8A : hover ? 0xFF555555 : C_CARD_EDGE);
            drawItemFill(ms, 1, DETAIL_X + 4, ry + 2, 34, 34, false, 2);
            textMiddleLeft(nameOf(mod.getItemId()), DETAIL_X + 48, ry + (MOD_ROW_H - 4) / 2, 15, problem == null ? C_TEXT : C_DIM, 0.0F, false, 330);
            textMiddleRight(modStatus(problem), DETAIL_X + 580, ry + (MOD_ROW_H - 4) / 2, 13, problem == null ? 0xFF7FB77E : C_LABEL, 0.0F, false, 0.0F);
            if (hover && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(ms, 1));
            }
        }
        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && chosen != null && Upgrade.modProblem(inv, s, st, chosen, rules) == null;
        drawActionButton(BTN_MAIN, up("ui.despitechernobyl.workbench.mods_button"), enabled, hoverMain && enabled);
        if (crafting) {
            drawActionButton(BTN_CANCEL, up("ui.despitechernobyl.workbench.cancel"), true, hoverCancel);
        }
    }

    /** Полоска идущей работы (крафт или ремонт) с подписью, либо «Готово» и сообщение сервера. Возвращает, идёт ли работа. */
    private boolean drawJobStatus() {
        boolean crafting = ClientCraftingState.isCrafting(null);
        if (crafting) {
            String working = ClientCraftingState.jobRecipe();
            String label;
            int kind = ClientCraftingState.jobKind();
            if (kind == CraftingService.JOB_REPAIR) {
                label = I18n.format("ui.despitechernobyl.workbench.repairing", nameOf(working));
            } else if (kind == CraftingService.JOB_UPGRADE) {
                label = I18n.format("ui.despitechernobyl.workbench.upgrading", nameOf(working));
            } else if (kind == CraftingService.JOB_MOD) {
                label = I18n.format("ui.despitechernobyl.workbench.installing", nameOf(working));
            } else {
                Recipe job = ModRecipeCatalog.get().get(working);
                label = I18n.format("ui.despitechernobyl.workbench.crafting", job == null ? "" : nameOf(job.getResult().getItemId()));
            }
            boolean gearJob = kind == CraftingService.JOB_REPAIR || kind == CraftingService.JOB_UPGRADE || kind == CraftingService.JOB_MOD;
            text(label, DETAIL_X, 764, 14, C_TEXT, 0.0F, false, gearJob ? 510 : 590);
            if (gearJob) {
                // предмет на время работы лежит на верстаке (из рюкзака он убран): показываем его здесь, чтобы он не «пропадал бесследно»
                ItemSpec onBench = spec(working);
                if (onBench != null) {
                    drawItemCell(onBench, DETAIL_X + 530, 728, 60, 60);
                    drawItemFill(onBench, 1, DETAIL_X + 530, 728, 60, 60, false, 4);
                }
                text(I18n.format("ui.despitechernobyl.workbench.on_bench"), DETAIL_X, 812, 13, C_LABEL, 0.0F, false, 590);
            }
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
        return crafting;
    }

    private void drawRepairList(List<Repair.Candidate> list) {
        int shift = scroll.pixels(ROW_H);
        scissor(LIST_X, LIST_Y, LIST_X + ROW_W, LIST_Y + VISIBLE_ROWS * ROW_H - 8);
        Repair.Candidate sel = selectedRepair(list);
        for (int i = 0; i < list.size(); i++) {
            int y = LIST_Y + i * ROW_H - shift;
            if (y + ROW_H < LIST_Y || y > LIST_Y + VISIBLE_ROWS * ROW_H) {
                continue;
            }
            Repair.Candidate c = list.get(i);
            ItemSpec s = c.getSpec();
            boolean full = c.getCondition() >= Condition.MAX;
            boolean kit = Repair.hasKit(ClientInventoryState.get(), s);
            boolean isSel = c == sel;
            boolean hover = hoverRow >= 0 && (int) Math.round(scroll.target()) + hoverRow == i;
            box(LIST_X, y, LIST_X + ROW_W, y + ROW_H - 8, isSel ? 0xFF2A2A2A : C_CARD, isSel ? 0xFF8A8A8A : hover ? 0xFF555555 : C_CARD_EDGE);
            drawItemCell(s, LIST_X + 8, y + 8, 60, 60);
            drawItemFill(s, 1, LIST_X + 8, y + 8, 60, 60, false, 4);
            textMiddleLeft(nameOf(s.getId()), LIST_X + 84, y + 26, 17, full ? C_DIM : C_TEXT, 0.0F, true, ROW_W - 190);
            String where = I18n.format(c.getTarget().isEquipped() ? "ui.despitechernobyl.workbench.repair_equipped" : "ui.despitechernobyl.workbench.repair_pack");
            String status = full ? I18n.format("ui.despitechernobyl.workbench.repair_full")
                    : kit ? I18n.format("ui.despitechernobyl.workbench.repair_can") : I18n.format("ui.despitechernobyl.workbench.repair_nokit");
            int statusColor = full ? C_LABEL : kit ? 0xFF7FB77E : C_LABEL;
            textMiddleLeft(where + "  ·  " + status, LIST_X + 84, y + 50, 13, statusColor, 0.0F, false, ROW_W - 100);
            drawRowState(s, c.getState(), y);
        }
        endScissor();
        if (list.size() > VISIBLE_ROWS) {
            int trackH = VISIBLE_ROWS * ROW_H - 8;
            drawRect(LIST_X + ROW_W + 8, LIST_Y, LIST_X + ROW_W + 12, LIST_Y + trackH, 0xFF262626);
            int thumbH = Math.max(40, trackH * VISIBLE_ROWS / list.size());
            int thumbY = LIST_Y + (int) ((trackH - thumbH) * (scroll.offset() / Math.max(1, list.size() - VISIBLE_ROWS)));
            drawRect(LIST_X + ROW_W + 8, thumbY, LIST_X + ROW_W + 12, thumbY + thumbH, 0xFF8A8A8A);
        }
    }

    private void drawRepairDetails(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        float cond = c.getCondition();
        boolean full = cond >= Condition.MAX;
        PlacedItem kit = Repair.findKit(ClientInventoryState.get(), s);
        drawItemCell(s, DETAIL_X, 296, 130, 130);
        drawItemFill(s, 1, DETAIL_X, 296, 130, 130, false, 6);
        drawItemState(s, c.getState(), DETAIL_X, 296, 130);
        text(nameOf(s.getId()), DETAIL_X + 154, 304, 24, C_TEXT, 0.0F, true, 440);
        String now = Math.round(cond) + "%";
        String line = kit != null && !full
                ? I18n.format("ui.despitechernobyl.workbench.repair_state_after", now, Math.round(Condition.repaired(cond, Repair.amountPerUse(kit.getSpec()))) + "%")
                : I18n.format("ui.despitechernobyl.workbench.repair_state", now);
        text(line, DETAIL_X + 154, 348, 14, C_TEXT, 0.0F, false, 440);
        if (kit != null) {
            text(I18n.format("ui.despitechernobyl.workbench.time", String.format(Locale.ROOT, "%.1f", kit.getSpec().getRepairSeconds())), DETAIL_X + 154, 376, 14, C_LABEL, 0.0F, false, 440);
        }
        if (dmx >= DETAIL_X && dmx < DETAIL_X + 130 && dmy >= 296 && dmy < 426) {
            tooltip.addAll(itemTooltipLines(s, 1, cond));
        }

        // ремнабор
        text(up("ui.despitechernobyl.workbench.repair_kit"), DETAIL_X, 456, 13, C_LABEL, 3.0F, false, 0.0F);
        drawRect(DETAIL_X, 482, DETAIL_X + 590, 483, 0xFF2A2A2A);
        ItemSpec kitSpec = kit != null ? kit.getSpec() : null;
        if (kitSpec == null) {
            for (ItemSpec candidate : ModItemCatalog.get().all()) {
                if (Repair.kitFits(s, candidate)) {
                    kitSpec = candidate;
                    break;
                }
            }
        }
        if (kitSpec != null) {
            drawItemCell(kitSpec, DETAIL_X, 496, 56, 56);
            drawItemFill(kitSpec, 1, DETAIL_X, 496, 56, 56, kit == null, 4);
            textMiddleLeft(nameOf(kitSpec.getId()), DETAIL_X + 72, 524, 16, kit != null ? C_TEXT : C_DIM, 0.0F, false, 380);
            String amount = kit != null ? Repair.usesLeft(kitSpec, kit.getCondition()) + " / " + kitSpec.getRepairUses() : "0";
            textMiddleRight(amount, DETAIL_X + 590, 524, 18, kit != null ? 0xFF7FB77E : C_RED, 0.0F, true, 0.0F);
            if (dmx >= DETAIL_X && dmx < DETAIL_X + 590 && dmy >= 496 && dmy < 552 && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(kitSpec, 1, kit != null ? kit.getCondition() : Condition.MAX));
            }
        }
        String hint = kit == null
                ? I18n.format("ui.despitechernobyl.workbench.repair_need", kitNameFor(s))
                : I18n.format("ui.despitechernobyl.workbench.repair_hint", Math.round(Repair.amountPerUse(kit.getSpec())) + "%");
        text(hint, DETAIL_X, 572, 14, kit == null ? C_LABEL : C_DIM, 0.0F, false, 590);

        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && kit != null && !full;
        drawActionButton(BTN_MAIN, up("ui.despitechernobyl.workbench.repair_button"), enabled, hoverMain && enabled);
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
            case CraftingService.NOTICE_NO_KIT:
                key = "ui.despitechernobyl.workbench.notice.no_kit";
                break;
            case CraftingService.NOTICE_NO_TARGET:
                key = "ui.despitechernobyl.workbench.notice.no_target";
                break;
            case CraftingService.NOTICE_FULL:
                key = "ui.despitechernobyl.workbench.notice.full";
                break;
            case CraftingService.NOTICE_NO_MATERIALS:
                key = "ui.despitechernobyl.workbench.notice.no_materials";
                break;
            case CraftingService.NOTICE_NEEDS_REPAIR:
                key = "ui.despitechernobyl.workbench.notice.needs_repair";
                break;
            case CraftingService.NOTICE_MAX_GRADE:
                key = "ui.despitechernobyl.workbench.notice.max_grade";
                break;
            case CraftingService.NOTICE_NO_SLOT:
                key = "ui.despitechernobyl.workbench.notice.no_slot";
                break;
            case CraftingService.NOTICE_DUPLICATE:
                key = "ui.despitechernobyl.workbench.notice.duplicate";
                break;
            case CraftingService.NOTICE_NOT_ALLOWED:
                key = "ui.despitechernobyl.workbench.notice.not_allowed";
                break;
            case CraftingService.NOTICE_UPGRADE_OK:
                key = "ui.despitechernobyl.workbench.notice.upgrade_ok";
                break;
            case CraftingService.NOTICE_UPGRADE_FAIL:
                key = "ui.despitechernobyl.workbench.notice.upgrade_fail";
                break;
            case CraftingService.NOTICE_MOD_DONE:
                key = "ui.despitechernobyl.workbench.notice.mod_done";
                break;
            default:
                break;
        }
        if (key != null) {
            // сообщение стоит над полоской (на месте подписи «Создаётся»), белое; если над полоской «Готово», то ещё выше
            int y = ClientCraftingState.justFinished() ? 736 : 764;
            text(I18n.format(key), DETAIL_X, y, 14, code == CraftingService.NOTICE_LEARNED || code == CraftingService.NOTICE_UPGRADE_OK || code == CraftingService.NOTICE_MOD_DONE ? 0xFF7FB77E : C_TEXT, 0.0F, false, 590);
        }
    }
}
