package ru.despitechernobyl.mc.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.inventory.InventoryGrid;
import ru.despitechernobyl.mc.container.ContainerSessions;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.mc.stash.PlayerStashHolder;

/**
 * Официальный личный схрон на базах (простой куб-заглушка до замены на 3D-модель).
 * Работает как эндер-сундук: каждый игрок видит только свои вещи, общие для всех официальных схронов.
 * Ставить и ломать в выживании нельзя — ставят строители/админы на базах.
 */
public class BlockOfficialStash extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    public BlockOfficialStash() {
        super(Material.IRON);
        setRegistryName(Reference.MOD_ID, "official_stash");
        setUnlocalizedName(Reference.MOD_ID + ".official_stash");
        setCreativeTab(ModCreativeTab.TAB);
        setSoundType(SoundType.METAL);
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

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (world.isRemote || !(player instanceof EntityPlayerMP)) {
            return true;
        }
        EntityPlayerMP mp = (EntityPlayerMP) player;
        InventoryGrid stash = PlayerStashHolder.of(mp);
        if (stash != null) {
            ContainerSessions.openStash(mp, pos, stash);
        }
        return true;
    }
}
