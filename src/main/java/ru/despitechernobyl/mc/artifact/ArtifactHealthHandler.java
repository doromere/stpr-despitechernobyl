package ru.despitechernobyl.mc.artifact;

import java.util.UUID;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Запас здоровья от артефактов: раз в секунду считает прибавку (или убавку) от артефактов в контейнере и ставит игроку модификатор максимального здоровья.
 * Остальные свойства артефактов считаются там, где и аналогичные свойства брони: вместимость и выносливость в {@link PlayerInventory#carryProfile()},
 * защиты и пулестойкость в экипировке, регенерация в {@code ArmorUpgradeHandler}, скорость в {@code EncumbranceHandler}, вывод радиации в {@code RadiationEvents}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArtifactHealthHandler {

    private static final UUID MODIFIER_ID = UUID.fromString("2f6b9d14-7c3a-4e58-b1d0-6a4c8e9f3b27");
    private static final String MODIFIER_NAME = "despitechernobyl.artifact_health";
    /** Меньше этого запаса здоровья артефакты не оставят (3 сердца). */
    private static final double MIN_MAX_HEALTH = 6.0;

    private ArtifactHealthHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP) || event.player.ticksExisted % 20 != 7) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        double bonus = inv == null ? 0.0 : inv.getLoadout().artifactMaxHealthBonus();
        IAttributeInstance max = player.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        AttributeModifier old = max.getModifier(MODIFIER_ID);
        double base = max.getBaseValue();
        if (base + bonus < MIN_MAX_HEALTH) {
            bonus = MIN_MAX_HEALTH - base; // минусы не оставят меньше трёх сердец
        }
        if (Math.abs(bonus) < 1.0e-6) {
            if (old != null) {
                max.removeModifier(MODIFIER_ID);
                clampHealth(player);
            }
            return;
        }
        if (old != null && Math.abs(old.getAmount() - bonus) < 1.0e-6) {
            return;
        }
        if (old != null) {
            max.removeModifier(MODIFIER_ID);
        }
        max.applyModifier(new AttributeModifier(MODIFIER_ID, MODIFIER_NAME, bonus, 0).setSaved(false));
        clampHealth(player);
    }

    private static void clampHealth(EntityPlayerMP player) {
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
