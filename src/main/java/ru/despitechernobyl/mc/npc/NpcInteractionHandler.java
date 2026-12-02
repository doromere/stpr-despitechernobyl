package ru.despitechernobyl.mc.npc;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;

/**
 * Перехватывает ПКМ по сущностям Custom NPCs:
 * - если оператор в креативе держит админ-инструмент (npcwand и т.д.), не мешает стандартному редактору Custom NPCs;
 * - иначе отменяет стандартные окна Custom NPCs и открывает наше кастомное окно диалога.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class NpcInteractionHandler {

    private NpcInteractionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != EnumHand.MAIN_HAND) {
            return;
        }
        Entity target = event.getTarget();
        if (!NpcTradeService.isCustomNpcEntity(target)) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        ItemStack held = player.getHeldItemMainhand();
        if (!held.isEmpty() && held.getItem().getRegistryName() != null) {
            String itemId = held.getItem().getRegistryName().toString();
            if (CustomNpcCleanupRules.isAdminOnlyItem(itemId)
                    && player.canUseCommand(2, "")
                    && player.capabilities.isCreativeMode) {
                return; // даём оператору редактировать NPC инструментом Custom NPCs
            }
        }

        event.setCanceled(true);
        if (player.world.isRemote || !(player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) player;
        NpcTraderWorldData data = NpcTraderWorldData.get(mp.world);
        NpcTraderWorldData.Entry entry = data.getEntry(target.getUniqueID());
        if (entry != null && entry.resolveProfile() != null) {
            NpcTradeService.openDialog(mp, target);
        } else if (mp.canUseCommand(2, "")) {
            mp.sendMessage(new TextComponentString(
                    "У этого NPC не задан профиль. Посмотрите на него и введите /dc npc edit или /dc npc assign <профиль>"));
        }
    }
}
