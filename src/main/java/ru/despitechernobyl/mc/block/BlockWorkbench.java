package ru.despitechernobyl.mc.block;

import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.init.ModBlocks;
import ru.despitechernobyl.mc.init.ModCreativeTab;

/**
 * Верстак: двойной блок (стол полутора блоков в длину с приборами). Главная клетка рисует всю модель и хранит данные, вторая половина
 * ({@link BlockWorkbenchPart}) только не пускает сквозь стол и перенаправляет клики на главную. Ставится лицом к игроку; вторая
 * половина встаёт справа от главной (если смотреть на стол спереди), для этого нужно свободное место (см. {@code ItemBlockWorkbench}).
 * Ломается только в творческом режиме, и ломается сразу обе половины.
 */
public class BlockWorkbench extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    public BlockWorkbench() {
        super(Material.IRON);
        setRegistryName(Reference.MOD_ID, "workbench");
        setUnlocalizedName(Reference.MOD_ID + ".workbench");
        setCreativeTab(ModCreativeTab.TAB);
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
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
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
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return WorkbenchGeometry.selection(true, state.getValue(FACING));
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return WorkbenchGeometry.collision(true, state.getValue(FACING));
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getBlockLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        if (!world.isRemote && hand == EnumHand.MAIN_HAND) {
            // окно крафта появится следующим шагом (docs/22-crafting-design.md)
            player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.workbench.soon"), true);
        }
        return true;
    }

    /** Сломана главная клетка: убираем и вторую половину. */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        BlockPos other = WorkbenchGeometry.partPos(pos, state.getValue(FACING));
        if (world.getBlockState(other).getBlock() == ModBlocks.WORKBENCH_PART) {
            world.setBlockToAir(other);
        }
        super.breakBlock(world, pos, state);
    }
}
