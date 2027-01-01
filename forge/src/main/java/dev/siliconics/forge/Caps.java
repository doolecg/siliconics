package dev.siliconics.forge;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/**
 * What a block entity of this mod offers, and what stands at a place offers. A handler that was handed out stays good until the
 * block says its faces changed or is removed; then those who kept it hear that it is gone and ask again.
 */
public final class Caps implements ICapabilityProvider {
    /** What the links to other mods let our blocks offer besides, for each capability of theirs. Filled while the mod is set up. */
    public static final Map<Capability<?>, BiFunction<BlockEntity, @Nullable Direction, @Nullable Object>> EXTRA = new ConcurrentHashMap<>();

    /**
     * @param packs whether a Packager looks at it, which is offered something else than the block that stood there before
     * @param fed   the same for a plate with a machine card
     */
    private record Face(Capability<?> what, @Nullable Direction side, boolean packs, boolean fed) {}

    private final BlockEntity entity;
    private final BiFunction<Capability<?>, Direction, Object> offer;
    private final Map<Face, LazyOptional<?>> handed = new HashMap<>();

    Caps(BlockEntity entity, BiFunction<Capability<?>, Direction, Object> offer) {
        this.entity = entity;
        this.offer = offer;
    }

    @Override public <T> LazyOptional<T> getCapability(Capability<T> what, @Nullable Direction side) {
        if (what != ForgeCapabilities.ITEM_HANDLER && what != ForgeCapabilities.FLUID_HANDLER && what != ForgeCapabilities.ENERGY && !EXTRA.containsKey(what)) return LazyOptional.empty();
        Face face = new Face(what, side, what == ForgeCapabilities.ITEM_HANDLER && ForgeFaces.packs(entity, side),
                (what == ForgeCapabilities.ITEM_HANDLER || what == ForgeCapabilities.FLUID_HANDLER) && ForgeFaces.fed(entity, side));
        LazyOptional<?> known = handed.get(face);
        if (known == null) {
            Object handler = offer.apply(what, side);
            // Nothing is not remembered: a face that offers nothing now may offer something a tick later without telling anybody.
            if (handler == null) return LazyOptional.empty();
            handed.put(face, known = LazyOptional.of(() -> handler));
        }
        return known.cast();
    }

    void invalidate() {
        var gone = java.util.List.copyOf(handed.values());
        handed.clear();
        gone.forEach(LazyOptional::invalidate);
    }

    BlockEntity entity() { return entity; }

    /** What the block at a place offers through one side, or nothing. Never loads a chunk. */
    static <T> LazyOptional<T> at(Level level, BlockPos pos, Capability<T> what, @Nullable Direction side) {
        if (!level.isLoaded(pos)) return LazyOptional.empty();
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity != null) return entity.getCapability(what, side);
        // Forge knows capabilities of block entities only, and a composter or a cauldron has none.
        BlockState state = level.getBlockState(pos);
        if (what == ForgeCapabilities.ITEM_HANDLER && state.getBlock() instanceof WorldlyContainerHolder holder) {
            var container = holder.getContainer(state, level, pos);
            return LazyOptional.of(() -> new SidedInvWrapper(container, side == null ? Direction.DOWN : side)).cast();
        }
        if (what == ForgeCapabilities.FLUID_HANDLER && CauldronTank.is(state)) {
            CauldronTank tank = new CauldronTank(level, pos);
            return LazyOptional.of(() -> tank).cast();
        }
        return LazyOptional.empty();
    }

    /** The same, with the handler itself or null. */
    public static <T> @Nullable T find(Level level, BlockPos pos, Capability<T> what, @Nullable Direction side) { return at(level, pos, what, side).orElse(null); }

    /** One side of one block, looked up again only once what was found there is gone. */
    public static final class Watch<T> {
        private final Level level;
        private final BlockPos pos;
        private final Capability<T> what;
        private final @Nullable Direction side;
        private LazyOptional<T> found = LazyOptional.empty();
        private @Nullable BlockEntity from;

        public Watch(Level level, BlockPos pos, Capability<T> what, @Nullable Direction side) {
            this.level = level;
            this.pos = pos;
            this.what = what;
            this.side = side;
        }

        public @Nullable T get() {
            // A block entity that was taken out need not have said that what it handed out is gone.
            if (!found.isPresent() || from == null || from.isRemoved()) {
                found = at(level, pos, what, side);
                from = found.isPresent() ? level.getBlockEntity(pos) : null;
            }
            return found.orElse(null);
        }
    }
}
