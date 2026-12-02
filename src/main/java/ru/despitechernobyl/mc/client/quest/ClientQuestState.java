package ru.despitechernobyl.mc.client.quest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.quest.AreaPoint;
import ru.despitechernobyl.core.quest.PlayerQuestData;
import ru.despitechernobyl.core.quest.QuestCatalog;
import ru.despitechernobyl.core.quest.QuestCodec;
import ru.despitechernobyl.core.quest.QuestDefinition;
import ru.despitechernobyl.core.quest.QuestEngine;
import ru.despitechernobyl.core.quest.QuestObjective;
import ru.despitechernobyl.core.quest.QuestProgress;
import ru.despitechernobyl.mc.quest.QuestSerializer;

/**
 * Клиентское состояние квестов игрока и мировых точек, получаемое по сети.
 */
@SideOnly(Side.CLIENT)
public final class ClientQuestState {

    private static PlayerQuestData data = new PlayerQuestData();
    private static Map<String, AreaPoint> overrides = Collections.emptyMap();
    private static boolean trackerVisible = true;

    private ClientQuestState() {
    }

    public static void receive(final byte[] bytes, final Map<String, AreaPoint> pointOverrides) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            data = QuestCodec.decode(bytes);
            overrides = pointOverrides == null
                    ? Collections.<String, AreaPoint>emptyMap()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(pointOverrides));
        });
    }

    public static void receiveCatalog(final String catalogJson, final boolean openEditor, final String initialTargetId) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            QuestCatalog parsed = QuestSerializer.fromJsonString(catalogJson);
            QuestCatalog.install(parsed);
            Minecraft mc = Minecraft.getMinecraft();
            if (openEditor) {
                mc.displayGuiScreen(new ru.despitechernobyl.mc.client.quest.editor.GuiQuestEditor(initialTargetId));
            }
        });
    }

    public static PlayerQuestData getData() {
        return data;
    }

    public static Map<String, AreaPoint> getOverrides() {
        return overrides;
    }

    public static boolean isTrackerVisible() {
        return trackerVisible;
    }

    public static void setTrackerVisible(boolean visible) {
        trackerVisible = visible;
    }

    public static void toggleTracker() {
        trackerVisible = !trackerVisible;
    }

    public static QuestDefinition getTrackedDefinition() {
        String id = data.getTrackedQuestId();
        if (id == null || id.isEmpty()) {
            return null;
        }
        return QuestCatalog.current().quest(id);
    }

    public static QuestProgress getTrackedProgress() {
        String id = data.getTrackedQuestId();
        return id == null || id.isEmpty() ? null : data.getActive(id);
    }

    public static AreaPoint resolveArea(String questId, int stageIndex, int objIndex, QuestObjective obj) {
        return QuestEngine.resolveArea(questId, stageIndex, objIndex, obj, overrides);
    }
}
