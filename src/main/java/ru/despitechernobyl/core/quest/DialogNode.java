package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Узел диалога: реплика NPC, флаг показа стандартных кнопок услуг (торговля/ремонт/учёный) и ветки ответов.
 */
public final class DialogNode {

    private final String id;
    private final String text;
    private final boolean showServiceButtons;
    private final List<DialogChoice> choices;
    private final int uiX;
    private final int uiY;

    public DialogNode(String id, String text, boolean showServiceButtons, List<DialogChoice> choices) {
        this(id, text, showServiceButtons, choices, 0, 0);
    }

    public DialogNode(String id, String text, boolean showServiceButtons, List<DialogChoice> choices, int uiX, int uiY) {
        this.id = id == null ? "" : id.trim();
        this.text = text == null ? "" : text;
        this.showServiceButtons = showServiceButtons;
        this.choices = choices == null
                ? Collections.<DialogChoice>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(choices));
        this.uiX = uiX;
        this.uiY = uiY;
    }

    public int getUiX() {
        return uiX;
    }

    public int getUiY() {
        return uiY;
    }

    public boolean hasExplicitUiPos() {
        return uiX != 0 || uiY != 0;
    }

    public String getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public boolean isShowServiceButtons() {
        return showServiceButtons;
    }

    public List<DialogChoice> getChoices() {
        return choices;
    }
}
