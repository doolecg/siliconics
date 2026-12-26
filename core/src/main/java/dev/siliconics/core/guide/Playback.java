package dev.siliconics.core.guide;

import java.util.List;

/** Where a scene has got to. It plays from the start until the last step is over, and can be moved by hand. */
public final class Playback {
    private final List<Integer> ticks;
    private int step, time;
    private boolean playing = true;

    /** @param ticks how long each step plays */
    public Playback(List<Integer> ticks) { this.ticks = List.copyOf(ticks); }

    public int step() { return step; }
    /** Ticks since the step began. */
    public int time() { return time; }
    public boolean playing() { return playing; }
    private boolean over() { return step == ticks.size() - 1 && time >= ticks.get(step); }

    public void tick() {
        if (!playing || ++time < ticks.get(step)) return;
        if (step < ticks.size() - 1) {
            step++;
            time = 0;
        } else {
            playing = false;
        }
    }

    public void toggle() {
        if (!playing && over()) step = time = 0;
        playing = !playing;
    }

    /** Plays from the start of a step. */
    public void from(int chosen) {
        step = Math.max(0, Math.min(ticks.size() - 1, chosen));
        time = 0;
        playing = true;
    }

    public void back() { show(Math.max(0, step - 1)); }
    public void forward() { show(Math.min(ticks.size() - 1, step + 1)); }

    /** A step chosen by hand is shown as it ends. */
    private void show(int chosen) {
        playing = false;
        step = chosen;
        time = ticks.get(chosen);
    }
}
