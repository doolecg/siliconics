package dev.siliconics.client.energy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.siliconics.Siliconics;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.energy.BankEntity;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws the level behind the windows of a power bank, at most two flat pieces for each side of a block. Each block draws its own
 * part, so that the game can leave out those that are not in sight.
 */
final class BankRenderer implements BlockEntityRenderer<BankEntity, BankRenderer.State> {
    private static final Identifier LEVEL = Siliconics.id("textures/block/bank_level.png"), TOP = Siliconics.id("textures/block/bank_level_top.png");
    private static final int BRIGHT = 0xF000F0, WHITE = 0xFFFFFFFF, FAR = 192;
    /** Between the glass and the dark back. */
    private static final float DEEP = 1.8f / 16;

    static final class State extends BlockEntityRenderState {
        Map<Side, Pane> panes = Map.of();
        int lit;
    }

    BankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public State createRenderState() { return new State(); }
    @Override public int getViewDistance() { return FAR; }
    @Override public boolean shouldRender(BankEntity bank, Vec3 camera) { return bank.lit() > 0 && BlockEntityRenderer.super.shouldRender(bank, camera); }

    @Override public void extractRenderState(BankEntity bank, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(bank, state, partialTicks, camera, breaking);
        state.panes = bank.panes();
        state.lit = bank.lit();
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        Map<Side, Pane> panes = state.panes;
        int lit = state.lit;
        int body = Math.min(16, lit - Windows.SURFACE);
        if (body > 0) out.submitCustomGeometry(pose, RenderTypes.entityCutout(LEVEL), (at, buffer) -> panes.forEach((side, pane) -> piece(at, buffer, side, pane, 0, body, 16)));
        if (lit < Windows.UNDER) out.submitCustomGeometry(pose, RenderTypes.entityCutout(TOP), (at, buffer) -> panes.forEach((side, pane) -> piece(at, buffer, side, pane, body, lit, lit)));
    }

    /** The rows from {@code low} up to {@code high} of what this block shows of a window. The picture starts at {@code from} and runs down. */
    private static void piece(PoseStack.Pose pose, VertexConsumer buffer, Side side, Pane pane, int low, int high, int from) {
        float left = Math.max(0, pane.left()) / 16f, right = Math.min(16, pane.right()) / 16f, foot = Math.max(Math.max(0, low), pane.bottom()) / 16f, top = Math.min(Math.min(16, high), pane.top()) / 16f, start = from / 16f;
        if (left >= right || foot >= top) return;
        Direction d = Direction.values()[side.ordinal()];
        corner(pose, buffer, d, left, top, start);
        corner(pose, buffer, d, left, foot, start);
        corner(pose, buffer, d, right, foot, start);
        corner(pose, buffer, d, right, top, start);
    }
    /** @param across from the left edge of the side as somebody outside sees it */
    private static void corner(PoseStack.Pose pose, VertexConsumer buffer, Direction d, float across, float up, float start) {
        float x = switch (d) { case NORTH -> 1 - across; case SOUTH -> across; case WEST -> DEEP; default -> 1 - DEEP; };
        float z = switch (d) { case WEST -> across; case EAST -> 1 - across; case NORTH -> DEEP; default -> 1 - DEEP; };
        buffer.addVertex(pose, x, up, z).setColor(WHITE).setUv(across, start - up).setOverlay(OverlayTexture.NO_OVERLAY).setLight(BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
