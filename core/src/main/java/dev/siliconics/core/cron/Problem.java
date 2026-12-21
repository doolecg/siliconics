package dev.siliconics.core.cron;

/** Why a script cannot be read. The message is the last part of a translation key, and {@code word} is what it is about. */
public final class Problem extends Exception {
    private final String word;
    private final int line;

    public Problem(String key, String word) { this(key, word, 0); }
    private Problem(String key, String word, int line) {
        super(key, null, false, false);
        this.word = word;
        this.line = line;
    }

    Problem at(int line) { return new Problem(key(), word, line); }

    public String key() { return getMessage(); }
    public String word() { return word; }
    /** The line it is in, counted from 1, or 0 if there is only one. */
    public int line() { return line; }
}
