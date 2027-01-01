package dev.siliconics.platform;

import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import org.jspecify.annotations.Nullable;

/** What a block entity of this mod offers to other mods through a side. The loader turns these into its own interfaces. */
public final class Faces {
    private Faces() {}

    public interface Items { @Nullable Container itemsAt(@Nullable Direction side); }
    public interface Energy { @Nullable EnergyPort energyAt(@Nullable Direction side); }

    /** Takes things in and gives nothing back. On commit it must take what it said it would, even if it has less room by then. */
    public interface Intake { long insert(ResKey key, long amount, boolean commit); }
    public interface Intakes { @Nullable Intake intakeAt(@Nullable Direction side); }

    /**
     * Network storage as a plate offers it to the pipes of other mods, taking and giving. A change that a pipe has not yet
     * committed is held, so that nothing is promised twice, and moved by {@link #move} when it commits.
     */
    public interface Access {
        /** What can be asked for now: items, or fluids and chemicals. */
        List<ResKey> offered();
        long stored(ResKey key);
        /** How much more could go in ({@code in}) or come out, besides what is held. */
        long can(ResKey key, long amount, boolean in);
        /** Holds that much for a transaction. Below zero lets go of it again. */
        void hold(ResKey key, long amount, boolean in);
        /** Lets go of what was held and moves it. */
        void move(ResKey key, long amount, boolean in);
        /**
         * The same for another mod's storage network, which reads all of it: every kind there is, without what this network only
         * sees in such a network itself.
         */
        Access own();
        /**
         * The same for a block that fills or empties a whole package in one tick and does not ask again for the rest: every kind
         * there is, and any amount at once.
         */
        Access whole();
        /** Everything on offer with its amount, in one go. */
        default void each(BiConsumer<ResKey, Long> seen) { for (ResKey key : offered()) seen.accept(key, stored(key)); }
        /** Equal for two calls between which nothing on offer changed, or null if it cannot tell. */
        default @Nullable Object state() { return null; }
        /**
         * Whether the network behind this is asking another mod's storage network at this moment. If that one reads this plate
         * for its answer, the network would be told of its own things as if they were more.
         */
        default boolean asking() { return false; }
        /** The same for the cards of our own plates, which see the true amounts and not only what fits in slots, or null if they go by the slots. */
        default @Nullable ResourcePort port() { return null; }
    }
    public interface Accesses { @Nullable Access accessAt(@Nullable Direction side, boolean fluid); }

    /** One kind of fluid or chemical, in thousandths of a bucket, that can be put in and taken out. */
    public interface Tank {
        @Nullable ResKey fluid();
        long stored();
        long capacity();
        long insert(ResKey key, long amount, boolean commit);
        long extract(ResKey key, long amount, boolean commit);
    }

    /** Stands in for another block: whatever that block offers, this one offers. */
    public interface Proxy { @Nullable Target proxyAt(@Nullable Direction side); }
    public record Target(ServerLevel level, BlockPos pos, @Nullable Direction side) {}
}
