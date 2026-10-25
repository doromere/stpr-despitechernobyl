package ru.despitechernobyl.mc.client.anomaly;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.VortexRules;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.PacketAnomalyTrigger;

/**
 * Что видно при работе аномалий.
 * Трамплин (по кадру из S.T.A.L.K.E.R.): облако серо-бурой пыли у земли, листья и обломки, летящие вверх, и ударная волна в искажении воздуха.
 * Воронка (по статье энциклопедии): в покое над ней кружат листья и пыль, воздух закручен; после срабатывания закрутка нарастает, листья
 * и пыль летят к центру; при разряде тёмное облако, обломки и ударная волна.
 * Ударную волну и закрутку рисует шейдер по времени, которое хранится здесь.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class AnomalyEffects {

    /** Сколько секунд длится кольцо ударной волны. */
    public static final double PULSE_SECONDS = 1.1;
    /** Сколько секунд нарастает закрутка воронки до максимума (как заряд в настройках, но для вида хватает общего числа). */
    private static final double SWIRL_RAMP_SECONDS = 2.5;

    private static final Map<BlockPos, Long> TRIGGERS = new HashMap<>();
    private static final Map<BlockPos, Long> CHARGING = new HashMap<>();
    private static final Random RANDOM = new Random();
    private static final double AMBIENT_DISTANCE = 48.0;
    /** Состояние блока для «сухой листвы»: тёмно-бурые еловые доски. */
    private static final int LITTER_ID = Block.getStateId(Blocks.PLANKS.getStateFromMeta(1));

    private AnomalyEffects() {
    }

    /** Аномалия в {@code pos} сработала (вызывается из пакета; можно звать с любого потока). */
    public static void trigger(final BlockPos pos, final int radius, final int event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            long now = System.nanoTime();
            switch (event) {
                case PacketAnomalyTrigger.VORTEX_CHARGE:
                    CHARGING.put(pos.toImmutable(), now);
                    break;
                case PacketAnomalyTrigger.VORTEX_DISCHARGE:
                    CHARGING.remove(pos);
                    TRIGGERS.put(pos.toImmutable(), now);
                    spawnDischarge(Minecraft.getMinecraft().world, pos, radius);
                    break;
                default:
                    TRIGGERS.put(pos.toImmutable(), now);
                    spawnParticles(Minecraft.getMinecraft().world, pos, radius);
                    break;
            }
        });
    }

    /** Фаза ударной волны 0..1 (расходится от центра к краю), или -1, если волны сейчас нет. */
    public static double pulsePhase(BlockPos pos) {
        Long start = TRIGGERS.get(pos);
        if (start == null) {
            return -1.0;
        }
        double t = (System.nanoTime() - start) / 1.0e9;
        if (t > PULSE_SECONDS) {
            TRIGGERS.remove(pos);
            return -1.0;
        }
        return t / PULSE_SECONDS;
    }

    /** Насколько воронка «разогналась» (0 в покое, растёт до 1 за зарядку). */
    public static double chargeLevel(BlockPos pos) {
        Long start = CHARGING.get(pos);
        if (start == null) {
            return 0.0;
        }
        double t = (System.nanoTime() - start) / 1.0e9;
        if (t > 30.0) {
            CHARGING.remove(pos); // сообщение о разряде потерялось: не держим закрутку вечно
            return 0.0;
        }
        return Math.min(1.0, t / SWIRL_RAMP_SECONDS);
    }

    /** Раз в тик: листья и пыль, кружащие над воронками рядом с игроком. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.world == null || mc.player == null || mc.isGamePaused()) {
            return;
        }
        for (TileEntityAnomaly tile : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (tile.getKind() != TileEntityAnomaly.Kind.VORTEX || tile.getPos().distanceSq(mc.player.getPosition()) > AMBIENT_DISTANCE * AMBIENT_DISTANCE) {
                continue;
            }
            spawnVortexAmbient(mc.world, tile.getPos(), tile.getRadius(), chargeLevel(tile.getPos()));
            spawnCoreSparks(mc.world, tile.getPos(), chargeLevel(tile.getPos()));
        }
    }

    private static void spawnVortexAmbient(World world, BlockPos pos, int radius, double charge) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.1;
        double cz = pos.getZ() + 0.5;
        boolean active = charge > 0.0;
        double pullRadius = VortexRules.pullRadius(radius, GameplayConfig.anomaly.vortexPullRadiusScale);
        int leavesId = LITTER_ID; // сухая листва и щепки (у листьев в частицах нет окраски, они были бы чёрными)
        // в покое немного, при зарядке много
        int count = active ? 3 + (int) (charge * 6.0) : (world.getTotalWorldTime() % 2 == 0 ? 1 : 0);
        for (int i = 0; i < count; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double reach = active ? pullRadius : Math.max(1.5, radius);
            double dist = (0.25 + RANDOM.nextDouble() * 0.75) * reach;
            double height = RANDOM.nextDouble() * (active ? 1.8 : 1.2);
            // по часовой стрелке и к центру; при зарядке быстрее и сильнее к центру
            double tangent = (active ? 0.16 : 0.07) * (0.6 + 0.4 * (1.0 - dist / reach));
            double inward = active ? 0.07 + 0.10 * charge : 0.02;
            double sx = Math.sin(ang) * tangent - Math.cos(ang) * inward;
            double sz = -Math.cos(ang) * tangent - Math.sin(ang) * inward;
            double px = cx + Math.cos(ang) * dist;
            double pz = cz + Math.sin(ang) * dist;
            if (RANDOM.nextInt(3) == 0) {
                world.spawnParticle(EnumParticleTypes.BLOCK_DUST, px, cy + height, pz, sx, 0.04, sz, leavesId);
            } else {
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, px, cy + height * 0.5, pz, sx, 0.01, sz);
            }
        }
    }

    /** Фиолетовые искры (частицы портала) летят к ядру воронки: в покое редко, при зарядке потоком. */
    private static void spawnCoreSparks(World world, BlockPos pos, double charge) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.0;
        double cz = pos.getZ() + 0.5;
        int count = charge > 0.0 ? 2 + (int) (charge * 4.0) : (world.getTotalWorldTime() % 3 == 0 ? 1 : 0);
        for (int i = 0; i < count; i++) {
            double ox = (RANDOM.nextDouble() - 0.5) * 2.4;
            double oy = (RANDOM.nextDouble() - 0.5) * 1.8;
            double oz = (RANDOM.nextDouble() - 0.5) * 2.4;
            // частица портала стартует со смещением и летит в заданную точку: рисует поток к центру
            world.spawnParticle(EnumParticleTypes.PORTAL, cx, cy, cz, ox, oy, oz);
        }
    }

    /** Разряд воронки: тёмное облако, обломки (комья земли и «останки»), разлетающиеся от центра. */
    private static void spawnDischarge(World world, BlockPos pos, int radius) {
        if (world == null) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.3;
        double cz = pos.getZ() + 0.5;
        IBlockState ground = world.getBlockState(pos.down());
        if (ground.getBlock() == Blocks.AIR) {
            ground = Blocks.DIRT.getDefaultState();
        }
        int groundId = Block.getStateId(ground);
        int soulId = Block.getStateId(Blocks.SOUL_SAND.getDefaultState());
        for (int i = 0; i < 40 + radius * 8; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.08 + RANDOM.nextDouble() * 0.30;
            world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, cx, cy + RANDOM.nextDouble() * 0.8, cz,
                    Math.cos(ang) * speed, 0.02 + RANDOM.nextDouble() * 0.10, Math.sin(ang) * speed);
        }
        for (int i = 0; i < 24 + radius * 6; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.15 + RANDOM.nextDouble() * 0.45;
            world.spawnParticle(EnumParticleTypes.BLOCK_DUST, cx, cy + RANDOM.nextDouble() * 0.8, cz,
                    Math.cos(ang) * speed, 0.25 + RANDOM.nextDouble() * 0.55, Math.sin(ang) * speed, i % 3 == 0 ? soulId : groundId);
        }
    }

    private static void spawnParticles(World world, BlockPos pos, int radius) {
        if (world == null) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.1;
        double cz = pos.getZ() + 0.5;
        IBlockState ground = world.getBlockState(pos.down());
        if (ground.getBlock() == Blocks.AIR) {
            ground = Blocks.DIRT.getDefaultState();
        }
        int groundId = Block.getStateId(ground);
        int leavesId = LITTER_ID;
        // пыль: низкое широкое облако, расползается по земле и медленно поднимается
        int puffs = 18 + radius * 8;
        for (int i = 0; i < puffs; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double dist = RANDOM.nextDouble() * radius * 0.9;
            double speed = 0.04 + RANDOM.nextDouble() * 0.10;
            world.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, cx + Math.cos(ang) * dist, cy + RANDOM.nextDouble() * 0.4, cz + Math.sin(ang) * dist,
                    Math.cos(ang) * speed, 0.02 + RANDOM.nextDouble() * 0.06, Math.sin(ang) * speed);
        }
        // комья земли и сухие листья: летят вверх и в стороны, закручиваются
        int bits = 14 + radius * 6;
        for (int i = 0; i < bits; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double dist = RANDOM.nextDouble() * radius * 0.8;
            double up = 0.35 + RANDOM.nextDouble() * 0.9;
            double side = 0.03 + RANDOM.nextDouble() * 0.16;
            world.spawnParticle(EnumParticleTypes.BLOCK_DUST, cx + Math.cos(ang) * dist, cy + 0.2, cz + Math.sin(ang) * dist,
                    Math.cos(ang + 1.2) * side, up, Math.sin(ang + 1.2) * side, i % 3 == 0 ? leavesId : groundId);
        }
    }
}
