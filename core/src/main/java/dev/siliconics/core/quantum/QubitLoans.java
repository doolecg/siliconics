package dev.siliconics.core.quantum;

import dev.siliconics.core.Seq;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who holds how many qubits of one quantum computer. A loan ends by itself unless its holder asks again, so nothing has to be
 * cleaned up when a holder is broken, unloaded or closed.
 *
 * @param <U> what the screen calls the use
 */
public final class QubitLoans<U> {
    /** How long a loan lasts from the last time its holder asked. */
    public static final int TICKS = 40;

    public record Loan<U>(Object holder, U use, int qubits, long since, long until) {}

    /** In the order they were given. */
    private final Map<Object, Loan<U>> loans = new LinkedHashMap<>();

    /** Gives, renews or changes a loan. {@code free} is what the worlds leave. False, with the old loan ended, if there is no room. */
    public boolean ask(Object holder, U use, int qubits, int free, long now) {
        Loan<U> old = loans.get(holder);
        if (qubits < 0 || qubits > free - lent() + (old == null ? 0 : old.qubits)) {
            loans.remove(holder);
            return false;
        }
        loans.put(holder, new Loan<>(holder, use, qubits, old == null ? now : old.since, now + TICKS));
        return true;
    }
    /** Ends what nobody asked for in time, then the newest until the rest fit. */
    public void settle(int free, long now) {
        loans.values().removeIf(l -> l.until < now);
        while (lent() > free) loans.remove(Seq.last(all()).holder);
    }
    public boolean holds(Object holder) { return loans.containsKey(holder); }
    public int lent() {
        int n = 0;
        for (Loan<U> l : loans.values()) n += l.qubits;
        return n;
    }
    /** The oldest first. */
    public List<Loan<U>> all() { return List.copyOf(loans.values()); }
    public void clear() { loans.clear(); }
}
