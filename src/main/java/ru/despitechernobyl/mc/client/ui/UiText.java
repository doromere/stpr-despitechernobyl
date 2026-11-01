package ru.despitechernobyl.mc.client.ui;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Правила записи надписей в нашем интерфейсе (одинаковые для экранов и HUD). */
public final class UiText {

    /** Аббревиатуры, которые остаются заглавными (ПНВ, названия кнопок мыши). */
    private static final Set<String> KEEP_UPPER = new HashSet<>(Arrays.asList("ПНВ", "ЛКМ", "ПКМ", "СКМ"));

    private UiText() {
    }

    /**
     * Надпись как предложение: первая буква заглавная, остальные строчные («СНАРЯЖЕНИЕ» -> «Снаряжение», «ОСНОВНОЕ ОРУЖИЕ» -> «Основное оружие»).
     * Не трогает аббревиатуры (ПНВ, ЛКМ, ПКМ), слова с цифрами и знаком «+» (Ctrl+Q, 5.45×39). Названия предметов и контейнеров так не обрабатываем:
     * в них свои заглавные буквы.
     */
    public static String sentenceCase(String text) {
        StringBuilder out = new StringBuilder(text.length());
        StringBuilder word = new StringBuilder();
        boolean first = true;
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : ' ';
            if (i < text.length() && !Character.isWhitespace(c)) {
                word.append(c);
                continue;
            }
            if (word.length() > 0) {
                out.append(caseWord(word.toString(), first));
                first = false;
                word.setLength(0);
            }
            if (i < text.length()) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String caseWord(String word, boolean capitalize) {
        if (KEEP_UPPER.contains(word.toUpperCase(Locale.ROOT)) || word.matches(".*[0-9+×].*")) {
            return word;
        }
        StringBuilder sb = new StringBuilder(word.length());
        boolean first = capitalize;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c)) {
                sb.append(first ? Character.toUpperCase(c) : Character.toLowerCase(c));
                first = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
