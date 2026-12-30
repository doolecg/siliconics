package dev.siliconics.client.whole;

import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.client.ClientReg;
import dev.siliconics.mc.BlockEntityRenderer;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.MultiBufferSource;
import dev.siliconics.mc.PoseStack;
import dev.siliconics.quantum.CryostatBlock;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.whole.CoreBlock;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Structure;
import dev.siliconics.whole.Wholes;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** What moves in a large model. The blocks of the structure draw all the rest, each its own piece. */
public final class WholeRenderer<E extends CoreEntity> implements BlockEntityRenderer<E> {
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

    private static ClientReg.Loose loose(String name) { return ClientReg.loose(Siliconics.id("block/whole/" + name)); }

    public static void init() {
        ClientReg.screen(Wholes.TUNNEL_MENU, TunnelScreen::new);
        ClientReg.screen(Wholes.REACTOR_MENU, ReactorScreen::new);
        BlockEntityRendererProvider<CoreEntity> provider = context -> new WholeRenderer<>();
        ClientReg.renderer(Wholes.BROADCASTER_TYPE, provider);
        ClientReg.renderer(Wholes.RECEIVER_TYPE, provider);
        ClientReg.renderer(Wholes.REACTOR_TYPE, provider);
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
    private static final Map<TileEntity, Motion> MOTIONS = new WeakHashMap<>();
    /** @param goal the power it is to have, from 0 to 1 */
    private static Motion motion(TileEntity entity, double goal, float partialTicks) {
        Motion m = MOTIONS.computeIfAbsent(entity, k -> new Motion());
        m.step(entity.getWorld() == null ? 0 : entity.getWorld().getTotalWorldTime() + (double) partialTicks, goal);
        return m;
    }
    private static boolean near(BlockPos at) {
        var eye = Lights.eye();
        return eye.squareDistanceTo(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) < DUST * DUST;
    }

    private static final class State {
        EnumFacing facing = EnumFacing.NORTH;
        Structure structure = Structure.TUNNEL;
        boolean whole, runs, warns, receiver, near;
        float rounds, power;
        BlockPos pos = BlockPos.ORIGIN;
    }
    private static State read(IBlockState at) {
        State state = new State();
        state.facing = at.getValue(MachineBlock.FACING);
        state.structure = ((CoreBlock) at.getBlock()).structure;
        state.whole = at.getValue(ShellBlocks.FORMED);
        state.runs = at.getValue(MachineBlock.LIT);
        state.receiver = at.getBlock() == Wholes.RECEIVER.get();
        state.warns = at.getValue(Glow.WARN);
        return state;
    }

    @Override public void render(E entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        IBlockState at = entity.getBlockState();
        if (!(at.getBlock() instanceof CoreBlock)) return;
        State state = read(at);
        Motion motion = motion(entity, state.runs ? 1 : 0, partialTicks);
        state.rounds = motion.rounds();
        state.power = motion.power();
        state.pos = entity.getPos();
        state.near = near(state.pos);
        draw(state);
    }

    /** What moves in the model round this block, for a picture in the guide: there is no block entity there, and no dust. The matrix lies at the block. */
    public static void picture(IBlockState at, float time) {
        float rounds = time / Lights.ROUND;
        if (at.getBlock() instanceof CoreBlock) {
            State state = read(at);
            state.rounds = rounds;
            state.power = state.runs ? 1 : 0;
            draw(state);
        } else if (at.getBlock() instanceof CryostatBlock && at.getValue(ShellBlocks.FORMED) && at.getValue(CryostatBlock.HALF) == DoubleBlockHalf.LOWER) {
            boolean runs = at.getValue(MachineBlock.LIT);
            crystal(rounds, runs ? 1 : 0, runs, at.getValue(Glow.WARN));
        }
    }

    /** The corner of the core in each model. */
    private static final Vector3f TUNNEL = new Vector3f(3, 3, -2), REACTOR = new Vector3f(3, 2, 3), QUANTUM = new Vector3f(1, 1, 1);

    private static void draw(State s) {
        if (!s.whole) return;
        float degrees = switch (s.facing) { case EAST -> -90; case SOUTH -> 180; case WEST -> 90; default -> 0; };
        boolean tunnel = s.structure == Structure.TUNNEL;
        Vector3f core = tunnel ? TUNNEL : REACTOR;
        begin();
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5f, 0, 0.5f);
        GlStateManager.rotate(degrees, 0, 1, 0);
        GlStateManager.translate(-0.5f - core.x, -core.y, -0.5f - core.z);
        if (tunnel) {
            part(OUTER, (s.receiver ? LAMPS_TEAL : LAMPS).at(s.power > LAMPS_ON, s.warns), 3.5f, 3.5f, 0.5f, false, 45 * s.rounds, 1);
            part(INNER, null, 3.5f, 3.5f, 0.5f, false, -90 * s.rounds, 1);
            if (s.power > 0) {
                // The light opens from the middle. It lies just before the dark plate that is always there.
                float wide = 1 - (1 - s.power) * (1 - s.power) * (1 - s.power);
                GlStateManager.pushMatrix();
                GlStateManager.translate(3.5f, 3.5f, 0.5f);
                GlStateManager.scale(wide, wide, 1.08f);
                glow(s.receiver ? PLATE_TEAL : PLATE, 1);
                GlStateManager.popMatrix();
            }
        } else {
            // The picture of the plasma runs round by itself. Turning it as well would only work against that.
            part(LIGHT, PLASMA.at(s.power > 0, s.warns && s.power > 0), 3.5f, 0, 3.5f, true, 0, burning(s.power, s.runs, s.rounds));
            part(ROTOR, null, 3.5f, 0, 3.5f, true, -90 * s.rounds, 1);
        }
        if (s.near && s.power > DUST_ON) Lights.submit(s.pos, core, degrees, s.rounds, tunnel ? Lights.tunnel(s.receiver) : Lights.REACTOR);
        GlStateManager.popMatrix();
        end();
    }

    /** The power at which the lamps of turning parts come on, and at which there is dust. */
    private static final float LAMPS_ON = 0.3f, DUST_ON = 0.6f;
    /** How bright a light is that comes on or goes out. It flickers while it catches. */
    private static float burning(float power, boolean runs, float rounds) {
        if (power <= 0 || power >= 1) return 1;
        float flicker = runs && power < 0.8f ? 0.75f + 0.25f * (float) Math.sin(rounds * 2_600) : 1;
        return (0.15f + 0.85f * power) * flicker;
    }

    /** The crystal over the pool of a whole quantum computer, and its mist. The matrix lies at the lower block of the cryostat. */
    public static void quantum(TileEntity cryostat, boolean runs, boolean warns, float goal, float partialTicks) {
        Motion motion = motion(cryostat, goal, partialTicks);
        crystal(motion.rounds(), motion.power(), runs, warns);
        if (motion.power() <= DUST_ON || !near(cryostat.getPos())) return;
        begin();
        GlStateManager.pushMatrix();
        GlStateManager.translate(-1, -1, -1);
        Lights.submit(cryostat.getPos(), QUANTUM, 0, motion.rounds(), Lights.QUANTUM);
        GlStateManager.popMatrix();
        end();
    }
    private static void crystal(float rounds, float power, boolean runs, boolean warns) {
        begin();
        GlStateManager.pushMatrix();
        GlStateManager.translate(-1, -1, -1);
        part(null, warns ? CRYSTAL_WARN : power > 0 ? CRYSTAL : CRYSTAL_OFF, 1.5f, 0, 1.5f, true, 180 * rounds, warns ? 1 : burning(power, runs, rounds));
        GlStateManager.popMatrix();
        end();
    }

    // ------------------------------------------------------------------ the parts
    private static void begin() {
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableRescaleNormal();
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.color(1, 1, 1, 1);
    }
    private static void end() {
        GlStateManager.disableRescaleNormal();
        GlStateManager.color(1, 1, 1, 1);
    }
    /** One part that turns about its own axis, along y or along z. */
    private static void part(ClientReg.Loose body, ClientReg.Loose glow, float x, float y, float z, boolean upright, float degrees, float bright) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(degrees % 360, 0, upright ? 1 : 0, upright ? 0 : 1);
        if (body != null) GlStateManager.callList(list(body));
        if (glow != null) glow(glow, bright);
        GlStateManager.popMatrix();
    }
    /** Lamps keep their full colour however they are turned and however dark it is round them. */
    private static void glow(ClientReg.Loose part, float bright) {
        boolean lit = GL11.glIsEnabled(GL11.GL_LIGHTING);
        float blockLight = OpenGlHelper.lastBrightnessX, skyLight = OpenGlHelper.lastBrightnessY;
        GlStateManager.disableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        GlStateManager.color(bright, bright, bright, 1);
        GlStateManager.callList(list(part));
        GlStateManager.color(1, 1, 1, 1);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, blockLight, skyLight);
        if (lit) GlStateManager.enableLighting();
    }

    private static final Map<ClientReg.Loose, Drawn> LISTS = new java.util.HashMap<>();
    private record Drawn(List<BakedQuad> quads, int list) {}
    /** A part is the same every time, so the graphics card keeps it. Models that are loaded anew are sent anew. */
    private static int list(ClientReg.Loose part) {
        List<BakedQuad> quads = part.get();
        Drawn had = LISTS.get(part);
        if (had != null && had.quads == quads) return had.list;
        int list = had == null ? GLAllocation.generateDisplayLists(1) : had.list;
        GlStateManager.glNewList(list, GL11.GL_COMPILE);
        BufferBuilder out = Tessellator.getInstance().getBuffer();
        out.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_NORMAL);
        for (BakedQuad quad : quads) add(out, quad);
        Tessellator.getInstance().draw();
        GlStateManager.glEndList();
        LISTS.put(part, new Drawn(quads, list));
        return list;
    }
    private static void add(BufferBuilder out, BakedQuad quad) {
        VertexFormat format = quad.getFormat();
        int[] data = quad.getVertexData();
        int size = format.getIntegerSize(), uv = format.getUvOffsetById(0) / 4;
        Vector3f[] at = new Vector3f[4];
        for (int i = 0; i < 4; i++) at[i] = new Vector3f(Float.intBitsToFloat(data[i * size]), Float.intBitsToFloat(data[i * size + 1]), Float.intBitsToFloat(data[i * size + 2]));
        // By the diagonals, which also holds for a triangle given as four corners.
        Vector3f normal = new Vector3f(at[2]).sub(at[0]).cross(new Vector3f(at[3]).sub(at[1]));
        if (normal.lengthSquared() > 0) normal.normalize();
        for (int i = 0; i < 4; i++) {
            out.pos(at[i].x, at[i].y, at[i].z).tex(Float.intBitsToFloat(data[i * size + uv]), Float.intBitsToFloat(data[i * size + uv + 1])).normal(normal.x, normal.y, normal.z).endVertex();
        }
    }

    // The core can be out of sight while the ring round it is not.
    @Override public int getViewDistance() { return 256; }
}
