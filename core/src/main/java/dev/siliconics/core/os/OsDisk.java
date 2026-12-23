package dev.siliconics.core.os;

import java.util.List;
import java.util.UUID;

/** What one OS drive holds: the jobs of a computer and the number its address is made from. It never holds items. */
public final class OsDisk {
    /** How many jobs a disk has room for. */
    public static final int JOBS = 8;

    private final UUID id;
    private final long number;
    private final String[] jobs = new String[JOBS];
    /** The device it is fitted in, or 0. */
    long host;

    /** @param jobs may be shorter than {@link #JOBS} */
    public OsDisk(UUID id, long number, long host, List<String> jobs) {
        this.id = id;
        this.number = number;
        this.host = host;
        for (int i = 0; i < JOBS; i++) this.jobs[i] = i < jobs.size() ? jobs.get(i) : "";
    }

    public UUID id() { return id; }
    /** What its address is made from. It stays the same wherever the disk goes. */
    public long number() { return number; }
    /** The id of the device it is fitted in, or 0. */
    public long host() { return host; }

    public List<String> jobs() { return List.of(jobs); }
    public String job(int index) { return jobs[index]; }
    public void job(int index, String text) { jobs[index] = text; }
    /** How many jobs have something in them. */
    public int written() {
        int n = 0;
        for (String job : jobs) if (!job.isBlank()) n++;
        return n;
    }
}
