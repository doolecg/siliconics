package dev.siliconics.core.craft;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The workers of one network during one tick, and which of them are free. */
final class Crew {
    private final Set<Long> here = new HashSet<>();
    private final Map<Long, Worker> free = new LinkedHashMap<>();
    /** How many more the job at work may take, and whether it was refused one that was free. */
    private int share = Integer.MAX_VALUE;
    private boolean limited;

    Crew(Collection<? extends Worker> workers) {
        for (Worker w : workers) {
            here.add(w.id());
            free.put(w.id(), w);
        }
    }

    boolean isEmpty() { return here.isEmpty(); }

    boolean has(Worker worker) { return here.contains(worker.id()); }

    void busy(Worker worker) { free.remove(worker.id()); }

    /** Starts the turn of one of {@code jobs} jobs that all want workers. */
    void turn(int jobs) {
        share = Math.max(1, (free.size() + jobs - 1) / jobs);
        limited = false;
    }

    /** Whether the last job could have used more than its share. */
    boolean limited() { return limited; }

    /** How many the job may still take in this turn. */
    int left() {
        if (share == 0 && !free.isEmpty()) limited = true;
        return Math.min(share, free.size());
    }

    /** The next one for the job, {@code first} if that is free. Call only while {@link #left} is above zero. */
    Worker take(long first) {
        Worker worker = free.getOrDefault(first, free.values().iterator().next());
        // One that crafts at once is free again by the time this returns.
        if (worker.ticks() > 0) {
            free.remove(worker.id());
            share--;
        }
        return worker;
    }
}
