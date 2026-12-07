package ru.despitechernobyl.core.pda;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Одна статья справочника ПДА (загружается из assets/despitechernobyl/pda/pda_guide.json).
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaGuideEntry {

    public enum Category {
        ALL("ВСЕ"),
        SURVIVAL("ВЫЖИВАНИЕ"),
        ANOMALIES("АНОМАЛИИ"),
        GEAR("СНАРЯЖЕНИЕ");

        public final String label;

        Category(String label) {
            this.label = label;
        }

        public static Category fromKey(String key) {
            if (key == null) {
                return SURVIVAL;
            }
            String up = key.trim().toUpperCase(Locale.ROOT);
            for (Category c : values()) {
                if (c != ALL && (c.name().equals(up) || c.label.equals(up))) {
                    return c;
                }
            }
            return SURVIVAL;
        }
    }

    public static final class Section {
        public final String heading;
        public final List<String> bullets;
        public final String body;

        public Section(String heading, List<String> bullets, String body) {
            this.heading = heading == null ? "" : heading;
            this.bullets = bullets == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(bullets));
            this.body = body == null ? "" : body;
        }
    }

    public final String id;
    public final String code;
    public final Category category;
    public final String title;
    public final String readTime;
    public final String intro;
    /** Необязательный путь к картинке 818×210 внутри assets/despitechernobyl/ (или пусто). */
    public final String illustration;
    public final List<Section> sections;
    public final String tipTitle;
    public final String tipText;

    public PdaGuideEntry(String id, String code, Category category, String title, String readTime,
                         String intro, String illustration, List<Section> sections,
                         String tipTitle, String tipText) {
        this.id = id == null ? "" : id;
        this.code = code == null ? "" : code;
        this.category = category == null || category == Category.ALL ? Category.SURVIVAL : category;
        this.title = title == null ? "" : title;
        this.readTime = readTime == null ? "" : readTime;
        this.intro = intro == null ? "" : intro;
        this.illustration = illustration == null ? "" : illustration;
        this.sections = sections == null
                ? Collections.<Section>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(sections));
        this.tipTitle = tipTitle == null ? "" : tipTitle;
        this.tipText = tipText == null ? "" : tipText;
    }

    public boolean matchesQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return true;
        }
        String q = rawQuery.trim().toLowerCase(Locale.ROOT);
        if (title.toLowerCase(Locale.ROOT).contains(q)
                || intro.toLowerCase(Locale.ROOT).contains(q)
                || category.label.toLowerCase(Locale.ROOT).contains(q)
                || tipText.toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        for (Section s : sections) {
            if (s.heading.toLowerCase(Locale.ROOT).contains(q) || s.body.toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
            for (String b : s.bullets) {
                if (b.toLowerCase(Locale.ROOT).contains(q)) {
                    return true;
                }
            }
        }
        return false;
    }
}
