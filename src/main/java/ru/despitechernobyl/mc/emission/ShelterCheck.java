package ru.despitechernobyl.mc.emission;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Укрытие от выброса: у игрока над головой есть крыша. Правило (проект в docs/30-emission-design.md):
 * над игроком и над всеми восемью соседними столбиками (квадрат 3 на 3) вверх до неба есть хотя бы один сплошной непрозрачный блок.
 * Стекло, листва, лёд (не непрозрачные), ступени, плиты, заборы (не полные кубы) крышей не считаются.
 * Подвалы и подземелья подходят сами собой: над ними есть блоки. Стены не проверяются.
 */
public final class ShelterCheck {

    private ShelterCheck() {
    }

    /** Под крышей ли игрок (считает сервер). */
    public static boolean isCovered(World world, EntityPlayer player) {
        int x = MathHelper.floor(player.posX);
        int z = MathHelper.floor(player.posZ);
        int headY = MathHelper.floor(player.posY + player.height);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!hasRoof(world, x + dx, headY, z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Есть ли в столбике над точкой {@code (x, fromY, z)} (включая её) сплошной блок до верха мира. */
    public static boolean hasRoof(World world, int x, int fromY, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
        int top = world.getHeight();
        for (int y = Math.max(0, fromY); y < top; y++) {
            pos.setY(y);
            IBlockState state = world.getBlockState(pos);
            if (isRoofBlock(state)) {
                return true;
            }
        }
        return false;
    }

    /** Годится ли блок как крыша: непрозрачный полный куб. */
    public static boolean isRoofBlock(IBlockState state) {
        return state.getMaterial().isOpaque() && state.isFullCube();
    }
}
