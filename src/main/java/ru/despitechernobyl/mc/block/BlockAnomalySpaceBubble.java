package ru.despitechernobyl.mc.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntitySpaceBubble;

/**
 * Маркер аномалии «Пространственный пузырь» для строителей карты. Правый клик в творческом режиме меняет размер шара («радиус» 1..8) и показывает,
 * куда ведёт пузырь. Выход задаёт инструмент «Связыватель пузырей» ({@code ItemBubbleLinker}).
 */
public class BlockAnomalySpaceBubble extends BlockAnomalySpringboard {

    public BlockAnomalySpaceBubble() {
        super("anomaly_bubble");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntitySpaceBubble();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        boolean handled = super.onBlockActivated(world, pos, state, player, hand, facing, hitX, hitY, hitZ);
        TileEntity tile = world.getTileEntity(pos);
        if (handled && !world.isRemote && hand == EnumHand.MAIN_HAND && tile instanceof TileEntitySpaceBubble) {
            TileEntitySpaceBubble bubble = (TileEntitySpaceBubble) tile;
            BlockPos t = bubble.getTarget();
            player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.info", bubble.getRadius(),
                    t == null ? new TextComponentTranslation("msg.despitechernobyl.bubble.none").getUnformattedText() : t.getX() + "," + t.getY() + "," + t.getZ()), true);
        }
        return handled;
    }
}
