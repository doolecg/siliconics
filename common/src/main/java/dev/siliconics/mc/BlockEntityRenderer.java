package dev.siliconics.mc;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.Vec3d;
import org.jspecify.annotations.Nullable;

/** Draws what a block's model cannot show, such as moving parts. */
public interface BlockEntityRenderer<T extends TileEntity> {
    void render(T entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay);
    /** In blocks. */
    default int getViewDistance() { return 64; }
    default boolean shouldRender(T entity, Vec3d camera) { return Positions.atCenterOf(entity.getPos()).squareDistanceTo(camera) < (double) getViewDistance() * getViewDistance(); }

    /** The same as the game wants it. */
    final class Special<T extends TileEntity> extends TileEntitySpecialRenderer<T> {
        private static final MultiBufferSource.BufferSource BUFFERS = new MultiBufferSource.BufferSource();
        private final BlockEntityRendererProvider<T> make;
        private @Nullable BlockEntityRenderer<T> own;
        public Special(BlockEntityRendererProvider<T> make) { this.make = make; }

        private BlockEntityRenderer<T> own() {
            if (own == null) own = make.create(new BlockEntityRendererProvider.Context());
            return own;
        }
        /** In blocks, squared. */
        public double reach() { int far = own().getViewDistance(); return (double) far * far; }

        @Override public void render(T entity, double x, double y, double z, float partialTicks, int cracks, float alpha) {
            Vec3d eye = new Vec3d(TileEntityRendererDispatcher.staticPlayerX, TileEntityRendererDispatcher.staticPlayerY, TileEntityRendererDispatcher.staticPlayerZ);
            if (cracks >= 0 || !own().shouldRender(entity, eye)) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            BUFFERS.eye(-x, -y, -z);
            own.render(entity, partialTicks, new PoseStack(), BUFFERS, entity.hasWorld() ? entity.getWorld().getCombinedLight(entity.getPos(), 0) : 0xF000F0, 0);
            BUFFERS.endBatch();
            GlStateManager.popMatrix();
        }
    }
}
