package dev.siliconics.client.whole;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.client.ClientReg;
import dev.siliconics.quantum.CryostatBlock;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.whole.CoreBlock;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Structure;
import dev.siliconics.whole.Wholes;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** What moves in a large model. The blocks of the structure draw all the rest, each its own piece. */
public final class WholeRenderer<E extends CoreEntity> implements BlockEntityRenderer<E, WholeRenderer.State> {
    /** The glowing faces of a part, for every way its lamps can burn. */
    private record Look(ClientReg.Loose on, ClientReg.Loose off, ClientReg.Loose warn) {
        static Look of(String name, String colour) { return new Look(loose(name + "_glow" + colour), loose(name + "_glow_off"), loose(name + "_glow_warn")); }
        ClientReg.Loose at(boolean on, boolean warns) { return warns ? warn : on ? this.on : off; }
    }
    private static final ClientReg.Loose OUTER = loose("tunnel_outer"), INNER = loose("tunnel_inner"), PLATE = loose("tunnel_plate_glow"), PLATE_TEAL = loose("tunnel_plate_glow_teal"),
            LIGHT = loose("reactor_light"), ROTOR = loose("reactor_rotor"), CRYSTAL = loose("quantum_crystal_glow"), CRYSTAL_OFF = loose("quantum_crystal_glow_off"), CRYSTAL_WARN = loose("quantum_crystal_glow_warn");
    private static final Look LAMPS = Look.of("tunnel_outer", ""), LAMPS_TEAL = Look.of("tunnel_outer", "_teal"), PLASMA = Look.of("reactor_light", "");
    /** Beyond this many blocks the dust is too small to be seen. */
    private static final double DUST = 48;
    private static final int[] NO_TINT = {};

    private static ClientReg.Loose loose(String name) { return ClientReg.loose(Siliconics.id("block/whole/" + name)); }

    public static void init() {
        ClientReg.screen(Wholes.TUNNEL_MENU, TunnelScreen::new);
        ClientReg.screen(Wholes.REACTOR_MENU, ReactorScreen::new);
        reg(Wholes.BROADCASTER_TYPE);
        reg(Wholes.RECEIVER_TYPE);
        reg(Wholes.REACTOR_TYPE);
    }
    /** The registry takes an object only once, so every type has a provider of its own. */
    private static <E extends CoreEntity> void reg(Reg.Entry<BlockEntityType<E>> type) {
        ClientReg.renderer(type, new BlockEntityRendererProvider<E, State>() {
            @Override public BlockEntityRenderer<E, State> create(Context context) { return new WholeRenderer<>(); }
        });
    }

    public static final class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        Structure structure = Structure.TUNNEL;
        boolean whole, runs, warns, receiver, near;
        float rounds, power;
    }

    /** Ticks a large model takes to come up to speed, and to stand still again. */
    private static final double UP = 45, DOWN = 40;
    /** What moves in one model. It picks up speed and slows down, so where it stands does not follow from the time alone. */
    public static final class Motion {
        private double turned, power, last = Double.NaN;
        private void step(double now, double goal) {
            double gone = now - last;
            last = now;
            // Seen for the first time, or again after a while: then it is long past any change.
            if (!(gone >= 0 && gone < 2 * UP)) { power = goal; return; }
            power = power < goal ? Math.min(goal, power + gone / UP) : Math.max(goal, power - gone / DOWN);
            turned = (turned + power * gone / Lights.ROUND) % Lights.ROUNDS;
        }
        public float rounds() { return (float) turned; }
        /** From 0, off, to 1, at full speed. */
        public float power() { return (float) power; }
    }
    private static final Map<BlockEntity, Motion> MOTIONS = new WeakHashMap<>();
    /** @param goal the power it is to have, from 0 to 1 */
    public static Motion motion(BlockEntity entity, double goal, float partialTicks) {
        Motion m = MOTIONS.computeIfAbsent(entity, k -> new Motion());
        m.step(entity.getLevel() == null ? 0 : entity.getLevel().getGameTime() + (double) partialTicks, goal);
        return m;
    }
    public static boolean dust(BlockPos at, Vec3 camera) { return camera.closerThan(Vec3.atCenterOf(at), DUST); }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(E entity, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, camera, breaking);
        read(state, entity.getBlockState());
        Motion motion = motion(entity, state.runs ? 1 : 0, partialTicks);
        state.rounds = motion.rounds();
        state.power = motion.power();
        state.near = dust(entity.getBlockPos(), camera);
    }

    private static void read(State state, BlockState at) {
        state.facing = at.getValue(MachineBlock.FACING);
        state.structure = ((CoreBlock) at.getBlock()).structure;
        state.whole = at.getValue(ShellBlocks.FORMED);
        state.runs = at.getValue(MachineBlock.LIT);
        state.receiver = at.is(Wholes.RECEIVER.get());
        state.warns = at.getValue(Glow.WARN);
    }

    /** What moves in the model round this block, for a picture in the guide: there is no block entity there, and no dust. The pose lies at the block. */
    public static void picture(PoseStack pose, SubmitNodeCollector out, BlockState at, BlockPos pos, float time) {
        float rounds = time / Lights.ROUND;
        if (at.getBlock() instanceof CoreBlock) {
            State state = new State();
            read(state, at);
            state.lightCoords = Lights.FULL_BRIGHT;
            state.rounds = rounds;
            state.power = state.runs ? 1 : 0;
            draw(state, pose, out, null);
        } else if (at.getBlock() instanceof CryostatBlock && at.getValue(ShellBlocks.FORMED) && at.getValue(CryostatBlock.HALF) == DoubleBlockHalf.LOWER) {
            boolean runs = at.getValue(MachineBlock.LIT);
            quantum(pose, out, null, pos, Lights.FULL_BRIGHT, rounds, runs ? 1 : 0, runs, at.getValue(Glow.WARN), false);
        }
    }

    /** The corner of the core in each model. */
    private static final Vector3f TUNNEL = new Vector3f(3, 3, -2), REACTOR = new Vector3f(3, 2, 3), QUANTUM = new Vector3f(1, 1, 1);

    @Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) { draw(s, pose, out, camera); }

    /** @param camera only the dust needs it, so a state that is not {@code near} can do without */
    private static void draw(State s, PoseStack pose, SubmitNodeCollector out, @Nullable CameraRenderState camera) {
        if (!s.whole) return;
        float degrees = switch (s.facing) { case EAST -> -90; case SOUTH -> 180; case WEST -> 90; default -> 0; };
        boolean tunnel = s.structure == Structure.TUNNEL;
        Vector3f core = tunnel ? TUNNEL : REACTOR, up = up(pose);
        pose.pushPose();
        pose.translate(0.5f, 0, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(degrees));
        pose.translate(-0.5f - core.x, -core.y, -0.5f - core.z);
        if (tunnel) {
            part(pose, out, up, OUTER, (s.receiver ? LAMPS_TEAL : LAMPS).at(s.power > LAMPS_ON, s.warns), s.lightCoords, 3.5f, 3.5f, 0.5f, Axis.ZP, 45 * s.rounds, 1);
            part(pose, out, up, INNER, null, s.lightCoords, 3.5f, 3.5f, 0.5f, Axis.ZP, -90 * s.rounds, 1);
            if (s.power > 0) {
                // The light opens from the middle. It lies just before the dark plate that is always there.
                float wide = 1 - (1 - s.power) * (1 - s.power) * (1 - s.power);
                pose.pushPose();
                pose.translate(3.5f, 3.5f, 0.5f);
                pose.scale(wide, wide, 1.08f);
                glow(pose, out, up, s.receiver ? PLATE_TEAL : PLATE, 1);
                pose.popPose();
            }
        } else {
            // The picture of the plasma runs round by itself. Turning it as well would only work against that.
            part(pose, out, up, LIGHT, PLASMA.at(s.power > 0, s.warns && s.power > 0), s.lightCoords, 3.5f, 0, 3.5f, Axis.YP, 0, burning(s.power, s.runs, s.rounds));
            part(pose, out, up, ROTOR, null, s.lightCoords, 3.5f, 0, 3.5f, Axis.YP, -90 * s.rounds, 1);
        }
        if (s.near && s.power > DUST_ON) Lights.submit(pose, out, camera, s.blockPos, core, degrees, s.rounds, tunnel ? Lights.tunnel(s.receiver) : Lights.REACTOR);
        pose.popPose();
    }

    /** The power at which the lamps of turning parts come on, and at which there is dust. */
    private static final float LAMPS_ON = 0.3f, DUST_ON = 0.6f;
    /** How bright a light is that comes on or goes out. It flickers while it catches. */
    private static float burning(float power, boolean runs, float rounds) {
        if (power <= 0 || power >= 1) return 1;
        float flicker = runs && power < 0.8f ? 0.75f + 0.25f * (float) Math.sin(rounds * 2_600) : 1;
        return (0.15f + 0.85f * power) * flicker;
    }

    /** The crystal over the pool of a whole quantum computer, and its mist. The pose lies at the lower block of the cryostat. */
    public static void quantum(PoseStack pose, SubmitNodeCollector out, @Nullable CameraRenderState camera, BlockPos cryostat, int light, float rounds, float power, boolean runs, boolean warns, boolean near) {
        Vector3f up = up(pose);
        pose.pushPose();
        pose.translate(-1, -1, -1);
        part(pose, out, up, null, warns ? CRYSTAL_WARN : power > 0 ? CRYSTAL : CRYSTAL_OFF, light, 1.5f, 0, 1.5f, Axis.YP, 180 * rounds, warns ? 1 : burning(power, runs, rounds));
        if (near && power > DUST_ON) Lights.submit(pose, out, camera, cryostat, QUANTUM, 0, rounds, Lights.QUANTUM);
        pose.popPose();
    }

    private static void part(PoseStack pose, SubmitNodeCollector out, Vector3f up, ClientReg.@Nullable Loose body, ClientReg.@Nullable Loose glow, int light, float x, float y, float z, Axis axis, float degrees, float bright) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(axis.rotationDegrees(degrees % 360));
        if (body != null) out.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), List.of(body.get()), NO_TINT, light, OverlayTexture.NO_OVERLAY, 0);
        if (glow != null) glow(pose, out, up, glow, bright);
        pose.popPose();
    }
    /** Where up is, as the light sees it. In a picture that is not where it is in the world. */
    private static Vector3f up(PoseStack pose) { return pose.last().transformNormal(0, 1, 0, new Vector3f()); }
    private static void glow(PoseStack pose, SubmitNodeCollector out, Vector3f up, ClientReg.Loose glow, float bright) {
        List<BakedQuad> quads = glow.get().getQuads(null);
        int colour = ARGB.colorFromFloat(1, bright, bright, bright);
        out.submitCustomGeometry(pose, Sheets.cutoutBlockItemSheet(), (at, buf) -> {
            for (BakedQuad quad : quads) for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                Vector3fc p = quad.position(i);
                long uv = quad.packedUV(i);
                // Seen as a face that looks up, it keeps its full colour however the part is turned.
                buf.addVertex(at, p.x(), p.y(), p.z()).setColor(colour).setUv(UVPair.unpackU(uv), UVPair.unpackV(uv)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(Lights.FULL_BRIGHT).setNormal(up.x, up.y, up.z);
            }
        });
    }

    // The core can be out of sight while the ring round it is not.
    @Override public boolean shouldRenderOffScreen() { return true; }
    @Override public int getViewDistance() { return 256; }
    /** NeoForge calls this by its name, to leave out what is out of sight. */
    public AABB getRenderBoundingBox(BlockEntity entity) { return new AABB(entity.getBlockPos()).inflate(5.5); }
}
