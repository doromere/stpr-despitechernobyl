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
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.upgrade.ArmorStats;
import ru.despitechernobyl.core.upgrade.UpgradeRules;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.inventory.InventoryScreenHandler;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.crafting.CraftingService;
import ru.despitechernobyl.mc.crafting.ModRecipeCatalog;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketWorkbench;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно верстака по правилам макета v2 (как инвентарь и контейнер; холст 1920×1080): две панели со срезанным правым верхним углом и белой диагональю,
 * «01» слева (вкладки и список), «02» справа (выбранное и что нужно). Всё жёлтое белое, шрифт Inter, надписи как предложения, подсказки клавиш под панелями.
 * Вкладка «Создание»: список рецептов (известные и те, чей чертёж лежит в рюкзаке), справа что получится, сколько секунд и какие нужны компоненты
 * (есть / нужно), кнопка «Создать», полоска времени и «Отмена». Вкладки «Ремонт», «Улучшение» и «Модификации» работают с бронёй и оружием
 * (docs/22-crafting-design.md). Окно без верстака (клавиша крафта) показывает только простые рецепты, остальные вкладки в нём недоступны.
 * Окно ничего не решает само: шлёт запросы серверу и показывает ответ.
 */
@SideOnly(Side.CLIENT)
public class GuiWorkbench extends GuiCanvasScreen {

    private static final int[] PANEL_LIST = {271, 152, 930, 880};
    private static final int[] PANEL_INFO = {960, 152, 1619, 880};
    private static final int PAD = 45;

    // левая панель: вкладки и список
    private static final int LIST_X = 316;
    private static final int LIST_W = 570;
    private static final int LIST_Y = 286;
    private static final int ROW_H = 80;
    private static final int CARD_H = 72;
    private static final int VISIBLE_ROWS = 7;
    private static final int SCROLL_X = 904;
    private static final int[][] TABS = {{316, 226, 454, 262}, {460, 226, 598, 262}, {604, 226, 742, 262}, {748, 226, 886, 262}};

    // правая панель: выбранное
    private static final int DETAIL_X = 1005;
    private static final int DETAIL_W = 569;
    private static final int BIG_Y = 236;
    private static final int BIG = 130;
    private static final int TEXT_X = DETAIL_X + BIG + 24;
    private static final int SECTION_Y = 392;
    private static final int ROWS_Y = 428;
    private static final int MAT_H = 58;
    private static final int MAT_STEP = 64;
    private static final int MOD_ROWS = 3;
    private static final int MOD_ROW_Y = 536;
    private static final int MOD_ROW_H = 44;

    // правая панель: работа и кнопки
    private static final int NOTICE_Y = 712;
    private static final int JOB_Y = 736;
    private static final int BAR_Y = 752;
    private static final int BAR_H = 12;
    private static final int[] BTN_MAIN = {1005, 802, 1305, 858};
    private static final int[] BTN_CANCEL = {1321, 802, 1574, 858};

    private static final int C_OK = 0xFF7FB77E;
    private static final int C_FAIL = 0xFFE5645A;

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

    private int maxScroll(int rows) {
        return Math.max(0, rows - VISIBLE_ROWS);
    }

    /** Строк в списке открытой вкладки. */
    private int rowCount() {
        return tab == 1 ? repairList().size() : tab >= 2 ? upgradeList().size() : listed().size();
    }

    /** Без верстака доступно только создание простых вещей: ремонт, улучшение и модификации работают только у верстака. */
    private boolean tabEnabled(int index) {
        return index == 0 || station != null;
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
        if (hoverTab >= 0) {
            if (hoverTab != tab && tabEnabled(hoverTab)) {
                switchTab(hoverTab);
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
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
            scroll.by(wheel > 0 ? -1 : 1, maxScroll(rowCount()));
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
        if (dx >= LIST_X && dx < LIST_X + LIST_W && dy >= LIST_Y && dy < LIST_Y + VISIBLE_ROWS * ROW_H - 8) {
            int row = (int) ((dy - LIST_Y) / ROW_H);
            boolean onCard = (dy - LIST_Y) - row * ROW_H < CARD_H; // между карточками (зазор 8) строки нет
            hoverRow = onCard ? row : -1;
            if (hoverRow >= 0 && (int) Math.round(scroll.target()) + hoverRow >= rows) {
                hoverRow = -1;
            }
        }
        hoverMain = inside(BTN_MAIN, dx, dy);
        hoverCancel = inside(BTN_CANCEL, dx, dy);
    }

    private static boolean inside(int[] r, double x, double y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    // ---------------------------------------------------------------- улучшение и модификации (данные и действия)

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
                if (dx >= DETAIL_X && dx < DETAIL_X + DETAIL_W && dy >= y && dy < y + MOD_ROW_H - 4) {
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

    private static int slotsOf(ItemSpec spec) {
        UpgradeRules.ClassDef def = UpgradeRules.current().classDef(spec.getRepairClass());
        return def == null ? 0 : def.getSlots();
    }

    // ---------------------------------------------------------------- рисование: экран

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        List<Recipe> list = listed();
        List<Repair.Candidate> repairs = repairList();
        List<Repair.Candidate> upgrades = upgradeList();
        int rows = tab == 1 ? repairs.size() : tab >= 2 ? upgrades.size() : list.size();
        scroll.tick(maxScroll(rows));
        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, rows);
        Recipe recipe = selected(list);
        Repair.Candidate repairChosen = selectedRepair(repairs);
        Repair.Candidate upgradeChosen = selectedUpgrade(upgrades);

        drawRect(0, 0, width, height, C_BG);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);

        List<String> tooltip = new ArrayList<>();

        // 01: вкладки и список
        chamferBox(PANEL_LIST[0], PANEL_LIST[1], PANEL_LIST[2], PANEL_LIST[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(PANEL_LIST, PAD, "01", up(station == null ? "ui.despitechernobyl.workbench.title_portable" : "ui.despitechernobyl.workbench.title"),
                up(tab == 0 ? "ui.despitechernobyl.workbench.recipes_count" : "ui.despitechernobyl.workbench.items_count"), String.valueOf(rows));
        drawTabs(tooltip);
        if (tab == 1) {
            drawRepairList(repairs);
        } else if (tab >= 2) {
            drawUpgradeList(upgrades);
        } else {
            drawRecipeList(list);
        }
        if (rows == 0) {
            drawEmptyList();
        }

        // 02: выбранное
        chamferBox(PANEL_INFO[0], PANEL_INFO[1], PANEL_INFO[2], PANEL_INFO[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(PANEL_INFO, PAD, "02", infoTitle(recipe, repairChosen, upgradeChosen), null);
        if (tab == 1) {
            if (repairChosen != null) {
                drawRepairDetails(repairChosen, dmx, dmy, tooltip);
            } else {
                drawJobWhenListEmpty();
            }
        } else if (tab >= 2) {
            if (upgradeChosen != null) {
                if (tab == 2) {
                    drawUpgradeDetails(upgradeChosen, dmx, dmy, tooltip);
                } else {
                    drawModsDetails(upgradeChosen, dmx, dmy, tooltip);
                }
            } else {
                drawJobWhenListEmpty();
            }
        } else if (recipe != null) {
            drawDetails(recipe, dmx, dmy, tooltip);
        } else {
            drawJobWhenListEmpty();
        }

        drawKeyHintsText(I18n.format("ui.despitechernobyl.hint.workbench", enterActionLabel(recipe)), 912, 280);
        if (!tooltip.isEmpty()) {
            drawTooltipLines(tooltip, dmx, dmy);
        }
        GlStateManager.popMatrix();
    }

    /** Заголовок правой панели: название выбранного предмета (или названия вкладки, если выбирать нечего). */
    private String infoTitle(Recipe recipe, Repair.Candidate repair, Repair.Candidate upgrade) {
        if (tab == 0 && recipe != null) {
            return nameOf(recipe.getResult().getItemId());
        }
        if (tab == 1 && repair != null) {
            return nameOf(repair.getSpec().getId());
        }
        if (tab >= 2 && upgrade != null) {
            return nameOf(upgrade.getSpec().getId());
        }
        return up(tab == 0 ? "ui.despitechernobyl.workbench.tab_craft" : tab == 1 ? "ui.despitechernobyl.workbench.tab_repair"
                : tab == 2 ? "ui.despitechernobyl.workbench.tab_upgrade" : "ui.despitechernobyl.workbench.tab_mods");
    }

    /** Что делает клавиша Enter на открытой вкладке (для подсказки внизу). */
    private String enterActionLabel(Recipe recipe) {
        switch (tab) {
            case 1:
                return up("ui.despitechernobyl.workbench.repair_button");
            case 2:
                return up("ui.despitechernobyl.workbench.upgrade_button");
            case 3:
                return up("ui.despitechernobyl.workbench.mods_button");
            default:
                return up(recipe != null && !ClientCraftingState.knows(recipe) ? "ui.despitechernobyl.workbench.learn" : "ui.despitechernobyl.workbench.craft");
        }
    }

    /** Если в списке не осталось предметов (единственный ушёл на верстак), полоска работы и «Отмена» всё равно видны. */
    private void drawJobWhenListEmpty() {
        if (drawJobStatus()) {
            drawCancelButton();
        }
    }

    // ---------------------------------------------------------------- рисование: вкладки, карточки, списки

    private void drawTabs(List<String> tooltip) {
        String[] keys = {"ui.despitechernobyl.workbench.tab_craft", "ui.despitechernobyl.workbench.tab_repair", "ui.despitechernobyl.workbench.tab_upgrade",
                "ui.despitechernobyl.workbench.tab_mods"};
        for (int i = 0; i < TABS.length; i++) {
            int[] t = TABS[i];
            boolean active = i == tab;
            boolean enabled = tabEnabled(i);
            boolean hover = hoverTab == i && enabled && !active;
            if (active) {
                chamferBox(t[0], t[1], t[2], t[3], 10, false, C_ACCENT, C_ACCENT, C_ACCENT, 1.0F);
            } else {
                chamferBox(t[0], t[1], t[2], t[3], 10, false, hover ? 0xFF262626 : 0xFF1E1E1E, hover ? 0xFF7A7A7A : 0xFF303030, 0xFF404040, 1.0F);
            }
            String label = up(keys[i]);
            float w = Math.min(t[2] - t[0] - 20, textWidth(label, 12, 0.8F, true));
            textMiddleLeft(label, (t[0] + t[2]) / 2.0F - w / 2.0F, (t[1] + t[3]) / 2, 12, active ? C_ON_ACCENT : !enabled ? C_DIM : hover ? C_TEXT : C_LABEL,
                    0.8F, true, t[2] - t[0] - 20);
            if (hoverTab == i && !enabled) {
                tooltip.add(I18n.format("ui.despitechernobyl.workbench.need_station"));
            }
        }
    }

    /** Карточка со срезанным правым нижним углом (как карточки слотов макета v2). Выбранная: белая рамка и белый уголок слева сверху. */
    private void card(int x0, int y0, int x1, int y1, boolean selected, boolean hover) {
        if (selected) {
            chamferBox(x0, y0, x1, y1, 10, false, C_ACCENT, C_ACCENT, C_ACCENT, 2.0F);
            chamferBox(x0 + 2, y0 + 2, x1 - 2, y1 - 2, 8, false, 0xFF292929, 0xFF292929, 0xFF292929, 1.0F);
            fillTriangle(x0, y0, x0 + 10, y0, x0, y0 + 10, C_ACCENT);
        } else {
            chamferBox(x0, y0, x1, y1, 10, false, C_CARD, hover ? 0xFF6A6A6A : C_CARD_EDGE, 0xFF4A4A4A, 1.0F);
        }
    }

    private interface RowContent {
        void draw(int index, int y);
    }

    /** Список слева: карточки, прокрутка колесом и полоса прокрутки. {@code selectedIndex}: какая карточка выбрана (-1: никакая). */
    private void drawRows(int count, int selectedIndex, RowContent content) {
        int shift = scroll.pixels(ROW_H);
        scissor(LIST_X - 3, LIST_Y - 3, LIST_X + LIST_W + 3, LIST_Y + VISIBLE_ROWS * ROW_H - 5);
        for (int i = 0; i < count; i++) {
            int y = LIST_Y + i * ROW_H - shift;
            if (y + ROW_H < LIST_Y || y > LIST_Y + VISIBLE_ROWS * ROW_H) {
                continue;
            }
            boolean hover = hoverRow >= 0 && (int) Math.round(scroll.target()) + hoverRow == i;
            card(LIST_X, y, LIST_X + LIST_W, y + CARD_H, i == selectedIndex, hover);
            content.draw(i, y);
        }
        endScissor();
        int max = maxScroll(count);
        if (max > 0) {
            int length = VISIBLE_ROWS * ROW_H - 8;
            drawRect(SCROLL_X, LIST_Y, SCROLL_X + 4, LIST_Y + length, 0xFF222222);
            int thumb = Math.max(24, length * VISIBLE_ROWS / count);
            int thumbY = LIST_Y + (int) Math.round((length - thumb) * scroll.offset() / max);
            drawRect(SCROLL_X, thumbY, SCROLL_X + 4, thumbY + thumb, 0xFF8A8A8A);
        }
    }

    /** Значок предмета в строке списка: ячейка с цветом редкости и иконка почти во всю ячейку. */
    private void rowIcon(ItemSpec spec, int y, boolean dim) {
        drawItemCell(spec, LIST_X + 6, y + 6, 60, 60);
        drawItemFill(spec, 1, LIST_X + 6, y + 6, 60, 60, dim, 4);
    }

    private void drawRecipeList(final List<Recipe> list) {
        final Recipe sel = selected(list);
        drawRows(list.size(), list.indexOf(sel), new RowContent() {
            @Override
            public void draw(int i, int y) {
                Recipe r = list.get(i);
                boolean known = ClientCraftingState.knows(r);
                boolean can = known && Crafting.hasIngredients(pack(), r);
                rowIcon(spec(r.getResult().getItemId()), y, !known);
                int count = r.getResult().getCount();
                textMiddleLeft(nameOf(r.getResult().getItemId()) + (count > 1 ? " ×" + count : ""), LIST_X + 82, y + 24, 17, known && !can ? C_DIM : C_TEXT, 0.0F,
                        true, LIST_W - 100);
                String status = I18n.format(!known ? "ui.despitechernobyl.workbench.blueprint_ready" : can ? "ui.despitechernobyl.workbench.can"
                        : "ui.despitechernobyl.workbench.missing");
                textMiddleLeft(status, LIST_X + 82, y + 49, 13, !known ? C_ACCENT : can ? C_OK : C_LABEL, 0.0F, false, LIST_W - 100);
            }
        });
    }

    private void drawRepairList(final List<Repair.Candidate> list) {
        final Repair.Candidate sel = selectedRepair(list);
        drawRows(list.size(), list.indexOf(sel), new RowContent() {
            @Override
            public void draw(int i, int y) {
                Repair.Candidate c = list.get(i);
                ItemSpec s = c.getSpec();
                boolean full = c.getCondition() >= Condition.MAX;
                boolean kit = Repair.hasKit(ClientInventoryState.get(), s);
                rowIcon(s, y, false);
                textMiddleLeft(nameOf(s.getId()), LIST_X + 82, y + 24, 17, full ? C_DIM : C_TEXT, 0.0F, true, LIST_W - 190);
                String where = I18n.format(c.getTarget().isEquipped() ? "ui.despitechernobyl.workbench.repair_equipped" : "ui.despitechernobyl.workbench.repair_pack");
                String status = full ? I18n.format("ui.despitechernobyl.workbench.repair_full")
                        : kit ? I18n.format("ui.despitechernobyl.workbench.repair_can") : I18n.format("ui.despitechernobyl.workbench.repair_nokit");
                textMiddleLeft(where + "  ·  " + status, LIST_X + 82, y + 49, 13, kit && !full ? C_OK : C_LABEL, 0.0F, false, LIST_W - 100);
                drawRowState(s, c.getState(), y);
            }
        });
    }

    private void drawUpgradeList(final List<Repair.Candidate> list) {
        final Repair.Candidate sel = selectedUpgrade(list);
        drawRows(list.size(), list.indexOf(sel), new RowContent() {
            @Override
            public void draw(int i, int y) {
                Repair.Candidate c = list.get(i);
                ItemSpec s = c.getSpec();
                rowIcon(s, y, false);
                textMiddleLeft(nameOf(s.getId()), LIST_X + 82, y + 24, 17, C_TEXT, 0.0F, true, LIST_W - 190);
                String where = I18n.format(c.getTarget().isEquipped() ? "ui.despitechernobyl.workbench.repair_equipped" : "ui.despitechernobyl.workbench.repair_pack");
                String status = tab == 2 ? gradeStatus(c) : I18n.format("ui.despitechernobyl.workbench.mods_slots", c.getState().getMods().size(), slotsOf(s));
                textMiddleLeft(where + "  ·  " + status, LIST_X + 82, y + 49, 13, C_LABEL, 0.0F, false, LIST_W - 100);
                drawRowState(s, c.getState(), y);
            }
        });
    }

    /** Состояние в строке списка: ступень «+3» и износ «45%» справа, по центру той же линии, что и название. */
    private void drawRowState(ItemSpec spec, ItemState state, int rowY) {
        String grade = gradeLabel(spec, state);
        String cond = conditionLabel(spec, state);
        int right = LIST_X + LIST_W - 16;
        if (cond != null) {
            drawItemConditionMiddle(spec, state, right, rowY + 24, 13.0F);
            right -= Math.round(textWidth(cond, 13.0F, 0.5F, false)) + 14;
        }
        if (grade != null) {
            textMiddleRight(grade, right, rowY + 24, 13.0F, C_TEXT, 0.5F, false, 0.0F);
        }
    }

    /** Сообщение на месте пустого списка (по словам в несколько строк, по центру). */
    private void drawEmptyList() {
        String key = tab == 1 ? "ui.despitechernobyl.workbench.repair_empty" : tab >= 2 ? "ui.despitechernobyl.workbench.upgrade_empty"
                : "ui.despitechernobyl.workbench.empty";
        List<String> lines = wrapDescription(I18n.format(key), LIST_W - 80);
        float y = LIST_Y + 150 - lines.size() * 13.0F;
        for (String line : lines) {
            textCentered(line.substring(1), LIST_X + LIST_W / 2.0F, y, 15, C_LABEL, 0.0F, false, LIST_W - 40);
            y += 26.0F;
        }
    }

    // ---------------------------------------------------------------- рисование: общие части правой панели

    /** Подпись раздела: чёрточка слева, мелкая жирная серая подпись и тонкая линия под ней (как подписи карточек слотов). */
    private void section(int y, String label) {
        drawRect(DETAIL_X, y, DETAIL_X + 2, y + 16, 0xFF5A5A5A);
        textMiddleLeft(label, DETAIL_X + 12, y + 8, 11.5F, C_LABEL, 0.8F, true, DETAIL_W - 20);
        drawRect(DETAIL_X, y + 24, DETAIL_X + DETAIL_W, y + 25, 0xFF2E2E2E);
    }

    /** Большая ячейка предмета слева сверху. */
    private void bigCell(ItemSpec spec, int count) {
        drawItemCell(spec, DETAIL_X, BIG_Y, BIG, BIG);
        drawItemFill(spec, count, DETAIL_X, BIG_Y, BIG, BIG, false, 6);
    }

    /** Строка текста справа от большой ячейки: {@code index} из {@code total} строк, всё вместе по центру ячейки. */
    private void bigLine(int index, int total, String text, float size, int color) {
        float mid = BIG_Y + BIG / 2.0F + (index - (total - 1) / 2.0F) * 28.0F;
        textMiddleLeft(text, TEXT_X, mid, size, color, 0.0F, false, DETAIL_W - BIG - 24);
    }

    private boolean overBigCell(double dmx, double dmy) {
        return dmx >= DETAIL_X && dmx < DETAIL_X + BIG && dmy >= BIG_Y && dmy < BIG_Y + BIG;
    }

    /**
     * Строка материала: карточка, значок, название и справа «есть / нужно» (зелёным, если хватает, красным, если нет).
     * Возвращает, наведён ли на неё курсор (чтобы показать подсказку предмета).
     */
    private boolean materialRow(ItemSpec s, int y, String amount, boolean enough, boolean dim, double dmx, double dmy) {
        card(DETAIL_X, y, DETAIL_X + DETAIL_W, y + MAT_H, false, false);
        drawItemCell(s, DETAIL_X + 6, y + 6, 46, 46);
        drawItemFill(s, 1, DETAIL_X + 6, y + 6, 46, 46, dim, 3);
        textMiddleLeft(nameOf(s.getId()), DETAIL_X + 66, y + MAT_H / 2, 16, dim ? C_DIM : C_TEXT, 0.0F, false, DETAIL_W - 66 - 110);
        textMiddleRight(amount, DETAIL_X + DETAIL_W - 18, y + MAT_H / 2, 18, enough ? C_OK : C_RED, 0.0F, true, 0.0F);
        return dmx >= DETAIL_X && dmx < DETAIL_X + DETAIL_W && dmy >= y && dmy < y + MAT_H;
    }

    /** Список компонентов: строки с «есть / нужно». Возвращает y под последней строкой. */
    private int materialRows(List<Ingredient> list, double dmx, double dmy, List<String> tooltip) {
        int y = ROWS_Y;
        for (Ingredient in : list) {
            ItemSpec s = spec(in.getItemId());
            int have = pack().totalCount(in.getItemId());
            if (materialRow(s, y, have + " / " + in.getCount(), have >= in.getCount(), false, dmx, dmy) && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(s, have));
            }
            y += MAT_STEP;
        }
        return y;
    }

    /** Мелкая подсказка под списком материалов. */
    private void hintLine(int y, String text, int color) {
        textMiddleLeft(text, DETAIL_X, y, 13.5F, color, 0.0F, false, DETAIL_W);
    }

    // ---------------------------------------------------------------- рисование: создание

    private void drawDetails(Recipe recipe, double dmx, double dmy, List<String> tooltip) {
        boolean known = ClientCraftingState.knows(recipe);
        ItemSpec resultSpec = spec(recipe.getResult().getItemId());
        bigCell(resultSpec, recipe.getResult().getCount());
        bigLine(0, 2, I18n.format("ui.despitechernobyl.workbench.result", recipe.getResult().getCount()), 16, C_TEXT);
        bigLine(1, 2, I18n.format("ui.despitechernobyl.workbench.time", String.format(Locale.ROOT, "%.1f", recipe.getSeconds())), 14, C_LABEL);
        if (overBigCell(dmx, dmy)) {
            tooltip.addAll(itemTooltipLines(resultSpec, recipe.getResult().getCount()));
        }

        section(SECTION_Y, up("ui.despitechernobyl.workbench.ingredients"));
        int y = materialRows(recipe.getIngredients(), dmx, dmy, tooltip);
        if (!known) {
            hintLine(y + 12, I18n.format("ui.despitechernobyl.workbench.blueprint_hint", nameOf(recipe.getBlueprint())), C_TEXT);
        }

        boolean crafting = drawJobStatus();
        boolean can = known && Crafting.hasIngredients(pack(), recipe);
        boolean enabled = !crafting && (!known || can);
        drawMainButton(up(known ? "ui.despitechernobyl.workbench.craft" : "ui.despitechernobyl.workbench.learn"), enabled, hoverMain && enabled);
        if (crafting) {
            drawCancelButton();
        }
    }

    // ---------------------------------------------------------------- рисование: улучшение и модификации

    /** Шапка справа: большая ячейка предмета с состоянием. */
    private void drawUpgradeHeader(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        bigCell(s, 1);
        drawItemState(s, c.getState(), DETAIL_X, BIG_Y, BIG);
        if (overBigCell(dmx, dmy)) {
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
            bigLine(0, 1, I18n.format("ui.despitechernobyl.workbench.upgrade_maxed"), 15, C_TEXT);
        } else {
            ItemState after = st.withGrade(next);
            bigLine(0, 3, I18n.format("ui.despitechernobyl.workbench.upgrade_grade", st.getGrade(), next), 14.5F, C_TEXT);
            bigLine(1, 3, I18n.format("ui.despitechernobyl.workbench.upgrade_bullet", Math.round(ArmorStats.bulletResist(s, st.withCondition(Condition.MAX))) + "%",
                    Math.round(ArmorStats.bulletResist(s, after.withCondition(Condition.MAX))) + "%"), 14.5F, C_TEXT);
            bigLine(2, 3, I18n.format("ui.despitechernobyl.workbench.upgrade_chance", Math.round((1.0 - rules.failChance(next)) * 100.0) + "%"), 14.5F, C_TEXT);
        }
        // материалы: набор класса и материалы ступени
        section(SECTION_Y, up("ui.despitechernobyl.workbench.upgrade_materials"));
        int y = ROWS_Y;
        if (!maxed) {
            for (Ingredient in : rules.gradeCost(s.getRepairClass(), next)) {
                ItemSpec is = spec(in.getItemId());
                int have = inv.getGrid().totalCount(in.getItemId());
                if (materialRow(is, y, have + " / " + in.getCount(), have >= in.getCount(), false, dmx, dmy) && tooltip.isEmpty()) {
                    tooltip.addAll(itemTooltipLines(is, have));
                }
                y += MAT_STEP;
            }
            hintLine(y + 12, I18n.format(st.getCondition() < Condition.MAX ? "ui.despitechernobyl.workbench.upgrade_hint_repair"
                    : "ui.despitechernobyl.workbench.upgrade_hint_fail"), C_LABEL);
        }
        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && !maxed && Upgrade.gradeProblem(inv, s, st, rules) == null;
        drawMainButton(up("ui.despitechernobyl.workbench.upgrade_button"), enabled, hoverMain && enabled);
        if (crafting) {
            drawCancelButton();
        }
    }

    private void drawModsDetails(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        ItemState st = c.getState();
        UpgradeRules rules = UpgradeRules.current();
        PlayerInventory inv = ClientInventoryState.get();
        drawUpgradeHeader(c, dmx, dmy, tooltip);
        bigLine(0, 2, I18n.format("ui.despitechernobyl.workbench.mods_slots", st.getMods().size(), slotsOf(s)), 15, C_TEXT);
        bigLine(1, 2, I18n.format("ui.despitechernobyl.workbench.mods_time", String.format(Locale.ROOT, "%.1f", rules.getModSeconds())), 14, C_LABEL);

        // что уже установлено
        section(SECTION_Y, up("ui.despitechernobyl.workbench.mods_installed"));
        if (st.getMods().isEmpty()) {
            hintLine(ROWS_Y + 8, I18n.format("ui.despitechernobyl.workbench.mods_none"), C_DIM);
        }
        int y = ROWS_Y - 2;
        int shown = 0;
        for (String id : st.getMods()) {
            UpgradeRules.ModDef mod = rules.mod(id);
            if (mod == null || shown >= 3) {
                continue;
            }
            List<String> effect = modEffectLines(mod);
            textMiddleLeft(nameOf(mod.getItemId()), DETAIL_X, y + 11, 15, C_TEXT, 0.0F, false, 330);
            if (!effect.isEmpty()) {
                textMiddleRight(effect.get(0), DETAIL_X + DETAIL_W, y + 11, 13, C_LABEL, 0.0F, false, 0.0F);
            }
            y += 24;
            shown++;
        }

        // модификации в рюкзаке
        section(MOD_ROW_Y - 44, up("ui.despitechernobyl.workbench.mods_pack"));
        List<UpgradeRules.ModDef> mods = Upgrade.modsInPack(inv, rules);
        if (mods.isEmpty()) {
            hintLine(MOD_ROW_Y + 8, I18n.format("ui.despitechernobyl.workbench.mods_pack_empty"), C_DIM);
        }
        UpgradeRules.ModDef chosen = chosenMod();
        for (int i = 0; i < Math.min(MOD_ROWS, mods.size()); i++) {
            UpgradeRules.ModDef mod = mods.get(i);
            int ry = MOD_ROW_Y + i * MOD_ROW_H;
            int rh = MOD_ROW_H - 4;
            ItemSpec ms = spec(mod.getItemId());
            boolean sel = chosen != null && chosen.getId().equals(mod.getId());
            boolean hover = dmx >= DETAIL_X && dmx < DETAIL_X + DETAIL_W && dmy >= ry && dmy < ry + rh;
            Upgrade.Failure problem = Upgrade.modProblem(inv, s, st, mod, rules);
            card(DETAIL_X, ry, DETAIL_X + DETAIL_W, ry + rh, sel, hover);
            drawItemFill(ms, 1, DETAIL_X + 6, ry + 3, 34, 34, false, 2);
            textMiddleLeft(nameOf(mod.getItemId()), DETAIL_X + 52, ry + rh / 2, 15, problem == null ? C_TEXT : C_DIM, 0.0F, false, 320);
            textMiddleRight(modStatus(problem), DETAIL_X + DETAIL_W - 16, ry + rh / 2, 13, problem == null ? C_OK : C_LABEL, 0.0F, false, 0.0F);
            if (hover && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(ms, 1));
            }
        }
        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && chosen != null && Upgrade.modProblem(inv, s, st, chosen, rules) == null;
        drawMainButton(up("ui.despitechernobyl.workbench.mods_button"), enabled, hoverMain && enabled);
        if (crafting) {
            drawCancelButton();
        }
    }

    // ---------------------------------------------------------------- рисование: ремонт

    private void drawRepairDetails(Repair.Candidate c, double dmx, double dmy, List<String> tooltip) {
        ItemSpec s = c.getSpec();
        float cond = c.getCondition();
        boolean full = cond >= Condition.MAX;
        PlacedItem kit = Repair.findKit(ClientInventoryState.get(), s);
        bigCell(s, 1);
        drawItemState(s, c.getState(), DETAIL_X, BIG_Y, BIG);
        String now = Math.round(cond) + "%";
        String line = kit != null && !full
                ? I18n.format("ui.despitechernobyl.workbench.repair_state_after", now, Math.round(Condition.repaired(cond, Repair.amountPerUse(kit.getSpec()))) + "%")
                : I18n.format("ui.despitechernobyl.workbench.repair_state", now);
        int lines = kit != null ? 2 : 1;
        bigLine(0, lines, line, 15, C_TEXT);
        if (kit != null) {
            bigLine(1, lines, I18n.format("ui.despitechernobyl.workbench.time", String.format(Locale.ROOT, "%.1f", kit.getSpec().getRepairSeconds())), 14, C_LABEL);
        }
        if (overBigCell(dmx, dmy)) {
            tooltip.addAll(itemTooltipLines(s, 1, cond));
        }

        // ремнабор
        section(SECTION_Y, up("ui.despitechernobyl.workbench.repair_kit"));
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
            String amount = kit != null ? Repair.usesLeft(kitSpec, kit.getCondition()) + " / " + kitSpec.getRepairUses() : "0";
            if (materialRow(kitSpec, ROWS_Y, amount, kit != null, kit == null, dmx, dmy) && tooltip.isEmpty()) {
                tooltip.addAll(itemTooltipLines(kitSpec, 1, kit != null ? kit.getCondition() : Condition.MAX));
            }
        }
        String hint = kit == null
                ? I18n.format("ui.despitechernobyl.workbench.repair_need", kitNameFor(s))
                : I18n.format("ui.despitechernobyl.workbench.repair_hint", Math.round(Repair.amountPerUse(kit.getSpec())) + "%");
        hintLine(ROWS_Y + MAT_STEP + 12, hint, kit == null ? C_TEXT : C_LABEL);

        boolean crafting = drawJobStatus();
        boolean enabled = !crafting && kit != null && !full;
        drawMainButton(up("ui.despitechernobyl.workbench.repair_button"), enabled, hoverMain && enabled);
        if (crafting) {
            drawCancelButton();
        }
    }

    // ---------------------------------------------------------------- рисование: работа, кнопки, сообщения

    private static int lerp(int from, int to, float t) {
        int a = Math.round(((from >>> 24) & 255) + (((to >>> 24) & 255) - ((from >>> 24) & 255)) * t);
        int r = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * t);
        int g = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Шкала из делений (как шкала нагрузки): заполненные белые, передняя кромка плавно загорается; {@code done}: все деления зелёные. */
    private void drawSegments(double progress, boolean done) {
        int n = 38;
        int seg = 13;
        int gap = 2;
        double filled = progress * n;
        for (int i = 0; i < n; i++) {
            int x = DETAIL_X + i * (seg + gap);
            float f = (float) Math.max(0.0, Math.min(1.0, filled - i));
            int color = done ? C_OK : lerp(0xFF262626, C_ACCENT, f);
            drawRect(x, BAR_Y, x + seg, BAR_Y + BAR_H, color);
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
            textMiddleLeft(label, DETAIL_X, JOB_Y, 14.5F, C_TEXT, 0.0F, false, gearJob ? DETAIL_W - 70 : DETAIL_W);
            if (gearJob) {
                // предмет на время работы лежит на верстаке (из рюкзака он убран): показываем его здесь, чтобы он не «пропадал бесследно»
                ItemSpec onBench = spec(working);
                if (onBench != null) {
                    int ix = DETAIL_X + DETAIL_W - 52;
                    drawItemCell(onBench, ix, JOB_Y - 40, 52, 52);
                    drawItemFill(onBench, 1, ix, JOB_Y - 40, 52, 52, false, 3);
                }
                textMiddleLeft(I18n.format("ui.despitechernobyl.workbench.on_bench"), DETAIL_X, BAR_Y + BAR_H + 20, 13, C_LABEL, 0.0F, false, DETAIL_W);
            }
            drawSegments(ClientCraftingState.smoothProgress(), false);
        } else {
            if (ClientCraftingState.justFinished()) {
                textMiddleLeft(I18n.format("ui.despitechernobyl.workbench.done"), DETAIL_X, JOB_Y, 14.5F, C_OK, 0.0F, false, DETAIL_W);
                drawSegments(1.0, true);
            }
            drawNotice();
        }
        return crafting;
    }

    /** Главная кнопка: белая плашка со срезанным правым нижним углом, тёмная подпись и клавиша Enter справа (как «Взять всё» в контейнере). */
    private void drawMainButton(String label, boolean enabled, boolean hover) {
        int[] r = BTN_MAIN;
        int midY = (r[1] + r[3]) / 2;
        if (!enabled) {
            chamferBox(r[0], r[1], r[2], r[3], 12, false, C_CARD, C_CARD_EDGE, 0xFF4A4A4A, 1.0F);
            textMiddleLeft(label, r[0] + 22, midY, 14.5F, C_DIM, 0.8F, true, r[2] - r[0] - 44);
            return;
        }
        int fill = hover ? 0xFFE2E2E2 : C_ACCENT;
        chamferBox(r[0], r[1], r[2], r[3], 12, false, fill, fill, fill, 1.0F);
        String key = "Enter";
        int badgeW = Math.round(textWidth(key, 10.5F, 0.5F, true)) + 14;
        int bx = r[2] - 22 - badgeW;
        textMiddleLeft(label, r[0] + 22, midY, 14.5F, C_ON_ACCENT, 0.8F, true, bx - 12 - (r[0] + 22));
        drawRect(bx, midY - 10, bx + badgeW, midY + 10, C_ON_ACCENT);
        UiFont.bold().drawMiddle(key, bx + badgeW / 2.0F, midY, 10.5F * ts(), C_ACCENT, 0.5F);
    }

    private void drawCancelButton() {
        int[] r = BTN_CANCEL;
        chamferBox(r[0], r[1], r[2], r[3], 12, false, hoverCancel ? 0xFF262626 : 0xFF1E1E1E, hoverCancel ? 0xFF8A8A8A : 0xFF4A4A4A, 0xFF5A5A5A, 1.0F);
        String label = up("ui.despitechernobyl.workbench.cancel");
        float w = Math.min(r[2] - r[0] - 24, textWidth(label, 14.5F, 0.8F, true));
        textMiddleLeft(label, (r[0] + r[2]) / 2.0F - w / 2.0F, (r[1] + r[3]) / 2, 14.5F, hoverCancel ? C_TEXT : 0xFFB8B8B8, 0.8F, true, r[2] - r[0] - 24);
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
            // сообщение стоит над полоской (на месте подписи «Создаётся»); если там «Готово», то ещё выше
            int y = ClientCraftingState.justFinished() ? NOTICE_Y : JOB_Y;
            boolean good = code == CraftingService.NOTICE_LEARNED || code == CraftingService.NOTICE_UPGRADE_OK || code == CraftingService.NOTICE_MOD_DONE;
            int color = good ? C_OK : code == CraftingService.NOTICE_UPGRADE_FAIL ? C_FAIL : C_TEXT;
            textMiddleLeft(I18n.format(key), DETAIL_X, y, 14.5F, color, 0.0F, false, DETAIL_W);
        }
    }
}
