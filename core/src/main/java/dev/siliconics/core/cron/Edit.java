package dev.siliconics.core.cron;

import dev.siliconics.core.Seq;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Changes to the steps of a job. A path leads to a step: its place in the job, and for one inside a condition the place of that
 * condition, 0 for what is done if it holds or 1 if not, and the place there.
 */
public final class Edit {
    private Edit() {}

    public static Task when(Task task, Task.When when) { return new Task(when, task.steps()); }
    public static Task.Step at(Task task, List<Integer> path) { return beside(task, path).get(Seq.last(path)); }
    /** The steps of the block that this path leads into. */
    public static List<Task.Step> beside(Task task, List<Integer> path) { return list(task.steps(), path); }

    public static Task insert(Task task, List<Integer> path, Task.Step step) { return change(task, path, l -> l.add(Seq.last(path), step)); }
    public static Task remove(Task task, List<Integer> path) { return change(task, path, l -> l.remove((int) Seq.last(path))); }
    /** Puts another step in the place of one. What lies inside a condition stays if the new one is a condition too. */
    public static Task replace(Task task, List<Integer> path, Task.Step step) {
        return change(task, path, l -> l.set(Seq.last(path),
                step instanceof Task.Branch n && l.get(Seq.last(path)) instanceof Task.Branch o ? new Task.Branch(n.test(), o.yes(), o.no()) : step));
    }
    /** Moves a step {@code by} places among those beside it. */
    public static Task move(Task task, List<Integer> path, int by) {
        return change(task, path, l -> l.add(Seq.last(path) + by, l.remove((int) Seq.last(path))));
    }

    private static List<Task.Step> list(List<Task.Step> steps, List<Integer> path) {
        if (path.size() == 1) return steps;
        Task.Branch b = (Task.Branch) steps.get(path.get(0));
        return list(path.get(1) == 0 ? b.yes() : b.no(), path.subList(2, path.size()));
    }
    private static Task change(Task task, List<Integer> path, Consumer<List<Task.Step>> how) { return new Task(task.when(), change(task.steps(), path, how)); }
    private static List<Task.Step> change(List<Task.Step> steps, List<Integer> path, Consumer<List<Task.Step>> how) {
        List<Task.Step> out = new ArrayList<>(steps);
        if (path.size() == 1) how.accept(out);
        else {
            Task.Branch b = (Task.Branch) steps.get(path.get(0));
            List<Integer> rest = path.subList(2, path.size());
            boolean yes = path.get(1) == 0;
            out.set(path.get(0), new Task.Branch(b.test(), yes ? change(b.yes(), rest, how) : b.yes(), yes ? b.no() : change(b.no(), rest, how)));
        }
        return List.copyOf(out);
    }
}
