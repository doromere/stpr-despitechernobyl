package ru.despitechernobyl.core.quest;

/**
 * Готовый для отображения на клиенте вариант ответа (после серверной проверки условий).
 */
public final class DialogChoiceView {

    private final String choiceId;
    private final String text;
    private final String tag;
    private final DialogHighlight highlight;

    public DialogChoiceView(String choiceId, String text, String tag, DialogHighlight highlight) {
        this.choiceId = choiceId == null ? "" : choiceId;
        this.text = text == null ? "" : text;
        this.tag = tag == null ? "" : tag;
        this.highlight = highlight == null ? DialogHighlight.NONE : highlight;
    }

    public String getChoiceId() {
        return choiceId;
    }

    public String getText() {
        return text;
    }

    public String getTag() {
        return tag;
    }

    public DialogHighlight getHighlight() {
        return highlight;
    }
}
