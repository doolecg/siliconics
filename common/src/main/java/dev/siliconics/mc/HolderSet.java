package dev.siliconics.mc;

import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

/** The members of a group. */
public record HolderSet<T>(List<Holder<T>> members) implements Iterable<Holder<T>> {
    public int size() { return members.size(); }
    public Holder<T> get(int i) { return members.get(i); }
    public Stream<Holder<T>> stream() { return members.stream(); }
    @Override public Iterator<Holder<T>> iterator() { return members.iterator(); }
}
