package ru.despitechernobyl.mc.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import ru.despitechernobyl.core.anomaly.PendulumRules;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityPendulum;

/**
 * Маркер аномалии «Маятник» для строителей карты. Центр полосы в маркере, полоса идёт вдоль взгляда того, кто поставил блок. Правый клик в творческом
 * режиме меняет длину («радиус» 1..8, 4 блока на единицу), правый клик по верхней грани меняет ширину (1..6 блоков), правый клик с пустой рукой на
 * корточках поворачивает полосу на 90 градусов.
 */
public class BlockAnomalyPendulum extends BlockAnomalySpringboard {

    public BlockAnomalyPendulum() {
        super("anomaly_pendulum");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityPendulum();
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityPendulum && placer != null) {
            ((TileEntityPendulum) tile).setAxis(PendulumRules.axisFromYaw(placer.rotationYaw));
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (!player.isCreative()) {
            return false;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntityPendulum)) {
            return false;
        }
        TileEntityPendulum pend = (TileEntityPendulum) tile;
        boolean main = hand == EnumHand.MAIN_HAND;
        if (player.isSneaking()) {
            if (!world.isRemote && main) {
                pend.setAxis(PendulumRules.rotate(pend.getAxis()));
                status(player, pend);
            }
            return true;
        }
        if (facing == EnumFacing.UP) { // верхняя грань: ширина
            if (!world.isRemote && main) {
                pend.setWidth(PendulumRules.nextWidth(pend.getWidth()));
                status(player, pend);
            }
            return true;
        }
        boolean handled = super.onBlockActivated(world, pos, state, player, hand, facing, hitX, hitY, hitZ);
        if (!world.isRemote && main) {
            status(player, pend);
        }
        return handled;
    }

    private static void status(EntityPlayer player, TileEntityPendulum pend) {
        player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.anomaly.pendulum", pend.getAxis() == 0 ? "X" : "Z",
                (int) PendulumRules.length(pend.getRadius()), pend.getWidth()), true);
    }
}
