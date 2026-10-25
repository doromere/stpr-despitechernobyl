package ru.despitechernobyl.mc.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import ru.despitechernobyl.mc.crafting.CraftingService;

/** Клиент → сервер: окно верстака просит действие (обновить состояние, начать крафт или ремонт, изучить чертёж, отменить). Все проверки делает сервер. */
public class PacketWorkbench implements IMessage {

    public static final int REFRESH = 0;
    public static final int START = 1;
    public static final int LEARN = 2;
    public static final int CANCEL = 3;
    /** Ремонт: в поле рецепта идёт цель, "g:x:y" (клетка рюкзака) или "e:СЛОТ:номер" (надетое). */
    public static final int REPAIR = 4;
    /** Ступень улучшения: в поле рецепта цель, как у ремонта. */
    public static final int UPGRADE = 5;
    /** Установка модификации: в поле рецепта "цель|имя_модификации". */
    public static final int INSTALL_MOD = 6;

    private int action;
    private String recipeId = "";
    private boolean hasStation;
    private long station;

    public PacketWorkbench() {
    }

    /** {@code station} это блок верстака, у которого стоит игрок, или null для крафта без верстака. */
    public PacketWorkbench(int action, String recipeId, BlockPos station) {
        this.action = action;
        this.recipeId = recipeId == null ? "" : recipeId;
        this.hasStation = station != null;
        this.station = station == null ? 0L : station.toLong();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readUnsignedByte();
        recipeId = ByteBufUtils.readUTF8String(buf);
        hasStation = buf.readBoolean();
        station = buf.readLong();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        ByteBufUtils.writeUTF8String(buf, recipeId);
        buf.writeBoolean(hasStation);
        buf.writeLong(station);
    }

    public static class Handler implements IMessageHandler<PacketWorkbench, IMessage> {
        @Override
        public IMessage onMessage(final PacketWorkbench message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                BlockPos pos = message.hasStation ? BlockPos.fromLong(message.station) : null;
                switch (message.action) {
                    case START:
                        CraftingService.start(player, message.recipeId, pos);
                        break;
                    case LEARN:
                        CraftingService.learn(player, message.recipeId);
                        break;
                    case REPAIR:
                        CraftingService.startRepair(player, message.recipeId, pos);
                        break;
                    case UPGRADE:
                        CraftingService.startUpgrade(player, message.recipeId, pos);
                        break;
                    case INSTALL_MOD: {
                        int bar = message.recipeId.indexOf('|');
                        if (bar > 0) {
                            CraftingService.startMod(player, message.recipeId.substring(0, bar), message.recipeId.substring(bar + 1), pos);
                        }
                        break;
                    }
                    case CANCEL:
                        CraftingService.cancel(player, CraftingService.NOTICE_CANCELLED);
                        break;
                    default:
                        CraftingService.refresh(player);
                        break;
                }
            });
            return null;
        }
    }
}
