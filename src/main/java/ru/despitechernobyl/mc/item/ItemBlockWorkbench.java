package ru.despitechernobyl.mc.item;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.core.props.BlockBoxes;
import ru.despitechernobyl.mc.block.BlockWorkbench;
import ru.despitechernobyl.mc.block.BlockWorkbenchPart;
import ru.despitechernobyl.mc.init.ModBlocks;

/**
 * Предмет верстака. Ставит сразу две клетки: главную и вторую половину справа от неё (если смотреть на стол спереди).
 * Если для второй половины нет места, верстак не ставится, а игрок видит подсказку.
 */
public class ItemBlockWorkbench extends ItemBlock {

    public ItemBlockWorkbench(Block block) {
        super(block);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
                                float hitZ, IBlockState newState) {
        EnumFacing facing = newState.getValue(BlockWorkbench.FACING);
        BlockPos partPos = partPos(pos, facing);
        if (!world.isAirBlock(partPos) && !world.getBlockState(partPos).getBlock().isReplaceable(world, partPos)) {
            if (!world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.workbench.no_space"), true);
            }
            return false;
        }
        if (!super.placeBlockAt(stack, player, world, pos, side, hitX, hitY, hitZ, newState)) {
            return false;
        }
        world.setBlockState(partPos, ModBlocks.WORKBENCH_PART.getDefaultState().withProperty(BlockWorkbenchPart.FACING, facing), 3);
        return true;
    }

    private static BlockPos partPos(BlockPos pos, EnumFacing facing) {
        int turns = facing == EnumFacing.WEST ? 1 : facing == EnumFacing.NORTH ? 2 : facing == EnumFacing.EAST ? 3 : 0;
        int[] o = BlockBoxes.partOffset(turns);
        return pos.add(o[0], 0, o[1]);
    }
}
