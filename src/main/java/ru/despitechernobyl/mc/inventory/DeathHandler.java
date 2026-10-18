package ru.despitechernobyl.mc.inventory;

import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.DeathRule;
import ru.despitechernobyl.core.inventory.PlacedItem;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Правило смерти (сервер): расходуемые предметы сетки теряются, личные и надетые остаются.
 * Перенос оставшегося в нового игрока делает {@link InventoryEvents#clone}. Сами правила: {@link DeathRule}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class DeathHandler {

    private DeathHandler() {
    }

    /** Последним из обработчиков и только если смерть не отменили другие моды. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.isCanceled()) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        if (!GameplayConfig.death.lossEnabled || player.world.getGameRules().getBoolean("keepInventory")) {
            return;
        }
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv == null) {
            return;
        }
        List<PlacedItem> lost = DeathRule.applyDeath(inv);
        if (!GameplayConfig.death.dropLostItems) {
            return;
        }
        for (PlacedItem stack : lost) {
            Item item = Item.REGISTRY.getObject(new ResourceLocation(stack.getSpec().getId()));
            if (item != null) {
                player.entityDropItem(new ItemStack(item, stack.getCount()), 0.5F);
            }
        }
    }
}
