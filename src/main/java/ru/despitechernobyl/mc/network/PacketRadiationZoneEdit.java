package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.radiation.TileEntityRadiationZone;

/** Клиент → сервер: «поменяй радиус и уровень маркера зоны». Принимается только от творческих игроков и операторов вблизи. */
public class PacketRadiationZoneEdit implements IMessage {

    private static final double MAX_DISTANCE_SQ = 12.0 * 12.0;

    private long pos;
    private int radius;
    private int level;

    public PacketRadiationZoneEdit() {
    }

    public PacketRadiationZoneEdit(BlockPos pos, int radius, int level) {
        this.pos = pos.toLong();
        this.radius = radius;
        this.level = level;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        radius = buf.readInt();
        level = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        buf.writeInt(radius);
        buf.writeInt(level);
    }

    public static class Handler implements IMessageHandler<PacketRadiationZoneEdit, IMessage> {
        @Override
        public IMessage onMessage(final PacketRadiationZoneEdit message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.isCreative() && !player.canUseCommand(2, "dc")) {
                    return;
                }
                BlockPos target = BlockPos.fromLong(message.pos);
                if (player.getDistanceSq(target) > MAX_DISTANCE_SQ || !player.world.isBlockLoaded(target)) {
                    return;
                }
                TileEntity tile = player.world.getTileEntity(target);
                if (tile instanceof TileEntityRadiationZone) {
                    ((TileEntityRadiationZone) tile).configure(message.radius, message.level);
                }
            });
            return null;
        }
    }
}
