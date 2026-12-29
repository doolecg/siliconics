package dev.siliconics.client.tank;

import dev.siliconics.Keys;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BlockEntityRenderer;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.MultiBufferSource;
import dev.siliconics.mc.PoseStack;
import dev.siliconics.mc.RenderType;
import dev.siliconics.mc.States;
import dev.siliconics.mc.VertexConsumer;
import dev.siliconics.tank.TankEntity;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** Draws the fluid or chemical in a tank. Faces between two blocks of the same one are left out, so joined tanks show one body of it. */
final class TankRenderer implements BlockEntityRenderer<TankEntity> {
    /** Just behind the pane, which lies a sixteenth in. */
    private static final float IN = 1.05f / 16;
    private static final int BRIGHT = 0xF000F0;

    private static final class State {
        @Nullable TextureAtlasSprite sprite;
        int colour;
        boolean glows;
        float top;
        /** For each side, how full the tank there is of the same fluid, from 0 to 1. */
        final float[] beside = new float[6];
    }

    TankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(TankEntity tank, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        State state = new State();
        read(tank, state);
        draw(state, pose, buffers, light);
    }

    private static void read(TankEntity tank, State state) {
        ResKey held = tank.shownKey();
        Fluid fluid = held == null ? null : Keys.fluid(held);
        state.sprite = null;
        if (held == null || fluid == null && !Keys.chemical(held) || tank.shown() <= 0 || !(tank.getWorld() instanceof WorldClient level)) return;
        BlockPos at = tank.getPos();
        state.sprite = Diagram.sprite(held);
        state.colour = Diagram.colour(held, level, at);
        state.glows = fluid != null && States.getLightEmission(fluid.defaultFluidState().createLegacyBlock()) > 0;
        for (EnumFacing d : EnumFacing.values()) {
            state.beside[d.ordinal()] = level.getTileEntity(at.offset(d)) instanceof TankEntity t && held.equals(t.shownKey()) ? (float) t.shown() / TankEntity.STEPS : 0;
        }
        // With more of it above, it reaches the top of the block. Otherwise its surface stays under the pane.
        float floor = state.beside[EnumFacing.DOWN.ordinal()] > 0 ? 0 : IN;
        state.top = state.beside[EnumFacing.UP.ordinal()] > 0 ? 1 : floor + (float) tank.shown() / TankEntity.STEPS * (1 - IN - floor);
    }

    private static void draw(State state, PoseStack pose, MultiBufferSource buffers, int around) {
        TextureAtlasSprite sprite = state.sprite;
        if (sprite == null) return;
        int light = state.glows ? BRIGHT : around;
        new Body(pose.last(), buffers.getBuffer(RenderType.entityTranslucentCull(TextureMap.LOCATION_BLOCKS_TEXTURE)), sprite, state.colour, light, state.top, state.beside).draw();
    }

    private record Body(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, int colour, int light, float top, float[] beside) {
        private boolean meets(EnumFacing d) { return beside[d.ordinal()] > 0; }

        void draw() {
            float w = meets(EnumFacing.WEST) ? 0 : IN, e = meets(EnumFacing.EAST) ? 1 : 1 - IN, n = meets(EnumFacing.NORTH) ? 0 : IN, s = meets(EnumFacing.SOUTH) ? 1 : 1 - IN;
            float foot = meets(EnumFacing.DOWN) ? 0 : IN;
            if (!meets(EnumFacing.UP)) quad(EnumFacing.UP, w, top, n, w, top, s, e, top, s, e, top, n, w, n, w, s, e, s, e, n);
            if (!meets(EnumFacing.DOWN)) quad(EnumFacing.DOWN, w, foot, s, w, foot, n, e, foot, n, e, foot, s, w, s, w, n, e, n, e, s);
            side(EnumFacing.NORTH, foot, e, n, w, n);
            side(EnumFacing.SOUTH, foot, w, s, e, s);
            side(EnumFacing.WEST, foot, w, n, w, s);
            side(EnumFacing.EAST, foot, e, s, e, n);
        }
        /** One upright face, from its left to its right edge as seen from outside. */
        private void side(EnumFacing d, float foot, float x0, float z0, float x1, float z1) {
            // A lower level next to it leaves the part above that in sight.
            float there = beside[d.ordinal()], from = there <= 0 ? foot : there >= 1 ? 1 : foot + there * (1 - IN - foot);
            if (from >= top - 0.001f) return;
            float u0 = d.getAxis() == EnumFacing.Axis.Z ? x0 : z0, u1 = d.getAxis() == EnumFacing.Axis.Z ? x1 : z1;
            if (u0 > u1) { u0 = 1 - u0; u1 = 1 - u1; }
            quad(d, x0, top, z0, x0, from, z0, x1, from, z1, x1, top, z1, u0, 1 - top, u0, 1 - from, u1, 1 - from, u1, 1 - top);
        }
        /** @param p four corners, then the place of each in the picture */
        private void quad(EnumFacing d, float... p) {
            for (int i = 0; i < 4; i++) {
                buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(colour).setUv(sprite.getInterpolatedU(p[12 + i * 2]), sprite.getInterpolatedV(p[13 + i * 2]))
                        .setLight(light).setNormal(pose, d.getXOffset(), d.getYOffset(), d.getZOffset());
            }
        }
    }
}
