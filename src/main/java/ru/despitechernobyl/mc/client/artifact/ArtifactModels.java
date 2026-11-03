package ru.despitechernobyl.mc.client.artifact;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.model.ArtifactModelData;
import ru.despitechernobyl.mc.artifact.model.ArtifactModelJson;

/**
 * Загруженные 3D-модели артефактов. Файл {@code assets/despitechernobyl/artifact_models/<имя>.json} (его делает
 * {@code tools/prepare_artifact_model.py}) подхватывается сам: достаточно положить его и текстуры {@code textures/artifact_models/<имя>_N.png}.
 * Нет файла (или он повреждён, причина пишется в журнал один раз) значит артефакт на земле рисуется обычным значком.
 * Модели читаются при первом показе и забываются при перезагрузке ресурсов (F3+T).
 */
@SideOnly(Side.CLIENT)
public final class ArtifactModels {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final Map<String, Loaded> CACHE = new HashMap<>();

    /** Модель вместе с адресами текстур и номерами списков рисования частей (заводятся при первом показе). */
    static final class Loaded {
        final ArtifactModelData data;
        final List<ResourceLocation> textures = new ArrayList<>();
        /** Номер списка OpenGL для каждой части с неизменной формой (0: ещё не собран или часть считается на процессоре). */
        final int[] lists;
        /** Буферы для частей, форма которых меняется (скелет или формы-ключи). */
        final float[][] positions;
        final float[][] normals;

        Loaded(ArtifactModelData data) {
            this.data = data;
            for (String t : data.getTextures()) {
                textures.add(new ResourceLocation(Reference.MOD_ID, "textures/" + t));
            }
            int n = data.getParts().size();
            lists = new int[n];
            positions = new float[n][];
            normals = new float[n][];
        }
    }

    private ArtifactModels() {
    }

    /** Модель для предмета на земле или null (не артефакт, моделей нет, файл не читается). */
    static Loaded forStack(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return null;
        }
        String id = stack.getItem().getRegistryName().toString();
        if (!ArtifactCatalog.current().isArtifact(id)) {
            return null;
        }
        if (CACHE.containsKey(id)) {
            return CACHE.get(id);
        }
        Loaded loaded = load(stack.getItem().getRegistryName().getResourcePath());
        CACHE.put(id, loaded);
        return loaded;
    }

    private static Loaded load(String name) {
        ResourceLocation file = new ResourceLocation(Reference.MOD_ID, "artifact_models/" + name + ".json");
        try (IResource res = Minecraft.getMinecraft().getResourceManager().getResource(file)) {
            ArtifactModelData data = ArtifactModelJson.parse(res.getInputStream());
            LOG.info("Artifact model {}: {} parts, {} triangles, {} frames", name, data.getParts().size(), data.triangleCount(), data.getFrames());
            return new Loaded(data);
        } catch (FileNotFoundException e) {
            return null; // модели нет: рисуется значок
        } catch (IOException | RuntimeException e) {
            LOG.error("Artifact model {} could not be read, the flat icon is used: {}", name, e.toString());
            return null;
        }
    }

    /** Забыть всё загруженное (перезагрузка ресурсов); списки рисования освобождаются. */
    public static void clear() {
        for (Loaded l : CACHE.values()) {
            if (l == null) {
                continue;
            }
            for (int id : l.lists) {
                if (id != 0) {
                    net.minecraft.client.renderer.GLAllocation.deleteDisplayLists(id);
                }
            }
        }
        CACHE.clear();
    }
}
