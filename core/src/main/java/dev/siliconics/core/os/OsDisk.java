package dev.siliconics.core.os;

import dev.siliconics.core.comms.Mailbox;
import dev.siliconics.core.cron.Problem;
import dev.siliconics.core.cron.Task;
import java.util.List;
import java.util.UUID;

/** What one OS drive holds: the jobs of a computer, its mail and the number its address is made from. It never holds items. */
public final class OsDisk {
    /** How many jobs a disk has room for. */
    public static final int JOBS = 8;

    private final UUID id;
    private final long number;
    private final String[] jobs = new String[JOBS];
    /** The word each job waits for, or empty for one that waits for none. Null until somebody asks. */
    private final String[] words = new String[JOBS];
    private final Mailbox mail;
    /** The device it is fitted in, or 0. */
    long host;

    /** @param jobs may be shorter than {@link #JOBS} */
    public OsDisk(UUID id, long number, long host, List<String> jobs) { this(id, number, host, jobs, new Mailbox()); }
    public OsDisk(UUID id, long number, long host, List<String> jobs, Mailbox mail) {
        this.id = id;
        this.mail = mail;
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
    /** A signal that waits for the job is dropped if the new one does not listen for it. */
    public void job(int index, String text) {
        jobs[index] = text;
        words[index] = null;
        Mailbox.Waiting w = mail.waiting().get(index);
        if (w != null && !w.word().equals(word(index))) mail.waiting().remove(index);
    }
    /** The word from another computer that starts a job, or empty if it has another reason to run. */
    public String word(int index) {
        if (words[index] == null) {
            words[index] = "";
            try {
                Task t = Task.parse(jobs[index]).orElse(null);
                if (t != null && t.when() instanceof Task.Heard h) words[index] = h.word();
            } catch (Problem p) {
                // A job that cannot be read listens for nothing.
            }
        }
        return words[index];
    }
    public Mailbox mail() { return mail; }
    /** How many jobs have something in them. */
    public int written() {
        int n = 0;
        for (String job : jobs) if (!job.isBlank()) n++;
        return n;
    }
}
