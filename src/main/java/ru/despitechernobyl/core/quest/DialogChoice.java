package ru.despitechernobyl.core.quest;

/**
 * Один вариант ответа игрока внутри узла диалога.
 */
public final class DialogChoice {

    private final String id;
    private final String text;
    private final String tag;
    private final DialogHighlight highlight;
    private final DialogCondition condition;
    private final DialogEffect effect;

    public DialogChoice(String id, String text, String tag, DialogHighlight highlight,
                        DialogCondition condition, DialogEffect effect) {
        this.id = id == null ? "" : id.trim();
        this.text = text == null ? "" : text;
        this.tag = tag == null ? "" : tag;
        this.highlight = highlight == null ? DialogHighlight.NONE : highlight;
        this.condition = condition == null ? DialogCondition.ALWAYS : condition;
        this.effect = effect == null ? DialogEffect.NONE : effect;
    }

    public String getId() {
        return id;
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

    public DialogCondition getCondition() {
        return condition;
    }

    public DialogEffect getEffect() {
        return effect;
    }
}
