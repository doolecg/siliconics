package dev.siliconics.api;

/**
 * A craft job as read at one moment. Stable.
 *
 * @param id        a number for the job, the same for as long as the server runs. It is not kept across a restart
 * @param resource  what the job makes
 * @param amount    how much of it was asked for
 * @param progress  0 to 1, by recipe runs finished
 * @param status    why the job is going as it is
 * @param machine   the machine group the job waits for when {@code status} is {@link Status#WAITING_FOR_MACHINE}, else empty
 * @param cancelled whether the job was cancelled. A cancelled job stays until machines have handed back what they hold
 */
public record JobInfo(long id, Resource resource, long amount, double progress, Status status, String machine, boolean cancelled) {
    /** Why a job is going as it is. The same reasons the jobs screen shows. */
    public enum Status {
        /** Crafting at full speed. */
        CRAFTING,
        /** Gathering equal steps to run them together. */
        BATCHING,
        /** Waiting for a machine of its group to take work or hand back a result. */
        WAITING_FOR_MACHINE,
        /** A result has nowhere to go. */
        STORAGE_FULL,
        /** The network's processors are too slow for all its work. */
        SLOW_CPU,
        /** The network's memory is too small for all its work. */
        SLOW_RAM,
        /** It needs a fabricator and the network has none. */
        NO_FABRICATOR
    }
}
