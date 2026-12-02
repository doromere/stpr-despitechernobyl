package ru.despitechernobyl.mc.artifact;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Защита от разрыва (свойство артефактов в контейнере): режет урон от ударов мобов вблизи (когти, зубы, удар), как «разрыв» в S.T.A.L.K.E.R.
 * Не действует на стрелы и снаряды (их режет пулестойкость), огонь, взрывы, аномалии и заражения (у них свои защиты) и на удары других игроков.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArtifactDamageHandler {

    private ArtifactDamageHandler() {
    }

    /** Это удар моба вблизи (разрыв)? */
    static boolean isRupture(DamageSource source) {
        return source != null && !source.isProjectile() && !source.isFireDamage() && !source.isExplosion() && !source.isMagicDamage()
                && source.getTrueSource() instanceof EntityLiving && !(source.getTrueSource() instanceof EntityPlayer);
    }

    /** Урон после защиты от разрыва: на сколько процентов защита, на столько и режется. */
    public static float reduce(float amount, double resistPercent) {
        return resistPercent <= 0.0 || amount <= 0.0F ? amount : (float) (amount * (1.0 - Math.min(90.0, resistPercent) / 100.0));
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.isCanceled() || !isRupture(event.getSource())) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of((EntityPlayerMP) event.getEntityLiving());
        if (inv == null) {
            return;
        }
        double resist = inv.getLoadout().artifactRuptureResist();
        if (event.getAmount() > 0.0F && resist > 0.0) {
            ArtifactWearHandler.wearStat((EntityPlayerMP) event.getEntityLiving(),
                    ru.despitechernobyl.core.artifact.ArtifactStat.RUPTURE_RESIST,
                    ru.despitechernobyl.core.artifact.ArtifactWear.COMBAT_HIT_WEAR);
        }
        event.setAmount(reduce(event.getAmount(), resist));
    }
}
