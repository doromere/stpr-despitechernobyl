package ru.despitechernobyl.mc.crafting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.crafting.Recipe;
import ru.despitechernobyl.core.crafting.RecipeCatalog;

/**
 * Читает assets/despitechernobyl/recipes.json в {@link RecipeCatalog}. Ошибки в записях не ломают игру: запись пропускается,
 * в журнал пишется предупреждение. Каталог один на клиент и сервер (из одного файла).
 */
public final class ModRecipeCatalog {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static RecipeCatalog catalog;

    private ModRecipeCatalog() {
    }

    public static synchronized RecipeCatalog get() {
        if (catalog == null) {
            catalog = new RecipeCatalog(parse(ModRecipeCatalog.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/recipes.json")));
        }
        return catalog;
    }

    /** Разбирает файл рецептов (поток закрывается). Для проверок можно звать с любым потоком. */
    public static List<Recipe> parse(InputStream in) {
        List<Recipe> result = new ArrayList<>();
        if (in == null) {
            LOG.warn("recipes.json not found: the workbench has no recipes");
            return result;
        }
        try (InputStream stream = in) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray array = root.has("recipes") ? root.getAsJsonArray("recipes") : new JsonArray();
            Set<String> seen = new HashSet<>();
            for (JsonElement element : array) {
                try {
                    JsonObject o = element.getAsJsonObject();
                    List<Ingredient> ingredients = new ArrayList<>();
                    for (JsonElement ing : o.getAsJsonArray("ingredients")) {
                        JsonObject io = ing.getAsJsonObject();
                        ingredients.add(new Ingredient(io.get("item").getAsString(), io.has("count") ? io.get("count").getAsInt() : 1));
                    }
                    JsonObject ro = o.getAsJsonObject("result");
                    Ingredient resultItem = new Ingredient(ro.get("item").getAsString(), ro.has("count") ? ro.get("count").getAsInt() : 1);
                    Recipe recipe = new Recipe(o.get("id").getAsString(), ingredients, resultItem,
                            o.has("seconds") ? o.get("seconds").getAsDouble() : 3.0,
                            o.has("blueprint") ? o.get("blueprint").getAsString() : null,
                            o.has("simple") && o.get("simple").getAsBoolean());
                    if (!seen.add(recipe.getId())) {
                        LOG.warn("recipes.json: duplicate recipe id {}", recipe.getId());
                        continue;
                    }
                    result.add(recipe);
                } catch (RuntimeException e) {
                    LOG.warn("recipes.json: bad entry skipped: {} ({})", element, e.toString());
                }
            }
        } catch (Exception e) {
            LOG.error("recipes.json could not be read, no recipes", e);
        }
        return result;
    }
}
