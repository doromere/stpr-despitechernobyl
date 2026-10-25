package ru.despitechernobyl.mc.inventory;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.ArmorWear;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.config.GameplayConfig;
import ru.despitechernobyl.mc.network.ModNetwork;

/**
 * Износ надетой брони от урона (сервер). Урон, который обходит броню (радиация, химия, пси, падение, аномалии, голод), броню не изнашивает.
 * Правила износа: {@link ArmorWear}; баланс: раздел wear в gameplay.cfg.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ArmorWearHandler {

    private ArmorWearHandler() {
    }

    /** После всех расчётов урона, когда он точно будет нанесён. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.isCanceled() || event.getSource().isUnblockable()
                || !GameplayConfig.wear.enabled || event.getAmount() <= 0.0F) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv != null && ArmorWear.apply(inv.getLoadout(), event.getAmount(), GameplayConfig.wear.percentPerDamage)) {
            ModNetwork.syncInventory(player);
        }
    }
}
