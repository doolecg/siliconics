package dev.siliconics.mc;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import org.joml.Vector3f;

/** Sums with places, boxes and chunks. */
public final class Positions {
    private Positions() {}
    public static BlockPos atY(BlockPos p, int y) { return new BlockPos(p.getX(), y, p.getZ()); }
    public static BlockPos containing(Vec3d v) { return new BlockPos(v); }
    public static BlockPos.MutableBlockPos setWithOffset(BlockPos.MutableBlockPos p, Vec3i from, int x, int y, int z) { return p.setPos(from.getX() + x, from.getY() + y, from.getZ() + z); }
    public static String toShortString(Vec3i p) { return p.getX() + ", " + p.getY() + ", " + p.getZ(); }
    public static boolean closerThan(Vec3i a, Vec3i b, double by) { return a.distanceSq(b) < by * by; }

    public static Vec3d atCenterOf(Vec3i p) { return new Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }
    public static Vec3d atLowerCornerOf(Vec3i p) { return new Vec3d(p.getX(), p.getY(), p.getZ()); }
    public static Vec3d fromRGB24(int rgb) { return new Vec3d((rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0); }
    public static Vector3f toVector3f(Vec3d v) { return new Vector3f((float) v.x, (float) v.y, (float) v.z); }
    public static Vec3d relative(Vec3d v, EnumFacing to, double by) { return v.add(to.getXOffset() * by, to.getYOffset() * by, to.getZOffset() * by); }
    public static double get(Vec3d v, EnumFacing.Axis a) { return switch (a) { case X -> v.x; case Y -> v.y; case Z -> v.z; }; }

    public static AxisAlignedBB box(BlockPos a, BlockPos b) {
        return new AxisAlignedBB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }
    public static AxisAlignedBB box(StructureBoundingBox b) { return new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX + 1, b.maxY + 1, b.maxZ + 1); }
    public static AxisAlignedBB boxAround(Vec3d c, double x, double y, double z) { return new AxisAlignedBB(c.x - x / 2, c.y - y / 2, c.z - z / 2, c.x + x / 2, c.y + y / 2, c.z + z / 2); }
    public static StructureBoundingBox bounds(Vec3i a, Vec3i b) { return StructureBoundingBox.createProper(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()); }
    public static StructureBoundingBox moved(StructureBoundingBox b, int x, int y, int z) { return new StructureBoundingBox(b.minX + x, b.minY + y, b.minZ + z, b.maxX + x, b.maxY + y, b.maxZ + z); }
    public static BlockPos centre(StructureBoundingBox b) { return new BlockPos(b.minX + (b.maxX - b.minX + 1) / 2, b.minY + (b.maxY - b.minY + 1) / 2, b.minZ + (b.maxZ - b.minZ + 1) / 2); }

    public static int blockToSectionCoord(int block) { return block >> 4; }
    public static int sectionToBlockCoord(int section) { return section << 4; }
    public static ChunkPos chunk(long packed) { return new ChunkPos((int) packed, (int) (packed >> 32)); }
    public static long chunkLong(BlockPos p) { return ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4); }
    public static BlockPos corner(ChunkPos c) { return new BlockPos(c.getXStart(), 0, c.getZStart()); }
}
