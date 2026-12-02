package ru.despitechernobyl.core.npc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Динамический набор вкладок категорий для магазина и скупщика.
 * Включает вкладку «Все» и только те категории, в которых реально есть хотя бы один предмет у данного НПС.
 * При добавлении предмета новой категории вкладка появляется автоматически; пустые разделы скрыты.
 * Это правила (ядро): без Minecraft.
 */
public final class TraderCategoryTabs {

    public static final String KEY_ALL = "all";

    private static final String[] TRADE_ORDER = {"meds", "food", "gear", "misc"};
    private static final String[] BUYBACK_ORDER = {"junk", "artifact", "mutant", "misc"};

    private TraderCategoryTabs() {
    }

    public static final class Tabs {
        private final String[] keys;
        private final String[] labels;

        Tabs(String[] keys, String[] labels) {
            this.keys = keys;
            this.labels = labels;
        }

        public String[] getKeys() {
            return keys.clone();
        }

        public String[] getLabels() {
            return labels.clone();
        }

        public int size() {
            return keys.length;
        }

        public String keyAt(int index) {
            if (index < 0 || index >= keys.length) {
                return KEY_ALL;
            }
            return keys[index];
        }

        public int resolveIndex(String desiredKey) {
            if (desiredKey != null) {
                for (int i = 0; i < keys.length; i++) {
                    if (keys[i].equals(desiredKey)) {
                        return i;
                    }
                }
            }
            return 0;
        }
    }

    /** Вкладки разделов покупки для списка товаров торговца/техника. */
    public static Tabs forOffers(Collection<TraderOffer> offers) {
        Set<String> present = new LinkedHashSet<>();
        if (offers != null) {
            for (TraderOffer offer : offers) {
                if (offer != null) {
                    String cat = normalize(offer.getCategory());
                    if (!cat.isEmpty() && !KEY_ALL.equals(cat)) {
                        present.add(cat);
                    }
                }
            }
        }
        return buildTabs(present, TRADE_ORDER);
    }

    /** Вкладки разделов продажи для списка скупщика. */
    public static Tabs forBuyback(Collection<BuybackOffer> offers) {
        Set<String> present = new LinkedHashSet<>();
        if (offers != null) {
            for (BuybackOffer offer : offers) {
                if (offer != null) {
                    String cat = normalize(offer.getCategory());
                    if (!cat.isEmpty() && !KEY_ALL.equals(cat)) {
                        present.add(cat);
                    }
                }
            }
        }
        return buildTabs(present, BUYBACK_ORDER);
    }

    /** Человекопонятная русская подпись для стандартных ключей категорий и произвольных названий. */
    public static String labelFor(String key) {
        String k = normalize(key);
        switch (k) {
            case "all":
                return "Все";
            case "meds":
                return "Медицина";
            case "food":
                return "Еда";
            case "gear":
                return "Снаряжение";
            case "junk":
                return "Хлам";
            case "artifact":
                return "Артефакты";
            case "mutant":
                return "Мутанты";
            case "misc":
                return "Прочее";
            default:
                return k.isEmpty() ? "Прочее" : Character.toUpperCase(k.charAt(0)) + k.substring(1);
        }
    }

    private static Tabs buildTabs(Set<String> present, String[] canonicalOrder) {
        List<String> keys = new ArrayList<>();
        keys.add(KEY_ALL);
        for (String key : canonicalOrder) {
            if (present.contains(key)) {
                keys.add(key);
            }
        }
        for (String extra : present) {
            if (!keys.contains(extra)) {
                keys.add(extra);
            }
        }
        String[] keyArr = keys.toArray(new String[0]);
        String[] labelArr = new String[keyArr.length];
        for (int i = 0; i < keyArr.length; i++) {
            labelArr[i] = labelFor(keyArr[i]);
        }
        return new Tabs(keyArr, labelArr);
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
