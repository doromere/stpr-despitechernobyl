package ru.despitechernobyl.mc.inventory;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;

/**
 * Действие улучшений брони (сервер): пулестойкость режет урон от стрел и снарядов, модификация «стимуляция свёртывания крови» понемногу
 * возвращает здоровье. Числа считает ядро ({@code ArmorStats}). Для будущих пуль оружия то же правило: {@link #reduce}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArmorUpgradeHandler {

    private ArmorUpgradeHandler() {
    }

    /** Урон после пулестойкости игрока: на сколько процентов режется, столько и убирается. Оружие будет звать это для своих пуль. */
    public static float reduce(EntityPlayerMP player, float amount) {
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null || amount <= 0.0F) {
            return amount;
        }
        double resist = inv.bulletResistance();
        if (resist <= 0.0) {
            return amount;
        }
        ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearStat(player,
                ru.despitechernobyl.core.artifact.ArtifactStat.BULLET_RESIST,
                ru.despitechernobyl.core.artifact.ArtifactWear.COMBAT_HIT_WEAR);
        return (float) (amount * (1.0 - resist / 100.0));
    }

    /** До расчёта износа брони: стрелы и снаряды режутся пулестойкостью. */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.isCanceled() || !event.getSource().isProjectile()) {
            return;
        }
        event.setAmount(reduce((EntityPlayerMP) event.getEntityLiving(), event.getAmount()));
    }

    /** Раз в секунду: регенерация от модификаций. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP) || event.player.ticksExisted % 20 != 0) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.isDead || player.getHealth() <= 0.0F || player.getHealth() >= player.getMaxHealth()) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double regen = inv == null ? 0.0 : inv.getLoadout().totalRegenPerSecond();
        if (regen > 0.0) {
            player.heal((float) regen);
            ru.despitechernobyl.mc.artifact.ArtifactWearHandler.wearStat(player,
                    ru.despitechernobyl.core.artifact.ArtifactStat.REGEN,
                    ru.despitechernobyl.core.artifact.ArtifactWear.REGEN_PER_SECOND);
        }
    }
}
