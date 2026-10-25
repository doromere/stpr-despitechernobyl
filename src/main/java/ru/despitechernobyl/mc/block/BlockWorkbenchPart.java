package ru.despitechernobyl.mc.block;

import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.init.ModBlocks;

/**
 * Вторая половина верстака: ничего не рисует (всю модель рисует главная клетка), только держит столкновения и выделение своей части
 * стола и передаёт клики главной клетке. Предмета у неё нет: появляется и исчезает вместе с главной клеткой.
 */
public class BlockWorkbenchPart extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    public BlockWorkbenchPart() {
        super(Material.IRON);
        setRegistryName(Reference.MOD_ID, "workbench_part");
        setUnlocalizedName(Reference.MOD_ID + ".workbench_part");
        setBlockUnbreakable();
        setResistance(6000000.0F);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex();
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rotation) {
        return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) {
        return state.withRotation(mirror.toRotation(state.getValue(FACING)));
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.INVISIBLE;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return WorkbenchGeometry.selection(false, state.getValue(FACING));
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return WorkbenchGeometry.collision(false, state.getValue(FACING));
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    /** Клик по второй половине действует как клик по главной клетке. */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        BlockPos masterPos = WorkbenchGeometry.masterPos(pos, state.getValue(FACING));
        IBlockState master = world.getBlockState(masterPos);
        if (master.getBlock() == ModBlocks.WORKBENCH) {
            return master.getBlock().onBlockActivated(world, masterPos, master, player, hand, facing, hitX, hitY, hitZ);
        }
        return false;
    }

    /** Сломана вторая половина: убираем и главную клетку. */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        BlockPos masterPos = WorkbenchGeometry.masterPos(pos, state.getValue(FACING));
        if (world.getBlockState(masterPos).getBlock() == ModBlocks.WORKBENCH) {
            world.setBlockToAir(masterPos);
        }
        super.breakBlock(world, pos, state);
    }

    /** Если на месте главной клетки уже ничего нет, вторая половина лишняя. */
    @Override
    public ItemStack getPickBlock(IBlockState state, net.minecraft.util.math.RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(ModBlocks.WORKBENCH);
    }
}
