package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.radiation.TileEntityRadiationZone;

/** Клиент → сервер: «поменяй радиус, уровень и вид (радиация или химия) маркера зоны». Принимается только от творческих игроков и операторов вблизи. */
public class PacketRadiationZoneEdit implements IMessage {

    private static final double MAX_DISTANCE_SQ = 12.0 * 12.0;

    private long pos;
    private int radius;
    private int level;
    private int kind; // 0 радиация, 1 химия, 2 пси-излучение, 3 жар

    public PacketRadiationZoneEdit() {
    }

    public PacketRadiationZoneEdit(BlockPos pos, int radius, int level, int kind) {
        this.pos = pos.toLong();
        this.radius = radius;
        this.level = level;
        this.kind = kind;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        radius = buf.readInt();
        level = buf.readInt();
        kind = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        buf.writeInt(radius);
        buf.writeInt(level);
        buf.writeInt(kind);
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
                    ((TileEntityRadiationZone) tile).configure(message.radius, message.level,
                            message.kind == 1 ? ru.despitechernobyl.core.radiation.HazardType.CHEMICAL
                                    : message.kind == 2 ? ru.despitechernobyl.core.radiation.HazardType.PSIONIC
                                    : message.kind == 3 ? ru.despitechernobyl.core.radiation.HazardType.THERMAL : ru.despitechernobyl.core.radiation.HazardType.RADIATION);
                }
            });
            return null;
        }
    }
}
