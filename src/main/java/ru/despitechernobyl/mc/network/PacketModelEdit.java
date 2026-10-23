package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.core.props.ObjectTransform;
import ru.despitechernobyl.mc.block.BlockLootContainer;

/**
 * Клиент → сервер: редактор объектов задал размер, поворот и смещение модели. Сервер сам проверяет права (творческий режим или оператор),
 * расстояние и ограничивает числа, потом записывает их в блок и рассылает всем.
 */
public class PacketModelEdit implements IMessage {

    private static final double MAX_DISTANCE_SQ = 16.0 * 16.0;

    private long pos;
    private float[] values = new float[9];

    public PacketModelEdit() {
    }

    public PacketModelEdit(BlockPos pos, ObjectTransform transform) {
        this.pos = pos.toLong();
        double[] v = transform.toArray();
        for (int i = 0; i < 9; i++) {
            values[i] = (float) v[i];
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        for (int i = 0; i < 9; i++) {
            values[i] = buf.readFloat();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        for (float v : values) {
            buf.writeFloat(v);
        }
    }

    public static class Handler implements IMessageHandler<PacketModelEdit, IMessage> {
        @Override
        public IMessage onMessage(final PacketModelEdit message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.isCreative() && !player.canUseCommand(2, "dc")) {
                    return; // редактор только для творческого режима и операторов
                }
                BlockPos target = BlockPos.fromLong(message.pos);
                if (player.getDistanceSq(target) > MAX_DISTANCE_SQ || !player.world.isBlockLoaded(target)) {
                    return;
                }
                double[] v = new double[9];
                for (int i = 0; i < 9; i++) {
                    v[i] = message.values[i];
                }
                BlockLootContainer.applyTransform(player.world, target, ObjectTransform.fromArray(v));
            });
            return null;
        }
    }
}
