package ru.despitechernobyl.mc.block;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ContainerType;
import ru.despitechernobyl.mc.container.ContainerSessions;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Блок-контейнер с лутом. Игрок ПКМ открывает окно с сеткой, содержимое берётся из таблицы лута
 * и периодически обновляется (респавн). Сломать может только оператор/креатив.
 */
public class BlockLootContainer extends BlockContainer {

    /** Куда смотрит лицевая сторона (текстура _front). Поворачивается при установке и при поворотах WorldEdit. */
    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    private final ContainerType type;

    public BlockLootContainer(ContainerType type) {
        super(Material.WOOD);
        this.type = type;
        setRegistryName(Reference.MOD_ID, type.getName());
        setUnlocalizedName(Reference.MOD_ID + "." + type.getName());
        setCreativeTab(ModCreativeTab.TAB);
        // На сервере с лутом контейнеры нельзя ломать выживанием и взрывами.
        setBlockUnbreakable();
        setResistance(6000000.0F);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    public ContainerType getContainerType() {
        return type;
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

    /** Лицевая сторона смотрит на игрока, который ставит блок. */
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
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityLootContainer(type);
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        // BlockContainer по умолчанию невидим, нам нужна обычная json-модель.
        return EnumBlockRenderType.MODEL;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityLootContainer) {
            TileEntityLootContainer container = (TileEntityLootContainer) tile;
            container.prepareForOpen();
            ContainerSessions.open((EntityPlayerMP) player, container);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        // Оператор сломал контейнер: содержимое выбрасываем на землю.
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityLootContainer) {
            for (ItemStack stack : ((TileEntityLootContainer) tile).toItemStacks()) {
                InventoryHelper.spawnItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            }
        }
        super.breakBlock(world, pos, state);
    }
}
