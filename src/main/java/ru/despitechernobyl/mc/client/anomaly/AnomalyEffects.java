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
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Что видно в момент срабатывания трамплина (по кадру из S.T.A.L.K.E.R.): облако серо-бурой пыли у земли, листья и обломки,
 * летящие вверх, и ударная волна в искажении воздуха (её рисует шейдер по времени, которое хранится здесь).
 */
@SideOnly(Side.CLIENT)
public final class AnomalyEffects {

    /** Сколько секунд длится кольцо ударной волны. */
    public static final double PULSE_SECONDS = 1.1;

    private static final Map<BlockPos, Long> TRIGGERS = new HashMap<>();
    private static final Random RANDOM = new Random();

    private AnomalyEffects() {
    }

    /** Аномалия в {@code pos} сработала (вызывается из пакета; можно звать с любого потока). */
    public static void trigger(final BlockPos pos, final int radius) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            TRIGGERS.put(pos.toImmutable(), System.nanoTime());
            spawnParticles(Minecraft.getMinecraft().world, pos, radius);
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
        int leavesId = Block.getStateId(Blocks.LEAVES.getDefaultState());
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
