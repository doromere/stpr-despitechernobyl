package ru.despitechernobyl.mc.artifact;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactLifetime;
import ru.despitechernobyl.core.artifact.ArtifactSpawnRules;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.emission.EmissionData;

/**
 * Появление артефактов в аномалиях (сервер), по решениям автора (2026-11-03):
 * <ul>
 * <li>только после выброса: когда выброс заканчивается, начинается «партия» ({@link #startBatch});</li>
 * <li>не сразу: у каждой загруженной аномалии при первой встрече бросается жребий ({@link #tick}); до {@code maxPerAnomaly} (4) артефактов,
 *     каждый со своей задержкой от начала партии (по умолчанию от 5 до 45 минут);</li>
 * <li>лежат на земле как обычные предметы, видны сразу, подбираются в сетку обычным подбором;</li>
 * <li>неподобранные исчезают за час до следующего выброса ({@link ArtifactLifetime}); сроком помечен каждый предмет, поэтому те, что лежали
 *     в выгруженной части мира, исчезнут при загрузке ({@link ArtifactEvents}).</li>
 * </ul>
 * Правила выбора в {@code core/artifact/}, числа в разделе {@code artifacts} файла gameplay.cfg. Работает только в главном мире и только
 * с аномалиями в загруженных частях мира (маркеры выгруженных частей не видны).
 */
public final class ArtifactSpawner {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    /** Метка в данных предмета-сущности: «этот артефакт создала раздача». */
    public static final String TAG = "DcEmissionArtifact";
    /** Тик мира, после которого такой предмет исчезает (0 или нет метки: без срока). */
    public static final String EXPIRE_TAG = "DcArtifactExpire";

    /** Как далеко вниз от маркера ищем землю (пух висит на потолке и спускается до пола). */
    private static final int MAX_FALL = 40;

    private ArtifactSpawner() {
    }

    private static World overworld(World any) {
        return any.getMinecraftServer() == null ? any : any.getMinecraftServer().getWorld(0);
    }

    /** Итог мгновенной раздачи командой: сколько аномалий было, сколько старых убрано, что и где появилось. */
    public static final class Result {
        public final int anomalies;
        public final int removed;
        public final List<String> placed = new ArrayList<>();

        Result(int anomalies, int removed) {
            this.anomalies = anomalies;
            this.removed = removed;
        }
    }

    // ------------------------------------------------------------------------------------------ партия после выброса

    /** Выброс закончился: старая партия кончается, начинается новая; сами артефакты появятся позже (см. {@link #tick}). */
    public static void onEmissionEnd(World world) {
        if (world.isRemote || !GameplayConfig.artifacts.spawnAfterEmission) {
            return;
        }
        startBatch(world);
    }

    /** Начинает новую партию (после выброса или командой оператора). Возвращает данные партии. */
    public static ArtifactData startBatch(World world) {
        World main = overworld(world);
        ArtifactData data = ArtifactData.get(main);
        int removed = GameplayConfig.artifacts.clearUnclaimed ? clearUnclaimed(main) : 0;
        long now = main.getTotalWorldTime();
        double secondsToWarning = EmissionData.get(main).getClock().secondsToWarning();
        long expire = ArtifactLifetime.expireTick(now, secondsToWarning, GameplayConfig.artifacts.vanishBeforeEmissionMinutes * 60.0);
        data.begin(now, expire);
        LOG.info("Artifacts: new batch, {} old removed, they vanish in {} min of world time", removed, (expire - now) / 20 / 60);
        tick(main);
        return data;
    }

    /**
     * Раз в несколько секунд: конец партии по сроку; жребий у новых аномалий; появление тех артефактов, чей час пришёл.
     * Вызывается из {@link ArtifactEvents} и командами оператора.
     */
    public static void tick(World world) {
        World main = overworld(world);
        if (main.isRemote) {
            return;
        }
        ArtifactData data = ArtifactData.get(main);
        if (!data.isActive()) {
            return;
        }
        long now = main.getTotalWorldTime();
        if (ArtifactLifetime.expired(data.getExpireTick(), now)) {
            int removed = GameplayConfig.artifacts.clearUnclaimed ? clearUnclaimed(main) : 0;
            data.end();
            LOG.info("Artifacts: the batch is over (an hour before the next emission), {} unclaimed removed", removed);
            return;
        }
        rollNewAnomalies(main, data, new Random());
        spawnDue(main, data, now, new Random());
    }

    /** Жребий для аномалий, которых в этой партии ещё не видели: сколько артефактов и когда. */
    private static void rollNewAnomalies(World world, ArtifactData data, Random random) {
        List<TileEntityAnomaly> fresh = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(world)) {
            if (!a.isInvalid() && a.getKind() != TileEntityAnomaly.Kind.BUBBLE_EXIT && !data.getRolled().contains(a.getPos().toLong())) {
                fresh.add(a);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        Collections.shuffle(fresh, random); // при нехватке лимита не всегда доставалось одним и тем же
        GameplayConfig.Artifacts cfg = GameplayConfig.artifacts;
        int budget = Math.max(0, cfg.maxPerEmission - data.getAssigned());
        for (TileEntityAnomaly a : fresh) {
            String kind = a.getKind().name().toLowerCase(Locale.ROOT);
            List<ArtifactSpawnRules.Pick> picks = ArtifactSpawnRules.plan(ArtifactCatalog.current(), Collections.singletonList(kind),
                    cfg.spawnChance, cfg.maxPerAnomaly, budget, cfg.delayMinMinutes * 60.0, Math.max(cfg.delayMinMinutes, cfg.delayMaxMinutes) * 60.0, random);
            budget -= picks.size();
            for (ArtifactSpawnRules.Pick p : picks) {
                data.getPending().add(new ArtifactData.Pending(a.getPos().toLong(), p.getSpec().getId(), data.getStartTick() + Math.round(p.getDelaySeconds() * 20.0)));
            }
            data.addAssigned(picks.size());
            data.getRolled().add(a.getPos().toLong());
        }
        data.markDirty();
    }

    /** Кладёт на землю артефакты, у которых пришло время и чья аномалия загружена. */
    private static int spawnDue(World world, ArtifactData data, long now, Random random) {
        int spawned = 0;
        boolean changed = false;
        for (Iterator<ArtifactData.Pending> it = data.getPending().iterator(); it.hasNext();) {
            ArtifactData.Pending p = it.next();
            if (p.due > now) {
                continue;
            }
            BlockPos pos = BlockPos.fromLong(p.pos);
            if (!world.isBlockLoaded(pos)) {
                continue; // подождём, пока игрок подойдёт
            }
            TileEntity te = world.getTileEntity(pos);
            ArtifactSpec spec = ArtifactCatalog.current().get(p.artifactId);
            if (te instanceof TileEntityAnomaly && spec != null) {
                if (place(world, (TileEntityAnomaly) te, spec, random, data.getExpireTick()) != null) {
                    spawned++;
                }
            }
            it.remove(); // аномалии уже нет или артефакт убран из справочника: задание снимается
            changed = true;
        }
        if (changed) {
            data.markDirty();
        }
        return spawned;
    }

    /** Сделать все ожидающие артефакты «созревшими» сейчас и разложить их (команда оператора). Возвращает, сколько появилось. */
    public static int forceDue(World world) {
        World main = overworld(world);
        ArtifactData data = ArtifactData.get(main);
        long now = main.getTotalWorldTime();
        for (ArtifactData.Pending p : data.getPending()) {
            p.due = now;
        }
        data.markDirty();
        return data.isActive() ? spawnDue(main, data, now, new Random()) : 0;
    }

    /** Закончить партию и убрать всё неподобранное (команда оператора). */
    public static int endBatch(World world) {
        World main = overworld(world);
        int removed = clearUnclaimed(main);
        ArtifactData.get(main).end();
        return removed;
    }

    // ------------------------------------------------------------------------------------------ мгновенная раздача (команда)

    /** Раздаёт по одному артефакту загруженным аномалиям сразу, без задержки (проверка командой /dc artifact spawn). */
    public static Result spawnAll(World world, double chance, int maxCount, Random random) {
        World main = overworld(world);
        int removed = GameplayConfig.artifacts.clearUnclaimed ? clearUnclaimed(main) : 0;
        List<TileEntityAnomaly> anomalies = new ArrayList<>();
        List<String> kinds = new ArrayList<>();
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(main)) {
            if (a.isInvalid() || a.getKind() == TileEntityAnomaly.Kind.BUBBLE_EXIT) {
                continue; // выход пузыря это метка, а не аномалия
            }
            anomalies.add(a);
            kinds.add(a.getKind().name().toLowerCase(Locale.ROOT));
        }
        Result result = new Result(anomalies.size(), removed);
        ArtifactData data = ArtifactData.get(main);
        long expire = data.isActive() ? data.getExpireTick() : 0L;
        for (ArtifactSpawnRules.Pick pick : ArtifactSpawnRules.plan(ArtifactCatalog.current(), kinds, chance, maxCount, random)) {
            TileEntityAnomaly a = anomalies.get(pick.getAnomalyIndex());
            EntityItem item = place(main, a, pick.getSpec(), random, expire);
            if (item != null) {
                result.placed.add(pick.getSpec().getId().substring(pick.getSpec().getId().indexOf(':') + 1) + "@" + (int) item.posX + "," + (int) item.posY + "," + (int) item.posZ);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------------------------------ предметы на земле

    /** Кладёт артефакт на землю в аномалии {@code a}; null, если предмета нет в игре. {@code expireTick} 0: без срока. */
    public static EntityItem place(World world, TileEntityAnomaly a, ArtifactSpec spec, Random random, long expireTick) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(spec.getId()));
        if (item == null) {
            LOG.warn("Artifact {} has no item in the game", spec.getId());
            return null;
        }
        BlockPos ground = groundBelow(world, a.getPos());
        // небольшой разброс, чтобы артефакты лежали не стопкой, но в зоне аномалии
        double spread = Math.min(1.0, Math.max(0.0, a.getRadius() * 0.2));
        double x = ground.getX() + 0.5 + (random.nextDouble() * 2.0 - 1.0) * spread;
        double z = ground.getZ() + 0.5 + (random.nextDouble() * 2.0 - 1.0) * spread;
        EntityItem entity = new EntityItem(world, x, ground.getY() + 0.25, z, new ItemStack(item));
        entity.motionX = 0.0;
        entity.motionY = 0.0;
        entity.motionZ = 0.0;
        entity.setDefaultPickupDelay();
        entity.setNoDespawn(); // лежит, пока не подберут или пока не выйдет срок
        entity.getEntityData().setBoolean(TAG, true);
        if (expireTick > 0L) {
            entity.getEntityData().setLong(EXPIRE_TAG, expireTick);
        }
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

    /** Убирает неподобранные артефакты раздачи, которые лежат в загруженной части мира. Возвращает сколько убрано. */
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

    /** Сколько неподобранных артефактов раздачи сейчас лежит в загруженной части мира. */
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
