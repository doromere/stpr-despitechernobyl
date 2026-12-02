package ru.despitechernobyl.mc.client.npc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.economy.MoneyBalance;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.npc.BuybackOffer;
import ru.despitechernobyl.core.npc.MedicServiceSpec;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.RepairServiceSpec;
import ru.despitechernobyl.core.npc.ResearchServiceSpec;
import ru.despitechernobyl.core.npc.TraderOffer;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.mc.client.ui.GuiCanvasScreen;
import ru.despitechernobyl.mc.client.ui.SmoothScroll;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketNpcAction;

/**
 * Внутриигровой админ-редактор профиля торговца/медика для операторов (/dc npc edit).
 * Позволяет выбрать шаблон из traders.json или прямо в игре изменить имя, приветствие,
 * лечение медика, товары и их цены/остатки.
 */
@SideOnly(Side.CLIENT)
public class GuiNpcTraderAdmin extends GuiCanvasScreen {

    private static final int[] PANEL = {180, 120, 1740, 960};

    private static final String[] CATEGORIES = {"meds", "food", "gear", "misc"};
    private static final String[] BUYBACK_CATEGORIES = {"junk", "artifact", "mutant", "misc"};
    private static final int[] RESTOCK_CHOICES = {0, 15, 30, 60};

    private static final int[] BTN_TPL_PREV = {220, 232, 260, 268};
    private static final int[] BTN_TPL_NEXT = {470, 232, 510, 268};
    private static final int[] BTN_TPL_APPLY = {518, 232, 626, 268};

    private static final int[] FLD_NAME = {220, 302, 626, 338};
    private static final int[] FLD_ROLE = {220, 372, 626, 408};
    private static final int[] FLD_GREETING = {220, 442, 626, 524};

    private static final int[] BTN_MED_TOGGLE = {220, 558, 420, 594};
    private static final int[] BTN_MED_M100 = {430, 558, 480, 594};
    private static final int[] BTN_MED_M10 = {486, 558, 528, 594};
    private static final int[] BTN_MED_P10 = {534, 558, 576, 594};
    private static final int[] BTN_MED_P100 = {582, 558, 626, 594};

    private static final int[] BTN_RESTOCK_MIN = {220, 624, 415, 660};
    private static final int[] BTN_RESTOCK_EM = {425, 624, 626, 660};
    private static final int[] BTN_RESTOCK_NOW = {220, 672, 626, 708};
    private static final int[] BTN_ROLE_MODE = {220, 740, 626, 776};

    private static final int[] FLD_REP_PRICE = {220, 804, 388, 840};
    private static final int[] BTN_REP_M10 = {394, 804, 446, 840};
    private static final int[] BTN_REP_M1 = {452, 804, 502, 840};
    private static final int[] BTN_REP_P1 = {508, 804, 558, 840};
    private static final int[] BTN_REP_P10 = {564, 804, 626, 840};

    private static final int OFFER_X = 656;
    private static final int OFFER_W = 520;
    private static final int OFFER_Y = 232;
    private static final int OFFER_ROW = 54;
    private static final int OFFER_VISIBLE = 9;

    private static final int[] BTN_PRICE_M500 = {656, 738, 720, 774};
    private static final int[] BTN_PRICE_M50 = {726, 738, 786, 774};
    private static final int[] BTN_PRICE_P50 = {792, 738, 852, 774};
    private static final int[] BTN_PRICE_P500 = {858, 738, 922, 774};
    private static final int[] BTN_CNT_M = {940, 738, 980, 774};
    private static final int[] BTN_CNT_P = {986, 738, 1026, 774};
    private static final int[] BTN_CAT = {1036, 738, 1176, 774};

    private static final int[] BTN_BUY_M500 = {656, 738, 720, 774};
    private static final int[] BTN_BUY_M50 = {726, 738, 782, 774};
    private static final int[] BTN_BUY_M10 = {788, 738, 840, 774};
    private static final int[] BTN_BUY_P10 = {846, 738, 898, 774};
    private static final int[] BTN_BUY_P50 = {904, 738, 960, 774};
    private static final int[] BTN_BUY_P500 = {966, 738, 1030, 774};

    private static final int[] BTN_STK_INF = {656, 782, 766, 818};
    private static final int[] BTN_STK_M1 = {772, 782, 822, 818};
    private static final int[] BTN_STK_P1 = {828, 782, 878, 818};
    private static final int[] BTN_STK_P5 = {884, 782, 938, 818};
    private static final int[] BTN_DEL_OFFER = {1036, 782, 1176, 818};

    private static final int CAT_X = 1206;
    private static final int CAT_W = 494;
    private static final int[] FLD_SEARCH = {1206, 232, 1700, 268};
    private static final int CAT_Y = 280;
    private static final int CAT_ROW = 48;
    private static final int CAT_VISIBLE = 10;
    private static final int[] BTN_ADD_ITEM = {1206, 782, 1700, 818};

    private static final int[] BTN_SAVE = {220, 886, 540, 934};
    private static final int[] BTN_DIALOG = {556, 886, 760, 934};
    private static final int[] BTN_TRADE = {776, 886, 1010, 934};
    private static final int[] BTN_REPAIR = {1026, 886, 1260, 934};
    private static final int[] BTN_DIALOG_PICK = {1276, 886, 1528, 934};
    private static final int[] BTN_OPEN_SCHEME = {1538, 886, 1700, 934};

    private final SmoothScroll offerScroll = new SmoothScroll();
    private final SmoothScroll catalogScroll = new SmoothScroll();

    private int tplIndex = 0;
    private int focusedField = -1; // 0 name, 1 role, 2 greeting, 3 search
    private String editId = "custom";
    private NpcRole editRoleMode = NpcRole.TRADER;
    private String editName = "Торговец";
    private String editRole = "Торговец";
    private String editGreeting = "Заходи, не стой на пороге.";
    private String editDialogId = "";
    private int editRestockMinutes = 30;
    private boolean editRestockOnEmission = true;
    private boolean editMedicEnabled = false;
    private long editMedicPrice = 350L;
    private long editRepairPrice = RepairServiceSpec.DEFAULT_PRICE_PER_PERCENT;
    private double editResearchMult = 1.0;
    private final List<MutableOffer> offers = new ArrayList<>();
    private final List<MutableBuyback> buybackOffers = new ArrayList<>();
    private int selectedOffer = 0;
    private int selectedBuyback = 0;

    private String searchQuery = "";
    private int selectedCatalogIndex = 0;
    private boolean dirty = false;

    private static final class MutableOffer {
        String itemId;
        int count;
        long price;
        int maxStock;
        String category;

        MutableOffer(TraderOffer of) {
            this.itemId = of.getItemId();
            this.count = of.getCount();
            this.price = of.getBasePrice();
            this.maxStock = of.getMaxStock();
            this.category = of.getCategory();
        }
    }

    private static final class MutableBuyback {
        String itemId;
        long price;
        String category;

        MutableBuyback(BuybackOffer bf) {
            this.itemId = bf.getItemId();
            this.price = bf.getUnitPrice();
            this.category = bf.getCategory();
        }
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        loadFromClientState();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    public void onProfileUpdated() {
        loadFromClientState();
    }

    private void loadFromClientState() {
        TraderProfile p = ClientNpcState.getProfile();
        if (p == null) {
            return;
        }
        editId = p.getId();
        editRoleMode = p.getRole();
        editName = p.getDisplayName();
        editRole = p.getRoleLabel();
        editGreeting = p.getGreeting();
        editDialogId = p.getDialogId();
        editRestockMinutes = p.getRestockMinutes();
        editRestockOnEmission = p.isRestockOnEmission();
        editMedicEnabled = p.getMedic().isEnabled();
        editMedicPrice = p.getMedic().getPrice();
        editRepairPrice = p.getRepair().getPricePerPercent();
        editResearchMult = p.getResearch().getPriceMultiplier();
        offers.clear();
        for (TraderOffer of : p.getOffers()) {
            offers.add(new MutableOffer(of));
        }
        buybackOffers.clear();
        for (BuybackOffer bf : p.getBuybackOffers()) {
            buybackOffers.add(new MutableBuyback(bf));
        }
        selectedOffer = offers.isEmpty() ? -1 : 0;
        selectedBuyback = buybackOffers.isEmpty() ? -1 : 0;
        List<String> tpls = ClientNpcState.getAvailableProfiles();
        for (int i = 0; i < tpls.size(); i++) {
            if (tpls.get(i).equals(editId)) {
                tplIndex = i;
                break;
            }
        }
        dirty = false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateCanvas();
        drawRect(0, 0, width, height, C_BG);

        List<ItemSpec> catalogItems = filteredCatalog();
        int middleCount = editRoleMode == NpcRole.BUYER ? buybackOffers.size() : offers.size();
        offerScroll.tick(Math.max(0, middleCount - OFFER_VISIBLE));
        catalogScroll.tick(Math.max(0, catalogItems.size() - CAT_VISIBLE));

        double dmx = toDesignX(mouseX);
        double dmy = toDesignY(mouseY);

        GlStateManager.pushMatrix();
        GlStateManager.translate(offX, offY, 0.0);
        GlStateManager.scale(cs, cs, 1.0);

        chamferBox(PANEL[0], PANEL[1], PANEL[2], PANEL[3], 22, true, C_PANEL, C_PANEL_EDGE, C_ACCENT, 2.0F);
        // Чистый заголовок без номера "01" и без нижней линии
        text("Настройка NPC: " + editName, 220, 148, 19, C_TEXT, 0.0F, true, 960);
        String status = dirty ? "Есть несохранённые изменения" : ("Шаблон: " + editId);
        textRight(status, 1700, 152, 13, dirty ? 0xFFE5645A : C_LABEL, 0.2F, false);

        drawLeftColumn(dmx, dmy);
        drawOffersColumn(dmx, dmy);
        if (editRoleMode != NpcRole.SCIENTIST && editRoleMode != NpcRole.QUEST_GIVER) {
            drawCatalogColumn(catalogItems, dmx, dmy);
        }

        String notice = ClientNpcState.getNotice();
        if (!notice.isEmpty()) {
            text(notice, 220, 848, 13.5F, ClientNpcState.isNoticeError() ? 0xFFE5645A : 0xFF7FB77E, 0.0F, false, 950);
        }

        boolean hoverSave = in(dmx, dmy, BTN_SAVE);
        chamferBox(BTN_SAVE[0], BTN_SAVE[1], BTN_SAVE[2], BTN_SAVE[3], 10, false,
                hoverSave ? 0xFFE2E2E2 : C_ACCENT, C_ACCENT, C_ACCENT, 1.0F);
        textCentered("Сохранить в мир", (BTN_SAVE[0] + BTN_SAVE[2]) / 2.0F, BTN_SAVE[1] + 15, 14.5F, C_ON_ACCENT, 0.3F, true, 290);
        drawSmallButton(BTN_DIALOG, "К диалогу", in(dmx, dmy, BTN_DIALOG));
        if (editRoleMode != NpcRole.QUEST_GIVER) {
            String actionBtnLabel = editRoleMode == NpcRole.BUYER ? "Открыть скупку"
                    : (editRoleMode == NpcRole.SCIENTIST ? "Открыть изучение" : "Открыть торговлю");
            drawSmallButton(BTN_TRADE, actionBtnLabel, in(dmx, dmy, BTN_TRADE));
        }
        if (editRoleMode == NpcRole.TECHNICIAN) {
            drawSmallButton(BTN_REPAIR, "Открыть ремонт", in(dmx, dmy, BTN_REPAIR));
        }
        String dlgLabel = editDialogId.isEmpty() ? "Диалог: нет" : ("Диалог: " + editDialogId);
        drawSmallButton(BTN_DIALOG_PICK, dlgLabel, in(dmx, dmy, BTN_DIALOG_PICK));
        drawSmallButton(BTN_OPEN_SCHEME, "Схема", in(dmx, dmy, BTN_OPEN_SCHEME));

        GlStateManager.popMatrix();
    }

    private void drawLeftColumn(double dmx, double dmy) {
        List<String> tpls = ClientNpcState.getAvailableProfiles();
        String tplName = tpls.isEmpty() ? "-" : tpls.get(Math.max(0, Math.min(tplIndex, tpls.size() - 1)));
        text("Шаблон из traders.json", 220, 206, 12, C_LABEL, 0.2F, false, 406);
        drawSmallButton(BTN_TPL_PREV, "<", in(dmx, dmy, BTN_TPL_PREV));
        box(266, 232, 464, 268, C_CELL, C_CELL_EDGE);
        scissor(270, 234, 460, 266);
        textCentered(tplName, 365, 242, 12.5F, C_TEXT, 0.0F, false, 184);
        endScissor();
        drawSmallButton(BTN_TPL_NEXT, ">", in(dmx, dmy, BTN_TPL_NEXT));
        drawSmallButton(BTN_TPL_APPLY, "Применить", in(dmx, dmy, BTN_TPL_APPLY));

        drawSingleLineField(FLD_NAME, "Имя NPC", editName, focusedField == 0);
        drawSingleLineField(FLD_ROLE, "Роль / подпись", editRole, focusedField == 1);
        drawMultiLineField(FLD_GREETING, "Приветствие в диалоге", editGreeting, focusedField == 2);

        text("Услуга медика в диалоге", 220, 538, 12, C_LABEL, 0.2F, false, 400);
        drawSmallButton(BTN_MED_TOGGLE,
                editMedicEnabled ? ("Медик: ВКЛ (" + MoneyBalance.format(editMedicPrice) + ")") : "Медик: ВЫКЛ",
                in(dmx, dmy, BTN_MED_TOGGLE));
        drawSmallButton(BTN_MED_M100, "-100", in(dmx, dmy, BTN_MED_M100));
        drawSmallButton(BTN_MED_M10, "-10", in(dmx, dmy, BTN_MED_M10));
        drawSmallButton(BTN_MED_P10, "+10", in(dmx, dmy, BTN_MED_P10));
        drawSmallButton(BTN_MED_P100, "+100", in(dmx, dmy, BTN_MED_P100));

        if (editRoleMode == NpcRole.BUYER) {
            text("Правила скупки", 220, 604, 12, C_LABEL, 0.2F, false, 400);
            box(220, 624, 626, 708, C_CELL, C_CELL_EDGE);
            text("Скупщик только покупает вещи из списка.", 232, 640, 12.5F, C_TEXT, 0.0F, false, 384);
            text("Лимита бюджета и штук нет. Износ не режет цену.", 232, 666, 11.5F, C_LABEL, 0.0F, false, 384);
        } else if (editRoleMode == NpcRole.SCIENTIST) {
            text("Правила изучения", 220, 604, 12, C_LABEL, 0.2F, false, 400);
            box(220, 624, 626, 708, C_CELL, C_CELL_EDGE);
            text("Учёный мгновенно изучает артефакты за деньги.", 232, 640, 12.5F, C_TEXT, 0.0F, false, 384);
            text("Магазина нет. Изученный артефакт становится личным.", 232, 666, 11.5F, C_LABEL, 0.0F, false, 384);
        } else if (editRoleMode == NpcRole.QUEST_GIVER) {
            text("Роль без магазина", 220, 604, 12, C_LABEL, 0.2F, false, 400);
            box(220, 624, 626, 708, C_CELL, C_CELL_EDGE);
            text("Сталкер/квестодатель общается и выдаёт квесты.", 232, 640, 12.5F, C_TEXT, 0.0F, false, 384);
            text("Выберите диалог кнопкой справа внизу.", 232, 666, 11.5F, C_LABEL, 0.0F, false, 384);
        } else {
            text("Обновление остатков", 220, 604, 12, C_LABEL, 0.2F, false, 400);
            drawSmallButton(BTN_RESTOCK_MIN, "Таймер: " + (editRestockMinutes == 0 ? "нет" : (editRestockMinutes + " мин")),
                    in(dmx, dmy, BTN_RESTOCK_MIN));
            drawSmallButton(BTN_RESTOCK_EM, "После выброса: " + (editRestockOnEmission ? "ДА" : "НЕТ"),
                    in(dmx, dmy, BTN_RESTOCK_EM));
            drawSmallButton(BTN_RESTOCK_NOW, "Обновить остатки сейчас", in(dmx, dmy, BTN_RESTOCK_NOW));
        }

        text("Категория NPC (строго раздельно)", 220, 720, 12, C_LABEL, 0.2F, false, 400);
        String roleText;
        if (editRoleMode == NpcRole.BUYER) {
            roleText = "Тип: Скупщик (покупает у игрока)";
        } else if (editRoleMode == NpcRole.TECHNICIAN) {
            roleText = "Тип: Техник (чинит + продаёт)";
        } else if (editRoleMode == NpcRole.SCIENTIST) {
            roleText = "Тип: Учёный (изучает артефакты)";
        } else if (editRoleMode == NpcRole.QUEST_GIVER) {
            roleText = "Тип: Сталкер (квесты и диалоги)";
        } else {
            roleText = "Тип: Торговец (продаёт игроку)";
        }
        drawSmallButton(BTN_ROLE_MODE, roleText, in(dmx, dmy, BTN_ROLE_MODE));

        if (editRoleMode == NpcRole.TECHNICIAN) {
            text("Ремонт за деньги (база за 1%)", 220, 784, 12, C_LABEL, 0.2F, false, 406);
            box(FLD_REP_PRICE[0], FLD_REP_PRICE[1], FLD_REP_PRICE[2], FLD_REP_PRICE[3], C_CELL, C_CELL_EDGE);
            textCentered(editRepairPrice + " руб./%", (FLD_REP_PRICE[0] + FLD_REP_PRICE[2]) / 2.0F,
                    FLD_REP_PRICE[1] + 10, 12.5F, C_ACCENT, 0.0F, true, 156);
            drawSmallButton(BTN_REP_M10, "-10", in(dmx, dmy, BTN_REP_M10));
            drawSmallButton(BTN_REP_M1, "-1", in(dmx, dmy, BTN_REP_M1));
            drawSmallButton(BTN_REP_P1, "+1", in(dmx, dmy, BTN_REP_P1));
            drawSmallButton(BTN_REP_P10, "+10", in(dmx, dmy, BTN_REP_P10));
        } else if (editRoleMode == NpcRole.SCIENTIST) {
            text("Множитель цены изучения", 220, 784, 12, C_LABEL, 0.2F, false, 406);
            box(FLD_REP_PRICE[0], FLD_REP_PRICE[1], FLD_REP_PRICE[2], FLD_REP_PRICE[3], C_CELL, C_CELL_EDGE);
            textCentered(String.format(Locale.US, "×%.1f", editResearchMult),
                    (FLD_REP_PRICE[0] + FLD_REP_PRICE[2]) / 2.0F,
                    FLD_REP_PRICE[1] + 10, 12.5F, C_ACCENT, 0.0F, true, 156);
            drawSmallButton(BTN_REP_M10, "-0.5", in(dmx, dmy, BTN_REP_M10));
            drawSmallButton(BTN_REP_M1, "-0.1", in(dmx, dmy, BTN_REP_M1));
            drawSmallButton(BTN_REP_P1, "+0.1", in(dmx, dmy, BTN_REP_P1));
            drawSmallButton(BTN_REP_P10, "+0.5", in(dmx, dmy, BTN_REP_P10));
        }
    }

    private void drawSingleLineField(int[] r, String label, String value, boolean focused) {
        text(label, r[0], r[1] - 18, 12, C_LABEL, 0.2F, false, r[2] - r[0]);
        box(r[0], r[1], r[2], r[3], 0xFF141414, focused ? C_ACCENT : C_CELL_EDGE);
        String shown = value + (focused && (System.currentTimeMillis() / 500L) % 2L == 0L ? "|" : "");
        int padX = 10;
        int avail = r[2] - r[0] - padX * 2;
        scissor(r[0] + 4, r[1] + 2, r[2] - 4, r[3] - 2);
        float w = textWidth(shown, 13, 0.0F, false);
        float drawX = w > avail ? r[2] - padX - w : r[0] + padX;
        text(shown, drawX, r[1] + 10, 13, C_TEXT, 0.0F, false, 0.0F);
        endScissor();
    }

    private void drawMultiLineField(int[] r, String label, String value, boolean focused) {
        text(label, r[0], r[1] - 18, 12, C_LABEL, 0.2F, false, r[2] - r[0]);
        box(r[0], r[1], r[2], r[3], 0xFF141414, focused ? C_ACCENT : C_CELL_EDGE);
        String shown = value + (focused && (System.currentTimeMillis() / 500L) % 2L == 0L ? "|" : "");
        int padX = 10;
        int padY = 8;
        int lineH = 17;
        float maxW = r[2] - r[0] - padX * 2;
        List<String> wrapped = wrapChars(shown, maxW, 13);
        int maxLines = Math.max(1, (r[3] - r[1] - padY * 2) / lineH);
        int start = Math.max(0, wrapped.size() - maxLines);
        scissor(r[0] + 4, r[1] + 4, r[2] - 4, r[3] - 4);
        for (int i = start; i < wrapped.size(); i++) {
            text(wrapped.get(i), r[0] + padX, r[1] + padY + (i - start) * lineH, 13, C_TEXT, 0.0F, false, 0.0F);
        }
        endScissor();
    }

    private List<String> wrapChars(String raw, float maxWidth, float size) {
        List<String> out = new ArrayList<>();
        String text = raw == null ? "" : raw;
        for (String paragraph : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ", -1)) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && textWidth(candidate, size, 0.0F, false) > maxWidth) {
                    out.add(line.toString());
                    line.setLength(0);
                    appendBreakingWord(out, line, word, maxWidth, size);
                } else if (line.length() == 0 && textWidth(word, size, 0.0F, false) > maxWidth) {
                    appendBreakingWord(out, line, word, maxWidth, size);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    private void appendBreakingWord(List<String> out, StringBuilder line, String word, float maxWidth, float size) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            String candidate = line.toString() + c;
            if (line.length() > 0 && textWidth(candidate, size, 0.0F, false) > maxWidth) {
                out.add(line.toString());
                line.setLength(0);
            }
            line.append(c);
        }
    }

    private void drawOffersColumn(double dmx, double dmy) {
        if (editRoleMode == NpcRole.BUYER) {
            drawBuybackColumn(dmx, dmy);
            return;
        }
        if (editRoleMode == NpcRole.SCIENTIST) {
            drawResearchColumn();
            return;
        }
        if (editRoleMode == NpcRole.QUEST_GIVER) {
            drawQuestGiverColumn();
            return;
        }
        String offersHeading = (editRoleMode == NpcRole.TECHNICIAN ? "Товары техника (" : "Товары торговца (") + offers.size() + ")";
        text(offersHeading, OFFER_X, 206, 12, C_LABEL, 0.2F, false, OFFER_W);
        int viewH = OFFER_VISIBLE * OFFER_ROW - 6;
        scissor(OFFER_X, OFFER_Y, OFFER_X + OFFER_W, OFFER_Y + viewH);
        int shift = offerScroll.pixels(OFFER_ROW);
        for (int i = 0; i < offers.size(); i++) {
            int y0 = OFFER_Y + i * OFFER_ROW - shift;
            if (y0 + 48 < OFFER_Y || y0 > OFFER_Y + viewH) {
                continue;
            }
            MutableOffer of = offers.get(i);
            boolean sel = i == selectedOffer;
            box(OFFER_X, y0, OFFER_X + OFFER_W, y0 + 48, sel ? 0xFF282828 : C_CARD, sel ? C_ACCENT : C_CARD_EDGE);
            ItemSpec spec = ModItemCatalog.get().get(of.itemId);
            String title = displayName(spec) + " ×" + of.count;
            textMiddleLeft(title, OFFER_X + 12, y0 + 16, 13, C_TEXT, 0.0F, sel, 300);
            String sub = of.category + " · остаток: " + (of.maxStock < 0 ? "безлимит" : of.maxStock);
            textMiddleLeft(sub, OFFER_X + 12, y0 + 35, 11, C_LABEL, 0.0F, false, 300);
            textMiddleRight(MoneyBalance.format(of.price), OFFER_X + OFFER_W - 12, y0 + 24, 13.5F, C_ACCENT, 0.0F, true, 160);
        }
        endScissor();

        if (selectedOffer >= 0 && selectedOffer < offers.size()) {
            MutableOffer cur = offers.get(selectedOffer);
            drawSmallButton(BTN_PRICE_M500, "-500", in(dmx, dmy, BTN_PRICE_M500));
            drawSmallButton(BTN_PRICE_M50, "-50", in(dmx, dmy, BTN_PRICE_M50));
            drawSmallButton(BTN_PRICE_P50, "+50", in(dmx, dmy, BTN_PRICE_P50));
            drawSmallButton(BTN_PRICE_P500, "+500", in(dmx, dmy, BTN_PRICE_P500));
            drawSmallButton(BTN_CNT_M, "-", in(dmx, dmy, BTN_CNT_M));
            drawSmallButton(BTN_CNT_P, "+", in(dmx, dmy, BTN_CNT_P));
            drawSmallButton(BTN_CAT, "Кат: " + cur.category, in(dmx, dmy, BTN_CAT));

            drawSmallButton(BTN_STK_INF, cur.maxStock < 0 ? "Безлимит: ВКЛ" : "Безлимит", in(dmx, dmy, BTN_STK_INF));
            drawSmallButton(BTN_STK_M1, "-1", in(dmx, dmy, BTN_STK_M1));
            drawSmallButton(BTN_STK_P1, "+1", in(dmx, dmy, BTN_STK_P1));
            drawSmallButton(BTN_STK_P5, "+5", in(dmx, dmy, BTN_STK_P5));
            drawSmallButton(BTN_DEL_OFFER, "Удалить", in(dmx, dmy, BTN_DEL_OFFER));
        }
    }

    private void drawResearchColumn() {
        text("Тарифы изучения по редкости", OFFER_X, 206, 12, C_LABEL, 0.2F, false, OFFER_W);
        TraderProfile base = ClientNpcState.getProfile();
        ResearchServiceSpec spec = (base != null ? base.getResearch() : ResearchServiceSpec.DEFAULT)
                .withPriceMultiplier(editResearchMult);
        Rarity[] order = {
                Rarity.COMMON,
                Rarity.UNCOMMON,
                Rarity.RARE,
                Rarity.EPIC
        };
        String[] names = {"Обычный", "Необычный", "Редкий", "Эпический"};
        for (int i = 0; i < order.length; i++) {
            int y0 = OFFER_Y + i * 62;
            box(OFFER_X, y0, OFFER_X + OFFER_W, y0 + 52, C_CARD, C_CARD_EDGE);
            long price = Math.max(0L, Math.round(spec.basePrice(order[i]) * spec.getPriceMultiplier()));
            textMiddleLeft(names[i], OFFER_X + 16, y0 + 26, 14.0F, C_TEXT, 0.0F, true, 260);
            textMiddleRight(MoneyBalance.format(price), OFFER_X + OFFER_W - 16, y0 + 26, 15.0F, C_ACCENT, 0.0F, true, 200);
        }
        box(OFFER_X, OFFER_Y + 260, OFFER_X + OFFER_W, OFFER_Y + 344, C_CELL, C_CELL_EDGE);
        text("При изучении выпадает случайная", OFFER_X + 16, OFFER_Y + 278, 12.5F, C_TEXT, 0.0F, false, OFFER_W - 32);
        text("эффективность от 0% до 100%.", OFFER_X + 16, OFFER_Y + 302, 12.5F, C_LABEL, 0.0F, false, OFFER_W - 32);
    }

    private void drawQuestGiverColumn() {
        text("Настройка диалогов и квестов", OFFER_X, 206, 12, C_LABEL, 0.2F, false, OFFER_W);
        box(OFFER_X, OFFER_Y, OFFER_X + OFFER_W, OFFER_Y + 180, C_CARD, C_CARD_EDGE);
        String cur = editDialogId.isEmpty() ? "нет (только приветствие)" : editDialogId;
        text("Привязанное дерево диалога:", OFFER_X + 16, OFFER_Y + 20, 12.5F, C_LABEL, 0.0F, false, OFFER_W - 32);
        text(cur, OFFER_X + 16, OFFER_Y + 46, 16.0F, C_ACCENT, 0.0F, true, OFFER_W - 32);
        text("Квесты и реплики настраиваются в quests.json.", OFFER_X + 16, OFFER_Y + 90, 12.5F, C_TEXT, 0.0F, false, OFFER_W - 32);
        text("Нажмите кнопку Диалог внизу справа для смены.", OFFER_X + 16, OFFER_Y + 116, 12.0F, C_LABEL, 0.0F, false, OFFER_W - 32);
        text("Команды: /dc quest list · /dc quest reload", OFFER_X + 16, OFFER_Y + 142, 12.0F, C_DIM, 0.0F, false, OFFER_W - 32);
    }

    private void drawBuybackColumn(double dmx, double dmy) {
        text("Список скупки (" + buybackOffers.size() + ")", OFFER_X, 206, 12, C_LABEL, 0.2F, false, OFFER_W);
        int viewH = OFFER_VISIBLE * OFFER_ROW - 6;
        scissor(OFFER_X, OFFER_Y, OFFER_X + OFFER_W, OFFER_Y + viewH);
        int shift = offerScroll.pixels(OFFER_ROW);
        for (int i = 0; i < buybackOffers.size(); i++) {
            int y0 = OFFER_Y + i * OFFER_ROW - shift;
            if (y0 + 48 < OFFER_Y || y0 > OFFER_Y + viewH) {
                continue;
            }
            MutableBuyback bf = buybackOffers.get(i);
            boolean sel = i == selectedBuyback;
            box(OFFER_X, y0, OFFER_X + OFFER_W, y0 + 48, sel ? 0xFF282828 : C_CARD, sel ? C_ACCENT : C_CARD_EDGE);
            ItemSpec spec = ModItemCatalog.get().get(bf.itemId);
            textMiddleLeft(displayName(spec), OFFER_X + 12, y0 + 16, 13, C_TEXT, 0.0F, sel, 320);
            String sub = bf.category + " · скупка за 1 шт. (безлимит)";
            textMiddleLeft(sub, OFFER_X + 12, y0 + 35, 11, C_LABEL, 0.0F, false, 320);
            textMiddleRight(MoneyBalance.format(bf.price), OFFER_X + OFFER_W - 12, y0 + 24, 13.5F, C_ACCENT, 0.0F, true, 160);
        }
        endScissor();

        if (selectedBuyback >= 0 && selectedBuyback < buybackOffers.size()) {
            MutableBuyback cur = buybackOffers.get(selectedBuyback);
            drawSmallButton(BTN_BUY_M500, "-500", in(dmx, dmy, BTN_BUY_M500));
            drawSmallButton(BTN_BUY_M50, "-50", in(dmx, dmy, BTN_BUY_M50));
            drawSmallButton(BTN_BUY_M10, "-10", in(dmx, dmy, BTN_BUY_M10));
            drawSmallButton(BTN_BUY_P10, "+10", in(dmx, dmy, BTN_BUY_P10));
            drawSmallButton(BTN_BUY_P50, "+50", in(dmx, dmy, BTN_BUY_P50));
            drawSmallButton(BTN_BUY_P500, "+500", in(dmx, dmy, BTN_BUY_P500));
            drawSmallButton(BTN_CAT, "Кат: " + cur.category, in(dmx, dmy, BTN_CAT));

            text("Цена за 1 шт. Обычный износ цену не снижает.", OFFER_X, 794, 12, C_LABEL, 0.0F, false, 370);
            drawSmallButton(BTN_DEL_OFFER, "Удалить", in(dmx, dmy, BTN_DEL_OFFER));
        }
    }

    private void drawCatalogColumn(List<ItemSpec> items, double dmx, double dmy) {
        drawSingleLineField(FLD_SEARCH, "Добавить предмет (поиск)", searchQuery, focusedField == 3);
        int viewH = CAT_VISIBLE * CAT_ROW - 6;
        scissor(CAT_X, CAT_Y, CAT_X + CAT_W, CAT_Y + viewH);
        int shift = catalogScroll.pixels(CAT_ROW);
        for (int i = 0; i < items.size(); i++) {
            int y0 = CAT_Y + i * CAT_ROW - shift;
            if (y0 + 42 < CAT_Y || y0 > CAT_Y + viewH) {
                continue;
            }
            ItemSpec spec = items.get(i);
            boolean sel = i == selectedCatalogIndex;
            box(CAT_X, y0, CAT_X + CAT_W, y0 + 42, sel ? 0xFF282828 : C_CELL, sel ? C_ACCENT : C_CELL_EDGE);
            drawItem(spec, 1, CAT_X + 6, y0 + 5, 32, 32, false, false);
            textMiddleLeft(displayName(spec), CAT_X + 46, y0 + 15, 12.5F, C_TEXT, 0.0F, sel, 300);
            textMiddleLeft(spec.getId(), CAT_X + 46, y0 + 32, 10.5F, C_DIM, 0.0F, false, 430);
        }
        endScissor();
        String addLabel = editRoleMode == NpcRole.BUYER
                ? "Добавить в список скупки"
                : "Добавить выбранный предмет";
        drawSmallButton(BTN_ADD_ITEM, addLabel, in(dmx, dmy, BTN_ADD_ITEM));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton != 0) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        updateCanvas();
        double dx = toDesignX(mouseX);
        double dy = toDesignY(mouseY);

        focusedField = in(dx, dy, FLD_NAME) ? 0
                : in(dx, dy, FLD_ROLE) ? 1
                : in(dx, dy, FLD_GREETING) ? 2
                : in(dx, dy, FLD_SEARCH) ? 3 : -1;

        List<String> tpls = ClientNpcState.getAvailableProfiles();
        if (!tpls.isEmpty()) {
            if (in(dx, dy, BTN_TPL_PREV)) {
                tplIndex = (tplIndex - 1 + tpls.size()) % tpls.size();
                return;
            }
            if (in(dx, dy, BTN_TPL_NEXT)) {
                tplIndex = (tplIndex + 1) % tpls.size();
                return;
            }
            if (in(dx, dy, BTN_TPL_APPLY)) {
                ModNetwork.CHANNEL.sendToServer(PacketNpcAction.assign(ClientNpcState.getEntityId(), tpls.get(tplIndex)));
                return;
            }
        }

        if (in(dx, dy, BTN_MED_TOGGLE)) {
            editMedicEnabled = !editMedicEnabled;
            dirty = true;
            return;
        }
        if (in(dx, dy, BTN_MED_M100)) { editMedicPrice = Math.max(0L, editMedicPrice - 100L); dirty = true; return; }
        if (in(dx, dy, BTN_MED_M10)) { editMedicPrice = Math.max(0L, editMedicPrice - 10L); dirty = true; return; }
        if (in(dx, dy, BTN_MED_P10)) { editMedicPrice += 10L; dirty = true; return; }
        if (in(dx, dy, BTN_MED_P100)) { editMedicPrice += 100L; dirty = true; return; }

        if (in(dx, dy, BTN_ROLE_MODE)) {
            editRoleMode = editRoleMode.next();
            if (isDefaultRoleText(editName)) {
                editName = editRoleMode.getDefaultLabel();
            }
            if (isDefaultRoleText(editRole)) {
                editRole = editRoleMode.getDefaultLabel();
            }
            dirty = true;
            return;
        }
        if (editRoleMode == NpcRole.TECHNICIAN) {
            if (in(dx, dy, BTN_REP_M10)) { editRepairPrice = Math.max(1L, editRepairPrice - 10L); dirty = true; return; }
            if (in(dx, dy, BTN_REP_M1)) { editRepairPrice = Math.max(1L, editRepairPrice - 1L); dirty = true; return; }
            if (in(dx, dy, BTN_REP_P1)) { editRepairPrice += 1L; dirty = true; return; }
            if (in(dx, dy, BTN_REP_P10)) { editRepairPrice += 10L; dirty = true; return; }
        } else if (editRoleMode == NpcRole.SCIENTIST) {
            if (in(dx, dy, BTN_REP_M10)) { editResearchMult = stepMult(editResearchMult, -0.5); dirty = true; return; }
            if (in(dx, dy, BTN_REP_M1)) { editResearchMult = stepMult(editResearchMult, -0.1); dirty = true; return; }
            if (in(dx, dy, BTN_REP_P1)) { editResearchMult = stepMult(editResearchMult, 0.1); dirty = true; return; }
            if (in(dx, dy, BTN_REP_P10)) { editResearchMult = stepMult(editResearchMult, 0.5); dirty = true; return; }
        }
        if (editRoleMode == NpcRole.TRADER || editRoleMode == NpcRole.TECHNICIAN) {
            if (in(dx, dy, BTN_RESTOCK_MIN)) {
                int next = RESTOCK_CHOICES[0];
                for (int i = 0; i < RESTOCK_CHOICES.length; i++) {
                    if (RESTOCK_CHOICES[i] == editRestockMinutes) {
                        next = RESTOCK_CHOICES[(i + 1) % RESTOCK_CHOICES.length];
                        break;
                    }
                }
                editRestockMinutes = next;
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_RESTOCK_EM)) {
                editRestockOnEmission = !editRestockOnEmission;
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_RESTOCK_NOW)) {
                ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.ADMIN_RESTOCK));
                return;
            }
        }

        if (editRoleMode != NpcRole.SCIENTIST) {
            int offerViewH = OFFER_VISIBLE * OFFER_ROW - 6;
            if (dx >= OFFER_X && dx < OFFER_X + OFFER_W && dy >= OFFER_Y && dy < OFFER_Y + offerViewH) {
            int idx = (int) Math.floor((dy - OFFER_Y + offerScroll.pixels(OFFER_ROW)) / OFFER_ROW);
            if (editRoleMode == NpcRole.BUYER) {
                if (idx >= 0 && idx < buybackOffers.size()) {
                    selectedBuyback = idx;
                }
            } else if (idx >= 0 && idx < offers.size()) {
                selectedOffer = idx;
            }
            return;
        }

        if (editRoleMode == NpcRole.BUYER) {
            if (selectedBuyback >= 0 && selectedBuyback < buybackOffers.size()) {
                MutableBuyback cur = buybackOffers.get(selectedBuyback);
                if (in(dx, dy, BTN_BUY_M500)) { cur.price = Math.max(1L, cur.price - 500L); dirty = true; return; }
                if (in(dx, dy, BTN_BUY_M50)) { cur.price = Math.max(1L, cur.price - 50L); dirty = true; return; }
                if (in(dx, dy, BTN_BUY_M10)) { cur.price = Math.max(1L, cur.price - 10L); dirty = true; return; }
                if (in(dx, dy, BTN_BUY_P10)) { cur.price += 10L; dirty = true; return; }
                if (in(dx, dy, BTN_BUY_P50)) { cur.price += 50L; dirty = true; return; }
                if (in(dx, dy, BTN_BUY_P500)) { cur.price += 500L; dirty = true; return; }
                if (in(dx, dy, BTN_CAT)) {
                    cur.category = cycleOption(BUYBACK_CATEGORIES, cur.category);
                    dirty = true;
                    return;
                }
                if (in(dx, dy, BTN_DEL_OFFER)) {
                    buybackOffers.remove(selectedBuyback);
                    selectedBuyback = Math.min(selectedBuyback, buybackOffers.size() - 1);
                    dirty = true;
                    return;
                }
            }
        } else if (selectedOffer >= 0 && selectedOffer < offers.size()) {
            MutableOffer cur = offers.get(selectedOffer);
            if (in(dx, dy, BTN_PRICE_M500)) { cur.price = Math.max(1L, cur.price - 500L); dirty = true; return; }
            if (in(dx, dy, BTN_PRICE_M50)) { cur.price = Math.max(1L, cur.price - 50L); dirty = true; return; }
            if (in(dx, dy, BTN_PRICE_P50)) { cur.price += 50L; dirty = true; return; }
            if (in(dx, dy, BTN_PRICE_P500)) { cur.price += 500L; dirty = true; return; }
            if (in(dx, dy, BTN_CNT_M)) { cur.count = Math.max(1, cur.count - 1); dirty = true; return; }
            if (in(dx, dy, BTN_CNT_P)) { cur.count = Math.min(64, cur.count + 1); dirty = true; return; }
            if (in(dx, dy, BTN_CAT)) {
                cur.category = cycleOption(CATEGORIES, cur.category);
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_STK_INF)) {
                cur.maxStock = cur.maxStock < 0 ? 10 : TraderOffer.UNLIMITED_STOCK;
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_STK_M1)) {
                cur.maxStock = cur.maxStock < 0 ? 1 : Math.max(0, cur.maxStock - 1);
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_STK_P1)) {
                cur.maxStock = cur.maxStock < 0 ? 1 : cur.maxStock + 1;
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_STK_P5)) {
                cur.maxStock = cur.maxStock < 0 ? 5 : cur.maxStock + 5;
                dirty = true;
                return;
            }
            if (in(dx, dy, BTN_DEL_OFFER)) {
                offers.remove(selectedOffer);
                selectedOffer = Math.min(selectedOffer, offers.size() - 1);
                dirty = true;
                return;
            }
        }

        List<ItemSpec> catItems = filteredCatalog();
        int catViewH = CAT_VISIBLE * CAT_ROW - 6;
        if (dx >= CAT_X && dx < CAT_X + CAT_W && dy >= CAT_Y && dy < CAT_Y + catViewH) {
            int idx = (int) Math.floor((dy - CAT_Y + catalogScroll.pixels(CAT_ROW)) / CAT_ROW);
            if (idx >= 0 && idx < catItems.size()) {
                selectedCatalogIndex = idx;
            }
            return;
        }
        if (in(dx, dy, BTN_ADD_ITEM) && selectedCatalogIndex >= 0 && selectedCatalogIndex < catItems.size()) {
            ItemSpec spec = catItems.get(selectedCatalogIndex);
            if (editRoleMode == NpcRole.BUYER) {
                int existing = findBuybackIndex(spec.getId());
                if (existing >= 0) {
                    selectedBuyback = existing;
                } else {
                    long basePrice = spec.getSlotKind() == SlotKind.ARTIFACT ? 1500L : 100L;
                    buybackOffers.add(new MutableBuyback(new BuybackOffer(
                            spec.getId(), basePrice, guessBuybackCategory(spec))));
                    selectedBuyback = buybackOffers.size() - 1;
                    dirty = true;
                }
            } else {
                offers.add(new MutableOffer(new TraderOffer(spec.getId(), 1, 200L, 10, guessCategory(spec))));
                selectedOffer = offers.size() - 1;
                dirty = true;
            }
            return;
        }
        }

        if (in(dx, dy, BTN_SAVE)) {
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.saveProfile(ClientNpcState.getEntityId(), buildProfile(), true));
            return;
        }
        if (in(dx, dy, BTN_DIALOG)) {
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_DIALOG));
            return;
        }
        if (editRoleMode != NpcRole.QUEST_GIVER && in(dx, dy, BTN_TRADE)) {
            int action = editRoleMode == NpcRole.BUYER ? PacketNpcAction.OPEN_BUYBACK
                    : (editRoleMode == NpcRole.SCIENTIST ? PacketNpcAction.OPEN_RESEARCH : PacketNpcAction.OPEN_TRADE);
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), action));
            return;
        }
        if (editRoleMode == NpcRole.TECHNICIAN && in(dx, dy, BTN_REPAIR)) {
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.simple(ClientNpcState.getEntityId(), PacketNpcAction.OPEN_REPAIR));
            return;
        }
        if (in(dx, dy, BTN_DIALOG_PICK)) {
            List<String> dialogs = ClientNpcState.getAvailableDialogs();
            List<String> cycle = new ArrayList<>();
            cycle.add("");
            cycle.addAll(dialogs);
            int curIdx = cycle.indexOf(editDialogId);
            editDialogId = cycle.get((curIdx + 1) % cycle.size());
            dirty = true;
            return;
        }
        if (in(dx, dy, BTN_OPEN_SCHEME)) {
            ModNetwork.CHANNEL.sendToServer(PacketNpcAction.openQuestEditor(ClientNpcState.getEntityId(), editDialogId));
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
            if (dx >= CAT_X) {
                catalogScroll.by(delta, Math.max(0, filteredCatalog().size() - CAT_VISIBLE));
            } else if (dx >= OFFER_X) {
                int middleCount = editRoleMode == NpcRole.BUYER ? buybackOffers.size() : offers.size();
                offerScroll.by(delta, Math.max(0, middleCount - OFFER_VISIBLE));
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (focusedField >= 0 && keyCode != Keyboard.KEY_ESCAPE) {
            if (keyCode == Keyboard.KEY_BACK) {
                setFocusedText(trimLast(getFocusedText()));
                return;
            }
            if (focusedField == 2 && (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER)) {
                setFocusedText(getFocusedText() + "\n");
                return;
            }
            if (typedChar >= 32 && typedChar != 127) {
                setFocusedText(getFocusedText() + typedChar);
                return;
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private String getFocusedText() {
        switch (focusedField) {
            case 0: return editName;
            case 1: return editRole;
            case 2: return editGreeting;
            case 3: return searchQuery;
            default: return "";
        }
    }

    private void setFocusedText(String value) {
        switch (focusedField) {
            case 0: editName = limit(value, 40); dirty = true; break;
            case 1: editRole = limit(value, 30); dirty = true; break;
            case 2: editGreeting = limit(value, 220); dirty = true; break;
            case 3: searchQuery = limit(value, 40); selectedCatalogIndex = 0; catalogScroll.jumpTo(0, 0); break;
            default: break;
        }
    }

    private TraderProfile buildProfile() {
        TraderProfile base = ClientNpcState.getProfile();
        RepairServiceSpec baseRepair = base != null ? base.getRepair() : RepairServiceSpec.DEFAULT;
        ResearchServiceSpec baseResearch = base != null ? base.getResearch() : ResearchServiceSpec.DEFAULT;
        TraderProfile.Builder b = (base != null ? base.toBuilder() : new TraderProfile.Builder(editId))
                .role(editRoleMode)
                .displayName(editName)
                .roleLabel(editRole)
                .greeting(editGreeting)
                .dialogId(editDialogId)
                .restockMinutes(editRestockMinutes)
                .restockOnEmission(editRestockOnEmission)
                .medic(new MedicServiceSpec(editMedicEnabled, editMedicPrice, true, true, true, true, true))
                .repair(baseRepair.withPricePerPercent(editRepairPrice))
                .research(baseResearch.withPriceMultiplier(editResearchMult));
        List<TraderOffer> built = new ArrayList<>();
        if (editRoleMode == NpcRole.TRADER || editRoleMode == NpcRole.TECHNICIAN) {
            for (MutableOffer m : offers) {
                built.add(new TraderOffer(m.itemId, m.count, m.price, m.maxStock, m.category));
            }
        }
        b.offers(built);
        List<BuybackOffer> builtBuyback = new ArrayList<>();
        if (editRoleMode == NpcRole.BUYER) {
            for (MutableBuyback m : buybackOffers) {
                builtBuyback.add(new BuybackOffer(m.itemId, m.price, m.category));
            }
        }
        b.buybackOffers(builtBuyback);
        return b.build();
    }

    private int findBuybackIndex(String itemId) {
        for (int i = 0; i < buybackOffers.size(); i++) {
            if (buybackOffers.get(i).itemId.equals(itemId)) {
                return i;
            }
        }
        return -1;
    }

    private static String guessBuybackCategory(ItemSpec spec) {
        if (spec.getSlotKind() == SlotKind.ARTIFACT) {
            return "artifact";
        }
        return BuybackOffer.DEFAULT_CATEGORY;
    }

    private List<ItemSpec> filteredCatalog() {
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<ItemSpec> out = new ArrayList<>();
        for (ItemSpec spec : ModItemCatalog.get().all()) {
            if (q.isEmpty() || spec.getId().toLowerCase(Locale.ROOT).contains(q)
                    || displayName(spec).toLowerCase(Locale.ROOT).contains(q)) {
                out.add(spec);
            }
        }
        return out;
    }

    private String displayName(ItemSpec spec) {
        String fromJson = ItemNames.lookup(spec.getId(), mc.gameSettings.language);
        return fromJson != null && !fromJson.isEmpty() ? fromJson : stackFor(spec, 1).getDisplayName();
    }

    private static String guessCategory(ItemSpec spec) {
        if (spec.getHeal() > 0 || spec.getRadiationCure() > 0 || spec.getUse().getToxicCure() > 0
                || spec.getUse().getPsiCure() > 0 || spec.getUse().getThermalCure() > 0) {
            return "meds";
        }
        if (spec.getUse().getFoodHunger() > 0) {
            return "food";
        }
        if (spec.getSlotKind() != null || spec.isDurable() || spec.isRepairKit() || spec.isUpgradable()
                || spec.getId().contains("upgrade_kit")) {
            return "gear";
        }
        return "misc";
    }

    private static boolean isDefaultRoleText(String value) {
        for (NpcRole role : NpcRole.values()) {
            if (role.getDefaultLabel().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static String cycleOption(String[] options, String cur) {
        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(cur)) {
                return options[(i + 1) % options.length];
            }
        }
        return options[0];
    }

    private static String trimLast(String s) {
        return s.isEmpty() ? s : s.substring(0, s.length() - 1);
    }

    private static String limit(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static double stepMult(double cur, double delta) {
        return Math.max(0.1, Math.min(10.0, Math.round((cur + delta) * 10.0) / 10.0));
    }

    private static boolean in(double x, double y, int[] r) {
        return x >= r[0] && y >= r[1] && x < r[2] && y < r[3];
    }
}
