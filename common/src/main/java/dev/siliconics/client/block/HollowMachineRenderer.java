package dev.siliconics.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.Automation;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.client.ClientReg;
import dev.siliconics.making.Making;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.quantum.Quantum;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Animates the moving mechanical parts and layered glowing beams inside the hollow working bays
 * of Lithography, Fabricator, Recovery Bench, Matter Condenser, Scanner, and Replicator.
 */
public final class HollowMachineRenderer<E extends MachineEntity> implements BlockEntityRenderer<E, HollowMachineRenderer.State> {
    public enum Kind { LITHOGRAPHY, FABRICATOR, RECOVERY_BENCH, MATTER_CONDENSER, SCANNER, REPLICATOR, CRYOSTAT }

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final Identifier TEX_IRON = tex("block/hollow_iron");
    private static final Identifier TEX_COPPER = tex("block/hollow_copper");
    private static final Identifier TEX_DARK = tex("block/part/dark");
    private static final Identifier TEX_BEAM_BLUE = tex("block/hollow_beam_blue");
    private static final Identifier TEX_BEAM_AMBER = tex("block/hollow_beam_amber");
    private static final Identifier TEX_BEAM_TEAL = tex("block/hollow_beam_teal");
    private static final Identifier TEX_HOLO = tex("block/hollow_holo");
    private static final Identifier TEX_PURPLE = tex("block/part/glow_purple");

    private final Kind kind;

    private HollowMachineRenderer(Kind kind, BlockEntityRendererProvider.Context context) {
        this.kind = kind;
    }

    public static void init() {
        reg(Making.LITHOGRAPHY.entity(), Kind.LITHOGRAPHY);
        reg(Automation.FABRICATOR.entity(), Kind.FABRICATOR);
        reg(NasFeature.BENCH.entity(), Kind.RECOVERY_BENCH);
        reg(Quantum.CONDENSER.entity(), Kind.MATTER_CONDENSER);
        reg(Quantum.SCANNER.entity(), Kind.SCANNER);
        reg(Quantum.REPLICATOR.entity(), Kind.REPLICATOR);
        reg(Quantum.CRYOSTAT, Kind.CRYOSTAT);
    }

    private static <T extends MachineEntity> void reg(dev.siliconics.Reg.Entry<net.minecraft.world.level.block.entity.BlockEntityType<T>> type, Kind kind) {
        BlockEntityRendererProvider<T, State> provider = ctx -> new HollowMachineRenderer<>(kind, ctx);
        ClientReg.renderer(type, provider);
    }

    private static Identifier tex(String path) {
        return Identifier.fromNamespaceAndPath(Siliconics.ID, "textures/" + path + ".png");
    }

    public static final class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        boolean lit;
        float time;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(E entity, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, camera, breaking);
        BlockState bs = entity.getBlockState();
        state.facing = bs.hasProperty(MachineBlock.FACING) ? bs.getValue(MachineBlock.FACING) : Direction.NORTH;
        state.lit = bs.hasProperty(MachineBlock.LIT) && bs.getValue(MachineBlock.LIT);
        long ticks = entity.getLevel() != null ? entity.getLevel().getGameTime() : 0L;
        state.time = (ticks % 24000L) + partialTicks;
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        float yDeg = switch (state.facing) {
            case EAST -> -90.0f;
            case SOUTH -> 180.0f;
            case WEST -> 90.0f;
            default -> 0.0f;
        };
        if (yDeg != 0.0f) pose.mulPose(Axis.YP.rotationDegrees(yDeg));
        pose.translate(-0.5f, 0.0f, -0.5f);

        int light = state.lightCoords;
        float t = state.time;
        boolean active = state.lit;

        switch (kind) {
            case LITHOGRAPHY -> renderLithography(pose, out, light, t, active);
            case FABRICATOR -> renderFabricator(pose, out, light, t, active);
            case RECOVERY_BENCH -> renderRecoveryBench(pose, out, light, t, active);
            case MATTER_CONDENSER -> renderCondenser(pose, out, light, t, active);
            case SCANNER -> renderScanner(pose, out, light, t, active);
            case REPLICATOR -> renderReplicator(pose, out, light, t, active);
            case CRYOSTAT -> renderCryostat(pose, out, light, t, active);
        }

        pose.popPose();
    }

    private static void renderLithography(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        float hx = active ? 8.0f + 2.6f * (float) Math.sin(t * 0.14f) : 8.0f;
        float hz = active ? 8.0f + 1.8f * (float) Math.cos(t * 0.09f) : 8.0f;
        // Upper gantry rail + sliding optical lens carriage + copper nozzle
        submitBox(pose, out, TEX_IRON, 2.2f, 11.4f, hz - 0.7f, 15.2f, 12.6f, hz + 0.7f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_DARK, hx - 1.9f, 9.6f, hz - 1.9f, hx + 1.9f, 12.2f, hz + 1.9f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_COPPER, hx - 1.1f, 8.9f, hz - 1.1f, hx + 1.1f, 9.7f, hz + 1.1f, 0xFFFFFFFF, light);
        if (active) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(t * 0.6f);
            float br = 0.7f + 0.2f * pulse;
            submitBox(pose, out, TEX_BEAM_BLUE, hx - br, 5.1f, hz - br, hx + br, 8.9f, hz + br, 0xE8FFFFFF, FULL_BRIGHT);
            submitBox(pose, out, TEX_BEAM_BLUE, hx - 1.6f, 5.1f, hz - 1.6f, hx + 1.6f, 5.45f, hz + 1.6f, 0xD8FFFFFF, FULL_BRIGHT);
        }
    }

    private static void renderFabricator(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        // Gentle idle CNC patrol; faster laser welding when lit
        float spd = active ? 0.16f : 0.045f;
        float gx = 8.0f + 2.8f * (float) Math.sin(t * spd);
        float gz = 7.6f + 2.2f * (float) Math.sin(t * spd * 1.47f + 1.1f);
        submitBox(pose, out, TEX_IRON, 2.1f, 11.4f, gz - 0.65f, 14.5f, 12.5f, gz + 0.65f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_DARK, gx - 1.4f, 9.2f, gz - 1.4f, gx + 1.4f, 12.6f, gz + 1.4f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_COPPER, gx - 0.8f, 8.2f, gz - 0.8f, gx + 0.8f, 9.2f, gz + 0.8f, 0xFFFFFFFF, light);
        // Subtle pulsing amber weld beam onto the 3x3 build bed
        boolean weld = active || Math.sin(t * 0.12f) > 0.35f;
        if (weld) {
            float r = active ? 0.65f : 0.45f;
            submitBox(pose, out, TEX_BEAM_AMBER, gx - r, 4.0f, gz - r, gx + r, 8.2f, gz + r, 0xE4FFFFFF, FULL_BRIGHT);
            submitBox(pose, out, TEX_BEAM_AMBER, gx - 1.3f, 4.0f, gz - 1.3f, gx + 1.3f, 4.45f, gz + 1.3f, 0xD0FFFFFF, FULL_BRIGHT);
        }
    }

    private static void renderRecoveryBench(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        float sz = active ? 6.6f + 2.8f * (float) Math.sin(t * 0.12f) : 9.4f;
        // Overhead hopper-iron diagnostic scanner bar
        submitBox(pose, out, TEX_IRON, 2.5f, 11.4f, sz - 0.85f, 13.5f, 12.8f, sz + 0.85f, 0xFFFFFFFF, light);
        if (active) {
            submitBox(pose, out, TEX_BEAM_TEAL, 4.2f, 5.3f, sz - 0.35f, 11.8f, 11.4f, sz + 0.35f, 0xCCFFFFFF, FULL_BRIGHT);
        }
    }

    private static void renderCondenser(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        // AE2-Inscriber-style 4-way compression pistons pumping around a faceted violet singularity crystal!
        float wave = active ? (0.5f - 0.5f * (float) Math.cos(t * 0.22f)) : 0.0f;
        float stroke = wave * 2.3f;
        float coreR = active ? (2.5f - wave * 0.7f) : 1.7f;
        // Top & bottom iron rams
        submitBox(pose, out, TEX_IRON, 4.6f, 3.3f, 4.6f, 11.4f, 4.3f + stroke, 11.4f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_IRON, 4.6f, 11.7f - stroke, 4.6f, 11.4f, 12.7f, 11.4f, 0xFFFFFFFF, light);
        // Left & right copper rams
        submitBox(pose, out, TEX_COPPER, 1.0f, 6.0f, 5.6f, 2.8f + stroke * 0.85f, 10.0f, 10.4f, 0xFFFFFFFF, light);
        submitBox(pose, out, TEX_COPPER, 13.2f - stroke * 0.85f, 6.0f, 5.6f, 15.0f, 10.0f, 10.4f, 0xFFFFFFFF, light);
        // Suspended faceted violet singularity core (rotates gently!)
        pose.pushPose();
        pose.translate(0.5f, 0.5f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(active ? t * 4.5f : t * 0.8f));
        if (active) pose.mulPose(Axis.XP.rotationDegrees(22.5f * (float) Math.sin(t * 0.1f)));
        pose.translate(-0.5f, -0.5f, -0.5f);
        submitBox(pose, out, TEX_PURPLE, 8.0f - coreR, 8.0f - coreR, 8.0f - coreR, 8.0f + coreR, 8.0f + coreR, 8.0f + coreR,
                active ? 0xFFFFFFFF : 0xB8FFFFFF, active ? FULL_BRIGHT : light, true);
        pose.popPose();
    }

    private static void renderScanner(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        if (active) {
            float sy = 8.0f + 3.4f * (float) Math.sin(t * 0.14f);
            // Pulsing holographic specimen rotating gently on pedestal
            pose.pushPose();
            pose.translate(0.5f, 0.45f, 0.5f);
            pose.mulPose(Axis.YP.rotationDegrees(t * 2.4f));
            pose.translate(-0.5f, -0.45f, -0.5f);
            submitBox(pose, out, TEX_HOLO, 6.3f, 4.5f, 6.3f, 9.7f, 10.5f, 9.7f, 0xC8FFFFFF, FULL_BRIGHT);
            pose.popPose();
            // Horizontal sweeping teal laser scan curtain
            submitBox(pose, out, TEX_BEAM_TEAL, 3.3f, sy, 4.2f, 12.7f, sy + 0.65f, 11.8f, 0xCCFFFFFF, FULL_BRIGHT);
        } else {
            // Subtle resting scan plane just above pedestal
            submitBox(pose, out, TEX_BEAM_TEAL, 4.6f, 4.05f, 5.6f, 11.4f, 4.35f, 10.4f, 0x70FFFFFF, FULL_BRIGHT);
        }
    }

    private static void renderReplicator(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        if (active) {
            // Layer-by-layer rising holographic reconstruction cube + vertical violet plasma column
            float cycle = (t * 0.025f) % 1.0f;
            float buildH = 1.2f + cycle * 6.4f;
            float r = 0.75f + 0.15f * (float) Math.sin(t * 0.4f);
            submitBox(pose, out, TEX_PURPLE, 8.0f - r, 3.9f, 8.0f - r, 8.0f + r, 12.1f, 8.0f + r, 0xD8FFFFFF, FULL_BRIGHT);
            submitBox(pose, out, TEX_HOLO, 5.5f, 4.0f, 5.5f, 10.5f, 4.0f + buildH, 10.5f, 0xD8FFFFFF, FULL_BRIGHT);
        } else {
            // Faint standby plasma filament between copper rings
            submitBox(pose, out, TEX_PURPLE, 7.6f, 3.9f, 7.6f, 8.4f, 12.1f, 8.4f, 0x78FFFFFF, FULL_BRIGHT);
        }
    }

    private static void renderCryostat(PoseStack pose, SubmitNodeCollector out, int light, float t, boolean active) {
        // Floating, gently rotating faceted amethyst QPU crystal suspended inside the golden dilution cradle (y=4.2..9.2)
        float bob = 0.35f * (float) Math.sin(t * (active ? 0.12f : 0.05f));
        float cy = 6.7f + bob;
        float r = active ? (1.95f + 0.15f * (float) Math.sin(t * 0.25f)) : 1.75f;
        pose.pushPose();
        pose.translate(0.5f, cy / 16.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(active ? t * 3.2f : t * 0.7f));
        pose.mulPose(Axis.XP.rotationDegrees(35.26f));
        pose.mulPose(Axis.ZP.rotationDegrees(45.0f));
        pose.translate(-0.5f, -cy / 16.0f, -0.5f);
        submitBox(pose, out, TEX_PURPLE, 8.0f - r, cy - r, 8.0f - r, 8.0f + r, cy + r, 8.0f + r,
                active ? 0xFFFFFFFF : 0xD0FFFFFF, active ? FULL_BRIGHT : light, true);
        pose.popPose();
        // When cold/running: glowing vertical cyan-violet containment beam connecting QPU into the gold stages!
        if (active) {
            float br = 0.65f + 0.15f * (float) Math.sin(t * 0.35f);
            submitBox(pose, out, TEX_BEAM_BLUE, 8.0f - br, 4.2f, 8.0f - br, 8.0f + br, 9.2f, 8.0f + br, 0xB8FFFFFF, FULL_BRIGHT);
        }
    }

    private static void submitBox(PoseStack pose, SubmitNodeCollector out, Identifier texture,
                                  float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
        submitBox(pose, out, texture, x0, y0, z0, x1, y1, z1, color, light, false);
    }

    private static void submitBox(PoseStack pose, SubmitNodeCollector out, Identifier texture,
                                  float x0, float y0, float z0, float x1, float y1, float z1, int color, int light, boolean fullCubeUv) {
        float fx0 = x0 / 16.0f, fy0 = y0 / 16.0f, fz0 = z0 / 16.0f;
        float fx1 = x1 / 16.0f, fy1 = y1 / 16.0f, fz1 = z1 / 16.0f;
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCullItemTarget(texture),
                (at, buf) -> drawTexturedBox(at, buf, fx0, fy0, fz0, fx1, fy1, fz1, color, light, fullCubeUv));
    }

    private static void drawTexturedBox(PoseStack.Pose p, VertexConsumer b,
                                        float x0, float y0, float z0, float x1, float y1, float z1, int color, int light, boolean fullCubeUv) {
        // 1:1 texel-accurate centered UVs (zero stretching on thin rails, rams, and beams) with CCW outward winding!
        float dx = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, x1 - x0));
        float dy = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, y1 - y0));
        float dz = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, z1 - z0));
        float ux0 = 0.5f - dx * 0.5f, ux1 = 0.5f + dx * 0.5f;
        float uy0 = 0.5f - dy * 0.5f, uy1 = 0.5f + dy * 0.5f;
        float uz0 = 0.5f - dz * 0.5f, uz1 = 0.5f + dz * 0.5f;
        // NORTH (-Z)
        quad(p, b, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, ux0, uy0, ux1, uy1, 0, 0, -1, color, light);
        // SOUTH (+Z)
        quad(p, b, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, ux0, uy0, ux1, uy1, 0, 0, 1, color, light);
        // WEST (-X)
        quad(p, b, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, uz0, uy0, uz1, uy1, -1, 0, 0, color, light);
        // EAST (+X)
        quad(p, b, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, uz0, uy0, uz1, uy1, 1, 0, 0, color, light);
        // UP (+Y)
        quad(p, b, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, ux0, uz0, ux1, uz1, 0, 1, 0, color, light);
        // DOWN (-Y)
        quad(p, b, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, ux0, uz0, ux1, uz1, 0, -1, 0, color, light);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz, int color, int light) {
        b.addVertex(p, x0, y0, z0).setColor(color).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x1, y1, z1).setColor(color).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x2, y2, z2).setColor(color).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x3, y3, z3).setColor(color).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
