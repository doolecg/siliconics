package dev.siliconics.core.craft;

/** A machine that crafts for jobs, one batch at a time. The job keeps the items, so nothing is lost with the machine. */
public interface Worker {
    /** The same for as long as the machine exists. */
    long id();

    /** Ticks a batch takes in it at present, or 0 for one that is made at once. */
    int ticks();
}
