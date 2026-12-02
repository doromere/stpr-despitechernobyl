package ru.despitechernobyl.mc.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistryModifiable;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.CustomNpcCleanupRules;

/**
 * Прослойка зачистки Custom NPCs: убирает рецепты, скрывает лишние предметы из творческой вкладки
 * и запрещает игрокам использовать вырезанные и админские предметы мода без прав оператора в креативе.
 * Работает только через реестры Forge без зависимости на .jar Custom NPCs во время сборки.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class CustomNpcGuard {

    private CustomNpcGuard() {
    }

    /** Убирает вырезанные предметы/блоки Custom NPCs из творческой вкладки. Вызывается из CommonProxy.postInit. */
    public static void hideRemovedItems() {
        if (!Loader.isModLoaded(CustomNpcCleanupRules.MOD_ID)) {
            return;
        }
        int hidden = 0;
        for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
            ResourceLocation name = item.getRegistryName();
            if (name != null && CustomNpcCleanupRules.isRemovedItem(name.toString())) {
                item.setCreativeTab(null);
                Block block = Block.getBlockFromItem(item);
                if (block != Blocks.AIR) {
                    block.setCreativeTab(null);
                }
                hidden++;
            }
        }
        if (DespiteChernobyl.logger != null && hidden > 0) {
            DespiteChernobyl.logger.info("CustomNPCs cleanup: hid {} removed items from creative tabs", hidden);
        }
    }

    /** Удаляет крафтовые рецепты домена customnpcs (Carpentry Bench, Mailbox и т.п.). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRegisterRecipes(RegistryEvent.Register<IRecipe> event) {
        if (!(event.getRegistry() instanceof IForgeRegistryModifiable)) {
            return;
        }
        IForgeRegistryModifiable<IRecipe> registry = (IForgeRegistryModifiable<IRecipe>) event.getRegistry();
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (ResourceLocation key : registry.getKeys()) {
            if (CustomNpcCleanupRules.shouldRemoveRecipe(key.getResourceDomain())) {
                toRemove.add(key);
            }
        }
        for (ResourceLocation key : toRemove) {
            registry.remove(key);
        }
        if (DespiteChernobyl.logger != null && !toRemove.isEmpty()) {
            DespiteChernobyl.logger.info("CustomNPCs cleanup: removed {} crafting recipes", toRemove.size());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (blockIfForbidden(event.getEntityPlayer(), idOf(event.getItemStack()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        EntityPlayer player = event.getEntityPlayer();
        String itemId = idOf(event.getItemStack());
        String blockId = idOf(event.getWorld().getBlockState(event.getPos()).getBlock());
        if (blockIfForbidden(player, itemId) || blockIfForbidden(player, blockId)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (blockIfForbidden(event.getEntityPlayer(), idOf(event.getItemStack()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntity();
        String blockId = idOf(event.getPlacedBlock().getBlock());
        if (blockIfForbidden(player, blockId)) {
            event.setCanceled(true);
        }
    }

    private static boolean blockIfForbidden(EntityPlayer player, String registryId) {
        if (player == null || registryId == null) {
            return false;
        }
        boolean isOp = player.canUseCommand(2, "");
        boolean isCreative = player.capabilities.isCreativeMode;
        if (CustomNpcCleanupRules.canUse(registryId, isOp, isCreative)) {
            return false;
        }
        if (!player.world.isRemote) {
            String msg = CustomNpcCleanupRules.isRemovedItem(registryId)
                    ? "Этот предмет отключён для проекта Despite Chernobyl"
                    : "Инструменты Custom NPCs доступны только оператору в творческом режиме";
            player.sendMessage(new TextComponentString(msg));
        }
        return true;
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return null;
        }
        return stack.getItem().getRegistryName().toString();
    }

    private static String idOf(Block block) {
        if (block == null || block.getRegistryName() == null) {
            return null;
        }
        return block.getRegistryName().toString();
    }
}
