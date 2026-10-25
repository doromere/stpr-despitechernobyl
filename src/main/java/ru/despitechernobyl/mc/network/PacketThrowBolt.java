package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.mc.anomaly.EntityBolt;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;

/**
 * Клиент → сервер: игрок бросает болт (клавиша B). Сервер сам проверяет, что болт есть в сетке (в творческом режиме болты бесконечные),
 * забирает один и бросает его по направлению взгляда.
 */
public class PacketThrowBolt implements IMessage {

    public static final String BOLT_ID = "despitechernobyl:bolt";

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<PacketThrowBolt, IMessage> {
        @Override
        public IMessage onMessage(PacketThrowBolt message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> throwBolt(player));
            return null;
        }
    }

    static void throwBolt(EntityPlayerMP player) {
        if (player.isSpectator() || player.isDead || player.getHealth() <= 0.0F) {
            return;
        }
        if (!player.isCreative()) {
            PlayerInventory inv = PlayerInventoryHolder.of(player);
            if (inv == null || !inv.consumeOne(BOLT_ID)) {
                return;
            }
            ModNetwork.syncInventory(player);
        }
        EntityBolt bolt = new EntityBolt(player.world, player);
        bolt.shoot(player, player.rotationPitch, player.rotationYaw, 0.0F, EntityBolt.throwSpeed(), 1.0F);
        player.world.spawnEntity(bolt);
        player.world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.4F, 1.6F);
    }
}
