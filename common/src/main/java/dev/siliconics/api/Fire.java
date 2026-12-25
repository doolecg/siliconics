package dev.siliconics.api;

import dev.siliconics.core.craft.Job;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Internal: where the mod tells the API what happened, and how it turns its own objects into the API's values. Not part
 * of the API; addons must not call it.
 */
public final class Fire {
    private static final Map<Job, Long> IDS = new WeakHashMap<>();
    private static long next = 1;

    private Fire() {}

    static long id(Job job) { return IDS.computeIfAbsent(job, j -> next++); }

    static JobInfo info(Network n, Job job) {
        // Read as the jobs screen reads it, so that a script and a player see the same reason.
        Job.Shortage shortage = n.cpuShare() < 1 && n.cpuShare() <= n.ramShare() ? Job.Shortage.CPU : n.ramShare() < 1 ? Job.Shortage.RAM : Job.Shortage.NONE;
        Job.Status s = job.status(shortage);
        JobInfo.Status status = switch (s.reason()) {
            case CRAFTING -> JobInfo.Status.CRAFTING;
            case BATCHING -> JobInfo.Status.BATCHING;
            case WAITING_FOR_MACHINE -> JobInfo.Status.WAITING_FOR_MACHINE;
            case STORAGE_FULL -> JobInfo.Status.STORAGE_FULL;
            case SLOW_CPU -> JobInfo.Status.SLOW_CPU;
            case SLOW_RAM -> JobInfo.Status.SLOW_RAM;
            case NO_FABRICATOR -> JobInfo.Status.NO_FABRICATOR;
            // Addons may switch over the values of the API, so it gets no new one.
            case FABRICATORS_BUSY -> JobInfo.Status.WAITING_FOR_MACHINE;
        };
        return new JobInfo(id(job), Resource.of(job.want().key()), job.want().amount(), job.progress(), status, s.reason() == Job.Reason.FABRICATORS_BUSY ? "fabricator" : s.machine(), job.isCancelled());
    }

    public static void jobStarted(Network n, Job job) {
        if (SiliconicsEvents.JOB_STARTED.listened()) SiliconicsEvents.JOB_STARTED.fire(new SiliconicsEvents.JobStarted(n.id, info(n, job)));
    }

    /** The jobs to look at after this tick's work, or none if nobody listens. */
    public static List<Job> jobsBefore(Network n) {
        return SiliconicsEvents.JOB_FINISHED.listened() ? List.copyOf(n.jobs().jobs()) : List.of();
    }

    /** Reports the jobs of {@link #jobsBefore} that the work of this tick finished. */
    public static void jobsAfter(Network n, List<Job> before) {
        for (Job job : before) {
            if (job.isDone()) SiliconicsEvents.JOB_FINISHED.fire(new SiliconicsEvents.JobFinished(n.id, info(n, job)));
        }
    }

    public static void driveFailed(NetDevice d) {
        if (!SiliconicsEvents.DRIVE_FAILED.listened()) return;
        Network n = d.network();
        SiliconicsEvents.DRIVE_FAILED.fire(new SiliconicsEvents.DriveFailed(d.level(), d.pos(), n == null ? 0 : n.id));
    }

    public static void networkFaulted(long network, SiliconicsEvents.Fault fault) {
        if (SiliconicsEvents.NETWORK_FAULTED.listened()) SiliconicsEvents.NETWORK_FAULTED.fire(new SiliconicsEvents.NetworkFaulted(network, fault));
    }
}
