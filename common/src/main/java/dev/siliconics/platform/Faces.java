package dev.siliconics.platform;

import dev.siliconics.core.ResKey;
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

    /** One kind of fluid, in thousandths of a bucket, that can be put in and taken out. */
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
