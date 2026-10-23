package ru.despitechernobyl.mc.client.editor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import ru.despitechernobyl.core.props.ObjectTransform;
import ru.despitechernobyl.mc.block.BlockLootContainer;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/**
 * Рисует ящик, который изменил редактор объектов (размер, поворот в любой угол, наклон, смещение). Нетронутые ящики рисует обычный блок;
 * у изменённых в blockstate стоит {@code edited=true} (пустая модель), и всю картинку делает этот рендер. Берётся та же запечённая
 * модель блока (с поворотом лицом к игроку), поэтому текстура и свет такие же, как у обычного ящика.
 * Порядок преобразований тот же, что в {@link ObjectTransform#apply}: размер, крен, наклон, поворот, смещение вокруг центра основания.
 */
public class TesrLootContainer extends TileEntitySpecialRenderer<TileEntityLootContainer> {

    @Override
    public void render(TileEntityLootContainer tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (tile.getWorld() == null) {
            return;
        }
        IBlockState state = tile.getWorld().getBlockState(tile.getPos());
        if (!(state.getBlock() instanceof BlockLootContainer) || !state.getValue(BlockLootContainer.EDITED)) {
            return;
        }
        IBlockState base = state.withProperty(BlockLootContainer.EDITED, false); // как обычный блок: его модель с поворотом лицом к игроку
        BlockRendererDispatcher dispatcher = Minecraft.getMinecraft().getBlockRendererDispatcher();
        IBakedModel model = dispatcher.getModelForState(base);
        ObjectTransform t = tile.getTransform();
        BlockPos pos = tile.getPos();

        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.translate(x + 0.5 + t.getOffsetX(), y + t.getOffsetY(), z + 0.5 + t.getOffsetZ());
        GlStateManager.rotate((float) t.getYaw(), 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((float) t.getPitch(), 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate((float) t.getRoll(), 0.0F, 0.0F, 1.0F);
        GlStateManager.scale((float) t.getScaleX(), (float) t.getScaleY(), (float) t.getScaleZ());
        GlStateManager.translate(-0.5, 0.0, -0.5);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        buffer.setTranslation(-pos.getX(), -pos.getY(), -pos.getZ()); // вершины в координатах блока 0..1
        dispatcher.getBlockModelRenderer().renderModel(tile.getWorld(), model, base, pos, buffer, false, MathHelper.getPositionRandom(pos));
        buffer.setTranslation(0.0, 0.0, 0.0);
        tessellator.draw();

        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }
}
