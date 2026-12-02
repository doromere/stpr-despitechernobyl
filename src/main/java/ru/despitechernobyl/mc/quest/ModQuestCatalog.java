package ru.despitechernobyl.mc.quest;

import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.quest.QuestCatalog;

/**
 * Загружает assets/despitechernobyl/quests.json и экспортирует готовый JSON из редактора.
 */
public final class ModQuestCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final String RESOURCE = "/assets/" + Reference.MOD_ID + "/quests.json";

    private ModQuestCatalog() {
    }

    public static synchronized void install() {
        QuestCatalog.install(load());
    }

    public static QuestCatalog reload() {
        QuestCatalog catalog = load();
        QuestCatalog.install(catalog);
        return catalog;
    }

    public static File exportFile(File gameDir) {
        File dir = new File(gameDir == null ? new File(".") : gameDir, "config/" + Reference.MOD_ID);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "quests_export.json");
    }

    public static File exportCatalog(File gameDir, QuestCatalog catalog) throws IOException {
        File outFile = exportFile(gameDir);
        String json = QuestSerializer.toJsonString(catalog);
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(outFile), StandardCharsets.UTF_8)) {
            writer.write(json);
        }
        return outFile;
    }

    public static QuestCatalog load() {
        try (InputStream in = ModQuestCatalog.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                LOG.warn("quests.json not found: using empty quest catalog");
                return QuestCatalog.EMPTY;
            }
            return QuestSerializer.fromJson(new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            LOG.warn("Failed to read quests.json: {}", e.getMessage());
            return QuestCatalog.EMPTY;
        }
    }
}
