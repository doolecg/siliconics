package dev.siliconics.mc;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.jspecify.annotations.Nullable;

public final class BlockHitResult extends HitResult {
    private final EnumFacing side;
    private final BlockPos pos;
    private final boolean missed, inside;
    public BlockHitResult(Vec3d at, EnumFacing side, BlockPos pos, boolean inside) { this(at, side, pos, inside, false); }
    private BlockHitResult(Vec3d at, EnumFacing side, BlockPos pos, boolean inside, boolean missed) { super(at); this.side = side; this.pos = pos; this.inside = inside; this.missed = missed; }
    static BlockHitResult miss(Vec3d at, EnumFacing side, BlockPos pos) { return new BlockHitResult(at, side, pos, false, true); }
    /** The game's own hit on a block, or null for any other. */
    public static @Nullable BlockHitResult of(@Nullable RayTraceResult hit) { return hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK ? null : new BlockHitResult(hit.hitVec, hit.sideHit, hit.getBlockPos(), false); }
    public BlockPos getBlockPos() { return pos; }
    public EnumFacing getDirection() { return side; }
    public boolean isInside() { return inside; }
    @Override public Type getType() { return missed ? Type.MISS : Type.BLOCK; }
}
