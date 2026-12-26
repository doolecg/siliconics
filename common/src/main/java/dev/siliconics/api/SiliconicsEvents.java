package dev.siliconics.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Events other mods can listen to, through {@link Event#listen}. Every event is fired on the server thread. Network
 * numbers are those of {@link NetworkAccess#networkId}; they change when cables join or split networks. Stable.
 */
public final class SiliconicsEvents {
    /** A craft job started, from a terminal, a task, a script or this API. */
    public record JobStarted(long network, JobInfo job) {}

    /** A craft job left its network: it finished, or it was cancelled and has handed back all it held. See {@link JobInfo#cancelled}. */
    public record JobFinished(long network, JobInfo job) {}

    /**
     * One or more drives of a machine failed, by wear or by a hit. Fired when the machine next looks at its drives,
     * which is about once a second; drives that had failed before the world loaded are not reported.
     *
     * @param network the network of the machine, or 0 if it is in none just now
     */
    public record DriveFailed(ServerLevel level, BlockPos pos, long network) {}

    /** What stopped after an error. */
    public enum Fault {
        /** The whole network stopped working this tick. It is tried again in the next. */
        NETWORK,
        /** The craft jobs of the network stopped. They are tried again after 30 seconds. */
        JOBS
    }

    /** Part of a network stopped after an error, which the server log records. Fired once until it works again. */
    public record NetworkFaulted(long network, Fault fault) {}

    public static final Event<JobStarted> JOB_STARTED = new Event<>("job started");
    public static final Event<JobFinished> JOB_FINISHED = new Event<>("job finished");
    public static final Event<DriveFailed> DRIVE_FAILED = new Event<>("drive failed");
    public static final Event<NetworkFaulted> NETWORK_FAULTED = new Event<>("network faulted");

    private SiliconicsEvents() {}
}
