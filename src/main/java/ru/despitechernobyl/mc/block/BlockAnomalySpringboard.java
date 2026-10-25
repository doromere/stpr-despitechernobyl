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
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.anomaly.SpringboardRules;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.init.ModCreativeTab;

/**
 * Маркер аномалии «Трамплин» для строителей карты. В мире блок невидим и не мешает проходить, а саму аномалию видно как дрожание воздуха
 * (шейдер, см. AnomalyDistortionRenderer). Правый клик в творческом режиме меняет радиус по кругу 1..8. Ломается только в творческом режиме.
 */
public class BlockAnomalySpringboard extends Block {

    private static final AxisAlignedBB SELECTION = new AxisAlignedBB(0.25, 0.0, 0.25, 0.75, 0.5, 0.75);

    public BlockAnomalySpringboard() {
        this("anomaly_springboard");
    }

    /** Для других аномалий-маркеров с тем же поведением блока (невидим, не мешает ходить, радиус по правому клику): имя блока и свой TileEntity. */
    protected BlockAnomalySpringboard(String name) {
        super(Material.CIRCUITS);
        setRegistryName(Reference.MOD_ID, name);
        setUnlocalizedName(Reference.MOD_ID + "." + name);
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
        return newTile();
    }

    protected TileEntityAnomaly newTile() {
        return new TileEntityAnomaly();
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
        return SELECTION; // чтобы строитель мог навести и нажать
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (!player.isCreative()) {
            return false;
        }
        if (!world.isRemote && hand == EnumHand.MAIN_HAND) {
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntityAnomaly) {
                TileEntityAnomaly anomaly = (TileEntityAnomaly) tile;
                anomaly.setRadius(SpringboardRules.nextRadius(anomaly.getRadius()));
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.anomaly.radius", anomaly.getRadius()), true);
            }
        }
        return true;
    }
}
