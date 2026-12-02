package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.crafting.Repair;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.RepairServiceSpec;
import ru.despitechernobyl.core.npc.TechnicianRepair;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно ремонта снаряжения у НПС-техника за рубли (две панели v2 на холсте 1920×1080):
 * слева список изношенного/доступного снаряжения и кнопки ремонта до 100%;
 * справа живой рюкзак игрока, где неподходящие или целые предметы затемнены.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcRepair extends GuiNpcTwoPanelScreen {

    private static final String[] CAT_KEYS = {"all", "equipped", "pack", "armor", "weapon"};
    private static final String[] CAT_LABELS = {"Все", "Надето", "Рюкзак", "Броня", "Оружие"};

    private static final int[] BTN_REPAIR = {316, 796, 536, 846};
    private static final int[] BTN_REPAIR_ALL = {548, 796, 742, 846};

    private static final int C_WARN = 0xFFE6A24C;

    private int activeCat = 0;
    private Repair.Target selectedTarget;
    private boolean overRepair;
    private boolean overRepairAll;

    @Override
    protected boolean isPackItemDimmed(PlacedItem item) {
        TraderProfile profile = ClientNpcState.getProfile();
        return profile == null
                || !profile.getRepair().canRepairItem(item.getSpec())
                || item.getCondition() >= Condition.MAX;
    }

    @Override
    protected boolean isPackItemSelected(PlacedItem item) {
        return selectedTarget != null && !selectedTarget.isEquipped()
                && item.getX() == selectedTarget.getX()
                && item.getY() == selectedTarget.getY();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null || !profile.canRepair()) {
            mc.displayGuiScreen(null);
            return;
        }

        PlayerInventory inv = ClientInventoryState.get();
        InventoryGrid pack = inv.getGrid();
        List<Repair.Candidate> all = TechnicianRepair.candidates(inv);
        List<Repair.Candidate> filtered = filterCandidates(all);
        syncSelection(filtered);

        scrollList.tick(maxListScroll(filtered.size()));
        scrollPack.tick(maxPackScroll(pack));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, filtered, pack);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        drawRepairPanel(profile, inv, filtered, pack);
        drawPackPanel(pack);
        drawKeyHintsText("ЛКМ — выбрать предмет · Колесо — прокрутка · Backspace — к диалогу · Esc — закрыть", 1004, 300);
        drawHoverTooltip(profile, inv, filtered, pack, dmx, dmy);

        GlStateManager.popMatrix();
    }

    private void drawRepairPanel(TraderProfile profile, PlayerInventory inv,
                                 List<Repair.Candidate> filtered, InventoryGrid pack) {
        int[] p = PANEL_LEFT;
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, PAD, "01", ClientNpcState.getTitleName(),
                "Баланс", MoneyBalance.format(ClientBalanceState.getBalance()));

        drawCategoryTabs(CAT_LABELS, activeCat);

        RepairServiceSpec repairSpec = profile.getRepair();
        long myMoney = ClientBalanceState.getBalance();

        int listViewH = VISIBLE_ROWS_LIST * ROW_H - (ROW_H - CARD_H);
        scissor(LIST_X, LIST_Y, LIST_X + LIST_W, LIST_Y + listViewH);
        int shift = scrollList.pixels(ROW_H);
        for (int i = 0; i < filtered.size(); i++) {
            int y0 = LIST_Y + i * ROW_H - shift;
            if (y0 + CARD_H < LIST_Y || y0 > LIST_Y + listViewH) {
                continue;
            }
            Repair.Candidate cand = filtered.get(i);
            boolean selected = isSameTarget(cand.getTarget(), selectedTarget);
            boolean hover = hoveredRow == i;
            boolean full = cand.getCondition() >= Condition.MAX;
            int stackCount = stackCountOf(cand, pack);
            long cost = full ? 0L : repairSpec.repairCost(cand.getSpec(), cand.getCondition(), stackCount);
            boolean canAfford = myMoney >= cost;

            box(LIST_X, y0, LIST_X + LIST_W, y0 + CARD_H,
                    selected ? 0xFF282828 : (hover ? 0xFF232323 : C_CARD),
                    selected ? C_ACCENT : C_CARD_EDGE);
            if (selected) {
                drawRect(LIST_X, y0, LIST_X + 4, y0 + CARD_H, C_ACCENT);
            }

            ItemSpec spec = cand.getSpec();
            int iconBox = 50;
            int ix = LIST_X + 10;
            int iy = y0 + (CARD_H - iconBox) / 2;
            drawItemCell(spec, ix, iy, iconBox, iconBox);
            drawItem(spec, stackCount, ix, iy, iconBox, iconBox, full, false);

            String grade = gradeLabel(spec, cand.getState());
            String title = displayName(spec) + (grade != null ? " " + grade : "");
            textMiddleLeft(title, ix + iconBox + 14, y0 + 23, 14.5F,
                    full ? C_DIM : C_TEXT, 0.0F, true, 290);

            int condPct = Math.round(cand.getCondition());
            String where = cand.getTarget().isEquipped() ? "Надето" : "В рюкзаке";
            int subColor = full ? C_LABEL : (condPct <= 0 ? C_ERR : (condPct < 50 ? C_WARN : C_OK));
            textMiddleLeft(where + "  ·  " + condPct + "%", ix + iconBox + 14, y0 + 46, 11.5F,
                    subColor, 0.2F, false, 290);

            if (full) {
                textMiddleRight("Целый", LIST_X + LIST_W - 14, y0 + 33, 13.5F, C_DIM, 0.0F, false, 140);
            } else {
                textMiddleRight(MoneyBalance.format(cost), LIST_X + LIST_W - 14, y0 + 25, 15.0F,
                        canAfford ? C_ACCENT : C_ERR, 0.0F, true, 160);
                textMiddleRight("до 100%", LIST_X + LIST_W - 14, y0 + 47, 10.5F, C_LABEL, 0.2F, false, 120);
            }
        }
        endScissor();
        drawListScrollbar(filtered.size(), listViewH);

        drawRect(LIST_X, 718, 886, 719, 0xFF2E2E2E);
        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text(notice, LIST_X, 762, 13, ClientNpcState.isNoticeError() ? C_ERR : C_OK, 0.0F, false, 570);
        }

        Repair.Candidate sel = findSelected(filtered);
        if (sel != null) {
            boolean full = sel.getCondition() >= Condition.MAX;
            int stackCount = stackCountOf(sel, pack);
            String itemName = displayName(sel.getSpec());
            if (full) {
                text(itemName + "  —  100% (ремонт не нужен)", LIST_X, 732, 14.5F, C_LABEL, 0.0F, true, 570);
                drawActionButton(BTN_REPAIR, "Целый", false, false);
            } else {
                long cost = repairSpec.repairCost(sel.getSpec(), sel.getCondition(), stackCount);
                String summary = itemName + " (" + Math.round(sel.getCondition()) + "% -> 100%)  —  "
                        + MoneyBalance.format(cost);
                text(summary, LIST_X, 732, 14.5F, C_TEXT, 0.0F, true, 570);
                boolean canRepairOne = myMoney >= cost;
                drawActionButton(BTN_REPAIR, canRepairOne ? "Починить" : "Мало руб.", canRepairOne, overRepair);
            }
        } else {
            text("Нет снаряжения в этой вкладке", LIST_X, 734, 14, C_LABEL, 0.0F, false, 570);
            drawActionButton(BTN_REPAIR, "Нечего чинить", false, false);
        }

        int damagedCount = TechnicianRepair.countDamaged(inv, repairSpec);
        long allCost = damagedCount > 0 ? TechnicianRepair.totalRepairCost(inv, repairSpec) : 0L;
        boolean canRepairAll = damagedCount > 0 && myMoney >= allCost;
        String allLabel = damagedCount == 0
                ? "Всё цело"
                : (canRepairAll ? ("Починить всё (" + damagedCount + ")") : "Мало на всё");
        drawSmallButton(BTN_REPAIR_ALL, allLabel, canRepairAll && overRepairAll);
        drawSmallButton(BTN_BACK, "К диалогу", overBack);
    }

    private void drawActionButton(int[] r, String label, boolean enabled, boolean hover) {
        int fill = enabled ? (hover ? 0xFFE2E2E2 : C_ACCENT) : 0xFF252525;
        int edge = enabled ? fill : C_CELL_EDGE;
        chamferBox(r[0], r[1], r[2], r[3], 10, false, fill, edge, edge, 1.0F);
        textCentered(label, (r[0] + r[2]) / 2.0F, r[1] + 16, 14.0F,
                enabled ? C_ON_ACCENT : C_DIM, 0.3F, true, r[2] - r[0] - 20);
    }

    private void drawHoverTooltip(TraderProfile profile, PlayerInventory inv,
                                  List<Repair.Candidate> filtered, InventoryGrid pack, double dmx, double dmy) {
        RepairServiceSpec repairSpec = profile.getRepair();
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            Repair.Candidate c = filtered.get(hoveredRow);
            int stackCount = stackCountOf(c, pack);
            List<String> lines = new ArrayList<>(itemTooltipLines(c.getSpec(), stackCount, c.getState()));
            if (c.getCondition() >= Condition.MAX) {
                lines.add("Ремонт не требуется (100%)");
            } else {
                long cost = repairSpec.repairCost(c.getSpec(), c.getCondition(), stackCount);
                lines.add("Ремонт до 100%: " + MoneyBalance.format(cost));
            }
            drawTooltipLines(lines, dmx, dmy);
            return;
        }
        if (overPack) {
            PlacedItem item = pack.itemAt(hoveredPackX, hoveredPackY);
            if (item != null) {
                List<String> lines = new ArrayList<>(itemTooltipLines(item.getSpec(), item.getCount(), item.getState()));
                if (!repairSpec.canRepairItem(item.getSpec())) {
                    lines.add("Техник не чинит этот предмет");
                } else if (item.getCondition() >= Condition.MAX) {
                    lines.add("Предмет уже целый (100%)");
                } else {
                    long cost = repairSpec.repairCost(item.getSpec(), item.getCondition(), item.getCount());
                    lines.add("Ремонт до 100%: " + MoneyBalance.format(cost));
                }
                drawTooltipLines(lines, dmx, dmy);
            }
            return;
        }
        if (overRepairAll) {
            int damaged = TechnicianRepair.countDamaged(inv, repairSpec);
            if (damaged > 0) {
                long total = TechnicianRepair.totalRepairCost(inv, repairSpec);
                List<String> lines = new ArrayList<>();
                lines.add("Починить всё повреждённое");
                lines.add("Предметов: " + damaged + " шт.");
                lines.add("Стоимость: " + MoneyBalance.format(total));
                drawTooltipLines(lines, dmx, dmy);
            }
        }
    }

    private void updateHover(double dx, double dy, List<Repair.Candidate> filtered, InventoryGrid pack) {
        updateCommonHover(dx, dy, CAT_KEYS.length, filtered.size(), pack);
        overRepair = in(dx, dy, BTN_REPAIR);
        overRepairAll = in(dx, dy, BTN_REPAIR_ALL);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        updateCanvas();
        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null) {
            return;
        }
        PlayerInventory inv = ClientInventoryState.get();
        InventoryGrid pack = inv.getGrid();
        List<Repair.Candidate> all = TechnicianRepair.candidates(inv);
        List<Repair.Candidate> filtered = filterCandidates(all);
        updateHover(toDesignX(mouseX), toDesignY(mouseY), filtered, pack);

        if (hoveredTab >= 0) {
            activeCat = hoveredTab;
            scrollList.jumpTo(0, maxListScroll(filterCandidates(all).size()));
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            selectedTarget = filtered.get(hoveredRow).getTarget();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (overPack) {
            PlacedItem clicked = pack.itemAt(hoveredPackX, hoveredPackY);
            if (clicked != null && profile.getRepair().canRepairItem(clicked.getSpec())) {
                selectedTarget = Repair.Target.grid(clicked.getX(), clicked.getY());
                ensureSelectedVisible(all);
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }
        if (overRepair) {
            Repair.Candidate sel = findSelected(filtered);
            if (sel != null && sel.getCondition() < Condition.MAX) {
                int stackCount = stackCountOf(sel, pack);
                long cost = profile.getRepair().repairCost(sel.getSpec(), sel.getCondition(), stackCount);
                if (ClientBalanceState.getBalance() >= cost) {
                    Repair.Target t = sel.getTarget();
                    if (t.isEquipped()) {
                        ModNetwork.CHANNEL.sendToServer(PacketNpcAction.repairEquipped(
                                ClientNpcState.getEntityId(), t.getKind().ordinal(), t.getIndex(), sel.getSpec().getId()));
                    } else {
                        ModNetwork.CHANNEL.sendToServer(PacketNpcAction.repairGrid(
                                ClientNpcState.getEntityId(), t.getX(), t.getY(), sel.getSpec().getId()));
                    }
                }
            }
            return;
        }
        if (overRepairAll) {
            int damaged = TechnicianRepair.countDamaged(inv, profile.getRepair());
            long total = TechnicianRepair.totalRepairCost(inv, profile.getRepair());
            if (damaged > 0 && ClientBalanceState.getBalance() >= total) {
                ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.REPAIR_ALL));
            }
            return;
        }
        if (overBack) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_DIALOG));
        }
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
                scrollPack.by(delta, maxPackScroll(ClientInventoryState.get().getGrid()));
            } else {
                int count = filterCandidates(TechnicianRepair.candidates(ClientInventoryState.get())).size();
                scrollList.by(delta, maxListScroll(count));
            }
        }
    }

    private void ensureSelectedVisible(List<Repair.Candidate> all) {
        List<Repair.Candidate> filtered = filterCandidates(all);
        if (findSelected(filtered) == null) {
            activeCat = 0;
            filtered = filterCandidates(all);
        }
        for (int i = 0; i < filtered.size(); i++) {
            if (isSameTarget(filtered.get(i).getTarget(), selectedTarget)) {
                int max = maxListScroll(filtered.size());
                if (i < scrollList.offset() || i >= scrollList.offset() + VISIBLE_ROWS_LIST) {
                    scrollList.jumpTo(Math.min(max, i), max);
                }
                break;
            }
        }
    }

    private void syncSelection(List<Repair.Candidate> filtered) {
        if (filtered.isEmpty()) {
            selectedTarget = null;
            return;
        }
        if (findSelected(filtered) == null) {
            selectedTarget = filtered.get(0).getTarget();
        }
    }

    private Repair.Candidate findSelected(List<Repair.Candidate> list) {
        if (selectedTarget == null) {
            return null;
        }
        for (Repair.Candidate c : list) {
            if (isSameTarget(c.getTarget(), selectedTarget)) {
                return c;
            }
        }
        return null;
    }

    private List<Repair.Candidate> filterCandidates(List<Repair.Candidate> all) {
        String key = CAT_KEYS[activeCat];
        if ("all".equals(key)) {
            return all;
        }
        List<Repair.Candidate> out = new ArrayList<>();
        for (Repair.Candidate c : all) {
            if (matchesFilter(c, key)) {
                out.add(c);
            }
        }
        return out;
    }

    private static boolean matchesFilter(Repair.Candidate c, String key) {
        SlotKind slot = c.getSpec().getSlotKind();
        switch (key) {
            case "equipped":
                return c.getTarget().isEquipped();
            case "pack":
                return !c.getTarget().isEquipped();
            case "armor":
                return slot == SlotKind.ARMOR;
            case "weapon":
                return slot == SlotKind.PRIMARY_WEAPON || slot == SlotKind.SIDEARM;
            default:
                return true;
        }
    }

    private static int stackCountOf(Repair.Candidate c, InventoryGrid pack) {
        if (c.getTarget().isEquipped()) {
            return 1;
        }
        PlacedItem item = pack.itemAt(c.getTarget().getX(), c.getTarget().getY());
        return item == null ? 1 : item.getCount();
    }

    private static boolean isSameTarget(Repair.Target a, Repair.Target b) {
        if (a == null || b == null || a.isEquipped() != b.isEquipped()) {
            return false;
        }
        if (a.isEquipped()) {
            return a.getKind() == b.getKind() && a.getIndex() == b.getIndex();
        }
        return a.getX() == b.getX() && a.getY() == b.getY();
    }
}
