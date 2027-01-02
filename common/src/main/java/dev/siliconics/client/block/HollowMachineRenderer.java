package dev.siliconics.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.Automation;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.whole.WholeRenderer;
import dev.siliconics.making.Making;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.whole.Glow;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Animates the moving mechanical parts and layered glowing beams inside the hollow working bays
 * of Lithography, Fabricator, Recovery Bench, Matter Condenser, Scanner, and Replicator, and the sticks in a Memory Reader.
 */
public final class HollowMachineRenderer<E extends MachineEntity> implements BlockEntityRenderer<E, HollowMachineRenderer.State> {
    public enum Kind { LITHOGRAPHY, FABRICATOR, RECOVERY_BENCH, MATTER_CONDENSER, SCANNER, REPLICATOR, CRYOSTAT, MEMORY_READER }

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final Identifier TEX_IRON = tex("block/hollow_iron");
    private static final Identifier TEX_COPPER = tex("block/hollow_copper");
    private static final Identifier TEX_DARK = tex("block/part/dark");
    private static final Identifier TEX_BEAM_BLUE = tex("block/hollow_beam_blue");
    private static final Identifier TEX_BEAM_TEAL = tex("block/hollow_beam_teal");
    /** White, for parts whose colour is their tint. */
    private static final Identifier TEX_WHITE = tex("block/hollow_white");
    private static final Identifier TEX_HOLO = tex("block/hollow_holo");
    private static final Identifier TEX_PURPLE = tex("block/part/glow_purple");

    private final Kind kind;
    private final ItemModelResolver items;

    private HollowMachineRenderer(Kind kind, BlockEntityRendererProvider.Context context) {
        this.kind = kind;
        this.items = context.itemModelResolver();
    }

    public static void init() {
        reg(Making.LITHOGRAPHY.entity(), Kind.LITHOGRAPHY);
        reg(Automation.FABRICATOR.entity(), Kind.FABRICATOR);
        reg(Automation.MEMORY_READER.entity(), Kind.MEMORY_READER);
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
        /** Of a cryostat: whether it stands in a whole quantum computer, how far the parts of that have turned, and whether its mist is near enough to see. */
        boolean whole, warns, dust;
        float rounds, power;
        /** Of a fabricator: what grows on the bed, how far it has grown, and how far the arm is out. */
        final ItemStackRenderState made = new ItemStackRenderState();
        ItemStack madeOf = ItemStack.EMPTY;
        float grown, reach;
        /** Of a memory reader: what the light beside each port shows. */
        final MemoryReader.Slot[] sticks = new MemoryReader.Slot[MemoryReader.STICKS];
    }

    /** The power of a quantum computer that has nearly reached the cold. The mist waits until it is there. */
    private static final float COOLING = 0.55f;

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(E entity, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, camera, breaking);
        BlockState bs = entity.getBlockState();
        state.facing = bs.hasProperty(MachineBlock.FACING) ? bs.getValue(MachineBlock.FACING) : Direction.NORTH;
        state.lit = bs.hasProperty(MachineBlock.LIT) && bs.getValue(MachineBlock.LIT);
        long ticks = entity.getLevel() != null ? entity.getLevel().getGameTime() : 0L;
        state.time = (ticks % 24000L) + partialTicks;
        state.whole = bs.hasProperty(ShellBlocks.FORMED) && bs.getValue(ShellBlocks.FORMED);
        if (state.whole) {
            WholeRenderer.Motion motion = WholeRenderer.motion(entity, state.lit ? 1 : entity instanceof Cryostat c ? COOLING * c.rising() : 0, partialTicks);
            state.warns = bs.getValue(Glow.WARN);
            state.rounds = motion.rounds();
            state.power = motion.power();
            state.dust = WholeRenderer.dust(entity.getBlockPos(), camera);
        }
        if (entity instanceof Fabricator f) {
            state.grown = f.grown(partialTicks);
            state.reach = f.reach(state.time, state.lit);
            if (!ItemStack.isSameItemSameComponents(f.making(), state.madeOf)) {
                state.madeOf = f.making();
                items.updateForTopItem(state.made, f.making(), ItemDisplayContext.FIXED, entity.getLevel(), null, 0);
            }
        }
        if (!(entity instanceof MemoryReader r)) return;
        for (int i = 0; i < MemoryReader.STICKS; i++) state.sticks[i] = r.shown(i);
        // The block is solid, so it is dark where it stands. Its ports open to the front.
        if (r.getLevel() != null) state.lightCoords = net.minecraft.client.renderer.LevelRenderer.getLightCoords(r.getLevel(), r.getBlockPos().relative(state.facing));
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (state.whole) {
            WholeRenderer.quantum(pose, out, camera, state.blockPos, state.lightCoords, state.rounds, state.power, state.lit, state.warns, state.dust);
            return;
        }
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
            case FABRICATOR -> renderFabricator(pose, out, light, state);
            case MEMORY_READER -> renderSticks(pose, out, light, state);
            case RECOVERY_BENCH -> renderRecoveryBench(pose, out, light, t, active);
            case MATTER_CONDENSER -> renderCondenser(pose, out, light, t, active);
            case SCANNER -> renderScanner(pose, out, light, t, active);
            case REPLICATOR -> renderReplicator(pose, out, light, t, active);
            case CRYOSTAT -> renderCryostat(pose, out, light, t, active);
        }

        pose.popPose();
    }

    // What is drawn in a whole quantum computer reaches up through its cooling tower, and it is as large as the other large models.
    private static boolean formed(BlockEntity entity) { return entity.getBlockState().hasProperty(ShellBlocks.FORMED) && entity.getBlockState().getValue(ShellBlocks.FORMED); }
    // The game does not say here which block is asked about, so it goes by the kind.
    @Override public boolean shouldRenderOffScreen() { return kind == Kind.CRYOSTAT; }
    @Override public int getViewDistance() { return kind == Kind.CRYOSTAT ? 256 : BlockEntityRenderer.super.getViewDistance(); }
    /** NeoForge calls this by its name, as in {@link WholeRenderer}. */
    public AABB getRenderBoundingBox(BlockEntity entity) {
        AABB own = new AABB(entity.getBlockPos());
        return formed(entity) ? own.inflate(1, 0, 1).expandTowards(0, 2, 0) : own;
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

    /** The bed of a fabricator, and the arm's place over it while nothing is made. */
    private static final float BED = 4.0f, HOME_X = 8.0f, HOME_Z = 10.4f;

    private static void renderFabricator(PoseStack pose, SubmitNodeCollector out, int light, State s) {
        float t = s.time, reach = s.reach * s.reach * (3 - 2 * s.reach);
        float gx = HOME_X + reach * 2.8f * (float) Math.sin(t * 0.16f);
        float gz = HOME_Z + reach * (7.6f - HOME_Z + 2.2f * (float) Math.sin(t * 0.2352f + 1.1f));
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCullItemTarget(TEX_WHITE), (at, buf) -> {
            // A steel rail between two brackets, the carriage with its copper cheeks, and the nozzle
            tinted(at, buf, 2.0f, 11.5f, gz - 0.45f, 14.6f, 12.4f, gz + 0.45f, 0xFF77777D, light);
            for (float x : new float[] {1.9f, 13.9f}) {
                tinted(at, buf, x, 10.8f, gz - 1.0f, x + 0.8f, 13.1f, gz + 1.0f, 0xFF33333B, light);
                tinted(at, buf, x - 0.02f, 11.5f, gz - 0.4f, x + 0.82f, 12.4f, gz + 0.4f, 0xFF8C8C92, light);
            }
            tinted(at, buf, gx - 1.3f, 9.7f, gz - 1.3f, gx + 1.3f, 13.2f, gz + 1.3f, 0xFF2C2C34, light);
            tinted(at, buf, gx - 1.34f, 10.4f, gz - 0.9f, gx + 1.34f, 12.0f, gz + 0.9f, 0xFFB25F3A, light);
            tinted(at, buf, gx - 0.45f, 10.3f, gz - 1.36f, gx + 0.45f, 12.2f, gz + 1.36f, 0xFFB25F3A, light);
            tinted(at, buf, gx - 0.8f, 8.9f, gz - 0.8f, gx + 0.8f, 9.7f, gz + 0.8f, 0xFFD0764A, light);
            tinted(at, buf, gx - 0.62f, 8.2f, gz - 0.62f, gx + 0.62f, 8.9f, gz + 0.62f, 0xFF9A4E2E, light);
        });
        float high = 0.05f;
        if (!s.made.isEmpty()) {
            // It lies flat on the bed and takes shape from the middle outwards.
            float size = 0.2f + 0.36f * Math.min(1, s.grown * 1.2f);
            pose.pushPose();
            pose.translate(0.5f, BED / 16 + 0.02f, 0.475f);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(size, size, 0.56f);
            s.made.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
            // The beam ends on top of what lies under it. A block stands half out of the plate, and anything else is flat.
            boolean block = s.made.usesBlockLight();
            float half = size * (block ? 4 : 7);
            if (Math.abs(gx - 8) < half && Math.abs(gz - 7.6f) < half) high = block ? 2.6f : 0.75f;
        }
        if (!s.lit || s.reach < 0.7f) return;
        float foot = BED + high, flicker = 0.05f * (float) Math.sin(t * 2.3f);
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCullItemTarget(TEX_WHITE), (at, buf) -> {
            // Where it hits: a white spot in a pool of light
            glow(at, buf, gx - 1.5f, foot, gz - 1.5f, gx + 1.5f, foot + 0.06f, gz + 1.5f, 0x66FF9A3C);
            glow(at, buf, gx - 0.85f, foot, gz - 0.85f, gx + 0.85f, foot + 0.12f, gz + 0.85f, 0xFFFFE9B8);
            // The shells are inside out, so that from every side the white core stands before its orange rim
            float halo = 0.95f + 2 * flicker, rim = 0.52f + flicker, core = 0.24f + flicker / 2;
            glow(at, buf, gx + halo, foot, gz - halo, gx - halo, 8.2f, gz + halo, 0x38FF7A30);
            glow(at, buf, gx + rim, foot, gz - rim, gx - rim, 8.2f, gz + rim, 0xFFFF6A2C);
            glow(at, buf, gx - core, foot, gz - core, gx + core, 8.2f, gz + core, 0xFFFFFAF0);
            sparks(at, buf, t, gx, foot, gz);
        });
    }

    /** Sparks fly off the weld in arcs. Each lives eight ticks, and its number gives its way. */
    private static void sparks(PoseStack.Pose at, VertexConsumer buf, float t, float x, float y, float z) {
        for (int i = 0; i < 6; i++) {
            float now = t + i * 1.33f, age = now % 8;
            int way = (int) (now / 8) * 37 + i * 61;
            float angle = way % 360 * (float) Math.PI / 180, far = age * (0.28f + (way % 5) * 0.06f), up = 0.75f * age - 0.105f * age * age;
            if (up < -0.3f) continue;
            float px = x + far * (float) Math.cos(angle), pz = z + far * (float) Math.sin(angle), r = age < 4 ? 0.2f : 0.14f;
            if (px < 2.6f || px > 13.4f || pz < 1 || pz > 12.2f) continue;
            glow(at, buf, px - r, y + up - r, pz - r, px + r, y + up + r, pz + r, age < 3 ? 0xFFFFF0C0 : age < 6 ? 0xFFFFD676 : 0xFFFF9A3C);
        }
    }

    /** The middles of the ports of a memory reader, as in its model. Someone in front of it looks along +z, so the first column is at the high end of x. */
    private static final float[] PORT_X = {12.05f, 8.38f, 4.71f}, PORT_Y = {12.3f, 9.55f, 6.8f};

    /** The sticks in the ports of a memory reader, plug first and label up, with a light beside each port. */
    private static void renderSticks(PoseStack pose, SubmitNodeCollector out, int light, State s) {
        MemoryReader.Slot[] sticks = s.sticks.clone();
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCullItemTarget(TEX_WHITE), (at, buf) -> {
            for (int i = 0; i < sticks.length; i++) {
                float x = PORT_X[i % 3], y = PORT_Y[i / 3];
                MemoryReader.Slot slot = sticks[i] == null ? MemoryReader.Slot.EMPTY : sticks[i];
                boolean in = slot != MemoryReader.Slot.EMPTY;
                int led = switch (slot) { case INSTALLED -> 0xFF6FE85A; case NEW -> 0xFFFF9A2E; case NO_ROOM -> 0xFFFF4A3A; case EMPTY -> 0xFF1D3A36; };
                if (in) glow(at, buf, x - 2.12f, y - 0.32f, 2.9f, x - 1.48f, y + 0.32f, 3.0f, led);
                else tinted(at, buf, x - 2.12f, y - 0.32f, 2.9f, x - 1.48f, y + 0.32f, 3.0f, led, light);
                if (!in) continue;
                tinted(at, buf, x - 1.0f, y - 0.55f, 2.3f, x + 1.0f, y + 0.55f, 2.55f, 0xFFD2703A, light);
                tinted(at, buf, x - 0.95f, y - 0.5f, 0.4f, x + 0.95f, y + 0.5f, 2.3f, 0xFF42424E, light);
                tinted(at, buf, x - 0.96f, y - 0.44f, 0.55f, x + 0.96f, y + 0.44f, 0.72f, 0xFF1A1A24, light);
                tinted(at, buf, x - 0.45f, y - 0.12f, 0.38f, x + 0.5f, y + 0.42f, 0.4f, 0xFF585460, light);
                // The label: a dark green field with a chip and its contact, and a small light at the end
                float top = y + 0.5f;
                tinted(at, buf, x - 0.75f, top, 0.95f, x + 0.65f, top + 0.02f, 2.05f, 0xFF23635C, light);
                tinted(at, buf, x + 0.02f, top, 1.2f, x + 0.48f, top + 0.04f, 1.65f, 0xFF52C4A6, light);
                tinted(at, buf, x - 0.5f, top, 1.1f, x - 0.22f, top + 0.04f, 1.75f, 0xFFF0CE4E, light);
                tinted(at, buf, x - 0.62f, top, 0.5f, x - 0.3f, top + 0.02f, 0.68f, 0xFF2E9A84, light);
            }
        });
    }
    /** A box in one colour, in sixteenths of a block. */
    private static void tinted(PoseStack.Pose at, VertexConsumer buf, float x0, float y0, float z0, float x1, float y1, float z1, int colour, int light) {
        drawTexturedBox(at, buf, x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16, colour, light, false, false);
    }
    /** The same, but it shines: neither the dark nor the way a side faces dims its colour. */
    private static void glow(PoseStack.Pose at, VertexConsumer buf, float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        drawTexturedBox(at, buf, x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16, colour, FULL_BRIGHT, false, true);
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
                (at, buf) -> drawTexturedBox(at, buf, fx0, fy0, fz0, fx1, fy1, fz1, color, light, fullCubeUv, false));
    }

    private static void drawTexturedBox(PoseStack.Pose p, VertexConsumer b,
                                        float x0, float y0, float z0, float x1, float y1, float z1, int color, int light, boolean fullCubeUv, boolean shines) {
        // 1:1 texel-accurate centered UVs (zero stretching on thin rails, rams, and beams) with CCW outward winding!
        float dx = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, x1 - x0));
        float dy = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, y1 - y0));
        float dz = fullCubeUv ? 1.0f : Math.min(1.0f, Math.max(0.03f, z1 - z0));
        float ux0 = 0.5f - dx * 0.5f, ux1 = 0.5f + dx * 0.5f;
        float uy0 = 0.5f - dy * 0.5f, uy1 = 0.5f + dy * 0.5f;
        float uz0 = 0.5f - dz * 0.5f, uz1 = 0.5f + dz * 0.5f;
        // NORTH (-Z)
        quad(p, b, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, ux0, uy0, ux1, uy1, shines ? Direction.UP : Direction.NORTH, color, light);
        // SOUTH (+Z)
        quad(p, b, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, ux0, uy0, ux1, uy1, shines ? Direction.UP : Direction.SOUTH, color, light);
        // WEST (-X)
        quad(p, b, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, uz0, uy0, uz1, uy1, shines ? Direction.UP : Direction.WEST, color, light);
        // EAST (+X)
        quad(p, b, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, uz0, uy0, uz1, uy1, shines ? Direction.UP : Direction.EAST, color, light);
        // UP (+Y)
        quad(p, b, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, ux0, uz0, ux1, uz1, shines ? Direction.UP : Direction.UP, color, light);
        // DOWN (-Y)
        quad(p, b, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, ux0, uz0, ux1, uz1, shines ? Direction.UP : Direction.DOWN, color, light);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1,
                             Direction faces, int color, int light) {
        float nx = faces.getStepX(), ny = faces.getStepY(), nz = faces.getStepZ();
        b.addVertex(p, x0, y0, z0).setColor(color).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x1, y1, z1).setColor(color).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x2, y2, z2).setColor(color).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        b.addVertex(p, x3, y3, z3).setColor(color).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
