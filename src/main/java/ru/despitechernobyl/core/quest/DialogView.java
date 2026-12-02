package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Текущий узел диалога, вычисленный сервером для конкретного игрока.
 */
public final class DialogView {

    private final String nodeId;
    private final String npcText;
    private final boolean showServiceButtons;
    private final List<DialogChoiceView> choices;

    public DialogView(String nodeId, String npcText, boolean showServiceButtons, List<DialogChoiceView> choices) {
        this.nodeId = nodeId == null ? "" : nodeId;
        this.npcText = npcText == null ? "" : npcText;
        this.showServiceButtons = showServiceButtons;
        this.choices = choices == null
                ? Collections.<DialogChoiceView>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(choices));
    }

    public String getNodeId() {
        return nodeId;
    }

    public String getNpcText() {
        return npcText;
    }

    public boolean isShowServiceButtons() {
        return showServiceButtons;
    }

    public List<DialogChoiceView> getChoices() {
        return choices;
    }
}
