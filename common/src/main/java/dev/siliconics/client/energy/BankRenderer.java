package dev.siliconics.client.energy;

import dev.siliconics.Siliconics;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.energy.BankEntity;
import dev.siliconics.mc.BlockEntityRenderer;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.MultiBufferSource;
import dev.siliconics.mc.PoseStack;
import dev.siliconics.mc.RenderType;
import dev.siliconics.mc.VertexConsumer;
import java.util.Map;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;

/**
 * Draws the level behind the windows of a power bank, at most two flat pieces for each side of a block. Each block draws its own
 * part, so that the game can leave out those that are not in sight.
 */
final class BankRenderer implements BlockEntityRenderer<BankEntity> {
    private static final ResourceLocation LEVEL = Siliconics.id("textures/block/bank_level.png"), TOP = Siliconics.id("textures/block/bank_level_top.png");
    private static final int BRIGHT = 0xF000F0, WHITE = 0xFFFFFFFF, FAR = 192;
    /** Between the glass and the dark back. */
    private static final float DEEP = 1.8f / 16;

    BankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public int getViewDistance() { return FAR; }
    @Override public boolean shouldRender(BankEntity bank, Vec3d camera) { return bank.lit() > 0 && BlockEntityRenderer.super.shouldRender(bank, camera); }

    @Override public void render(BankEntity bank, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Map<Side, Pane> panes = bank.panes();
        int lit = bank.lit(), body = Math.min(16, lit - Windows.SURFACE);
        if (body > 0) {
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutout(LEVEL));
            panes.forEach((side, pane) -> piece(pose.last(), buffer, side, pane, 0, body, 16));
        }
        if (lit < Windows.UNDER) {
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutout(TOP));
            panes.forEach((side, pane) -> piece(pose.last(), buffer, side, pane, body, lit, lit));
        }
    }

    /** The rows from {@code low} up to {@code high} of what this block shows of a window. The picture starts at {@code from} and runs down. */
    private static void piece(PoseStack.Pose pose, VertexConsumer buffer, Side side, Pane pane, int low, int high, int from) {
        float left = Math.max(0, pane.left()) / 16f, right = Math.min(16, pane.right()) / 16f, foot = Math.max(Math.max(0, low), pane.bottom()) / 16f, top = Math.min(Math.min(16, high), pane.top()) / 16f, start = from / 16f;
        if (left >= right || foot >= top) return;
        EnumFacing d = EnumFacing.values()[side.ordinal()];
        corner(pose, buffer, d, left, top, start);
        corner(pose, buffer, d, left, foot, start);
        corner(pose, buffer, d, right, foot, start);
        corner(pose, buffer, d, right, top, start);
    }
    /** @param across from the left edge of the side as somebody outside sees it */
    private static void corner(PoseStack.Pose pose, VertexConsumer buffer, EnumFacing d, float across, float up, float start) {
        float x = switch (d) { case NORTH -> 1 - across; case SOUTH -> across; case WEST -> DEEP; default -> 1 - DEEP; };
        float z = switch (d) { case WEST -> across; case EAST -> 1 - across; case NORTH -> DEEP; default -> 1 - DEEP; };
        buffer.addVertex(pose, x, up, z).setColor(WHITE).setUv(across, start - up).setLight(BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
