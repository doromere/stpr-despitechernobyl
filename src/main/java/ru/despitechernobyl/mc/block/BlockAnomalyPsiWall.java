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
import ru.despitechernobyl.core.anomaly.PsiWallRules;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.anomaly.TileEntityPsiWall;

/**
 * Маркер аномалии «Пси-искажение» для строителей карты. Стена встаёт поперёк взгляда того, кто поставил блок. Правый клик в творческом режиме
 * меняет длину («радиус» 1..8, 4 блока на единицу), правый клик по верхней грани маркера меняет высоту (по списку 2..24 блоков), правый клик с пустой рукой на корточках поворачивает стену на 90 градусов.
 */
public class BlockAnomalyPsiWall extends BlockAnomalySpringboard {

    public BlockAnomalyPsiWall() {
        super("anomaly_psi_wall");
    }

    @Override
    protected TileEntityAnomaly newTile() {
        return new TileEntityPsiWall();
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityPsiWall && placer != null) {
            ((TileEntityPsiWall) tile).setAxis(PsiWallRules.axisFromYaw(placer.rotationYaw));
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (!player.isCreative()) {
            return false;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (player.isSneaking() && tile instanceof TileEntityPsiWall) {
            if (!world.isRemote && hand == EnumHand.MAIN_HAND) {
                TileEntityPsiWall wall = (TileEntityPsiWall) tile;
                wall.setAxis(PsiWallRules.rotate(wall.getAxis()));
                status(player, wall);
            }
            return true;
        }
        if (facing == EnumFacing.UP && tile instanceof TileEntityPsiWall) { // верхняя грань: высота
            if (!world.isRemote && hand == EnumHand.MAIN_HAND) {
                TileEntityPsiWall wall = (TileEntityPsiWall) tile;
                wall.setHeight(PsiWallRules.nextHeight(wall.getHeight()));
                status(player, wall);
            }
            return true;
        }
        boolean handled = super.onBlockActivated(world, pos, state, player, hand, facing, hitX, hitY, hitZ);
        if (!world.isRemote && hand == EnumHand.MAIN_HAND && tile instanceof TileEntityPsiWall) {
            status(player, (TileEntityPsiWall) tile);
        }
        return handled;
    }

    /** Строка состояния: ось, длина и высота. */
    private static void status(EntityPlayer player, TileEntityPsiWall wall) {
        player.sendStatusMessage(new TextComponentTranslation("msg.despitechernobyl.anomaly.psiwall", wall.getAxis() == 0 ? "X" : "Z",
                (int) PsiWallRules.length(wall.getRadius()), wall.getHeight()), true);
    }
}
