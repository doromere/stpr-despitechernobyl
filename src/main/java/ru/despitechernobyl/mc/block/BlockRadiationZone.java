package ru.despitechernobyl.mc.block;

import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.mc.radiation.TileEntityRadiationZone;

/**
 * Маркер зоны радиации для строителей карты. В мире он невидим и не мешает проходить (как барьер), его видно только
 * в творческом режиме или с маркером в руке: вокруг рисуется сфера зоны. Правый клик в творческом режиме открывает
 * окно, где меняются радиус и уровень. Ломается только в творческом режиме.
 */
public class BlockRadiationZone extends Block {

    private static final AxisAlignedBB SELECTION = new AxisAlignedBB(0.25, 0.25, 0.25, 0.75, 0.75, 0.75);

    public BlockRadiationZone() {
        super(Material.CIRCUITS);
        setRegistryName(Reference.MOD_ID, "radiation_zone");
        setUnlocalizedName(Reference.MOD_ID + ".radiation_zone");
        setCreativeTab(ModCreativeTab.TAB);
        setBlockUnbreakable();
        setResistance(6000000.0F);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityRadiationZone();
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

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return NULL_AABB; // не мешает ходить
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SELECTION; // чтобы можно было навести и нажать
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (!player.isCreative()) {
            return false;
        }
        if (world.isRemote && hand == EnumHand.MAIN_HAND) {
            DespiteChernobyl.proxy.openZoneGui(pos);
        }
        return true;
    }
}
