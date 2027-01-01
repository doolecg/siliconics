package dev.siliconics.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The ends of a list, which Java 17 has no methods for. */
public final class Seq {
    private Seq() {}

    public static <T> T last(List<T> list) { return list.get(list.size() - 1); }
    public static <T> T removeLast(List<T> list) { return list.remove(list.size() - 1); }
    /** A copy, back to front. */
    public static <T> List<T> reversed(List<T> list) {
        List<T> out = new ArrayList<>(list);
        Collections.reverse(out);
        return out;
    }
}
