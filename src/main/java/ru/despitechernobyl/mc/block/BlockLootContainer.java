package ru.despitechernobyl.mc.block;

import javax.annotation.Nullable;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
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
import ru.despitechernobyl.core.ContainerType;
import ru.despitechernobyl.core.props.ObjectTransform;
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

    /**
     * Редактор изменил размер, поворот или смещение модели. Тогда блок сам модель не рисует (пустая модель в blockstate),
     * её рисует {@code TesrLootContainer} по настройкам из TileEntity. Нетронутые ящики остаются быстрыми обычными блоками.
     */
    public static final PropertyBool EDITED = PropertyBool.create("edited");

    private final ContainerType type;

    /** Коробка модели при повороте на юг/север (null: целый куб, обычный блок с текстурами по граням). Для запада и востока x и z меняются местами. */
    @Nullable
    private final AxisAlignedBB bounds;

    /** Контейнер в виде целого куба (текстуры по граням, json-модель). */
    public BlockLootContainer(ContainerType type) {
        this(type, null);
    }

    /**
     * Контейнер с 3D-моделью (OBJ): {@code bounds} это коробка модели в блоке {@code {x0, y0, z0, x1, y1, z1}} (её печатает
     * tools/glb_to_block_model.py), по ней считаются столкновения и выделение. Модель стоит по центру блока, поэтому поворот на 90 градусов
     * это обмен x и z.
     */
    public BlockLootContainer(ContainerType type, @Nullable double[] bounds) {
        super(Material.WOOD);
        this.type = type;
        this.bounds = bounds == null ? null : new AxisAlignedBB(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        setRegistryName(Reference.MOD_ID, type.getName());
        setUnlocalizedName(Reference.MOD_ID + "." + type.getName());
        setCreativeTab(ModCreativeTab.TAB);
        // На сервере с лутом контейнеры нельзя ломать выживанием и взрывами.
        setBlockUnbreakable();
        setResistance(6000000.0F);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(EDITED, false));
    }

    public ContainerType getContainerType() {
        return type;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, EDITED);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(EDITED, (meta & 4) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(EDITED) ? 4 : 0);
    }

    /** Лицевая сторона смотрит на игрока, который ставит блок. */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
                                            float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite()).withProperty(EDITED, false);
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

    // Модель не заполняет весь куб, поэтому соседние грани нельзя «прятать».
    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return bounds == null;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return bounds == null;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        AxisAlignedBB base = bounds == null ? FULL_BLOCK_AABB : bounds;
        EnumFacing facing = state.getValue(FACING);
        if (bounds != null && (facing == EnumFacing.EAST || facing == EnumFacing.WEST)) {
            base = new AxisAlignedBB(bounds.minZ, bounds.minY, bounds.minX, bounds.maxZ, bounds.maxY, bounds.maxX);
        }
        if (state.getValue(EDITED)) {
            TileEntity tile = source.getTileEntity(pos);
            if (tile instanceof TileEntityLootContainer) {
                // коробка по размеру изменённой модели (в пределах своего блока: Minecraft не умеет больше)
                double[] b = ((TileEntityLootContainer) tile).getTransform()
                        .boundsOf(new double[] {base.minX, base.minY, base.minZ, base.maxX, base.maxY, base.maxZ});
                return new AxisAlignedBB(b[0], b[1], b[2], b[3], b[4], b[5]);
            }
        }
        return base;
    }

    /**
     * Применяет настройки редактора (только сервер): записывает их в TileEntity, переключает способ рисования
     * (изменённая модель рисуется особым рендером, нетронутая обычным блоком) и рассылает клиентам.
     */
    public static void applyTransform(World world, BlockPos pos, ObjectTransform transform) {
        TileEntity tile = world.getTileEntity(pos);
        IBlockState state = world.getBlockState(pos);
        if (!(tile instanceof TileEntityLootContainer) || !(state.getBlock() instanceof BlockLootContainer)) {
            return;
        }
        ((TileEntityLootContainer) tile).setTransform(transform);
        IBlockState next = state.withProperty(EDITED, !transform.isIdentity());
        if (next != state) {
            world.setBlockState(pos, next, 3);
        } else {
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    /** К контейнеру-модели нельзя прикрепить факел, табличку и т.п. */
    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return bounds == null ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getBlockLayer() {
        return bounds == null ? BlockRenderLayer.SOLID : BlockRenderLayer.CUTOUT;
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
