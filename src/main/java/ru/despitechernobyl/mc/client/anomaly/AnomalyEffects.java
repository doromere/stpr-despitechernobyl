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
    /** Сколько секунд электра копит заряд до удара (для искр и коротких молний при зарядке). */
    private static final double ELECTRA_RAMP_SECONDS = 1.0;

    private static final Map<BlockPos, Long> TRIGGERS = new HashMap<>();
    private static final Map<BlockPos, Long> CHARGING = new HashMap<>();
    private static final Random RANDOM = new Random();
    private static final double AMBIENT_DISTANCE = 48.0;
    /** Состояние блока для «сухой листвы»: тёмно-бурые еловые доски. */
    private static final int LITTER_ID = Block.getStateId(Blocks.PLANKS.getStateFromMeta(1));
    /** Светлые обрывки (бумага, пластик): белая шерсть даёт мелкие белые кусочки. */
    private static final int CHIP_ID = Block.getStateId(Blocks.WOOL.getDefaultState());

    private AnomalyEffects() {
    }

    /** Аномалия в {@code pos} сработала (вызывается из пакета; можно звать с любого потока). */
    public static void trigger(final BlockPos pos, final int radius, final int event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            long now = AnomalyClock.nanoTime();
            switch (event) {
                case PacketAnomalyTrigger.VORTEX_CHARGE:
                    CHARGING.put(pos.toImmutable(), now);
                    break;
                case PacketAnomalyTrigger.ELECTRA_CHARGE:
                    CHARGING.put(pos.toImmutable(), now);
                    break;
                case PacketAnomalyTrigger.ELECTRA_DISCHARGE:
                    CHARGING.remove(pos);
                    TRIGGERS.put(pos.toImmutable(), now);
                    ElectraArcs.discharge(pos, radius);
                    spawnElectraDischarge(Minecraft.getMinecraft().world, pos, radius);
                    break;
                case PacketAnomalyTrigger.FRY_CHARGE:
                    CHARGING.put(pos.toImmutable(), now);
                    break;
                case PacketAnomalyTrigger.FRY_ERUPT:
                    CHARGING.remove(pos);
                    FryFlames.erupt(pos);
                    spawnFryBurst(Minecraft.getMinecraft().world, pos, radius);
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
        double t = (AnomalyClock.nanoTime() - start) / 1.0e9;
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
        double t = (AnomalyClock.nanoTime() - start) / 1.0e9;
        if (t > 30.0) {
            CHARGING.remove(pos); // сообщение о разряде потерялось: не держим закрутку вечно
            return 0.0;
        }
        return Math.min(1.0, t / SWIRL_RAMP_SECONDS);
    }

    /** Насколько электра «накопила заряд» 0..1 (0 в покое, за секунду зарядки растёт до 1). */
    public static double electraCharge(BlockPos pos) {
        Long start = CHARGING.get(pos);
        if (start == null) {
            return 0.0;
        }
        double t = (AnomalyClock.nanoTime() - start) / 1.0e9;
        if (t > 30.0) {
            CHARGING.remove(pos); // сообщение о разряде потерялось
            return 0.0;
        }
        return Math.min(1.0, t / ELECTRA_RAMP_SECONDS);
    }

    /** Насколько жарка «разогрелась» 0..1 (0 в покое, за {@link ru.despitechernobyl.core.anomaly.FryLook#CHARGE_SECONDS} секунды растёт до 1). */
    public static double fryCharge(BlockPos pos) {
        Long start = CHARGING.get(pos);
        if (start == null) {
            return 0.0;
        }
        double t = (AnomalyClock.nanoTime() - start) / 1.0e9;
        if (t > 30.0) {
            CHARGING.remove(pos); // сообщение о выбросе потерялось
            return 0.0;
        }
        return Math.min(1.0, t / ru.despitechernobyl.core.anomaly.FryLook.CHARGE_SECONDS);
    }

    /** Раз в тик: частицы у воронок и электр рядом с игроком. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.world == null || mc.player == null || mc.isGamePaused()) {
            return;
        }
        for (TileEntityAnomaly tile : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (tile.getKind() == TileEntityAnomaly.Kind.SPRINGBOARD || tile.getPos().distanceSq(mc.player.getPosition()) > AMBIENT_DISTANCE * AMBIENT_DISTANCE) {
                continue;
            }
            if (tile.getKind() == TileEntityAnomaly.Kind.VORTEX) {
                spawnVortexAmbient(mc.world, tile.getPos(), tile.getRadius(), chargeLevel(tile.getPos()));
            } else if (tile.getKind() == TileEntityAnomaly.Kind.FRY) {
                spawnFryAmbient(mc.world, tile.getPos(), tile.getRadius());
            }
        }
    }

    /**
     * Сила «ударного импульса» воронки 0..1 в этот момент (для купола бледной дымки в шейдере). По записи-референсу автора: в тихом состоянии
     * раз в две секунды вспыхивает слабый короткий импульс (быстро нарастает и плавно гаснет), после срабатывания импульсы частые и сильнее,
     * при разряде самый сильный. У каждой воронки своя фаза, чтобы соседние не мигали в такт.
     */
    public static double shock(BlockPos pos) {
        double charge = chargeLevel(pos);
        double now = AnomalyClock.nanoTime() / 1.0e9;
        double period = charge > 0.0 ? 0.75 : 2.0;
        double base = charge > 0.0 ? 0.8 + 0.2 * charge : 0.85;
        double phase = (pos.getX() * 0.37 + pos.getZ() * 0.61) % period;
        double u = ((now + phase) % period + period) % period;
        double env = u < 0.06 ? u / 0.06 : Math.exp(-(u - 0.06) * (charge > 0.0 ? 7.0 : 5.0));
        double value = base * env;
        double pulse = pulsePhase(pos);
        if (pulse >= 0.0) {
            value = Math.max(value, 1.0 - pulse * 0.8); // разряд: дымка вспыхивает сразу и держится
        }
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** Жарка вспыхнула: россыпь искр и горячих капель вверх из столба (само пламя рисует {@link FryFlames}). */
    private static void spawnFryBurst(World world, BlockPos pos, int radius) {
        if (world == null) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.15;
        double cz = pos.getZ() + 0.5;
        for (int i = 0; i < 14 + radius * 3; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(RANDOM.nextDouble()) * Math.max(0.5, radius * 0.5);
            world.spawnParticle(EnumParticleTypes.FLAME, cx + Math.cos(ang) * dist, cy, cz + Math.sin(ang) * dist,
                    Math.cos(ang) * 0.04, 0.18 + RANDOM.nextDouble() * 0.30, Math.sin(ang) * 0.04);
        }
        for (int i = 0; i < 6; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            world.spawnParticle(EnumParticleTypes.LAVA, cx + Math.cos(ang) * 0.4, cy + 0.5, cz + Math.sin(ang) * 0.4, 0.0, 0.0, 0.0);
        }
    }

    /** Жарка рядом с игроком раз в тик: пока горит, искры и дым вдоль столба; после горения дым поднимается ещё пару секунд; в покое редкая струйка дыма. */
    private static void spawnFryAmbient(World world, BlockPos pos, int radius) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5;
        double t = FryFlames.eruptSeconds(pos);
        double h = 3.0 + 0.35 * radius;
        if (t >= 0.0 && t < ru.despitechernobyl.core.anomaly.FryLook.ERUPT_SECONDS) {
            for (int i = 0; i < 2; i++) {
                double hh = RANDOM.nextDouble() * h * 0.9;
                world.spawnParticle(EnumParticleTypes.FLAME, cx + (RANDOM.nextDouble() - 0.5) * 0.5, cy + hh, cz + (RANDOM.nextDouble() - 0.5) * 0.5,
                        (RANDOM.nextDouble() - 0.5) * 0.03, 0.10 + RANDOM.nextDouble() * 0.12, (RANDOM.nextDouble() - 0.5) * 0.03);
            }
            if (RANDOM.nextInt(3) == 0) {
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, cx + (RANDOM.nextDouble() - 0.5) * 0.6, cy + h * (0.6 + 0.4 * RANDOM.nextDouble()),
                        cz + (RANDOM.nextDouble() - 0.5) * 0.6, 0.0, 0.05, 0.0);
            }
        } else if (t >= 0.0 && t < ru.despitechernobyl.core.anomaly.FryLook.ERUPT_SECONDS + 2.0) {
            if (RANDOM.nextInt(4) == 0) {
                world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, cx + (RANDOM.nextDouble() - 0.5) * 0.8, cy + 0.3 + RANDOM.nextDouble() * 1.5,
                        cz + (RANDOM.nextDouble() - 0.5) * 0.8, 0.0, 0.04, 0.0);
            }
        } else if (RANDOM.nextInt(60) == 0) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(RANDOM.nextDouble()) * Math.max(1.0, radius * 0.7);
            world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, cx + Math.cos(ang) * dist, cy + 0.1, cz + Math.sin(ang) * dist, 0.0, 0.03, 0.0);
        }
    }

    /** Разряд электры: несколько комьев земли подпрыгивают у центра (молнии, свет и ядро рисует {@link ElectraArcs}). */
    private static void spawnElectraDischarge(World world, BlockPos pos, int radius) {
        if (world == null) {
            return;
        }
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.2;
        double cz = pos.getZ() + 0.5;
        int dirtId = Block.getStateId(Blocks.DIRT.getDefaultState());
        for (int i = 0; i < 6 + radius; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(RANDOM.nextDouble()) * radius * 0.5;
            double speed = 0.03 + RANDOM.nextDouble() * 0.08;
            world.spawnParticle(EnumParticleTypes.BLOCK_DUST, cx + Math.cos(ang) * dist, cy, cz + Math.sin(ang) * dist,
                    Math.cos(ang) * speed, 0.12 + RANDOM.nextDouble() * 0.25, Math.sin(ang) * speed, dirtId);
        }
    }

    private static void spawnVortexAmbient(World world, BlockPos pos, int radius, double charge) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.1;
        double cz = pos.getZ() + 0.5;
        boolean active = charge > 0.0;
        double pullRadius = VortexRules.pullRadius(radius, GameplayConfig.anomaly.vortexPullRadiusScale);
        // по референсу в покое видно почти только редкие светлые обрывки (бумага, пластик), кружащие невысоко над землёй
        int chips = active ? 2 + (int) (charge * 4.0) : (world.getTotalWorldTime() % 7 == 0 ? 1 : 0);
        for (int i = 0; i < chips; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double reach = active ? pullRadius : Math.max(1.5, radius);
            double dist = (0.2 + RANDOM.nextDouble() * 0.8) * reach;
            double height = 0.15 + RANDOM.nextDouble() * (active ? 1.6 : 1.1);
            double tangent = (active ? 0.14 : 0.06) * (0.6 + 0.4 * (1.0 - dist / reach));
            double inward = active ? 0.06 + 0.10 * charge : 0.015;
            world.spawnParticle(EnumParticleTypes.BLOCK_DUST, cx + Math.cos(ang) * dist, cy + height, cz + Math.sin(ang) * dist,
                    Math.sin(ang) * tangent - Math.cos(ang) * inward, 0.045, -Math.cos(ang) * tangent - Math.sin(ang) * inward, CHIP_ID);
        }
        if (active) {
            // при зарядке добавляется пыль и сухая листва, летящие к центру
            int dust = 1 + (int) (charge * 4.0);
            for (int i = 0; i < dust; i++) {
                double ang = RANDOM.nextDouble() * Math.PI * 2.0;
                double dist = (0.25 + RANDOM.nextDouble() * 0.75) * pullRadius;
                double tangent = 0.14 * (0.6 + 0.4 * (1.0 - dist / pullRadius));
                double inward = 0.07 + 0.10 * charge;
                double sx = Math.sin(ang) * tangent - Math.cos(ang) * inward;
                double sz = -Math.cos(ang) * tangent - Math.sin(ang) * inward;
                double px = cx + Math.cos(ang) * dist;
                double pz = cz + Math.sin(ang) * dist;
                if (RANDOM.nextInt(3) == 0) {
                    world.spawnParticle(EnumParticleTypes.BLOCK_DUST, px, cy + RANDOM.nextDouble() * 1.4, pz, sx, 0.04, sz, LITTER_ID);
                } else {
                    world.spawnParticle(EnumParticleTypes.CLOUD, px, cy + RANDOM.nextDouble() * 0.8, pz, sx, 0.01, sz);
                }
            }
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
        // по референсу разряд это скорее бледная пыльная дымка, чем чёрный дым: серые клубы и комья земли
        for (int i = 0; i < 26 + radius * 5; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.06 + RANDOM.nextDouble() * 0.22;
            world.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, cx, cy + RANDOM.nextDouble() * 0.8, cz,
                    Math.cos(ang) * speed, 0.02 + RANDOM.nextDouble() * 0.08, Math.sin(ang) * speed);
        }
        for (int i = 0; i < 22 + radius * 5; i++) {
            double ang = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.12 + RANDOM.nextDouble() * 0.40;
            world.spawnParticle(EnumParticleTypes.BLOCK_DUST, cx, cy + RANDOM.nextDouble() * 0.8, cz,
                    Math.cos(ang) * speed, 0.22 + RANDOM.nextDouble() * 0.5, Math.sin(ang) * speed, i % 4 == 0 ? CHIP_ID : groundId);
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
