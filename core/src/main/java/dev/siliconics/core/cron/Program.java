package dev.siliconics.core.cron;

import java.util.ArrayList;
import java.util.List;

/** The steps of a job laid out in a row, with jumps in the place of conditions, so that a run is only a place in it. */
public final class Program {
    private Program() {}

    public sealed interface Op {}
    public record Run(Task.Command command) implements Op {}
    /** Goes on at {@code to} unless the test holds. */
    public record Unless(Task.Test test, int to) implements Op {}
    public record Jump(int to) implements Op {}

    public static List<Op> of(Task task) {
        List<Op> out = new ArrayList<>();
        add(out, task.steps());
        return List.copyOf(out);
    }

    private static void add(List<Op> out, List<Task.Step> steps) {
        for (Task.Step s : steps) {
            if (s instanceof Task.Do d) out.add(new Run(d.command()));
            if (!(s instanceof Task.Branch b)) continue;
            // The places to jump to are only known once what lies between is there.
            int test = out.size();
            out.add(new Jump(0));
            add(out, b.yes());
            int jump = out.size();
            if (!b.no().isEmpty()) out.add(new Jump(0));
            out.set(test, new Unless(b.test(), out.size()));
            if (b.no().isEmpty()) continue;
            add(out, b.no());
            out.set(jump, new Jump(out.size()));
        }
    }
}
