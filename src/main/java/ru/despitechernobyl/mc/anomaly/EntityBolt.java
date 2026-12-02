package ru.despitechernobyl.mc.anomaly;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Болт: металлическая гайка, которую бросают в аномалии, чтобы проверить, где они (как в играх серии). Летит дугой, при ударе о землю
 * или существо не наносит урона, замирает и ещё около секунды лежит (за это время аномалия успевает его заметить), потом исчезает.
 * Аномалии реагируют на болт как на любую цель: трамплин подбрасывает его, воронка втягивает и запускается.
 */
public class EntityBolt extends EntityThrowable {

    private static final int LANDED_TICKS = 24;

    private int landed;

    public EntityBolt(World world) {
        super(world);
        setSize(0.2F, 0.2F);
    }

    public EntityBolt(World world, EntityLivingBase thrower) {
        super(world, thrower);
        setSize(0.2F, 0.2F);
    }

    @Override
    protected float getGravityVelocity() {
        return 0.05F;
    }

    @Override
    public void onUpdate() {
        if (!world.isRemote && (ticksExisted % 4 == 0) && getThrower() instanceof net.minecraft.entity.player.EntityPlayerMP) {
            ru.despitechernobyl.mc.quest.QuestService.onBoltAt(
                    (net.minecraft.entity.player.EntityPlayerMP) getThrower(), posX, posY, posZ);
        }
        if (landed > 0) {
            // лежит на месте и ждёт: двигаться не надо, но аномалии продолжают видеть его (и могут подбросить или втянуть)
            landed++;
            if (!world.isRemote && landed > LANDED_TICKS) {
                setDead();
            }
            if (Math.abs(motionX) > 1.0e-3 || Math.abs(motionY) > 1.0e-3 || Math.abs(motionZ) > 1.0e-3) {
                landed = 0; // аномалия подхватила: летит снова
            } else {
                return;
            }
        }
        super.onUpdate();
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        if (result.typeOfHit == RayTraceResult.Type.ENTITY && result.entityHit == getThrower()) {
            return;
        }
        motionX = 0.0;
        motionY = 0.0;
        motionZ = 0.0;
        landed = 1;
        if (!world.isRemote && getThrower() instanceof net.minecraft.entity.player.EntityPlayerMP) {
            ru.despitechernobyl.mc.quest.QuestService.onBoltAt(
                    (net.minecraft.entity.player.EntityPlayerMP) getThrower(), posX, posY, posZ);
        }
        if (world.isRemote) {
            for (int i = 0; i < 3; i++) {
                world.spawnParticle(net.minecraft.util.EnumParticleTypes.CRIT, posX, posY, posZ, (rand.nextDouble() - 0.5) * 0.1, 0.05, (rand.nextDouble() - 0.5) * 0.1);
            }
        }
    }

    /** Скорость броска из настроек. */
    public static float throwSpeed() {
        return (float) GameplayConfig.anomaly.boltThrowSpeed;
    }
}
