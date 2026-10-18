package ru.despitechernobyl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.StringReader;
import java.util.Map;
import org.junit.Test;
import ru.despitechernobyl.mc.inventory.ItemNames;

public class ItemNamesTest {

    private static final String JSON = "{\"items\":["
            + "{\"id\":\"m:both\",\"nameRu\":\"Батарейка\",\"nameEn\":\"Battery\"},"
            + "{\"id\":\"m:ru_only\",\"nameRu\":\"Гайка\"},"
            + "{\"id\":\"m:en_only\",\"nameEn\":\"Bolt\"},"
            + "{\"id\":\"m:none\",\"width\":2},"
            + "{\"nameRu\":\"без id\"}]}";

    @Test
    public void readsNamesAndSkipsEntriesWithoutNamesOrId() {
        Map<String, String[]> names = ItemNames.parse(new StringReader(JSON));
        assertEquals(3, names.size());
        assertEquals("Батарейка", names.get("m:both")[0]);
        assertEquals("Battery", names.get("m:both")[1]);
    }

    @Test
    public void realItemsJsonDoesNotBreakAndUnknownIdHasNoName() {
        assertNull(ItemNames.lookup("despitechernobyl:no_such_item", "ru_ru"));
    }

    @Test
    public void languageChoiceFallsBackToTheOtherName() throws Exception {
        java.lang.reflect.Method pick = ItemNames.class.getDeclaredMethod("pick", String[].class, String.class);
        pick.setAccessible(true);
        assertEquals("Батарейка", pick.invoke(null, new String[] {"Батарейка", "Battery"}, "ru_ru"));
        assertEquals("Battery", pick.invoke(null, new String[] {"Батарейка", "Battery"}, "en_us"));
        assertEquals("Battery", pick.invoke(null, new String[] {"Батарейка", "Battery"}, "de_de"));
        assertEquals("Гайка", pick.invoke(null, new String[] {"Гайка", ""}, "en_us")); // английского нет: русское
        assertEquals("Bolt", pick.invoke(null, new String[] {"", "Bolt"}, "ru_ru")); // русского нет: английское
        assertNull(pick.invoke(null, new String[] {"", ""}, "ru_ru"));
        assertNull(pick.invoke(null, null, "ru_ru"));
    }
}
