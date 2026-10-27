package ru.despitechernobyl.mc.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityBubbleExit;

/**
 * Выход пространственного пузыря для строителей карты: невидимый маркер. Кого унесёт пузырь, тот появится в этом блоке и будет смотреть туда, куда
 * смотрел строитель, когда ставил блок. Правый клик в творческом режиме задаёт направление заново (как смотрите сейчас).
 */
public class BlockBubbleExit extends BlockAnomalySpringboard {

    public BlockBubbleExit() {
        super("bubble_exit");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityBubbleExit();
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityBubbleExit && placer != null) {
            ((TileEntityBubbleExit) tile).setYaw(placer.rotationYaw);
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (!player.isCreative()) {
            return false;
        }
        if (!world.isRemote && hand == EnumHand.MAIN_HAND) {
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntityBubbleExit) {
                ((TileEntityBubbleExit) tile).setYaw(player.rotationYaw);
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.exit_info", Math.round(player.rotationYaw)), true);
            }
        }
        return true;
    }
}
