package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.DoubleStream;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.jspecify.annotations.Nullable;

/** A shape made of boxes, for hits, outlines and collisions. */
public final class VoxelShape {
    /** Two sides closer than this are one side. */
    private static final double NEAR = 1e-6;
    final List<AxisAlignedBB> boxes;
    private @Nullable List<AxisAlignedBB> edges;
    VoxelShape(List<AxisAlignedBB> boxes) { this.boxes = boxes; }
    public boolean isEmpty() { return boxes.isEmpty(); }
    public List<AxisAlignedBB> toAabbs() { return boxes; }
    public AxisAlignedBB bounds() {
        AxisAlignedBB out = null;
        for (AxisAlignedBB b : boxes) out = out == null ? b : out.union(b);
        return out == null ? new AxisAlignedBB(0, 0, 0, 0, 0, 0) : out;
    }
    public double min(EnumFacing.Axis a) { AxisAlignedBB b = bounds(); return isEmpty() ? Double.POSITIVE_INFINITY : switch (a) { case X -> b.minX; case Y -> b.minY; case Z -> b.minZ; }; }
    public double max(EnumFacing.Axis a) { AxisAlignedBB b = bounds(); return isEmpty() ? Double.NEGATIVE_INFINITY : switch (a) { case X -> b.maxX; case Y -> b.maxY; case Z -> b.maxZ; }; }
    /** The lines round the whole shape, without those where two boxes lie flush against each other. */
    public List<AxisAlignedBB> edges() {
        List<AxisAlignedBB> now = edges;
        return now == null ? edges = findEdges() : now;
    }
    private List<AxisAlignedBB> findEdges() {
        double[][] at = new double[3][];
        for (int a = 0; a < 3; a++) {
            int axis = a;
            double[] all = boxes.stream().flatMapToDouble(b -> DoubleStream.of(low(b, axis), high(b, axis))).sorted().toArray();
            int n = 0;
            for (double d : all) if (n == 0 || d - all[n - 1] > NEAR) all[n++] = d;
            at[a] = Arrays.copyOf(all, n);
        }
        // One cell of air all round, so that no look at a neighbour leaves the grid.
        boolean[][][] full = new boolean[at[0].length + 1][at[1].length + 1][at[2].length + 1];
        for (AxisAlignedBB b : boxes) {
            for (int x = index(at[0], b.minX); x < index(at[0], b.maxX); x++) for (int y = index(at[1], b.minY); y < index(at[1], b.maxY); y++) for (int z = index(at[2], b.minZ); z < index(at[2], b.maxZ); z++) full[x + 1][y + 1][z + 1] = true;
        }
        List<AxisAlignedBB> out = new ArrayList<>();
        for (int along = 0; along < 3; along++) {
            int u = (along + 1) % 3, v = (along + 2) % 3;
            for (int i = 0; i < at[u].length; i++) for (int j = 0; j < at[v].length; j++) {
                int start = -1;
                for (int k = 0; k < at[along].length; k++) {
                    boolean edge = k < at[along].length - 1 && isEdge(full, along, k + 1, i, j);
                    if (edge && start < 0) start = k;
                    if (edge || start < 0) continue;
                    double[] from = new double[3], to = new double[3];
                    from[along] = at[along][start];
                    to[along] = at[along][k];
                    from[u] = to[u] = at[u][i];
                    from[v] = to[v] = at[v][j];
                    out.add(new AxisAlignedBB(from[0], from[1], from[2], to[0], to[1], to[2]));
                    start = -1;
                }
            }
        }
        return List.copyOf(out);
    }
    /** Whether the four cells round a line make an edge of it: one or three are full, or two that only touch there. */
    private static boolean isEdge(boolean[][][] full, int along, int k, int i, int j) {
        boolean a = cell(full, along, k, i, j), b = cell(full, along, k, i + 1, j), c = cell(full, along, k, i, j + 1), d = cell(full, along, k, i + 1, j + 1);
        return a ^ b ^ c ^ d || a == d && b == c && a != b;
    }
    private static boolean cell(boolean[][][] full, int along, int k, int u, int v) { return switch (along) { case 0 -> full[k][u][v]; case 1 -> full[v][k][u]; default -> full[u][v][k]; }; }
    private static int index(double[] in, double d) {
        int i = 0;
        while (i < in.length - 1 && d - in[i] > NEAR) i++;
        return i;
    }
    private static double low(AxisAlignedBB b, int axis) { return axis == 0 ? b.minX : axis == 1 ? b.minY : b.minZ; }
    private static double high(AxisAlignedBB b, int axis) { return axis == 0 ? b.maxX : axis == 1 ? b.maxY : b.maxZ; }

    /** The first box a line meets, or null. A line that starts inside a box hits that box where it starts. */
    public @Nullable BlockHitResult clip(Vec3d from, Vec3d to, BlockPos pos) {
        BlockHitResult best = null;
        double far = Double.MAX_VALUE;
        for (AxisAlignedBB b : boxes) {
            AxisAlignedBB at = b.offset(pos);
            Vec3d way = to.subtract(from);
            if (at.contains(from)) return new BlockHitResult(from, EnumFacing.getFacingFromVector((float) way.x, (float) way.y, (float) way.z).getOpposite(), pos, true);
            RayTraceResult hit = at.calculateIntercept(from, to);
            if (hit == null || hit.hitVec.squareDistanceTo(from) >= far) continue;
            far = hit.hitVec.squareDistanceTo(from);
            best = new BlockHitResult(hit.hitVec, hit.sideHit, pos, false);
        }
        return best;
    }
}
