package ru.despitechernobyl.mc.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityBubbleExit;
import ru.despitechernobyl.mc.anomaly.TileEntitySpaceBubble;
import ru.despitechernobyl.mc.init.ModCreativeTab;

/**
 * «Связыватель пузырей»: инструмент строителей карты, который связывает пространственные пузыри с выходами. Когда на карте много пузырей, это быстрее
 * всяких номеров: нажали на пузырь, нажали на выход, и пара готова (линия связи видна в творческом режиме и с маркерами в руке).
 * <ul>
 * <li>Нажать на <b>пузырь</b>: пузырь выбран (потом нажмите на выход). Если уже выбран <b>выход</b>, пузырь сразу связывается с ним, и выход остаётся
 * выбранным: так можно быстро нажать на много пузырей подряд.</li>
 * <li>Нажать на <b>выход</b>: если выбран пузырь, они связываются; иначе выход выбран (потом нажимайте на пузыри).</li>
 * <li>Правый клик по воздуху на корточках: сбросить выбор.</li>
 * </ul>
 * Выбор хранится в самом предмете. Работает в творческом режиме или у оператора.
 */
public class ItemBubbleLinker extends Item {

    private static final String KIND = "kind";
    private static final String POS = "pos";
    private static final int KIND_BUBBLE = 1;
    private static final int KIND_EXIT = 2;

    public ItemBubbleLinker() {
        setRegistryName(Reference.MOD_ID, "bubble_linker");
        setUnlocalizedName(Reference.MOD_ID + ".bubble_linker");
        setCreativeTab(ModCreativeTab.TAB);
        setMaxStackSize(1);
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ,
                                           EnumHand hand) {
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntitySpaceBubble) && !(tile instanceof TileEntityBubbleExit)) {
            return EnumActionResult.PASS;
        }
        if (!player.isCreative() && !player.canUseCommand(2, "dc")) {
            if (!world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.denied"), true);
            }
            return EnumActionResult.SUCCESS;
        }
        if (world.isRemote) {
            return EnumActionResult.SUCCESS;
        }
        ItemStack stack = player.getHeldItem(hand);
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        int kind = tag.getInteger(KIND);
        BlockPos selected = tag.hasKey(POS) ? BlockPos.fromLong(tag.getLong(POS)) : null;
        if (tile instanceof TileEntitySpaceBubble) {
            if (kind == KIND_EXIT && selected != null) {
                link(world, player, (TileEntitySpaceBubble) tile, selected);
            } else {
                select(stack, tag, KIND_BUBBLE, pos);
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.selected_bubble"), true);
            }
        } else {
            if (kind == KIND_BUBBLE && selected != null && world.getTileEntity(selected) instanceof TileEntitySpaceBubble) {
                link(world, player, (TileEntitySpaceBubble) world.getTileEntity(selected), pos);
                stack.setTagCompound(new NBTTagCompound()); // пузырь связан: выбор очищаем
            } else {
                select(stack, tag, KIND_EXIT, pos);
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.selected_exit"), true);
            }
        }
        return EnumActionResult.SUCCESS;
    }

    private static void select(ItemStack stack, NBTTagCompound tag, int kind, BlockPos pos) {
        tag.setInteger(KIND, kind);
        tag.setLong(POS, pos.toLong());
        stack.setTagCompound(tag);
    }

    /** Связывает пузырь с выходом и сообщает, сколько пузырей теперь ведёт на этот выход. */
    private static void link(World world, EntityPlayer player, TileEntitySpaceBubble bubble, BlockPos exit) {
        bubble.setTarget(exit);
        int count = 0;
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(world)) {
            if (a instanceof TileEntitySpaceBubble && exit.equals(((TileEntitySpaceBubble) a).getTarget())) {
                count++;
            }
        }
        player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.linked", exit.getX(), exit.getY(), exit.getZ(), count), true);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (player.isSneaking() && stack.hasTagCompound()) {
            if (!world.isRemote) {
                stack.setTagCompound(new NBTTagCompound());
                player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.bubble.cleared"), true);
            }
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        return new ActionResult<>(EnumActionResult.PASS, stack);
    }
}
