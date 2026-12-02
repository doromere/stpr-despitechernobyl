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
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Кастомное окно торговли с NPC в стиле v2 и в цветах инвентаря (холст 1920×1080):
 * слева ассортимент торговца, фильтр категорий, количество и покупка; справа рюкзак игрока и нагрузка.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcTrade extends GuiNpcTwoPanelScreen {

    private static final int[] BTN_MINUS = {316, 796, 360, 846};
    private static final int[] QTY_BOX = {366, 796, 424, 846};
    private static final int[] BTN_PLUS = {430, 796, 474, 846};
    private static final int[] BTN_X5 = {480, 796, 534, 846};
    private static final int[] BTN_BUY = {546, 796, 742, 846};

    private String activeCatKey = ru.despitechernobyl.core.npc.TraderCategoryTabs.KEY_ALL;
    private int selectedOfferIndex = 0;
    private int quantity = 1;

    private boolean overMinus;
    private boolean overPlus;
    private boolean overX5;
    private boolean overBuy;

    private static final class FilteredOffer {
        final int realIndex;
        final TraderOffer offer;

        FilteredOffer(int realIndex, TraderOffer offer) {
            this.realIndex = realIndex;
            this.offer = offer;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null || !profile.canSellGoods()) {
            mc.displayGuiScreen(null);
            return;
        }

        List<FilteredOffer> filtered = filteredOffers(profile);
        ensureValidSelection(filtered);
        scrollList.tick(maxListScroll(filtered.size()));
        InventoryGrid pack = ClientInventoryState.get().getGrid();
        scrollPack.tick(maxPackScroll(pack));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, filtered, pack);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        drawTradePanel(profile, filtered);
        drawPackPanel(pack);
        drawKeyHintsText("ЛКМ — выбрать · Колесо — прокрутка · Backspace — к диалогу · Esc — закрыть", 1004, 340);
        drawHoverTooltip(filtered, pack, dmx, dmy);

        GlStateManager.popMatrix();
    }

    private void drawTradePanel(TraderProfile profile, List<FilteredOffer> filtered) {
        int[] p = PANEL_LEFT;
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, PAD, "01", ClientNpcState.getTitleName(),
                "Баланс", MoneyBalance.format(ClientBalanceState.getBalance()));

        ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                ru.despitechernobyl.core.npc.TraderCategoryTabs.forOffers(profile.getOffers());
        int activeTab = tabs.resolveIndex(activeCatKey);
        activeCatKey = tabs.keyAt(activeTab);
        drawCategoryTabs(tabs.getLabels(), activeTab);

        int listViewH = VISIBLE_ROWS_LIST * ROW_H - (ROW_H - CARD_H);
        scissor(LIST_X, LIST_Y, LIST_X + LIST_W, LIST_Y + listViewH);
        int shift = scrollList.pixels(ROW_H);
        long myMoney = ClientBalanceState.getBalance();
        for (int i = 0; i < filtered.size(); i++) {
            int y0 = LIST_Y + i * ROW_H - shift;
            if (y0 + CARD_H < LIST_Y || y0 > LIST_Y + listViewH) {
                continue;
            }
            FilteredOffer fo = filtered.get(i);
            TraderOffer offer = fo.offer;
            boolean selected = fo.realIndex == selectedOfferIndex;
            boolean hover = hoveredRow == i;
            int stock = ClientNpcState.remaining(fo.realIndex);
            boolean outOfStock = offer.hasLimitedStock() && stock <= 0;
            long unitPrice = offer.effectivePrice(profile);
            boolean canAfford = myMoney >= unitPrice;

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
            drawItem(spec, offer.getCount(), ix, iy, iconBox, iconBox, outOfStock, false);

            String title = displayName(spec);
            textMiddleLeft(title, ix + iconBox + 14, y0 + 23, 14.5F,
                    outOfStock ? C_DIM : C_TEXT, 0.0F, true, 300);

            String stockText = offer.hasLimitedStock() ? ("Остаток: " + stock) : "Остаток: безлимит";
            String sizeText = spec == null ? "?" : (spec.getWidth() + "x" + spec.getHeight());
            textMiddleLeft(stockText + "  ·  " + sizeText,
                    ix + iconBox + 14, y0 + 46, 11.5F, outOfStock ? C_ERR : C_LABEL, 0.3F, false, 290);

            textMiddleRight(MoneyBalance.format(unitPrice), LIST_X + LIST_W - 14, y0 + 33, 15.0F,
                    outOfStock ? C_DIM : (canAfford ? C_ACCENT : C_ERR), 0.0F, true, 160);
        }
        endScissor();
        drawListScrollbar(filtered.size(), listViewH);

        drawRect(LIST_X, 718, 886, 719, 0xFF2E2E2E);
        TraderOffer sel = selectedOffer(profile);
        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text(notice, LIST_X, 762, 13, ClientNpcState.isNoticeError() ? C_ERR : C_OK, 0.0F, false, 570);
        }

        if (sel != null) {
            ItemSpec selSpec = ModItemCatalog.get().get(sel.getItemId());
            int stock = ClientNpcState.remaining(selectedOfferIndex);
            long total = sel.totalPrice(profile, quantity);
            String summary = displayName(selSpec) + " ×" + (sel.getCount() * quantity)
                    + "  —  " + MoneyBalance.format(total);
            text(summary, LIST_X, 732, 15, C_TEXT, 0.0F, true, 570);

            boolean canBuy = (!sel.hasLimitedStock() || stock >= quantity) && myMoney >= total;
            drawSmallButton(BTN_MINUS, "-", overMinus);
            box(QTY_BOX[0], QTY_BOX[1], QTY_BOX[2], QTY_BOX[3], C_CELL, C_CELL_EDGE);
            textCentered(String.valueOf(quantity), (QTY_BOX[0] + QTY_BOX[2]) / 2.0F, QTY_BOX[1] + 15, 15, C_TEXT, 0.0F, true, 50);
            drawSmallButton(BTN_PLUS, "+", overPlus);
            drawSmallButton(BTN_X5, "×5", overX5);

            int fill = canBuy ? (overBuy ? 0xFFE2E2E2 : C_ACCENT) : 0xFF252525;
            int edge = canBuy ? fill : C_CELL_EDGE;
            chamferBox(BTN_BUY[0], BTN_BUY[1], BTN_BUY[2], BTN_BUY[3], 10, false, fill, edge, edge, 1.0F);
            String buyLabel = canBuy ? "Купить" : (sel.hasLimitedStock() && stock < quantity ? "Нет остатка" : "Мало руб.");
            textCentered(buyLabel, (BTN_BUY[0] + BTN_BUY[2]) / 2.0F, BTN_BUY[1] + 16, 14.0F,
                    canBuy ? C_ON_ACCENT : C_DIM, 0.3F, true, BTN_BUY[2] - BTN_BUY[0] - 20);
        } else {
            text("Нет товаров в этой категории", LIST_X, 734, 14, C_LABEL, 0.0F, false, 570);
        }
        drawSmallButton(BTN_BACK, "К диалогу", overBack);
    }

    private void drawHoverTooltip(List<FilteredOffer> filtered, InventoryGrid pack, double dmx, double dmy) {
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            TraderOffer offer = filtered.get(hoveredRow).offer;
            ItemSpec spec = ModItemCatalog.get().get(offer.getItemId());
            if (spec != null) {
                drawTooltipLines(itemTooltipLines(spec, offer.getCount(), ItemState.NEW), dmx, dmy);
            }
            return;
        }
        if (overPack) {
            PlacedItem item = pack.itemAt(hoveredPackX, hoveredPackY);
            if (item != null) {
                drawTooltipLines(itemTooltipLines(item.getSpec(), item.getCount(), item.getState()), dmx, dmy);
            }
        }
    }

    private void updateHover(double dx, double dy, List<FilteredOffer> filtered, InventoryGrid pack) {
        TraderProfile profile = ClientNpcState.getProfile();
        int tabCount = profile == null ? 1
                : ru.despitechernobyl.core.npc.TraderCategoryTabs.forOffers(profile.getOffers()).size();
        updateCommonHover(dx, dy, tabCount, filtered.size(), pack);
        overMinus = in(dx, dy, BTN_MINUS);
        overPlus = in(dx, dy, BTN_PLUS);
        overX5 = in(dx, dy, BTN_X5);
        overBuy = in(dx, dy, BTN_BUY);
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
        List<FilteredOffer> filtered = filteredOffers(profile);
        updateHover(toDesignX(mouseX), toDesignY(mouseY), filtered, ClientInventoryState.get().getGrid());

        if (hoveredTab >= 0) {
            ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                    ru.despitechernobyl.core.npc.TraderCategoryTabs.forOffers(profile.getOffers());
            activeCatKey = tabs.keyAt(hoveredTab);
            scrollList.jumpTo(0, maxListScroll(filteredOffers(profile).size()));
            quantity = 1;
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            selectedOfferIndex = filtered.get(hoveredRow).realIndex;
            quantity = 1;
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (overMinus) {
            quantity = Math.max(1, quantity - 1);
            return;
        }
        if (overPlus) {
            quantity = clampQty(profile, quantity + 1);
            return;
        }
        if (overX5) {
            quantity = clampQty(profile, quantity == 1 ? 5 : quantity + 5);
            return;
        }
        if (overBuy && selectedOffer(profile) != null) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.buy(ClientNpcState.getEntityId(), selectedOfferIndex, quantity));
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
                TraderProfile profile = ClientNpcState.getProfile();
                int count = profile == null ? 0 : filteredOffers(profile).size();
                scrollList.by(delta, maxListScroll(count));
            }
        }
    }

    private int clampQty(TraderProfile profile, int q) {
        TraderOffer sel = selectedOffer(profile);
        int max = sel != null && sel.hasLimitedStock() ? Math.max(1, ClientNpcState.remaining(selectedOfferIndex)) : 64;
        return Math.max(1, Math.min(Math.min(64, max), q));
    }

    private List<FilteredOffer> filteredOffers(TraderProfile profile) {
        List<FilteredOffer> out = new ArrayList<>();
        ru.despitechernobyl.core.npc.TraderCategoryTabs.Tabs tabs =
                ru.despitechernobyl.core.npc.TraderCategoryTabs.forOffers(profile.getOffers());
        String cat = tabs.keyAt(tabs.resolveIndex(activeCatKey));
        activeCatKey = cat;
        List<TraderOffer> offers = profile.getOffers();
        for (int i = 0; i < offers.size(); i++) {
            TraderOffer of = offers.get(i);
            if ("all".equals(cat) || cat.equalsIgnoreCase(of.getCategory())) {
                out.add(new FilteredOffer(i, of));
            }
        }
        return out;
    }

    private void ensureValidSelection(List<FilteredOffer> filtered) {
        if (filtered.isEmpty()) {
            selectedOfferIndex = -1;
            return;
        }
        for (FilteredOffer fo : filtered) {
            if (fo.realIndex == selectedOfferIndex) {
                return;
            }
        }
        selectedOfferIndex = filtered.get(0).realIndex;
        quantity = 1;
    }

    private TraderOffer selectedOffer(TraderProfile profile) {
        if (selectedOfferIndex < 0 || selectedOfferIndex >= profile.getOffers().size()) {
            return null;
        }
        return profile.getOffers().get(selectedOfferIndex);
    }
}
