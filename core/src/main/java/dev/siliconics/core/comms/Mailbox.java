package dev.siliconics.core.comms;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** What an OS drive keeps for comms: mail, contacts, who gets through, and signals that wait for a job. */
public final class Mailbox {
    /** One other owner fills at most this part of an inbox. */
    private static final int SHARE = 4;
    /** How many contacts and how many blocked players there is room for, and how many senders one waiting signal remembers. */
    public static final int NAMES = 100, SENDERS = 8;

    /** A signal that has come and has not run yet, with everyone who sent it. */
    public record Waiting(String word, List<UUID> from) {
        public Waiting { from = List.copyOf(from); }
    }

    private final List<Mail> mails = new ArrayList<>();
    private final Map<String, String> contacts = new TreeMap<>();
    private final Map<UUID, String> blocked = new LinkedHashMap<>();
    private final Map<Integer, Waiting> waiting = new TreeMap<>();
    /** Announcements of the server that were read or put away on this computer. The server keeps the words. */
    private final Set<Long> heard = new HashSet<>(), hidden = new HashSet<>();
    private Level mail = Level.EVERYONE, signals = Level.OWNER;
    private long next = 1;

    // ------------------------------------------------------------------ mail
    /** The mails, oldest first. */
    public List<Mail> mails() { return List.copyOf(mails); }
    public Mail mail(long id) {
        for (Mail m : mails) if (m.id() == id) return m;
        return null;
    }
    public int unread() {
        int n = 0;
        for (Mail m : mails) if (!m.read()) n++;
        return n;
    }

    /**
     * Takes in a mail, which gets an id of its own. A full inbox drops its oldest mail that was read. Returns false, and
     * changes nothing, if all of it is unread.
     *
     * @param host who placed this computer
     * @param size how many mails there is room for
     */
    public boolean add(Mail m, UUID host, int size) {
        int theirs = 0;
        for (Mail o : mails) if (o.owner().equals(m.owner())) theirs++;
        Mail out = null;
        if (!m.owner().equals(host) && theirs >= Math.max(1, size / SHARE)) {
            out = oldestRead(m.owner());
            if (out == null) return false;
        } else if (mails.size() >= size) {
            out = oldestRead(null);
            if (out == null) return false;
        }
        mails.remove(out);
        // The server may have made inboxes smaller since.
        while (mails.size() >= size && (out = oldestRead(null)) != null) mails.remove(out);
        mails.add(new Mail(next++, m.owner(), m.player(), m.computer(), m.address(), m.job(), m.time(), m.text(), false));
        return true;
    }
    private Mail oldestRead(UUID of) {
        for (Mail m : mails) if (m.read() && (of == null || m.owner().equals(of))) return m;
        return null;
    }

    public boolean read(long id) {
        for (int i = 0; i < mails.size(); i++) {
            if (mails.get(i).id() != id || mails.get(i).read()) continue;
            mails.set(i, mails.get(i).seen());
            return true;
        }
        return false;
    }
    public boolean delete(long id) { return mails.removeIf(m -> m.id() == id); }

    // ------------------------------------------------------------------ announcements
    public Set<Long> heard() { return heard; }
    public Set<Long> hidden() { return hidden; }
    /** Forgets announcements that the server no longer has. */
    public void keepOnly(Collection<Long> announcements) {
        heard.retainAll(announcements);
        hidden.retainAll(announcements);
    }

    // ------------------------------------------------------------------ contacts and access
    /** Names and addresses, by name. */
    public Map<String, String> contacts() { return contacts; }
    /** The address of a contact, or the address itself, or null if there is no such contact. */
    public String address(String to) { return Address.like(to) ? to : contacts.get(to); }
    /** Players who get through at no level, with the names they had when they were blocked. */
    public Map<UUID, String> blocked() { return blocked; }
    public Level mailLevel() { return mail; }
    public Level signalLevel() { return signals; }
    public void mailLevel(Level to) { mail = to; }
    public void signalLevel(Level to) { signals = to; }

    // ------------------------------------------------------------------ signals
    /** Signals that wait, by the job they are for, from 0. */
    public Map<Integer, Waiting> waiting() { return waiting; }
    /** Notes a signal for a job. The same word waits once, however often it comes. */
    public void signal(int job, String word, UUID from) {
        Waiting had = waiting.get(job);
        List<UUID> all = new ArrayList<>(had != null && had.word().equals(word) ? had.from() : List.of());
        if (!all.contains(from) && all.size() < SENDERS) all.add(from);
        waiting.put(job, new Waiting(word, all));
    }

    /** Whether there is anything here to save. */
    public boolean blank() {
        return mails.isEmpty() && contacts.isEmpty() && blocked.isEmpty() && waiting.isEmpty() && heard.isEmpty() && hidden.isEmpty() && mail == Level.EVERYONE && signals == Level.OWNER;
    }
    /** Adds a mail that was saved. Later ones get higher ids. */
    public void put(Mail saved) {
        mails.add(saved);
        next = Math.max(next, saved.id() + 1);
    }
}
