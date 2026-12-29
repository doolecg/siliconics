package dev.siliconics.test;

import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Levels;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** What a running test can do, under the names of newer versions, which have game tests of their own. Positions are those of its platform. */
public final class GameTestHelper {
    /** Something to be done at a tick of the test. */
    private record Due(long tick, Runnable run) {}

    final SharedGameTests.Test test;
    private final WorldServer level;
    private final BlockPos origin;
    private final List<Due> due = new ArrayList<>();
    private final List<Runnable> each = new ArrayList<>();
    private final List<Sequence> sequences = new ArrayList<>();
    private long tick;
    private boolean done;
    private @Nullable Throwable problem;

    GameTestHelper(SharedGameTests.Test test, WorldServer level, BlockPos origin) { this.test = test; this.level = level; this.origin = origin; }

    // ------------------------------------------------------------------ the course of a test
    void start() {
        guarded(() -> test.function().accept(this));
        // As in newer versions, what is done at each tick is done in this one too.
        for (Runnable r : List.copyOf(each)) if (!done) guarded(r);
    }
    boolean isDone() { return done; }
    @Nullable Throwable problem() { return problem; }

    private void guarded(Runnable run) {
        try {
            run.run();
        } catch (Throwable e) {
            if (!done) { problem = e; if (Boolean.getBoolean("siliconics.trace")) e.printStackTrace(); }
            done = true;
        }
    }
    void step() {
        if (done) return;
        tick++;
        for (Due d : List.copyOf(due)) {
            if (done || d.tick > tick) continue;
            due.remove(d);
            guarded(d.run);
        }
        for (Runnable r : List.copyOf(each)) if (!done) guarded(r);
        for (Sequence s : List.copyOf(sequences)) if (!done) guarded(s::step);
        if (done || tick <= test.ticks()) return;
        done = true;
        Throwable waiting = sequences.stream().map(s -> s.last).filter(Objects::nonNull).findFirst().orElse(null);
        problem = waiting != null ? waiting : new Failure("it did not end within " + test.ticks() + " ticks");
    }

    public void succeed() { done = true; }
    public void fail(String why) { throw new Failure(why); }
    public long getTick() { return tick; }
    public void runAfterDelay(long ticks, Runnable run) { due.add(new Due(tick + ticks, run)); }
    public void onEachTick(Runnable run) { each.add(run); }
    /** Ends the test well as soon as this no longer fails. */
    public void succeedWhen(Runnable check) { startSequence().thenWaitUntil(check).thenSucceed(); }
    public Sequence startSequence() { Sequence s = new Sequence(); sequences.add(s); return s; }

    /** Steps one after another. */
    public final class Sequence {
        private record Part(int after, boolean waits, Runnable run) {}
        private final List<Part> parts = new ArrayList<>();
        private long since = tick;
        private @Nullable Failure last;

        public Sequence thenExecuteAfter(int ticks, Runnable run) { parts.add(new Part(ticks, false, run)); return this; }
        public Sequence thenExecute(Runnable run) { return thenExecuteAfter(0, run); }
        public Sequence thenIdle(int ticks) { return thenExecuteAfter(ticks, () -> {}); }
        public Sequence thenWaitUntil(Runnable check) { parts.add(new Part(0, true, check)); return this; }
        public void thenSucceed() { thenExecute(GameTestHelper.this::succeed); }

        private void step() {
            while (!parts.isEmpty() && !done && tick >= since + parts.getFirst().after) {
                Part p = parts.getFirst();
                try {
                    p.run.run();
                } catch (Failure f) {
                    if (!p.waits) throw f;
                    last = f;
                    return;
                }
                last = null;
                parts.removeFirst();
                since = tick;
            }
        }
    }

    // ------------------------------------------------------------------ the platform
    public WorldServer getLevel() { return level; }
    public BlockPos absolutePos(BlockPos pos) { return origin.add(pos); }
    public BlockPos relativePos(BlockPos pos) { return pos.subtract(origin); }
    public Vec3d absoluteVec(Vec3d at) { return at.add(new Vec3d(origin)); }
    public AxisAlignedBB getBounds() { return new AxisAlignedBB(origin, origin.add(SharedGameTests.WIDTH, SharedGameTests.HEIGHT, SharedGameTests.WIDTH)); }
    /** With what 1.12.2 cannot save of a state, as a player sees it. */
    public IBlockState getBlockState(BlockPos pos) { return level.getBlockState(absolutePos(pos)).getActualState(level, absolutePos(pos)); }
    public @Nullable TileEntity getBlockEntity(BlockPos pos) { return level.getTileEntity(absolutePos(pos)); }
    public void setBlock(BlockPos pos, Block block) { setBlock(pos, block.getDefaultState()); }
    public void setBlock(BlockPos pos, IBlockState state) { level.setBlockState(absolutePos(pos), state, 3); }
    public void destroyBlock(BlockPos pos) { Levels.destroyBlock(level, absolutePos(pos), false); }
    /** Puts one of these into the world, with its feet in the middle of a block. */
    public Entity spawn(EntityType<?> kind, BlockPos pos) {
        Entity entity = Objects.requireNonNull(kind.create(level));
        BlockPos at = absolutePos(pos);
        entity.setLocationAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.spawnEntity(entity);
        return entity;
    }

    // ------------------------------------------------------------------ checks
    public void assertTrue(boolean ok, String otherwise) { if (!ok) throw new Failure(otherwise); }
    public void assertFalse(boolean wrong, String otherwise) { assertTrue(!wrong, otherwise); }
    public void assertValueEqual(Object actual, Object wanted, String what) { assertTrue(Objects.equals(actual, wanted), "expected " + what + " to be " + wanted + ", but it was " + actual); }
    public void assertBlockPresent(Block block, BlockPos pos) {
        Block there = getBlockState(pos).getBlock();
        assertTrue(there == block, "expected " + block.getRegistryName() + " at " + pos + ", but it was " + there.getRegistryName());
    }
    private int lying(Item item, AxisAlignedBB in) { return level.getEntitiesWithinAABB(EntityItem.class, in, e -> !e.isDead && e.getItem().getItem() == item).stream().mapToInt(e -> e.getItem().getCount()).sum(); }
    public void assertItemEntityPresent(Item item) { assertTrue(lying(item, getBounds()) > 0, "no " + item.getRegistryName() + " lies there"); }
    public void assertItemEntityNotPresent(Item item) { assertTrue(lying(item, getBounds()) == 0, item.getRegistryName() + " lies there"); }
    public void assertItemEntityCountIs(Item item, BlockPos pos, double around, int count) {
        int n = lying(item, new AxisAlignedBB(absolutePos(pos)).grow(around));
        assertTrue(n == count, "expected " + count + " of " + item.getRegistryName() + ", but " + n + " lie there");
    }
}
