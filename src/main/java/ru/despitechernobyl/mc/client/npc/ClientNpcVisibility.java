package ru.despitechernobyl.mc.client.npc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.mc.client.quest.ClientQuestState;
import ru.despitechernobyl.mc.npc.NpcTradeService;

/**
 * Клиентский фильтр видимости NPC по флагам квестов и времени суток.
 * Оператор в креативе с палочкой {@code customnpcs:npcwand} в руке видит всех NPC, чтобы мог их редактировать.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ClientNpcVisibility {

    private static Map<UUID, NpcVisibilityRule> rules = Collections.emptyMap();

    private ClientNpcVisibility() {
    }

    public static void receive(Map<UUID, NpcVisibilityRule> incoming) {
        if (incoming == null || incoming.isEmpty()) {
            rules = Collections.emptyMap();
        } else {
            rules = Collections.unmodifiableMap(new LinkedHashMap<>(incoming));
        }
    }

    public static boolean isHiddenForLocalPlayer(EntityLivingBase entity) {
        if (entity == null || rules.isEmpty()) {
            return false;
        }
        NpcVisibilityRule rule = rules.get(entity.getUniqueID());
        if (rule == null || rule.isDefaultAlways()) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            return false;
        }
        // Не прячем NPC внутри нашей 3D-витрины студии или если оператор держит палочку в креативе
        if (mc.currentScreen instanceof GuiNpcStudio) {
            return false;
        }
        if (mc.player.capabilities.isCreativeMode) {
            ItemStack held = mc.player.getHeldItemMainhand();
            if (!held.isEmpty() && held.getItem().getRegistryName() != null
                    && "customnpcs:npcwand".equalsIgnoreCase(held.getItem().getRegistryName().toString())) {
                return false;
            }
        }
        return !rule.isVisibleFor(ClientQuestState.getData().getFlags(), mc.world.getWorldTime());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLiving(RenderLivingEvent.Pre<EntityLivingBase> event) {
        if (NpcTradeService.isCustomNpcEntity(event.getEntity()) && isHiddenForLocalPlayer(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderNameplate(RenderLivingEvent.Specials.Pre<EntityLivingBase> event) {
        if (NpcTradeService.isCustomNpcEntity(event.getEntity()) && isHiddenForLocalPlayer(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
