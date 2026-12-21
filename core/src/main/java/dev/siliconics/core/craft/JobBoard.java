package dev.siliconics.core.craft;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** All the running jobs of one network. Every job runs at once; none waits for hardware. */
public final class JobBoard {
    private final List<Job> jobs = new ArrayList<>();

    public void add(Job job) { jobs.add(job); }

    /** Moves every job of another board here, as when two networks are joined. */
    public void takeAll(JobBoard other) {
        jobs.addAll(other.jobs);
        other.jobs.clear();
    }

    /** Whether a job waits for a machine to finish some of this. A cancelled job only takes in what comes back, so it does not hold machines up. */
    public boolean awaits(ResKey key) { return jobs.stream().anyMatch(j -> !j.isCancelled() && j.due().containsKey(key)); }

    public List<Job> jobs() { return Collections.unmodifiableList(jobs); }

    /**
     * Splits the operations of one tick equally, passes what a stalled job cannot use to the others, and drops
     * finished jobs.
     */
    public void advance(double operations, int gpuWidth, Job.Host host) {
        List<Job> hungry = new ArrayList<>(jobs);
        double pool = operations;
        do {
            double share = hungry.isEmpty() ? 0 : pool / hungry.size();
            pool = 0;
            for (int i = hungry.size() - 1; i >= 0; i--) {
                double spare = hungry.get(i).advance(share, gpuWidth, host);
                if (spare > 0) {
                    pool += spare;
                    hungry.remove(i);
                }
            }
        } while (pool >= 1 && !hungry.isEmpty());
        jobs.removeIf(Job::isDone);
    }
}
