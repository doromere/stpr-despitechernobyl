package ru.despitechernobyl.mc.client.quest.editor;

import java.util.ArrayList;
import java.util.List;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Аккуратное контекстное меню по ПКМ в стиле HUD v2 (шрифт Inter, графит + белые акценты)
 * для быстрого редактирования, дублирования и удаления узлов, ответов, диалогов и сцен.
 */
public final class EditorContextMenu {

    public static final class Item {
        final String label;
        final boolean danger;
        final boolean enabled;
        final Runnable action;

        public Item(String label, boolean danger, boolean enabled, Runnable action) {
            this.label = label;
            this.danger = danger;
            this.enabled = enabled;
            this.action = action;
        }
    }

    private static final int MENU_W = 248;
    private static final int ROW_H = 34;
    private static final int PAD = 6;

    public boolean open;
    private int x0;
    private int y0;
    private String header = "";
    private final List<Item> items = new ArrayList<>();

    public void show(double dx, double dy, String header, List<Item> entries) {
        items.clear();
        if (entries == null || entries.isEmpty()) {
            open = false;
            return;
        }
        items.addAll(entries);
        this.header = header == null ? "" : header;
        int h = menuHeight();
        this.x0 = (int) Math.max(48, Math.min(1872 - MENU_W, Math.round(dx)));
        this.y0 = (int) Math.max(48, Math.min(1032 - h, Math.round(dy)));
        this.open = true;
        UiSounds.play(ModSounds.ITEM_MOVE);
    }

    public void close() {
        open = false;
        items.clear();
    }

    private int headerH() {
        return header.isEmpty() ? 0 : 28;
    }

    private int menuHeight() {
        return PAD * 2 + headerH() + items.size() * ROW_H;
    }

    public void draw(GuiQuestEditor gui, double dmx, double dmy) {
        if (!open) {
            return;
        }
        int h = menuHeight();
        int x1 = x0 + MENU_W;
        int y1 = y0 + h;
        // Мягкая тень и рамка HUD v2
        gui.rect(x0 + 4, y0 + 4, x1 + 4, y1 + 4, 0x88000000);
        gui.box(x0, y0, x1, y1, 0xF515171C, 0xFF3E4450);
        gui.rect(x0, y0, x1, y0 + 2, 0xFFFFFFFF);

        int ry = y0 + PAD;
        if (!header.isEmpty()) {
            gui.textMid(header, x0 + 12, ry + 12, 11.5F, 0xFF8C93A0, 0.3F, true, MENU_W - 24);
            gui.rect(x0 + 8, ry + 24, x1 - 8, ry + 25, 0xFF2B2E36);
            ry += headerH();
        }
        for (Item it : items) {
            boolean hov = it.enabled && dmx >= x0 + 4 && dmx < x1 - 4 && dmy >= ry && dmy < ry + ROW_H;
            if (hov) {
                gui.rect(x0 + 4, ry + 1, x1 - 4, ry + ROW_H - 1, it.danger ? 0xFF3D1D1E : 0xFF282C34);
            }
            int col = !it.enabled ? 0xFF555A64 : (it.danger ? (hov ? 0xFFFF8880 : 0xFFE5645A) : (hov ? 0xFFFFFFFF : 0xFFE4E4E4));
            gui.textMid(it.label, x0 + 14, ry + ROW_H / 2.0F, 13.0F, col, 0.0F, hov, MENU_W - 28);
            ry += ROW_H;
        }
    }

    public boolean mouseClicked(double dx, double dy, int button) {
        if (!open) {
            return false;
        }
        int h = menuHeight();
        int x1 = x0 + MENU_W;
        int y1 = y0 + h;
        if (dx < x0 || dx >= x1 || dy < y0 || dy >= y1) {
            close();
            return button == 0; // левый клик снаружи просто закрывает меню
        }
        if (button != 0) {
            return true;
        }
        int ry = y0 + PAD + headerH();
        for (Item it : items) {
            if (dy >= ry && dy < ry + ROW_H) {
                if (it.enabled && it.action != null) {
                    Runnable r = it.action;
                    close();
                    UiSounds.play(ModSounds.ITEM_MOVE);
                    r.run();
                }
                return true;
            }
            ry += ROW_H;
        }
        return true;
    }
}
