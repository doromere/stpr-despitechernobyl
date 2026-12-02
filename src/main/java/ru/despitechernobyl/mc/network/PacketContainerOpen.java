package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.client.container.ClientContainerState;

/** Сервер → клиент: открой окно контейнера (название, положение, содержимое). */
public class PacketContainerOpen implements IMessage {

    private long pos;
    private String nameKey = "";
    private int width;
    private int height;
    private double maxWeight;
    private byte[] grid = new byte[0];

    public PacketContainerOpen() {
    }

    public PacketContainerOpen(BlockPos pos, String nameKey, int width, int height, byte[] grid) {
        this(pos, nameKey, width, height, 0.0, grid);
    }

    public PacketContainerOpen(BlockPos pos, String nameKey, int width, int height, double maxWeight, byte[] grid) {
        this.pos = pos.toLong();
        this.width = width;
        this.height = height;
        this.maxWeight = maxWeight;
        this.nameKey = nameKey;
        this.grid = grid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = buf.readLong();
        nameKey = ByteBufUtils.readUTF8String(buf);
        width = buf.readUnsignedByte();
        height = buf.readUnsignedByte();
        maxWeight = buf.readDouble();
        grid = new byte[Math.min(buf.readableBytes(), buf.readUnsignedShort())];
        buf.readBytes(grid);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos);
        ByteBufUtils.writeUTF8String(buf, nameKey);
        buf.writeByte(width);
        buf.writeByte(height);
        buf.writeDouble(maxWeight);
        buf.writeShort(grid.length);
        buf.writeBytes(grid);
    }

    public static class Handler implements IMessageHandler<PacketContainerOpen, IMessage> {
        @Override
        public IMessage onMessage(PacketContainerOpen message, MessageContext ctx) {
            ClientContainerState.open(BlockPos.fromLong(message.pos), message.nameKey,
                    message.width, message.height, message.maxWeight, message.grid);
            return null;
        }
    }
}
