package dev.siliconics.mc;

/** 1.21.1 has no problem reporter: a value that cannot be read is skipped and logged. */
public final class ProblemReporter {
    public static final ProblemReporter DISCARDING = new ProblemReporter();

    private ProblemReporter() {}
}
