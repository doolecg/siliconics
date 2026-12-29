package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.AxisAlignedBB;

public final class Shapes {
    private Shapes() {}
    private static final VoxelShape EMPTY = new VoxelShape(List.of()), BLOCK = new VoxelShape(List.of(new AxisAlignedBB(0, 0, 0, 1, 1, 1)));
    public static VoxelShape empty() { return EMPTY; }
    public static VoxelShape block() { return BLOCK; }
    public static VoxelShape create(AxisAlignedBB box) { return new VoxelShape(List.of(box)); }
    public static VoxelShape create(double x, double y, double z, double toX, double toY, double toZ) { return create(new AxisAlignedBB(x, y, z, toX, toY, toZ)); }
    public static VoxelShape or(VoxelShape a, VoxelShape... more) {
        List<AxisAlignedBB> all = new ArrayList<>(a.boxes);
        for (VoxelShape s : more) all.addAll(s.boxes);
        return new VoxelShape(List.copyOf(all));
    }
}
