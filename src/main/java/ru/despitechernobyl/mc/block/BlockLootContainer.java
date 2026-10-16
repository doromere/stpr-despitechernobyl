package ru.despitechernobyl.mc.block;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ContainerType;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Блок-контейнер с лутом. Игрок ПКМ открывает инвентарь, содержимое берётся из таблицы лута
 * и периодически обновляется (респавн). Сломать может только оператор/креатив.
 */
public class BlockLootContainer extends BlockContainer {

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
    }

    public ContainerType getContainerType() {
        return type;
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
            player.displayGUIChest(container);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        // Оператор сломал контейнер: содержимое выбрасываем на землю.
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityLootContainer) {
            InventoryHelper.dropInventoryItems(world, pos, (TileEntityLootContainer) tile);
        }
        super.breakBlock(world, pos, state);
    }
}
