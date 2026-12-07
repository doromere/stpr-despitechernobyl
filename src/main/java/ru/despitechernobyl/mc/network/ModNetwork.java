package ru.despitechernobyl.mc.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.InventoryCodec;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/** Сетевой канал мода. Клиент шлёт только запросы, сервер отвечает полным состоянием инвентаря (оно маленькое). */
public final class ModNetwork {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(Reference.MOD_ID);

    private ModNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(PacketInventoryAction.Handler.class, PacketInventoryAction.class, 0, Side.SERVER);
        CHANNEL.registerMessage(PacketInventorySync.Handler.class, PacketInventorySync.class, 1, Side.CLIENT);
        CHANNEL.registerMessage(PacketRadiationZoneEdit.Handler.class, PacketRadiationZoneEdit.class, 2, Side.SERVER);
        CHANNEL.registerMessage(PacketRadiationDose.Handler.class, PacketRadiationDose.class, 3, Side.CLIENT);
        CHANNEL.registerMessage(PacketItemUse.Handler.class, PacketItemUse.class, 4, Side.CLIENT);
        CHANNEL.registerMessage(PacketStamina.Handler.class, PacketStamina.class, 5, Side.CLIENT);
        CHANNEL.registerMessage(PacketContainerOpen.Handler.class, PacketContainerOpen.class, 6, Side.CLIENT);
        CHANNEL.registerMessage(PacketContainerSync.Handler.class, PacketContainerSync.class, 7, Side.CLIENT);
        CHANNEL.registerMessage(PacketContainerAction.Handler.class, PacketContainerAction.class, 8, Side.SERVER);
        CHANNEL.registerMessage(PacketContainerClose.Handler.class, PacketContainerClose.class, 9, Side.SERVER);
        CHANNEL.registerMessage(PacketContainerClosed.Handler.class, PacketContainerClosed.class, 10, Side.CLIENT);
        CHANNEL.registerMessage(PacketQuickUse.Handler.class, PacketQuickUse.class, 11, Side.SERVER);
        CHANNEL.registerMessage(PacketQuietDrain.Handler.class, PacketQuietDrain.class, 12, Side.CLIENT);
        CHANNEL.registerMessage(PacketPickupFeed.Handler.class, PacketPickupFeed.class, 13, Side.CLIENT);
        CHANNEL.registerMessage(PacketToxicDose.Handler.class, PacketToxicDose.class, 14, Side.CLIENT);
        CHANNEL.registerMessage(PacketPsiDose.Handler.class, PacketPsiDose.class, 15, Side.CLIENT);
        CHANNEL.registerMessage(PacketModelEdit.Handler.class, PacketModelEdit.class, 16, Side.SERVER);
        CHANNEL.registerMessage(PacketAnomalyTrigger.Handler.class, PacketAnomalyTrigger.class, 17, Side.CLIENT);
        CHANNEL.registerMessage(PacketWorkbench.Handler.class, PacketWorkbench.class, 18, Side.SERVER);
        CHANNEL.registerMessage(PacketWorkbenchState.Handler.class, PacketWorkbenchState.class, 19, Side.CLIENT);
        CHANNEL.registerMessage(PacketThrowBolt.Handler.class, PacketThrowBolt.class, 20, Side.SERVER);
        CHANNEL.registerMessage(PacketThermalDose.Handler.class, PacketThermalDose.class, 21, Side.CLIENT);
        CHANNEL.registerMessage(PacketEmissionState.Handler.class, PacketEmissionState.class, 22, Side.CLIENT);
        CHANNEL.registerMessage(PacketEmissionEvent.Handler.class, PacketEmissionEvent.class, 23, Side.CLIENT);
        CHANNEL.registerMessage(PacketNotify.Handler.class, PacketNotify.class, 24, Side.CLIENT);
        CHANNEL.registerMessage(PacketBalanceSync.Handler.class, PacketBalanceSync.class, 25, Side.CLIENT);
        CHANNEL.registerMessage(PacketNpcSession.Handler.class, PacketNpcSession.class, 26, Side.CLIENT);
        CHANNEL.registerMessage(PacketNpcAction.Handler.class, PacketNpcAction.class, 27, Side.SERVER);
        CHANNEL.registerMessage(PacketQuestSync.Handler.class, PacketQuestSync.class, 28, Side.CLIENT);
        CHANNEL.registerMessage(PacketQuestAction.Handler.class, PacketQuestAction.class, 29, Side.SERVER);
        CHANNEL.registerMessage(PacketQuestCatalogSync.Handler.class, PacketQuestCatalogSync.class, 30, Side.CLIENT);
        CHANNEL.registerMessage(PacketQuestEditorAction.Handler.class, PacketQuestEditorAction.class, 31, Side.SERVER);
        CHANNEL.registerMessage(PacketNpcStudioOpen.Handler.class, PacketNpcStudioOpen.class, 32, Side.CLIENT);
        CHANNEL.registerMessage(PacketNpcStudioAction.Handler.class, PacketNpcStudioAction.class, 33, Side.SERVER);
        CHANNEL.registerMessage(PacketNpcVisibilitySync.Handler.class, PacketNpcVisibilitySync.class, 34, Side.CLIENT);
        CHANNEL.registerMessage(PacketScenePlay.Handler.class, PacketScenePlay.class, 35, Side.CLIENT);
        CHANNEL.registerMessage(PacketSceneControl.Handler.class, PacketSceneControl.class, 36, Side.SERVER);
        CHANNEL.registerMessage(PacketBleedingLevel.Handler.class, PacketBleedingLevel.class, 37, Side.CLIENT);
    }

    /** Отправляет игроку актуальное состояние его инвентаря. */
    public static void syncInventory(EntityPlayerMP player) {
        PlayerInventory inv = PlayerInventoryHolder.of(player);
        if (inv != null) {
            CHANNEL.sendTo(new PacketInventorySync(InventoryCodec.encode(inv)), player);
        }
    }
}
