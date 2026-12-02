package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.npc.ArtifactResearch;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.client.inventory.ClientInventoryState;
import ru.despitechernobyl.mc.client.economy.ClientBalanceState;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Экран мгновенного изучения артефактов у НПС-учёного (стиль v2, две панели на холсте 1920×1080):
 * слева артефакты с пояса и из рюкзака, редкость, цена изучения и итоговая эффективность (0..100%);
 * справа живой рюкзак игрока, где неартефактные предметы затемнены.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcResearch extends GuiNpcTwoPanelScreen {

    private static final String[] TAB_KEYS = {"unstudied", "studied", "all"};
    private static final String[] TAB_LABELS = {"Неизученные", "Изученные", "Все"};

    private static final int[] BTN_STUDY = {316, 796, 742, 846};

    private int activeTab = 0;
    private ArtifactResearch.Target selectedTarget;
    private boolean overStudy;

    @Override
    protected boolean isPackItemDimmed(PlacedItem item) {
        return !item.getSpec().isArtifact();
    }

    @Override
    protected boolean isPackItemSelected(PlacedItem item) {
        return selectedTarget != null && !selectedTarget.isEquipped()
                && selectedTarget.getArgA() == item.getX() && selectedTarget.getArgB() == item.getY();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        TraderProfile profile = ClientNpcState.getProfile();
        if (profile == null || !profile.canResearchArtifacts()) {
            mc.displayGuiScreen(null);
            return;
        }

        PlayerInventory inv = ClientInventoryState.get();
        List<ArtifactResearch.Candidate> all = ArtifactResearch.candidates(inv, profile.getResearch());
        List<ArtifactResearch.Candidate> filtered = filterCandidates(all);
        syncSelection(filtered, all);

        scrollList.tick(maxListScroll(filtered.size()));
        InventoryGrid pack = inv.getGrid();
        scrollPack.tick(maxPackScroll(pack));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);
        updateHover(dmx, dmy, filtered, pack);

        GlStateManagerHelper.push(offX, offY, cs);
        drawResearchPanel(all, filtered);
        drawPackPanel(pack);
        drawKeyHintsText("ЛКМ — выбрать артефакт · Колесо — прокрутка · Backspace — к диалогу · Esc — закрыть", 1004, 300);
        drawHoverTooltip(profile, filtered, inv, dmx, dmy);
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }

    private void drawResearchPanel(List<ArtifactResearch.Candidate> all, List<ArtifactResearch.Candidate> filtered) {
        int[] p = PANEL_LEFT;
        chamferBox(p[0], p[1], p[2], p[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        headingV2(p, PAD, "01", ClientNpcState.getTitleName(),
                "Баланс", MoneyBalance.format(ClientBalanceState.getBalance()));

        drawCategoryTabs(TAB_LABELS, activeTab);

        int listViewH = VISIBLE_ROWS_LIST * ROW_H - (ROW_H - CARD_H);
        scissor(LIST_X, LIST_Y, LIST_X + LIST_W, LIST_Y + listViewH);
        int shift = scrollList.pixels(ROW_H);
        long myMoney = ClientBalanceState.getBalance();
        for (int i = 0; i < filtered.size(); i++) {
            int y0 = LIST_Y + i * ROW_H - shift;
            if (y0 + CARD_H < LIST_Y || y0 > LIST_Y + listViewH) {
                continue;
            }
            ArtifactResearch.Candidate c = filtered.get(i);
            boolean selected = isSameTarget(c.getTarget(), selectedTarget);
            boolean hover = hoveredRow == i;
            boolean studied = c.isStudied();

            box(LIST_X, y0, LIST_X + LIST_W, y0 + CARD_H,
                    selected ? 0xFF282828 : (hover ? 0xFF232323 : C_CARD),
                    selected ? C_ACCENT : C_CARD_EDGE);
            if (selected) {
                drawRect(LIST_X, y0, LIST_X + 4, y0 + CARD_H, C_ACCENT);
            }

            int iconBox = 50;
            int ix = LIST_X + 10;
            int iy = y0 + (CARD_H - iconBox) / 2;
            drawItemCell(c.getSpec(), ix, iy, iconBox, iconBox);
            drawItem(c.getSpec(), 1, ix, iy, iconBox, iconBox, false, false);

            String title = displayName(c.getSpec());
            textMiddleLeft(title, ix + iconBox + 14, y0 + 23, 14.5F, C_TEXT, 0.0F, true, 290);

            String place = c.isEquipped() ? "На поясе" : "В рюкзаке";
            String sub;
            int subColor;
            if (studied) {
                int eff = Math.round(c.getState().getEfficiency());
                int cond = Math.round(c.getState().getCondition());
                sub = place + "  ·  Изучен  ·  Эфф. " + eff + "%  ·  Прочн. " + cond + "%";
                subColor = C_OK;
            } else {
                sub = place + "  ·  Не изучен  ·  " + rarityLabel(c.getArtifact().getRarity());
                subColor = C_LABEL;
            }
            textMiddleLeft(sub, ix + iconBox + 14, y0 + 46, 11.5F, subColor, 0.2F, false, 315);

            if (studied) {
                textMiddleRight("Изучен", LIST_X + LIST_W - 14, y0 + 24, 13.5F, C_OK, 0.0F, true, 140);
                textMiddleRight(Math.round(c.getState().getEfficiency()) + "% эфф.",
                        LIST_X + LIST_W - 14, y0 + 46, 11.0F, C_LABEL, 0.2F, false, 140);
            } else {
                boolean canAfford = myMoney >= c.getPrice();
                textMiddleRight(MoneyBalance.format(c.getPrice()), LIST_X + LIST_W - 14, y0 + 24, 15.0F,
                        canAfford ? C_ACCENT : C_ERR, 0.0F, true, 160);
                textMiddleRight("изучение", LIST_X + LIST_W - 14, y0 + 46, 10.5F, C_LABEL, 0.2F, false, 120);
            }
        }
        endScissor();
        drawListScrollbar(filtered.size(), listViewH);

        drawRect(LIST_X, 718, 886, 719, 0xFF2E2E2E);
        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text(notice, LIST_X, 762, 13, ClientNpcState.isNoticeError() ? C_ERR : C_OK, 0.0F, false, 570);
        }

        ArtifactResearch.Candidate sel = findSelected(filtered);
        if (sel != null) {
            if (sel.isStudied()) {
                int eff = Math.round(sel.getState().getEfficiency());
                text(displayName(sel.getSpec()) + "  —  эффективность " + eff + "%",
                        LIST_X, 732, 15, C_OK, 0.0F, true, 570);
                chamferBox(BTN_STUDY[0], BTN_STUDY[1], BTN_STUDY[2], BTN_STUDY[3], 10, false,
                        0xFF252525, C_CELL_EDGE, C_CELL_EDGE, 1.0F);
                textCentered("Артефакт уже изучен", (BTN_STUDY[0] + BTN_STUDY[2]) / 2.0F, BTN_STUDY[1] + 16, 14.0F,
                        C_DIM, 0.3F, true, BTN_STUDY[2] - BTN_STUDY[0] - 20);
            } else {
                long price = sel.getPrice();
                boolean canAfford = myMoney >= price;
                text(displayName(sel.getSpec()) + " (" + rarityLabel(sel.getArtifact().getRarity()) + ")  —  "
                                + MoneyBalance.format(price),
                        LIST_X, 732, 15, C_TEXT, 0.0F, true, 570);

                int fill = canAfford ? (overStudy ? 0xFFE2E2E2 : C_ACCENT) : 0xFF252525;
                int edge = canAfford ? fill : C_CELL_EDGE;
                chamferBox(BTN_STUDY[0], BTN_STUDY[1], BTN_STUDY[2], BTN_STUDY[3], 10, false, fill, edge, edge, 1.0F);
                String btnLabel = canAfford ? "Изучить мгновенно" : "Недостаточно средств";
                textCentered(btnLabel, (BTN_STUDY[0] + BTN_STUDY[2]) / 2.0F, BTN_STUDY[1] + 16, 14.0F,
                        canAfford ? C_ON_ACCENT : C_DIM, 0.3F, true, BTN_STUDY[2] - BTN_STUDY[0] - 20);
            }
        } else {
            String emptyText = all.isEmpty()
                    ? "У вас нет артефактов для изучения"
                    : "В этой вкладке нет артефактов";
            text(emptyText, LIST_X, 734, 14, C_LABEL, 0.0F, false, 570);
        }
        drawSmallButton(BTN_BACK, "К диалогу", overBack);
    }

    private void drawHoverTooltip(TraderProfile profile, List<ArtifactResearch.Candidate> filtered,
                                  PlayerInventory inv, double dmx, double dmy) {
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            ArtifactResearch.Candidate c = filtered.get(hoveredRow);
            List<String> lines = new ArrayList<>(itemTooltipLines(c.getSpec(), 1, c.getState()));
            if (!c.isStudied()) {
                lines.add("Цена изучения: " + MoneyBalance.format(c.getPrice()));
            }
            drawTooltipLines(lines, dmx, dmy);
            return;
        }
        if (overPack) {
            PlacedItem item = inv.getGrid().itemAt(hoveredPackX, hoveredPackY);
            if (item != null) {
                List<String> lines = new ArrayList<>(itemTooltipLines(item.getSpec(), item.getCount(), item.getState()));
                if (item.getSpec().isArtifact() && !item.getState().isStudied()) {
                    ru.despitechernobyl.core.artifact.ArtifactSpec art =
                            ru.despitechernobyl.core.artifact.ArtifactCatalog.current().get(item.getSpec().getId());
                    if (art != null) {
                        lines.add("Цена изучения: " + MoneyBalance.format(profile.getResearch().priceFor(art)));
                    }
                }
                drawTooltipLines(lines, dmx, dmy);
            }
        }
    }

    private void updateHover(double dx, double dy, List<ArtifactResearch.Candidate> filtered, InventoryGrid pack) {
        updateCommonHover(dx, dy, TAB_KEYS.length, filtered.size(), pack);
        overStudy = in(dx, dy, BTN_STUDY);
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
        List<ArtifactResearch.Candidate> all = ArtifactResearch.candidates(inv, profile.getResearch());
        List<ArtifactResearch.Candidate> filtered = filterCandidates(all);
        updateHover(toDesignX(mouseX), toDesignY(mouseY), filtered, inv.getGrid());

        if (hoveredTab >= 0) {
            activeTab = hoveredTab;
            List<ArtifactResearch.Candidate> next = filterCandidates(all);
            scrollList.jumpTo(0, maxListScroll(next.size()));
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < filtered.size()) {
            selectedTarget = filtered.get(hoveredRow).getTarget();
            UiSounds.play(ModSounds.ITEM_MOVE);
            return;
        }
        if (overPack) {
            PlacedItem clicked = inv.getGrid().itemAt(hoveredPackX, hoveredPackY);
            if (clicked != null && clicked.getSpec().isArtifact()) {
                selectedTarget = ArtifactResearch.Target.grid(clicked.getX(), clicked.getY());
                activeTab = clicked.getState().isStudied() ? 1 : 0;
                ensureSelectedVisible(filterCandidates(all));
                UiSounds.play(ModSounds.ITEM_MOVE);
            }
            return;
        }
        ArtifactResearch.Candidate sel = findSelected(filtered);
        if (overStudy && sel != null && !sel.isStudied() && ClientBalanceState.getBalance() >= sel.getPrice()) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            ArtifactResearch.Target t = sel.getTarget();
            PacketNpcAction pkt = t.isEquipped()
                    ? PacketNpcAction.researchEquipped(ClientNpcState.getEntityId(), t.getArgA(), sel.getSpec().getId())
                    : PacketNpcAction.researchGrid(ClientNpcState.getEntityId(), t.getArgA(), t.getArgB(), sel.getSpec().getId());
            ModNetwork.CHANNEL.sendToServer(pkt);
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
                int count = profile == null ? 0
                        : filterCandidates(ArtifactResearch.candidates(ClientInventoryState.get(), profile.getResearch())).size();
                scrollList.by(delta, maxListScroll(count));
            }
        }
    }

    private List<ArtifactResearch.Candidate> filterCandidates(List<ArtifactResearch.Candidate> all) {
        String key = TAB_KEYS[activeTab];
        List<ArtifactResearch.Candidate> out = new ArrayList<>();
        for (ArtifactResearch.Candidate c : all) {
            if ("all".equals(key)
                    || ("unstudied".equals(key) && !c.isStudied())
                    || ("studied".equals(key) && c.isStudied())) {
                out.add(c);
            }
        }
        return out;
    }

    private void syncSelection(List<ArtifactResearch.Candidate> filtered, List<ArtifactResearch.Candidate> all) {
        if (filtered.isEmpty()) {
            if (activeTab == 0 && !all.isEmpty() && selectedTarget != null) {
                for (ArtifactResearch.Candidate c : all) {
                    if (isSameTarget(c.getTarget(), selectedTarget) && c.isStudied()) {
                        activeTab = 2; // после мгновенного изучения переключился в "Изученные"/"Все", чтобы сразу видеть результат
                        return;
                    }
                }
            }
            selectedTarget = null;
            return;
        }
        if (findSelected(filtered) == null) {
            selectedTarget = filtered.get(0).getTarget();
        }
    }

    private void ensureSelectedVisible(List<ArtifactResearch.Candidate> filtered) {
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

    private ArtifactResearch.Candidate findSelected(List<ArtifactResearch.Candidate> filtered) {
        if (selectedTarget == null) {
            return null;
        }
        for (ArtifactResearch.Candidate c : filtered) {
            if (isSameTarget(c.getTarget(), selectedTarget)) {
                return c;
            }
        }
        return null;
    }

    private static boolean isSameTarget(ArtifactResearch.Target a, ArtifactResearch.Target b) {
        return a != null && b != null
                && a.isEquipped() == b.isEquipped()
                && a.getArgA() == b.getArgA()
                && a.getArgB() == b.getArgB();
    }

    private static String rarityLabel(Rarity r) {
        if (r == null) {
            return "Обычный";
        }
        switch (r) {
            case UNCOMMON:
                return "Необычный";
            case RARE:
                return "Редкий";
            case EPIC:
                return "Эпический";
            case COMMON:
            default:
                return "Обычный";
        }
    }

    private static final class GlStateManagerHelper {
        private static void push(double ox, double oy, double scale) {
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(ox, oy, 0.0);
            net.minecraft.client.renderer.GlStateManager.scale(scale, scale, 1.0);
        }
    }
}
