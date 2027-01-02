package dev.siliconics.client.tank;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.tank.TankEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws the fluid in a tank. Faces between two blocks of the same fluid are left out, so joined tanks show one body of it. */
final class TankRenderer implements BlockEntityRenderer<TankEntity, TankRenderer.State> {
    /** Just behind the pane, which lies a sixteenth in. */
    private static final float IN = 1.05f / 16;
    private static final int BRIGHT = 0xF000F0;

    static final class State extends BlockEntityRenderState {
        @Nullable TextureAtlasSprite sprite;
        int colour;
        boolean glows;
        float top;
        /** For each side, how full the tank there is of the same fluid, from 0 to 1. */
        final float[] beside = new float[6];
    }

    TankRenderer(BlockEntityRendererProvider.Context context) {}

    /** As far as the level of a power bank. With the 64 blocks of the game a tank looks empty from further away. */
    @Override public int getViewDistance() { return 192; }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(TankEntity tank, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(tank, state, partialTicks, camera, breaking);
        Fluid fluid = tank.shownFluid();
        state.sprite = null;
        if (fluid == null || tank.shown() <= 0 || !(tank.getLevel() instanceof ClientLevel level)) return;
        BlockPos at = tank.getBlockPos();
        state.sprite = Diagram.sprite(fluid);
        state.colour = Diagram.colour(fluid, level, at);
        state.glows = fluid.defaultFluidState().createLegacyBlock().getLightEmission() > 0;
        for (Direction d : Direction.values()) {
            state.beside[d.ordinal()] = level.getBlockEntity(at.relative(d)) instanceof TankEntity t && t.shownFluid() == fluid ? (float) t.shown() / TankEntity.STEPS : 0;
        }
        // With more of it above, it reaches the top of the block. Otherwise its surface stays under the pane.
        float floor = state.beside[Direction.DOWN.ordinal()] > 0 ? 0 : IN;
        state.top = state.beside[Direction.UP.ordinal()] > 0 ? 1 : floor + (float) tank.shown() / TankEntity.STEPS * (1 - IN - floor);
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        TextureAtlasSprite sprite = state.sprite;
        if (sprite == null) return;
        float[] beside = state.beside.clone();
        float top = state.top;
        int colour = state.colour, light = state.glows ? BRIGHT : state.lightCoords;
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCullItemTarget(sprite.atlasLocation()), (at, buffer) -> new Body(at, buffer, sprite, colour, light, top, beside).draw());
    }

    private record Body(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, int colour, int light, float top, float[] beside) {
        private boolean meets(Direction d) { return beside[d.ordinal()] > 0; }

        void draw() {
            float w = meets(Direction.WEST) ? 0 : IN, e = meets(Direction.EAST) ? 1 : 1 - IN, n = meets(Direction.NORTH) ? 0 : IN, s = meets(Direction.SOUTH) ? 1 : 1 - IN;
            float foot = meets(Direction.DOWN) ? 0 : IN;
            if (!meets(Direction.UP)) quad(Direction.UP, w, top, n, w, top, s, e, top, s, e, top, n, w, n, w, s, e, s, e, n);
            if (!meets(Direction.DOWN)) quad(Direction.DOWN, w, foot, s, w, foot, n, e, foot, n, e, foot, s, w, s, w, n, e, n, e, s);
            side(Direction.NORTH, foot, e, n, w, n);
            side(Direction.SOUTH, foot, w, s, e, s);
            side(Direction.WEST, foot, w, n, w, s);
            side(Direction.EAST, foot, e, s, e, n);
        }
        /** One upright face, from its left to its right edge as seen from outside. */
        private void side(Direction d, float foot, float x0, float z0, float x1, float z1) {
            // A lower level next to it leaves the part above that in sight.
            float there = beside[d.ordinal()], from = there <= 0 ? foot : there >= 1 ? 1 : foot + there * (1 - IN - foot);
            if (from >= top - 0.001f) return;
            float u0 = d.getAxis() == Direction.Axis.Z ? x0 : z0, u1 = d.getAxis() == Direction.Axis.Z ? x1 : z1;
            if (u0 > u1) { u0 = 1 - u0; u1 = 1 - u1; }
            quad(d, x0, top, z0, x0, from, z0, x1, from, z1, x1, top, z1, u0, 1 - top, u0, 1 - from, u1, 1 - from, u1, 1 - top);
        }
        /** @param p four corners, then the place of each in the picture */
        private void quad(Direction d, float... p) {
            for (int i = 0; i < 4; i++) {
                buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(colour).setUv(sprite.getU(p[12 + i * 2]), sprite.getV(p[13 + i * 2]))
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, d.getStepX(), d.getStepY(), d.getStepZ());
            }
        }
    }
}
