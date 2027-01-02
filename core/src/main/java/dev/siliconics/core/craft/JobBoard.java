package dev.siliconics.core.craft;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** All the running jobs of one network. Every job runs at once; none waits for hardware. */
public final class JobBoard {
    private final List<Job> jobs = new ArrayList<>();
    private long turns;

    public void add(Job job) { jobs.add(job); }

    /** Moves every job of another board here, as when two networks are joined. */
    public void takeAll(JobBoard other) {
        jobs.addAll(other.jobs);
        other.jobs.clear();
    }

    /** Whether a job waits for a machine to finish some of this. A cancelled job only takes in what comes back, so it does not hold machines up. */
    public boolean awaits(ResKey key) { return jobs.stream().anyMatch(j -> !j.isCancelled() && j.due().containsKey(key)); }

    /** Call when something came back from a machine and went to storage by another way than through a job. Cancelled jobs wait for that much less. */
    public void stored(ResKey key, long amount) {
        for (Job job : jobs) if (amount > 0) amount -= job.stored(key, amount);
    }

    public void remove(Job job) { jobs.remove(job); }

    public List<Job> jobs() { return Collections.unmodifiableList(jobs); }

    /**
     * Splits the operations and the free workers of one tick equally, passes what a stalled job cannot use to the others,
     * and drops finished jobs. The job that has waited longest for a worker chooses first.
     */
    public void advance(double operations, int gpuWidth, Job.Host host) {
        Crew crew = new Crew(host.workers());
        for (Job job : jobs) job.work(crew);
        List<Job> hungry = new ArrayList<>(jobs);
        hungry.sort(Comparator.comparingLong(j -> j.served));
        double pool = operations;
        do {
            double share = hungry.isEmpty() ? 0 : pool / hungry.size();
            pool = 0;
            List<Job> next = new ArrayList<>();
            for (int i = 0; i < hungry.size(); i++) {
                Job job = hungry.get(i);
                int batches = job.batches().size();
                crew.turn(hungry.size() - i);
                double spare = job.advance(share, gpuWidth, host, crew);
                if (job.batches().size() > batches) job.served = ++turns;
                pool += spare;
                if (spare <= 0 || crew.limited()) next.add(job);
            }
            hungry = next;
        } while (pool >= 1 && !hungry.isEmpty());
        jobs.removeIf(Job::isDone);
    }
}
