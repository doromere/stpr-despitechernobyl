package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.quest.QuestSchematicLayout;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.inventory.ModItemCatalog;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Модальное окно выбора (предметы, квесты, узлы диалога, флаги, NPC, типы целей и сущности) для визуального редактора.
 */
public final class EditorPickers {

    public enum Mode {
        ITEM,
        QUEST,
        NODE,
        ENTRY_NODE,
        FLAG_APPEND,
        QUEST_APPEND,
        NPC_TARGET,
        ENTITY_TARGET,
        SCENE
    }

    private static final int[] BOX = {520, 170, 1400, 910};
    private static final int[] FLD_SEARCH = {550, 238, 1200, 276};
    private static final int[] BTN_CLEAR = {1212, 238, 1370, 276};
    private static final int[] BTN_CLOSE = {1212, 850, 1370, 888};
    private static final int LIST_X0 = 550;
    private static final int LIST_X1 = 1370;
    private static final int LIST_Y0 = 294;
    private static final int ROW_H = 44;
    private static final int VISIBLE_ROWS = 12;

    private static final List<String> COMMON_ENTITIES = Arrays.asList(
            "minecraft:zombie",
            "minecraft:skeleton",
            "minecraft:spider",
            "minecraft:creeper",
            "*"
    );

    public boolean active = false;
    public Mode mode = Mode.ITEM;
    public String title = "";
    public String query = "";
    public int scroll = 0;
    private Consumer<String> callback;
    private QuestDraftModel.DraftDialog currentDialog;

    private static final class Entry {
        final String value;
        final String label;
        final String sub;
        final ItemSpec item;

        Entry(String value, String label, String sub, ItemSpec item) {
            this.value = value;
            this.label = label;
            this.sub = sub;
            this.item = item;
        }
    }

    public void open(Mode mode, String title, QuestDraftModel.DraftDialog dialog, Consumer<String> onSelect) {
        this.active = true;
        this.mode = mode;
        this.title = title;
        this.currentDialog = dialog;
        this.query = "";
        this.scroll = 0;
        this.callback = onSelect;
    }

    public void close() {
        this.active = false;
        this.callback = null;
    }

    private List<Entry> entries(GuiQuestEditor gui, QuestDraftModel draft) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        switch (mode) {
            case ITEM:
                for (ItemSpec spec : ModItemCatalog.get().all()) {
                    String ru = ItemNames.lookup(spec.getId(), gui.language());
                    String name = (ru != null && !ru.isEmpty()) ? ru : spec.getId();
                    if (q.isEmpty() || spec.getId().toLowerCase(Locale.ROOT).contains(q)
                            || name.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(spec.getId(), name, spec.getId(), spec));
                    }
                }
                break;
            case QUEST:
            case QUEST_APPEND:
                for (QuestDraftModel.DraftQuest dq : draft.quests) {
                    if (q.isEmpty() || dq.id.toLowerCase(Locale.ROOT).contains(q)
                            || dq.title.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(dq.id, dq.title, dq.id + " · " + dq.category.getLabel(), null));
                    }
                }
                break;
            case NODE:
                out.add(new Entry("close", "Закрыть диалог (close)", "Завершить разговор", null));
                // fall through
            case ENTRY_NODE:
                if (currentDialog != null) {
                    for (QuestDraftModel.DraftNode n : currentDialog.nodes) {
                        if (q.isEmpty() || n.id.toLowerCase(Locale.ROOT).contains(q)
                                || n.text.toLowerCase(Locale.ROOT).contains(q)) {
                            String snip = n.text.replace('\n', ' ');
                            if (snip.length() > 54) {
                                snip = snip.substring(0, 54) + "...";
                            }
                            out.add(new Entry(n.id, n.id, snip, null));
                        }
                    }
                }
                break;
            case FLAG_APPEND:
                for (String f : QuestSchematicLayout.collectAllKnownFlags(draft.toCatalog())) {
                    if (q.isEmpty() || f.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(f, f, "Флаг из проекта", null));
                    }
                }
                if (!q.isEmpty()) {
                    out.add(new Entry(query.trim(), "+ Создать флаг: " + query.trim(), "Добавить новый флаг", null));
                }
                break;
            case NPC_TARGET:
                out.add(new Entry("*", "Любой NPC (*)", "Подойдёт любой собеседник", null));
                for (TraderProfile p : TraderCatalog.current().all()) {
                    if (q.isEmpty() || p.getId().toLowerCase(Locale.ROOT).contains(q)
                            || p.getDisplayName().toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(p.getId(), p.getDisplayName() + " (" + p.getRoleLabel() + ")", p.getId(), null));
                    }
                }
                break;
            case ENTITY_TARGET:
                for (String eId : COMMON_ENTITIES) {
                    if (q.isEmpty() || eId.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(eId, "*".equals(eId) ? "Любое существо (*)" : eId, "Сущность", null));
                    }
                }
                if (!q.isEmpty() && !COMMON_ENTITIES.contains(query.trim())) {
                    out.add(new Entry(query.trim(), query.trim(), "Свой ID сущности", null));
                }
                break;
            case SCENE:
                for (QuestDraftModel.DraftScene ds : draft.scenes) {
                    if (q.isEmpty() || ds.id.toLowerCase(Locale.ROOT).contains(q)
                            || ds.title.toLowerCase(Locale.ROOT).contains(q)) {
                        out.add(new Entry(ds.id, ds.title + " (" + ds.id + ")",
                                ds.mode.getLabelRu() + " · " + ds.shots.size() + " кадр.", null));
                    }
                }
                break;
        }
        return out;
    }

    public void draw(GuiQuestEditor gui, QuestDraftModel draft, double dmx, double dmy) {
        if (!active) {
            return;
        }
        gui.rect(0, 0, 1920, 1080, 0xAA000000);
        gui.chamfer(BOX[0], BOX[1], BOX[2], BOX[3], 18, true, 0xFF1A1C20, 0xFF3E4450, 0xFFFFFFFF, 1.5F);
        gui.text(title, 550, 194, 17.5F, 0xFFFFFFFF, 0.0F, true, 760);

        gui.box(FLD_SEARCH[0], FLD_SEARCH[1], FLD_SEARCH[2], FLD_SEARCH[3], 0xFF121316, 0xFFFFFFFF);
        String shown = query.isEmpty() ? "Поиск (введите текст)..." : (query + "_");
        gui.textMid(shown, FLD_SEARCH[0] + 12, (FLD_SEARCH[1] + FLD_SEARCH[3]) / 2.0F, 13.5F,
                query.isEmpty() ? 0xFF707580 : 0xFFEAEAEA, 0.0F, false, 620);

        gui.btn(BTN_CLEAR, "Очистить", gui.hit(dmx, dmy, BTN_CLEAR));
        gui.btn(BTN_CLOSE, "Отмена", gui.hit(dmx, dmy, BTN_CLOSE));

        List<Entry> list = entries(gui, draft);
        int maxScroll = Math.max(0, list.size() - VISIBLE_ROWS);
        if (scroll > maxScroll) scroll = maxScroll;
        int viewH = VISIBLE_ROWS * ROW_H;
        gui.box(LIST_X0, LIST_Y0, LIST_X1, LIST_Y0 + viewH, 0xFF141518, 0xFF2B2E36);
        gui.scissor(LIST_X0 + 2, LIST_Y0 + 2, LIST_X1 - 2, LIST_Y0 + viewH - 2);
        for (int i = scroll; i < Math.min(list.size(), scroll + VISIBLE_ROWS); i++) {
            Entry e = list.get(i);
            int y0 = LIST_Y0 + (i - scroll) * ROW_H;
            int y1 = y0 + ROW_H - 3;
            boolean hov = dmx >= LIST_X0 + 4 && dmx < LIST_X1 - 4 && dmy >= y0 + 2 && dmy < y1;
            gui.box(LIST_X0 + 4, y0 + 2, LIST_X1 - 4, y1, hov ? 0xFF2B303A : 0xFF1F2229, hov ? 0xFFE8B84A : 0xFF2F343D);
            int tx = LIST_X0 + 14;
            if (e.item != null) {
                gui.itemIcon(e.item, 1, LIST_X0 + 8, y0 + 5, 32, 32);
                tx += 38;
            }
            gui.textMid(e.label, tx, y0 + 15, 13.5F, 0xFFEAEAEA, 0.0F, true, 460);
            if (!e.sub.isEmpty()) {
                gui.textMid(e.sub, tx, y0 + 31, 11.0F, 0xFF8A909B, 0.0F, false, 520);
            }
        }
        gui.endScissor();
        gui.text("Колесо — прокрутка · Esc — закрыть", 550, 862, 12.5F, 0xFF8A909B, 0.0F, false, 600);
    }

    public boolean mouseClicked(GuiQuestEditor gui, QuestDraftModel draft, double dx, double dy) {
        if (!active) {
            return false;
        }
        if (gui.hit(dx, dy, BTN_CLOSE) || dx < BOX[0] || dx > BOX[2] || dy < BOX[1] || dy > BOX[3]) {
            close();
            return true;
        }
        if (gui.hit(dx, dy, BTN_CLEAR)) {
            UiSounds.play(ModSounds.ITEM_MOVE);
            Consumer<String> cb = callback;
            close();
            if (cb != null) {
                cb.accept("");
            }
            return true;
        }
        int viewH = VISIBLE_ROWS * ROW_H;
        if (dx >= LIST_X0 && dx < LIST_X1 && dy >= LIST_Y0 && dy < LIST_Y0 + viewH) {
            List<Entry> list = entries(gui, draft);
            int idx = scroll + (int) ((dy - LIST_Y0) / ROW_H);
            if (idx >= 0 && idx < list.size()) {
                UiSounds.play(ModSounds.ITEM_MOVE);
                String val = list.get(idx).value;
                Consumer<String> cb = callback;
                close();
                if (cb != null) {
                    cb.accept(val);
                }
                return true;
            }
        }
        return true;
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!active) {
            return false;
        }
        if (keyCode == 1) { // ESC
            close();
            return true;
        }
        if (keyCode == 14) { // BACK
            if (!query.isEmpty()) {
                query = query.substring(0, query.length() - 1);
                scroll = 0;
            }
            return true;
        }
        if (typedChar >= 32 && typedChar != 127 && query.length() < 40) {
            query += typedChar;
            scroll = 0;
        }
        return true;
    }

    public boolean mouseWheel(GuiQuestEditor gui, QuestDraftModel draft, int delta) {
        if (!active) {
            return false;
        }
        int max = Math.max(0, entries(gui, draft).size() - VISIBLE_ROWS);
        scroll = Math.max(0, Math.min(max, scroll + delta));
        return true;
    }
}
