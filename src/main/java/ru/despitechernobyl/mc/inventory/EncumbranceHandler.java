package ru.despitechernobyl.mc.inventory;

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

/**
 * Применяет перегруз к скорости ходьбы: раз в полсекунды считает вес и ставит игроку модификатор скорости.
 * Скорость игрока синхронизируется клиенту самим Minecraft. Запрет бега и расход выносливости придут вместе с выносливостью.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class EncumbranceHandler {

    private static final UUID MODIFIER_ID = UUID.fromString("5d0c6e3a-8f1b-4c52-9a77-3b1e0d2c4f10");
    private static final String MODIFIER_NAME = "despitechernobyl.encumbrance";
    private static final int PERIOD_TICKS = 10;

    private EncumbranceHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (player.ticksExisted % PERIOD_TICKS != 0) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null) {
            return;
        }
        apply(player, inv.encumbrance().getSpeedMultiplier() * inv.getLoadout().artifactSpeedMultiplier());
    }

    /** Ставит скорость: перегруз (от 1 вниз) и артефакты (скорость выше или ниже обычной). */
    private static void apply(EntityPlayerMP player, double multiplier) {
        IAttributeInstance speed = player.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
        AttributeModifier old = speed.getModifier(MODIFIER_ID);
        double amount = multiplier - 1.0; // операция 2: итоговая скорость × (1 + amount)
        if (Math.abs(amount) < 1.0e-6) {
            if (old != null) {
                speed.removeModifier(MODIFIER_ID);
            }
            return;
        }
        if (old != null && Math.abs(old.getAmount() - amount) < 1.0e-3) {
            return; // уже стоит нужное значение: не дёргаем сеть
        }
        if (old != null) {
            speed.removeModifier(MODIFIER_ID);
        }
        speed.applyModifier(new AttributeModifier(MODIFIER_ID, MODIFIER_NAME, amount, 2).setSaved(false));
    }
}
