package dev.siliconics.energy;

/** What came into a store and went out of it, as FE a tick over the last second. */
public final class Flow {
    private static final int WINDOW = 20;
    private long in, out, sampled, inBefore, outBefore, inRate, outRate;

    public void in(long fe) { in += fe; }
    public void out(long fe) { out += fe; }

    public long[] rates(long now) {
        long gone = now - sampled;
        if (gone >= WINDOW) {
            // Nobody has looked for a while, so the old figures say nothing about now.
            boolean stale = gone > 3 * WINDOW;
            inRate = stale ? 0 : (in - inBefore) / gone;
            outRate = stale ? 0 : (out - outBefore) / gone;
            inBefore = in; outBefore = out; sampled = now;
        }
        return new long[] {inRate, outRate};
    }
}
