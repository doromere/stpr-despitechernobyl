package ru.despitechernobyl.mc.artifact;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpawnRules;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Появление артефактов в аномалиях (сервер). После выброса в каждой загруженной аномалии с шансом из настроек появляется один артефакт
 * из тех, что подходят к её виду ({@code spawn} в artifacts.json): лежит на земле в аномалии как обычный предмет, виден сразу и подбирается
 * в сетку инвентаря обычным подбором. Предметы помечены (метка {@link #TAG}), чтобы при следующем выбросе убрать неподобранные и не
 * заваливать мир. Правила выбора в {@code core/artifact/ArtifactSpawnRules}, числа в разделе {@code artifacts} файла gameplay.cfg.
 * Работает только с аномалиями в загруженных частях мира (маркеры выгруженных частей не видны).
 */
public final class ArtifactSpawner {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    /** Метка в данных предмета-сущности: «этот артефакт создал выброс». */
    public static final String TAG = "DcEmissionArtifact";

    /** Как далеко вниз от маркера ищем землю (пух висит на потолке и спускается до пола). */
    private static final int MAX_FALL = 40;

    private ArtifactSpawner() {
    }

    /** Итог одной раздачи: сколько аномалий было, сколько артефактов появилось и где. */
    public static final class Result {
        public final int anomalies;
        public final int removed;
        public final List<String> placed = new ArrayList<>();

        Result(int anomalies, int removed) {
            this.anomalies = anomalies;
            this.removed = removed;
        }
    }

    /** Выброс закончился: по настройкам убираем старые неподобранные и раздаём новые. */
    public static void onEmissionEnd(World world) {
        if (world.isRemote || !GameplayConfig.artifacts.spawnAfterEmission) {
            return;
        }
        Result r = spawnAll(world, GameplayConfig.artifacts.spawnChance, GameplayConfig.artifacts.maxPerEmission, new Random());
        LOG.info("Artifacts after emission: {} anomalies loaded, {} old removed, {} artifacts placed {}", r.anomalies, r.removed, r.placed.size(), r.placed);
    }

    /** Раздаёт артефакты по загруженным аномалиям мира (также вызывается командой /dc artifact spawn). */
    public static Result spawnAll(World world, double chance, int maxCount, Random random) {
        int removed = GameplayConfig.artifacts.clearUnclaimed ? clearUnclaimed(world) : 0;
        List<TileEntityAnomaly> anomalies = new ArrayList<>();
        List<String> kinds = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(world)) {
            if (a.isInvalid() || a.getKind() == TileEntityAnomaly.Kind.BUBBLE_EXIT) {
                continue; // выход пузыря это метка, а не аномалия
            }
            anomalies.add(a);
            kinds.add(a.getKind().name().toLowerCase(Locale.ROOT));
        }
        Result result = new Result(anomalies.size(), removed);
        for (ArtifactSpawnRules.Pick pick : ArtifactSpawnRules.plan(ArtifactCatalog.current(), kinds, chance, maxCount, random)) {
            TileEntityAnomaly a = anomalies.get(pick.getAnomalyIndex());
            EntityItem item = place(world, a, pick.getSpec(), random);
            if (item != null) {
                result.placed.add(pick.getSpec().getId().substring(pick.getSpec().getId().indexOf(':') + 1) + "@" + (int) item.posX + "," + (int) item.posY + "," + (int) item.posZ);
            }
        }
        return result;
    }

    /** Кладёт артефакт на землю в аномалии {@code a}; null, если предмета нет в игре. */
    public static EntityItem place(World world, TileEntityAnomaly a, ArtifactSpec spec, Random random) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(spec.getId()));
        if (item == null) {
            LOG.warn("Artifact {} has no item in the game", spec.getId());
            return null;
        }
        BlockPos ground = groundBelow(world, a.getPos());
        // небольшой разброс, чтобы артефакт лежал не точно в центре аномалии, но в её зоне
        double spread = Math.min(1.0, Math.max(0.0, a.getRadius() * 0.2));
        double x = ground.getX() + 0.5 + (random.nextDouble() * 2.0 - 1.0) * spread;
        double z = ground.getZ() + 0.5 + (random.nextDouble() * 2.0 - 1.0) * spread;
        EntityItem entity = new EntityItem(world, x, ground.getY() + 0.25, z, new ItemStack(item));
        entity.motionX = 0.0;
        entity.motionY = 0.0;
        entity.motionZ = 0.0;
        entity.setDefaultPickupDelay();
        entity.setNoDespawn(); // лежит, пока не подберут или пока следующий выброс не уберёт неподобранное
        entity.getEntityData().setBoolean(TAG, true);
        world.spawnEntity(entity);
        return entity;
    }

    /** Блок над землёй под маркером (или сам маркер, если стоит на земле). */
    static BlockPos groundBelow(World world, BlockPos from) {
        BlockPos p = from;
        for (int i = 0; i < MAX_FALL && p.getY() > 1; i++) {
            if (world.getBlockState(p.down()).getMaterial().blocksMovement()) {
                break;
            }
            p = p.down();
        }
        return p;
    }

    /** Убирает артефакты прошлых выбросов, которые лежат неподобранными в загруженной части мира. Возвращает сколько убрано. */
    public static int clearUnclaimed(World world) {
        int n = 0;
        for (Entity e : new ArrayList<>(world.loadedEntityList)) {
            if (e instanceof EntityItem && !e.isDead && e.getEntityData().getBoolean(TAG)) {
                e.setDead();
                n++;
            }
        }
        return n;
    }

    /** Сколько неподобранных артефактов выброса сейчас лежит в загруженной части мира. */
    public static int countUnclaimed(World world) {
        int n = 0;
        for (Entity e : new ArrayList<>(world.loadedEntityList)) {
            if (e instanceof EntityItem && !e.isDead && e.getEntityData().getBoolean(TAG)) {
                n++;
            }
        }
        return n;
    }
}
