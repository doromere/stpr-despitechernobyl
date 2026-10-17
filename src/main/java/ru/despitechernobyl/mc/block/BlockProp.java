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
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.PropDefinition;
import ru.despitechernobyl.mc.init.ModCreativeTab;

/**
 * Блок-декорация с 3D-моделью (OBJ из Blender). Модель и текстура задаются файлами, см. docs/13-3d-models-guide.md.
 * Блок ставится лицом к игроку, не ломается выживанием (как контейнеры), столкновения по границам из props.json.
 */
public class BlockProp extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    @Nullable
    private final AxisAlignedBB bounds;

    public BlockProp(PropDefinition definition) {
        super(Material.IRON);
        double[] b = definition.getBounds();
        this.bounds = b == null ? null : new AxisAlignedBB(b[0], b[1], b[2], b[3], b[4], b[5]);
        setRegistryName(Reference.MOD_ID, definition.getName());
        setUnlocalizedName(Reference.MOD_ID + "." + definition.getName());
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
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
                                            float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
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

    // Модель не обязана заполнять весь куб, поэтому соседние грани нельзя «прятать».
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
        return bounds != null ? bounds : FULL_BLOCK_AABB;
    }

    /** К декорации нельзя прикрепить факел, табличку и т.п. */
    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    /** Cutout: текстура может быть с прозрачными пикселями (решётки, цепи). */
    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getBlockLayer() {
        return BlockRenderLayer.CUTOUT;
    }
}
