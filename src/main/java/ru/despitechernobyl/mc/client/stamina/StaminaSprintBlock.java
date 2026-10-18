package ru.despitechernobyl.mc.client.stamina;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.FoodStats;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;

/**
 * Запрет бега, когда игрок выдохся. Клиент сам решает, бежать ли, и по правилам Minecraft бег разрешён только при еде выше 6.
 * Поэтому на время одного тика игрока мы подставляем уровень еды 6, а после тика возвращаем настоящий (на экране и в логике еды
 * ничего не меняется). Выдохшийся игрок идёт шагом, пока выносливость не вернётся до порога.
 * В творческом режиме бег от еды не зависит, поэтому там бег гасится в конце тика (может мелькнуть один тик бега).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class StaminaSprintBlock {

    private static final int NO_SPRINT_FOOD_LEVEL = 6;
    private static int savedFood = -1;

    private StaminaSprintBlock() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayerSP me = Minecraft.getMinecraft().player;
        if (event.side != Side.CLIENT || event.player != me || me == null) {
            return;
        }
        FoodStats food = me.getFoodStats();
        if (event.phase == TickEvent.Phase.START) {
            if (ClientStaminaState.isExhausted() && food.getFoodLevel() > NO_SPRINT_FOOD_LEVEL) {
                savedFood = food.getFoodLevel();
                food.setFoodLevel(NO_SPRINT_FOOD_LEVEL);
            }
        } else {
            if (savedFood >= 0) {
                food.setFoodLevel(savedFood);
                savedFood = -1;
            }
            // в творческом режиме еда бег не ограничивает: там просто гасим бег в конце тика
            if (ClientStaminaState.isExhausted() && me.isSprinting()) {
                me.setSprinting(false);
            }
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            savedFood = -1;
            ClientStaminaState.clear();
        }
    }
}
