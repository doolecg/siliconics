package dev.siliconics.block;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Lets a machine push what it has made into the block on one of its sides. Off until a player chooses the side. */
public final class Ejector {
    /** As often as a hopper. */
    private static final int EVERY = 8;

    private @Nullable Direction side;
    private Platform.@Nullable Neighbour there;

    public @Nullable Direction side() { return side; }
    /** Off, then each side in turn. */
    public void next() {
        Direction[] all = Direction.values();
        side = side == null ? all[0] : side.ordinal() + 1 < all.length ? all[side.ordinal() + 1] : null;
        there = null;
    }

    /** Pushes out of this stack of the machine. Returns true if it got smaller. */
    public boolean push(ServerLevel level, BlockPos at, ItemStack made) {
        if (side == null || made.isEmpty() || level.getGameTime() % EVERY != 0) return false;
        BlockPos next = at.relative(side);
        if (!level.isLoaded(next)) return false;
        if (there == null) there = Platform.GET.neighbour(level, next, side.getOpposite());
        ResourcePort to = there.items();
        ResKey key = to == null ? null : Keys.in(level.registryAccess()).of(made);
        if (key == null) return false;
        long moved = to.insert(key, made.getCount(), true);
        made.shrink((int) moved);
        return moved > 0;
    }

    public void save(ValueOutput out) { if (side != null) out.store("eject", Direction.CODEC, side); }
    public void load(ValueInput in) {
        side = in.read("eject", Direction.CODEC).orElse(null);
        there = null;
    }
}
