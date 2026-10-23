package ru.despitechernobyl.mc.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Инструмент «Редактор объектов» для операторов и строителей карты: правый клик по ящику открывает окно, где можно менять размер,
 * поворот в любой угол, наклон и смещение модели. Работает в творческом режиме или у оператора, сервер проверяет это ещё раз.
 * Срабатывает раньше обычного действия блока, поэтому окно ящика с лутом при этом не открывается.
 */
public class ItemModelEditor extends Item {

    public ItemModelEditor() {
        setRegistryName(Reference.MOD_ID, "model_editor");
        setUnlocalizedName(Reference.MOD_ID + ".model_editor");
        setCreativeTab(ModCreativeTab.TAB);
        setMaxStackSize(1);
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
                                           float hitZ, EnumHand hand) {
        if (!(world.getTileEntity(pos) instanceof TileEntityLootContainer)) {
            return EnumActionResult.PASS;
        }
        if (!player.isCreative() && !player.canUseCommand(2, "dc")) {
            if (!world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.editor.denied"), true);
            }
            return EnumActionResult.SUCCESS;
        }
        if (world.isRemote) {
            DespiteChernobyl.proxy.openEditorGui(pos);
        }
        return EnumActionResult.SUCCESS;
    }
}
