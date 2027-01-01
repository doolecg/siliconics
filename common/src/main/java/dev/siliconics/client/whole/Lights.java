package dev.siliconics.client.whole;

import dev.siliconics.mc.Verts;
import dev.siliconics.core.Maths;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The dust and the arcs round the large models: small squares in flat colours that always face the player. Their places follow
 * from the time alone, so nothing is kept and nothing has to be ticked. Every length is in blocks.
 */
final class Lights {
    private static final ResourceLocation WHITE = new ResourceLocation(dev.siliconics.Siliconics.ID, "textures/block/hollow_white.png");
    static final int FULL_BRIGHT = 0xF000F0;
    private static final float TURN = (float) (2 * Math.PI);

    /** Ticks in one round of the parts that turn. All movement here is counted in these rounds. */
    static final int ROUND = 126;
    /** After this many rounds everything stands as it did at first, so the clock can start again without a jump. */
    static final int ROUNDS = 40;

    private final PoseStack.Pose at;
    private final VertexConsumer buf;
    private final Vector3f right, up, eye;

    /** @param right and {@code up} as the player sees them, and {@code eye}, all in the space of the model */
    private Lights(PoseStack.Pose at, VertexConsumer buf, Vector3f right, Vector3f up, Vector3f eye) {
        this.at = at; this.buf = buf; this.right = right; this.up = up; this.eye = eye;
    }

    interface Drawing { void draw(Lights lights, float rounds, int amount); }

    /** @param core the corner of the core in the model, and {@code degrees} how far the model is turned */
    static void submit(PoseStack pose, MultiBufferSource out, BlockPos block, Vector3f core, float degrees, float rounds, Drawing drawing) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 from = camera.getPosition();
        float back = -degrees * TURN / 360;
        Vector3f right = camera.rotation().transform(new Vector3f(1, 0, 0)).rotateY(back), up = camera.rotation().transform(new Vector3f(0, 1, 0)).rotateY(back);
        Vector3f eye = new Vector3f((float) (from.x - block.getX() - 0.5), (float) (from.y - block.getY()), (float) (from.z - block.getZ() - 0.5)).rotateY(back).add(core.x + 0.5f, core.y, core.z + 0.5f);
        int amount = switch (Minecraft.getInstance().options.particles().get()) { case ALL -> 9; case DECREASED -> 4; case MINIMAL -> 1; };
        drawing.draw(new Lights(pose.last(), out.getBuffer(RenderType.entityTranslucentCull(WHITE)), right, up, eye), rounds, amount);
    }

    private void corner(float x, float y, float z, int colour, float u, float v) {
        // Light from above falls on a face that looks up, so the colour stays as it is.
        Verts.on(buf).addVertex(at, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(at, 0, 1, 0);
    }
    private void square(double x, double y, double z, double half, int colour) {
        if (half <= 0) return;
        float h = (float) half, rx = right.x * h, ry = right.y * h, rz = right.z * h, ux = up.x * h, uy = up.y * h, uz = up.z * h, a = (float) x, b = (float) y, c = (float) z;
        corner(a - rx - ux, b - ry - uy, c - rz - uz, colour, 0, 1);
        corner(a + rx - ux, b + ry - uy, c + rz - uz, colour, 1, 1);
        corner(a + rx + ux, b + ry + uy, c + rz + uz, colour, 1, 0);
        corner(a - rx + ux, b - ry + uy, c - rz + uz, colour, 0, 0);
    }
    /** A thin strip from one point to another that faces the player. */
    private void strip(Vector3f p, Vector3f q, float half, float nearer, int colour) {
        Vector3f to = new Vector3f(eye).sub(p).normalize(), s = new Vector3f(q).sub(p).cross(to);
        if (s.lengthSquared() < 1e-9f) return;
        s.normalize(half);
        to.mul(nearer);
        corner(p.x - s.x + to.x, p.y - s.y + to.y, p.z - s.z + to.z, colour, 0, 0);
        corner(p.x + s.x + to.x, p.y + s.y + to.y, p.z + s.z + to.z, colour, 0, 1);
        corner(q.x + s.x + to.x, q.y + s.y + to.y, q.z + s.z + to.z, colour, 1, 1);
        corner(q.x - s.x + to.x, q.y - s.y + to.y, q.z - s.z + to.z, colour, 1, 0);
    }

    /** The size over a life from 0 to 1: it grows out of nothing and goes back to that. */
    private static double grown(double u) { return Math.min(1, u / 0.3) * Math.min(1, (1 - u) / 0.12); }
    private static double part(double u) { return u - Math.floor(u); }
    /** A number from -1 to 1, most often near 0. */
    private static double near(Random r) { return r.nextDouble() + r.nextDouble() - 1; }

    /** Fixed numbers for every piece of dust: four that scatter it, and its size. */
    private static final double[][] SCATTER = new double[300][];
    static {
        double[] sizes = {0.5, 0.6, 0.75, 0.9, 1.1};
        for (int i = 0; i < SCATTER.length; i++) {
            Random r = new Random(2_100 + i * 613L);
            r.nextDouble();
            SCATTER[i] = new double[] {near(r), near(r), near(r), r.nextDouble(), sizes[r.nextInt(sizes.length)]};
        }
    }

    private static final int[] VIOLET_DUST = {0xFF1EA696, 0xFF4CE0C4, 0xFFC4FBE6, 0xFFF2FFF9, 0xFFB382F2}, TEAL_DUST = {0xFF009295, 0xFF29DFEB, 0xFF98F8FF, 0xFFE2FFFF, 0xFF29DFEB};

    /** Dust that winds into the mouth of the tunnel in five arms, denser towards the middle. */
    static Drawing tunnel(boolean receiver) {
        int[] c = receiver ? TEAL_DUST : VIOLET_DUST;
        return (l, rounds, amount) -> {
            int each = amount * 5;
            for (int arm = 0, n = 0; arm < 5; arm++) for (int i = 0; i < each; i++, n++) {
                double[] s = SCATTER[n];
                double u = part((double) i / each + rounds / 5), t = 1 - Math.pow(1 - u, 1.45), far = s[1] * (0.44 * (1 - t) + 0.14), way = Math.pow(1 - t, 0.85);
                double angle = arm * TURN / 5 + s[0] * (0.21 * (1 - t) + 0.075) - (2.75 * t + 1.65 * t * t), r = Math.max(4.65 * way + 2.18 * (1 - way) + far, 2.12 + Math.abs(far) * 0.3);
                double z = 1.48 * (1 - t) * (1 - t) - 1.24 * t * (1 - t) + 0.16 * t * t + s[2] * (0.24 * (1 - t) + 0.08), y = 3.5 + r * Math.sin(angle);
                if (y < 0.14) continue;
                int colour = t > 0.74 ? c[i % 3 != 2 ? 3 : 2] : t > 0.36 ? c[i % 4 == 0 ? 2 : i % 7 == 0 ? 4 : 1] : c[i % 4 == 0 ? 4 : 0];
                l.square(3.5 + r * Math.cos(angle), y, z - 0.35, Maths.clamp(s[4] * (0.8 + 0.2 * t), 0.45, 1.1) * grown(u) / 64, colour);
            }
            // A few sparks round the muzzle.
            for (int i = 0; i < amount; i++) {
                double[] s = SCATTER[250 + i];
                double u = part((double) i / amount + rounds), angle = s[3] * TURN - u * 1.8, r = 0.36 + 0.26 * (1 - u);
                l.square(3.5 + r * Math.cos(angle), 3.5 + r * Math.sin(angle), u * 1.05 - 1.2, 0.7 * grown(u) / 64, i % 3 == 0 ? 0xFFFFD488 : c[4]);
            }
        };
    }

    private static final int[] MOTES = {0xFFF4FCFF, 0xFFB5E8FF, 0xFFB5E8FF, 0xFF55B9FF, 0xFF2F7CF0};

    /** Dust that rises from the light of the reactor, and arcs that jump from its core to the crown. */
    static final Drawing REACTOR = (l, rounds, amount) -> {
        for (int i = 0; i < amount * 14; i++) {
            double[] s = SCATTER[i];
            double u = part(s[3] + rounds / 2), angle = (s[0] + 1) * TURN + u * 0.9, r = 2 + s[1] / 2 - u * 0.35;
            l.square(3.5 - r * Math.cos(angle), 1.9 + u * 1.9 + 0.1 * (s[2] + 1), 3.5 + r * Math.sin(angle), s[4] * 0.45 * grown(u) / 32, MOTES[i % MOTES.length]);
        }
        for (int k = 0; k < (amount == 1 ? 1 : 4); k++) {
            // A new shape four times a second.
            int beat = (int) ((rounds * 84 + k * 2) / 3) % 28;
            Random r = new Random((k * 97L + beat * 13L) * 7_919);
            r.nextDouble();
            if (r.nextDouble() < 0.3) continue;
            double a = Math.toRadians(22.5 + 45 * ((k * 2 + beat / 4) % 8)) + 0.1 * (2 * r.nextDouble() - 1), b = a + 0.12 * (2 * r.nextDouble() - 1);
            l.arc(r, new Vector3f(3.5f - 0.62f * (float) Math.cos(a), 2.95f, 3.5f + 0.62f * (float) Math.sin(a)),
                    new Vector3f(3.5f - 2.52f * (float) Math.cos(b), 2.84f, 3.5f + 2.52f * (float) Math.sin(b)), 4);
        }
    };
    private void arc(Random r, Vector3f p, Vector3f q, int splits) {
        if (splits == 0) {
            strip(p, q, 0.018f, 0, 0xFF55B9FF);
            strip(p, q, 0.0075f, 0.012f, 0xFFFAFDFF);
            return;
        }
        float bend = 0.2f * p.distance(q);
        Vector3f middle = new Vector3f(p).add(q).mul(0.5f).add(bend * (2 * r.nextFloat() - 1), bend * (2 * r.nextFloat() - 0.7f), bend * (2 * r.nextFloat() - 1));
        arc(r, p, middle, splits - 1);
        arc(r, middle, q, splits - 1);
    }

    private static final int[] MIST = {0xFFE8D6FF, 0xFFC9F0FF, 0xFFC9F0FF, 0xFFB382F2};
    /** Distance of the rods of the cooling tower from its middle, floor by floor from the top, in sixteenths. */
    private static final double[] RODS = {6.7, 10.1, 8.1, 6.1};

    /** Cold mist that sinks from the tower of a quantum computer to its pool, and pulses that run down the rods to the crystal. */
    static final Drawing QUANTUM = (l, rounds, amount) -> {
        for (int i = 0; i < amount * 5; i++) {
            double[] s = SCATTER[i];
            double u = part(s[3] + rounds), angle = (s[0] + 1) * TURN + u * 0.8, r = 0.615 + s[1] * 0.165 + 0.1 * u;
            l.square(1.5 - r * Math.cos(angle), 3.4 - u * (1.8 + 0.4 * s[2]), 1.5 + r * Math.sin(angle), s[4] * 0.42 * grown(u) / 32, MIST[i % MIST.length]);
        }
        for (int rod = 0; rod < 6; rod++) for (int e = 0; e < 2; e++) {
            double u = part(e / 2.0 + rounds * 3 + rod / 6.0), y = 63 - u * 29, r = RODS[y > 58 ? 0 : y > 49 ? 1 : y > 40 ? 2 : 3] / 16, angle = TURN / 12 + rod * TURN / 6;
            l.square(1.5 - r * Math.cos(angle), y / 16, 1.5 + r * Math.sin(angle), 0.016, 0xFFC9F0FF);
        }
    };
}
