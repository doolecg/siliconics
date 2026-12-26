package dev.siliconics.sound;

/**
 * A block entity of ours that hums. It is asked on the client, so it may only use what was sent there: its block state and the
 * values of {@code saveLook}. A new kind of block joins in by implementing this.
 */
public interface Audible {
    /** Says what the block sounds like now. Say nothing while it is silent. */
    void hum(Voices out);

    @FunctionalInterface
    interface Voices {
        /**
         * @param loop one of the loops of {@link Sounds}
         * @param load 0 to 1: how hard the block works, which sets how loud and high it is
         */
        void add(Sounds.Cue loop, double load);
    }
}
