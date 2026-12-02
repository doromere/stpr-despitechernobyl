package ru.despitechernobyl.mc.init;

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
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.core.PropDefinition;
import ru.despitechernobyl.mc.block.BlockLootContainer;
import ru.despitechernobyl.mc.block.BlockProp;
import ru.despitechernobyl.core.ContainerType;

/** Все блоки мода и их предметы-блоки. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ModBlocks {

    public static final Block WOODEN_CRATE = new BlockLootContainer(ContainerType.WOODEN_CRATE,
            new double[] {0.280, 0.0, 0.060, 0.720, 0.240, 0.940}); // модель box_1 (коробка из tools/glb_to_block_model.py)
    public static final Block METAL_LOCKER = new BlockLootContainer(ContainerType.METAL_LOCKER,
            new double[] {0.258, 0.0, 0.288, 0.742, 0.225, 0.712}); // модель box_3 (синий металлический ящик)
    public static final Block MILITARY_CRATE = new BlockLootContainer(ContainerType.MILITARY_CRATE,
            new double[] {0.079, 0.0, 0.060, 0.921, 0.806, 0.940}); // модель box_4 (большой военный деревянный ящик)
    public static final Block RADIATION_ZONE = new ru.despitechernobyl.mc.block.BlockRadiationZone();
    public static final Block OFFICIAL_STASH = new ru.despitechernobyl.mc.block.BlockOfficialStash();
    public static final Block WORKBENCH = new ru.despitechernobyl.mc.block.BlockWorkbench();
    public static final Block WORKBENCH_PART = new ru.despitechernobyl.mc.block.BlockWorkbenchPart();
    public static final Block ANOMALY_SPRINGBOARD = new ru.despitechernobyl.mc.block.BlockAnomalySpringboard();
    public static final Block ANOMALY_VORTEX = new ru.despitechernobyl.mc.block.BlockAnomalyVortex();
    public static final Block ANOMALY_ELECTRA = new ru.despitechernobyl.mc.block.BlockAnomalyElectra();
    public static final Block ANOMALY_FRY = new ru.despitechernobyl.mc.block.BlockAnomalyFry();
    public static final Block ANOMALY_WHIRL = new ru.despitechernobyl.mc.block.BlockAnomalyWhirl();
    public static final Block ANOMALY_FUZZ = new ru.despitechernobyl.mc.block.BlockAnomalyFuzz();
    public static final Block ANOMALY_PLASMA = new ru.despitechernobyl.mc.block.BlockAnomalyPlasma();
    public static final Block ANOMALY_PSI_WALL = new ru.despitechernobyl.mc.block.BlockAnomalyPsiWall();
    public static final Block ANOMALY_BUBBLE = new ru.despitechernobyl.mc.block.BlockAnomalySpaceBubble();
    public static final Block BUBBLE_EXIT = new ru.despitechernobyl.mc.block.BlockBubbleExit();
    public static final Block ANOMALY_PENDULUM = new ru.despitechernobyl.mc.block.BlockAnomalyPendulum();
    public static final Block ANOMALY_STEAM = new ru.despitechernobyl.mc.block.BlockAnomalySteam();
    public static final Block ANOMALY_KISSEL = new ru.despitechernobyl.mc.block.BlockAnomalyKissel(false);
    public static final Block ANOMALY_KISSEL_CYAN = new ru.despitechernobyl.mc.block.BlockAnomalyKissel(true);

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final Block[] ALL = buildAll();

    private static final Item[] ITEM_BLOCKS = buildItemBlocks();

    private static Block[] buildAll() {
        List<Block> all = new ArrayList<>();
        all.add(WOODEN_CRATE);
        all.add(METAL_LOCKER);
        all.add(MILITARY_CRATE);
        all.add(OFFICIAL_STASH);
        all.add(RADIATION_ZONE);
        all.add(ANOMALY_SPRINGBOARD);
        all.add(ANOMALY_VORTEX);
        all.add(ANOMALY_ELECTRA);
        all.add(ANOMALY_FRY);
        all.add(ANOMALY_WHIRL);
        all.add(ANOMALY_KISSEL);
        all.add(ANOMALY_FUZZ);
        all.add(ANOMALY_PLASMA);
        all.add(ANOMALY_PSI_WALL);
        all.add(ANOMALY_BUBBLE);
        all.add(BUBBLE_EXIT);
        all.add(ANOMALY_PENDULUM);
        all.add(ANOMALY_STEAM);
        all.add(ANOMALY_KISSEL_CYAN);
        all.add(WORKBENCH);
        all.add(WORKBENCH_PART);
        for (PropDefinition prop : loadProps()) {
            all.add(new BlockProp(prop));
        }
        return all.toArray(new Block[0]);
    }

    private static Item[] buildItemBlocks() {
        Item[] items = new Item[ALL.length];
        for (int i = 0; i < ALL.length; i++) {
            items[i] = (ALL[i] == WORKBENCH ? new ru.despitechernobyl.mc.item.ItemBlockWorkbench(ALL[i]) : new ItemBlock(ALL[i]))
                    .setRegistryName(ALL[i].getRegistryName());
        }
        return items;
    }

    /**
     * Читает список блоков-декораций из assets/despitechernobyl/props.json.
     * Файл ведёт инструмент tools/prepare_obj.py; ошибки в записях не ломают игру, запись просто пропускается.
     */
    private static List<PropDefinition> loadProps() {
        List<PropDefinition> result = new ArrayList<>();
        try (InputStream in = ModBlocks.class.getResourceAsStream("/assets/" + Reference.MOD_ID + "/props.json")) {
            if (in == null) {
                return result;
            }
            JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray array = root.has("props") ? root.getAsJsonArray("props") : new JsonArray();
            Set<String> seen = new HashSet<>();
            for (JsonElement element : array) {
                JsonObject entry = element.getAsJsonObject();
                double[] bounds = null;
                if (entry.has("bounds")) {
                    JsonArray b = entry.getAsJsonArray("bounds");
                    bounds = new double[b.size()];
                    for (int k = 0; k < b.size(); k++) {
                        bounds[k] = b.get(k).getAsDouble();
                    }
                }
                String[] error = new String[1];
                PropDefinition def = PropDefinition.create(
                        entry.has("name") ? entry.get("name").getAsString() : null, bounds, error);
                if (def == null) {
                    LOG.warn("props.json: skipped an entry: {}", error[0]);
                } else if (!seen.add(def.getName())) {
                    LOG.warn("props.json: duplicate prop '{}' skipped", def.getName());
                } else {
                    result.add(def);
                }
            }
        } catch (Exception e) {
            LOG.error("props.json could not be read, props are disabled", e);
        }
        return result;
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(ALL);
    }

    @SubscribeEvent
    public static void registerItemBlocks(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(ITEM_BLOCKS);
    }

    /** Нужно клиенту для регистрации моделей. */
    public static Item[] getItemBlocks() {
        return ITEM_BLOCKS.clone();
    }

    private ModBlocks() {
    }
}
