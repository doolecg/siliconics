package dev.siliconics.client;

import dev.siliconics.core.cron.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The fields for one step of a job, or for its trigger. The fields hold words of the script, and {@link #line} puts them back
 * together, so that a step changed here is read by the same parser as one that was typed.
 */
final class JobForm {
    /** What can be completed in a field. */
    enum Hint { NONE, THING, PLACE, HOST, CONTACT }

    static final class Cell {
        final String label;
        final int width;
        final Hint hint;
        /** The words to choose from, or none for a text box. */
        final List<String> options;
        String value;
        Cell(String label, int width, String value, Hint hint, String... options) {
            this.label = label;
            this.width = width;
            this.value = value;
            this.hint = hint;
            this.options = List.of(options);
        }
    }

    final List<Cell> cells;
    private final Function<List<String>, String> line;

    private JobForm(Function<List<String>, String> line, Cell... cells) {
        this.line = line;
        this.cells = List.of(cells);
    }

    /** The line of the script these fields stand for, or null while one is empty. */
    @Nullable String line() {
        List<String> values = new ArrayList<>();
        for (Cell c : cells) {
            String v = c.value.strip();
            if (v.isEmpty() && !c.label.equals("note")) return null;
            // A name with a space in it would be read as two words.
            values.add(c.hint == Hint.PLACE || c.hint == Hint.HOST || c.hint == Hint.CONTACT ? v.replaceAll("\\s+", "-") : v);
        }
        return line.apply(values);
    }

    private static Cell text(String label, int width, Object value) { return new Cell(label, width, value.toString(), Hint.NONE); }
    private static Cell thing(Task.What what, int width) { return new Cell("thing", width, what.word(), Hint.THING); }
    private static Cell place(String label, Task.Place place, int width) { return new Cell(label, width, place.word(), Hint.PLACE); }
    private static Cell host(String host) { return new Cell("host", 90, host, Hint.HOST); }
    private static Cell onOff(boolean on) { return new Cell("state", 46, on ? "on" : "off", Hint.NONE, "on", "off"); }
    private static String amount(long n) { return n == Task.MOST ? "all" : Long.toString(n); }

    // ------------------------------------------------------------------ the trigger
    private static final String[] KINDS = {"every", "boot", "lit", "heard"};
    private static final String[] UNITS = Arrays.stream(Task.Unit.values()).map(Task.Unit::word).toArray(String[]::new);

    static JobForm of(Task.When when, String host) {
        Function<List<String>, String> line = v -> switch (v.getFirst()) {
            case "boot" -> "when computer starts do";
            case "lit" -> "when signal " + (v.size() == 2 ? v.get(1) : host) + " do";
            case "heard" -> "when message " + (v.size() == 2 ? word(v.get(1)) : "restock") + " do";
            default -> v.size() < 3 ? "every 10 seconds do" : every(v);
        };
        Cell kind = new Cell("kind", 78, switch (when) { case Task.Every e -> "every"; case Task.Boot b -> "boot"; case Task.Lit l -> "lit"; case Task.Heard h -> "heard"; }, Hint.NONE, KINDS);
        return switch (when) {
            case Task.Boot b -> new JobForm(line, kind);
            case Task.Lit l -> new JobForm(line, kind, host(l.host()));
            case Task.Heard h -> new JobForm(line, kind, text("message", 110, h.word()));
            case Task.Every e -> {
                Cell count = text("count", 34, e.count()), unit = new Cell("unit", 60, e.unit().word(), Hint.NONE, UNITS);
                Cell time = text("time", 40, String.format(Locale.ROOT, "%d:%02d", e.hour(), e.minute()));
                yield switch (e.unit()) {
                    case WEEK -> new JobForm(line, kind, count, unit, time, new Cell("day", 46, Integer.toString(e.day()), Hint.NONE, "1", "2", "3", "4", "5", "6", "7"));
                    case DAY -> new JobForm(line, kind, count, unit, time);
                    default -> new JobForm(line, kind, count, unit);
                };
            }
        };
    }
    private static String every(List<String> v) {
        Task.Unit unit = Task.Unit.valueOf(v.get(2).toUpperCase(Locale.ROOT));
        String time = !unit.timed() ? "" : " at " + (v.size() > 3 ? v.get(3) : "6:00");
        return "every " + v.get(1) + " " + unit.word() + (unit == Task.Unit.WEEK ? " on day " + (v.size() > 4 ? v.get(4) : "1") : "") + time + " do";
    }

    // ------------------------------------------------------------------ the steps
    /** @param host a host to write in a field that is new */
    static JobForm of(Task.Step step, String host) {
        return switch (step) {
            case Task.Note n -> new JobForm(v -> "# " + v.getFirst(), text("note", 284, n.text()));
            case Task.Branch b -> test(b.test(), host);
            case Task.Do d -> switch (d.command()) {
                case Task.Move m -> new JobForm(v -> "move " + v.get(0) + " " + v.get(1) + " from " + v.get(2) + " to " + v.get(3),
                        text("amount", 40, amount(m.amount())), thing(m.what(), 100), place("from", m.from(), 66), place("to", m.to(), 66));
                case Task.Craft c -> new JobForm(v -> "craft " + v.get(0) + " " + v.get(1), text("amount", 40, amount(c.amount())), thing(c.what(), 120));
                case Task.Keep k -> new JobForm(v -> "keep " + v.get(0) + " " + v.get(1) + " in " + v.get(2), text("amount", 40, amount(k.amount())), thing(k.what(), 120), place("in", k.in(), 90));
                case Task.Signal s -> new JobForm(v -> "signal " + v.get(0) + " " + v.get(1), host(s.host()), onOff(s.on()));
                case Task.Say s -> new JobForm(v -> v.get(0) + " " + v.get(1), new Cell("say", 56, s.warning() ? "warn" : "echo", Hint.NONE, "echo", "warn"), text("text", 224, s.text()));
                case Task.Mail m -> message("mail", m.to(), "text", m.text());
                case Task.Send s -> message("send", s.to(), "message", s.word());
            };
        };
    }

    /** Mail and signals share their fields, so that one can be made into the other. */
    private static JobForm message(String kind, String to, String label, String text) {
        return new JobForm(v -> v.get(0) + " " + v.get(1) + " " + (v.get(0).equals("send") ? word(v.get(2)) : v.get(2)),
                new Cell("send", 48, kind, Hint.NONE, "mail", "send"), new Cell("contact", 84, to, Hint.CONTACT), text(label, 146, text));
    }
    /** A signal is one word. What was typed as several is joined to one. */
    private static String word(String typed) {
        String out = typed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_");
        return out.substring(0, Math.min(out.length(), Task.WORD));
    }

    private static final String[] TESTS = {"count", "signal", "worked", "failed"};
    private static final String[] SIGNS = Arrays.stream(Task.Compare.values()).map(c -> c.sign).toArray(String[]::new);

    private static JobForm test(Task.Test test, String host) {
        Function<List<String>, String> line = v -> "if " + switch (v.getFirst()) {
            case "count" -> v.size() < 5 ? "iron_ingot in store < 64" : v.get(1) + " in " + v.get(2) + " " + v.get(3) + " " + v.get(4);
            case "signal" -> "signal " + (v.size() == 3 ? v.get(1) + " " + v.get(2) : host + " on");
            default -> v.getFirst();
        } + " then";
        Cell kind = new Cell("test", 56, switch (test) { case Task.Count c -> "count"; case Task.HasSignal s -> "signal"; case Task.Went w -> w.well() ? "worked" : "failed"; }, Hint.NONE, TESTS);
        return switch (test) {
            case Task.Count c -> new JobForm(line, kind, thing(c.what(), 90), place("in", c.in(), 60), new Cell("compare", 24, c.compare().sign, Hint.NONE, SIGNS), text("number", 42, c.amount()));
            case Task.HasSignal s -> new JobForm(line, kind, host(s.host()), onOff(s.on()));
            case Task.Went w -> new JobForm(line, kind);
        };
    }
}
