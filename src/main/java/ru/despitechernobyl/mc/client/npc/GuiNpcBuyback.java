package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.npc.BuybackOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Окно скупки у НПС-скупщика (стиль v2, две панели на холсте 1920×1080):
 * слева список принимаемых предметов с ценами, количество и кнопка «Продать»;
 * справа живой рюкзак игрока, где неподходящие для скупки вещи затемнены.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcBuyback extends GuiNpcTwoPanelScreen {

    private static final int[] BTN_MINUS = {316, 796, 360, 846};
    private static final int[] QTY_BOX = {366, 796, 424, 846};
    private static final int[] BTN_PLUS = {430, 796, 474, 846};
    private static final int[] BTN_ALL = {480, 796, 534, 846};
    private static final int[] BTN_SELL = {546, 796, 742, 846};

    private String activeCatKey = ru.despitechernobyl.core.npc.TraderCategoryTabs.KEY_ALL;
    private int selectedBuyIndex = -1;
    private int selectedGridX = -1;
    private int selectedGridY = -1;
    private int quantity = 1;

    private boolean overMinus;
    private boolean overPlus;
    private boolean overAll;
    private boolean overSell;

    private static final class FilteredBuyback {
        final int realIndex;
        final BuybackOffer offer;

        FilteredBuyback(int realIndex, BuybackOffer offer) {
            this.realIndex = realIndex;
            this.offer = offer;
        }
    }

    @Override
    protected boolean isPackItemDimmed(PlacedItem item) {
        TraderProfile profile = ClientNpcState.getProfile();
        return profile == null || profile.findBuyback(item.getSpec().getId()) == null;
    }

    @Override
    protected boolean isPackItemSelected(PlacedItem item) {
        return item.getX() == selectedGridX && item.getY() == selectedGridY;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null || !profile.canBuyFromPlayer()) {
            mc.displayGuiScreen(null);
            return;
        }

        InventoryGrid pack = ClientInventoryState.get().getGrid();
        List<FilteredBuyback> filtered = filteredOffers(profile);
        syncSelection(profile, filtered, pack);

        scrollList.tick(maxListScroll(filtered.size()));
        scrollPack.tick(maxPackScroll(pack));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, filtered, pack);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        drawBuybackPanel(profile, filtered, pack);
        drawPackPanel(pack);
        drawKeyHintsText("ЛКМ — выбрать предмет · Колесо — прокрутка · Backspace — к диалогу · Esc — закрыть", 1004, 300);
        drawHoverTooltip(profile, filtered, pack, dmx, dmy);

        GlStateManager.popMatrix();
    }

    private void drawBuybackPanel(TraderProfile profile, List<FilteredBuyback> filtered, InventoryGrid pack) {
        int[] p = PANEL_LEFT;
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, PAD, "01", ClientNpcState.getTitleName(),
                "Баланс", MoneyBalance.format(ClientBalanceState.getBalance()));

        ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                ru.despitechernobyl.core.npc.TraderCategoryTabs.forBuyback(profile.getBuybackOffers());
        int activeTab = tabs.resolveIndex(activeCatKey);
        activeCatKey = tabs.keyAt(activeTab);
        drawCategoryTabs(tabs.getLabels(), activeTab);

        int listViewH = VISIBLE_ROWS_LIST * ROW_H - (ROW_H - CARD_H);
        scissor(LIST_X, LIST_Y, LIST_X + LIST_W, LIST_Y + listViewH);
        int shift = scrollList.pixels(ROW_H);
        for (int i = 0; i < filtered.size(); i++) {
            int y0 = LIST_Y + i * ROW_H - shift;
            if (y0 + CARD_H < LIST_Y || y0 > LIST_Y + listViewH) {
                continue;
            }
            FilteredBuyback fb = filtered.get(i);
            BuybackOffer offer = fb.offer;
            boolean selected = fb.realIndex == selectedBuyIndex;
            boolean hover = hoveredRow == i;
            int inPack = pack.totalCount(offer.getItemId());
            boolean hasItem = inPack > 0;

            box(LIST_X, y0, LIST_X + LIST_W, y0 + CARD_H,
                    selected ? 0xFF282828 : (hover ? 0xFF232323 : C_CARD),
                    selected ? C_ACCENT : C_CARD_EDGE);
            if (selected) {
                drawRect(LIST_X, y0, LIST_X + 4, y0 + CARD_H, C_ACCENT);
            }

            ItemSpec spec = ModItemCatalog.get().get(offer.getItemId());
            int iconBox = 50;
            int ix = LIST_X + 10;
            int iy = y0 + (CARD_H - iconBox) / 2;
            drawItemCell(spec, ix, iy, iconBox, iconBox);
            drawItem(spec, 1, ix, iy, iconBox, iconBox, !hasItem, false);

            textMiddleLeft(displayName(spec), ix + iconBox + 14, y0 + 23, 14.5F,
                    hasItem ? C_TEXT : C_DIM, 0.0F, true, 290);

            String availText = hasItem ? ("В рюкзаке: " + inPack + " шт.") : "Нет в рюкзаке";
            textMiddleLeft(availText, ix + iconBox + 14, y0 + 46, 11.5F,
                    hasItem ? C_OK : C_LABEL, 0.2F, false, 290);

            textMiddleRight(MoneyBalance.format(offer.getUnitPrice()), LIST_X + LIST_W - 14, y0 + 25, 15.0F,
                    hasItem ? C_ACCENT : C_DIM, 0.0F, true, 160);
            textMiddleRight("за 1 шт.", LIST_X + LIST_W - 14, y0 + 47, 10.5F,
                    C_LABEL, 0.2F, false, 120);
        }
        endScissor();
        drawListScrollbar(filtered.size(), listViewH);

        drawRect(LIST_X, 718, 886, 719, 0xFF2E2E2E);
        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text(notice, LIST_X, 762, 13, ClientNpcState.isNoticeError() ? C_ERR : C_OK, 0.0F, false, 570);
        }

        BuybackOffer selOffer = selectedOffer(profile);
        PlacedItem selStack = selectedStack(profile, pack);
        if (selStack != null && selOffer != null) {
            long unitPrice = selOffer.unitPriceFor(selStack);
            long total = BuybackOffer.totalPrice(unitPrice, quantity);
            String summary = displayName(selStack.getSpec()) + " ×" + quantity
                    + "  —  +" + MoneyBalance.format(total);
            text(summary, LIST_X, 732, 15, C_TEXT, 0.0F, true, 570);

            drawSmallButton(BTN_MINUS, "-", overMinus);
            box(QTY_BOX[0], QTY_BOX[1], QTY_BOX[2], QTY_BOX[3], C_CELL, C_CELL_EDGE);
            textCentered(String.valueOf(quantity), (QTY_BOX[0] + QTY_BOX[2]) / 2.0F, QTY_BOX[1] + 15, 15, C_TEXT, 0.0F, true, 50);
            drawSmallButton(BTN_PLUS, "+", overPlus);
            drawSmallButton(BTN_ALL, "Всё", overAll);

            int fill = overSell ? 0xFFE2E2E2 : C_ACCENT;
            chamferBox(BTN_SELL[0], BTN_SELL[1], BTN_SELL[2], BTN_SELL[3], 10, false, fill, fill, fill, 1.0F);
            textCentered("Продать", (BTN_SELL[0] + BTN_SELL[2]) / 2.0F, BTN_SELL[1] + 16, 14.0F,
                    C_ON_ACCENT, 0.3F, true, BTN_SELL[2] - BTN_SELL[0] - 20);
        } else if (selOffer != null) {
            ItemSpec spec = ModItemCatalog.get().get(selOffer.getItemId());
            text(displayName(spec) + "  —  " + MoneyBalance.format(selOffer.getUnitPrice()) + " / шт.",
                    LIST_X, 732, 14.5F, C_LABEL, 0.0F, true, 570);
            drawSmallButton(BTN_MINUS, "-", false);
            box(QTY_BOX[0], QTY_BOX[1], QTY_BOX[2], QTY_BOX[3], C_CELL, C_CELL_EDGE);
            textCentered("0", (QTY_BOX[0] + QTY_BOX[2]) / 2.0F, QTY_BOX[1] + 15, 15, C_DIM, 0.0F, false, 50);
            drawSmallButton(BTN_PLUS, "+", false);
            drawSmallButton(BTN_ALL, "Всё", false);
            chamferBox(BTN_SELL[0], BTN_SELL[1], BTN_SELL[2], BTN_SELL[3], 10, false, 0xFF252525, C_CELL_EDGE, C_CELL_EDGE, 1.0F);
            textCentered("Нет в рюкзаке", (BTN_SELL[0] + BTN_SELL[2]) / 2.0F, BTN_SELL[1] + 16, 13.5F,
                    C_DIM, 0.2F, true, BTN_SELL[2] - BTN_SELL[0] - 16);
        } else {
            text("В этой категории скупщик ничего не берёт", LIST_X, 734, 14, C_LABEL, 0.0F, false, 570);
        }
        drawSmallButton(BTN_BACK, "К диалогу", overBack);
    }

    private void drawHoverTooltip(TraderProfile profile, List<FilteredBuyback> filtered, InventoryGrid pack, double dmx, double dmy) {
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            BuybackOffer offer = filtered.get(hoveredRow).offer;
            ItemSpec spec = ModItemCatalog.get().get(offer.getItemId());
            if (spec != null) {
                List<String> lines = new ArrayList<>(itemTooltipLines(spec, 1, ItemState.NEW));
                lines.add("Скупка: " + MoneyBalance.format(offer.getUnitPrice()) + " / шт.");
                drawTooltipLines(lines, dmx, dmy);
            }
            return;
        }
        if (overPack) {
            PlacedItem item = pack.itemAt(hoveredPackX, hoveredPackY);
            if (item != null) {
                List<String> lines = new ArrayList<>(itemTooltipLines(item.getSpec(), item.getCount(), item.getState()));
                BuybackOffer offer = profile.findBuyback(item.getSpec().getId());
                lines.add(offer != null
                        ? ("Скупка: " + MoneyBalance.format(offer.unitPriceFor(item)) + " / шт.")
                        : "Скупщик не принимает этот предмет");
                drawTooltipLines(lines, dmx, dmy);
            }
        }
    }

    private void updateHover(double dx, double dy, List<FilteredBuyback> filtered, InventoryGrid pack) {
        TraderProfile profile = ClientNpcState.getProfile();
        int tabCount = profile == null ? 1
                : ru.despitechernobyl.core.npc.TraderCategoryTabs.forBuyback(profile.getBuybackOffers()).size();
        updateCommonHover(dx, dy, tabCount, filtered.size(), pack);
        overMinus = in(dx, dy, BTN_MINUS);
        overPlus = in(dx, dy, BTN_PLUS);
        overAll = in(dx, dy, BTN_ALL);
        overSell = in(dx, dy, BTN_SELL);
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
        InventoryGrid pack = ClientInventoryState.get().getGrid();
        List<FilteredBuyback> filtered = filteredOffers(profile);
        updateHover(toDesignX(mouseX), toDesignY(mouseY), filtered, pack);

        if (hoveredTab >= 0) {
            ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                    ru.despitechernobyl.core.npc.TraderCategoryTabs.forBuyback(profile.getBuybackOffers());
            activeCatKey = tabs.keyAt(hoveredTab);
            scrollList.jumpTo(0, maxListScroll(filteredOffers(profile).size()));
            quantity = 1;
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            selectedBuyIndex = filtered.get(hoveredRow).realIndex;
            selectedGridX = -1;
            selectedGridY = -1;
            quantity = 1;
            selectFirstStackForOffer(profile, pack);
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (overPack) {
            PlacedItem clicked = pack.itemAt(hoveredPackX, hoveredPackY);
            if (clicked != null && profile.findBuyback(clicked.getSpec().getId()) != null) {
                selectedGridX = clicked.getX();
                selectedGridY = clicked.getY();
                int idx = indexOfBuyback(profile, clicked.getSpec().getId());
                if (idx >= 0) {
                    selectedBuyIndex = idx;
                    ensureOfferVisibleInTabs(profile, idx);
                }
                quantity = 1;
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }

        PlacedItem selStack = selectedStack(profile, pack);
        if (selStack != null) {
            if (overMinus) {
                quantity = Math.max(1, quantity - 1);
                return;
            }
            if (overPlus) {
                quantity = Math.min(selStack.getCount(), quantity + 1);
                return;
            }
            if (overAll) {
                quantity = selStack.getCount();
                return;
            }
            if (overSell) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                ModNetwork.CHANNEL.sendToServer(PacketNpcAction.sell(
                        ClientNpcState.getEntityId(),
                        selStack.getX(),
                        selStack.getY(),
                        quantity,
                        selStack.getSpec().getId()));
                return;
            }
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
                TraderProfile profile = ClientNpcState.getProfile();
                int count = profile == null ? 0 : filteredOffers(profile).size();
                scrollList.by(delta, maxListScroll(count));
            }
        }
    }

    private void syncSelection(TraderProfile profile, List<FilteredBuyback> filtered, InventoryGrid pack) {
        if (filtered.isEmpty()) {
            selectedBuyIndex = -1;
            selectedGridX = -1;
            selectedGridY = -1;
            quantity = 1;
            return;
        }
        PlacedItem currentStack = selectedStack(profile, pack);
        if (currentStack != null) {
            int idx = indexOfBuyback(profile, currentStack.getSpec().getId());
            if (idx >= 0 && isInFiltered(filtered, idx)) {
                selectedBuyIndex = idx;
                quantity = Math.max(1, Math.min(currentStack.getCount(), quantity));
                return;
            }
        }
        if (selectedBuyIndex < 0 || !isInFiltered(filtered, selectedBuyIndex)) {
            int pick = -1;
            for (FilteredBuyback fb : filtered) {
                if (pack.totalCount(fb.offer.getItemId()) > 0) {
                    pick = fb.realIndex;
                    break;
                }
            }
            selectedBuyIndex = pick >= 0 ? pick : filtered.get(0).realIndex;
            quantity = 1;
        }
        selectedGridX = -1;
        selectedGridY = -1;
        selectFirstStackForOffer(profile, pack);
        PlacedItem resolved = selectedStack(profile, pack);
        quantity = resolved == null ? 1 : Math.max(1, Math.min(resolved.getCount(), quantity));
    }

    private void selectFirstStackForOffer(TraderProfile profile, InventoryGrid pack) {
        BuybackOffer offer = selectedOffer(profile);
        if (offer == null) {
            return;
        }
        for (PlacedItem item : pack.items()) {
            if (item.getSpec().getId().equals(offer.getItemId())) {
                selectedGridX = item.getX();
                selectedGridY = item.getY();
                return;
            }
        }
    }

    private void ensureOfferVisibleInTabs(TraderProfile profile, int realIndex) {
        if (realIndex < 0 || realIndex >= profile.getBuybackOffers().size()) {
            return;
        }
        String cat = profile.getBuybackOffers().get(realIndex).getCategory();
        ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                ru.despitechernobyl.core.npc.TraderCategoryTabs.forBuyback(profile.getBuybackOffers());
        String activeKey = tabs.keyAt(tabs.resolveIndex(activeCatKey));
        if (!"all".equals(activeKey) && !activeKey.equalsIgnoreCase(cat)) {
            activeCatKey = ru.despitechernobyl.core.npc.TraderCategoryTabs.KEY_ALL;
        }
        List<FilteredBuyback> filtered = filteredOffers(profile);
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).realIndex == realIndex) {
                int max = maxListScroll(filtered.size());
                if (i < scrollList.offset() || i >= scrollList.offset() + VISIBLE_ROWS_LIST) {
                    scrollList.jumpTo(Math.min(max, i), max);
                }
                break;
            }
        }
    }

    private PlacedItem selectedStack(TraderProfile profile, InventoryGrid pack) {
        if (selectedGridX < 0 || selectedGridY < 0) {
            return null;
        }
        PlacedItem item = pack.itemAt(selectedGridX, selectedGridY);
        if (item == null || profile.findBuyback(item.getSpec().getId()) == null) {
            return null;
        }
        return item;
    }

    private BuybackOffer selectedOffer(TraderProfile profile) {
        if (selectedBuyIndex < 0 || selectedBuyIndex >= profile.getBuybackOffers().size()) {
            return null;
        }
        return profile.getBuybackOffers().get(selectedBuyIndex);
    }

    private static int indexOfBuyback(TraderProfile profile, String itemId) {
        List<BuybackOffer> list = profile.getBuybackOffers();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getItemId().equals(itemId)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isInFiltered(List<FilteredBuyback> list, int realIndex) {
        for (FilteredBuyback fb : list) {
            if (fb.realIndex == realIndex) {
                return true;
            }
        }
        return false;
    }

    private List<FilteredBuyback> filteredOffers(TraderProfile profile) {
        List<FilteredBuyback> out = new ArrayList<>();
        ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                ru.despitechernobyl.core.npc.TraderCategoryTabs.forBuyback(profile.getBuybackOffers());
        String cat = tabs.keyAt(tabs.resolveIndex(activeCatKey));
        activeCatKey = cat;
        List<BuybackOffer> list = profile.getBuybackOffers();
        for (int i = 0; i < list.size(); i++) {
            BuybackOffer bf = list.get(i);
            if ("all".equals(cat) || cat.equalsIgnoreCase(bf.getCategory())) {
                out.add(new FilteredBuyback(i, bf));
            }
        }
        return out;
    }
}
