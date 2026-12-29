package dev.siliconics.core.cron;

import dev.siliconics.core.comms.Address;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * A job of a computer: when it runs, and what it does. It is written as a script with one step on each line, and
 * {@link #script} writes it out again, so that it can be changed as text or as nodes.
 */
public record Task(When when, List<Step> steps) {
    public sealed interface When {}
    public enum Unit {
        TICK(1), SECOND(20), HOUR(Clock.HOUR), DAY(Clock.DAY), WEEK(Clock.WEEK_DAYS * Clock.DAY);
        public final int ticks;
        Unit(int ticks) { this.ticks = ticks; }
        public String word() { return name().toLowerCase(Locale.ROOT); }
        /** Whether it follows the sun. Ticks and seconds are only counted. */
        public boolean clock() { return this == HOUR || timed(); }
        /** Whether it runs at a time of day. */
        public boolean timed() { return this == DAY || this == WEEK; }
    }
    /**
     * @param day of the week, from 1, for one that counts weeks
     * @param hour the time of day, with {@code minute}, for one that counts days or weeks
     */
    public record Every(int count, Unit unit, int day, int hour, int minute) implements When {
        public long period() { return (long) count * unit.ticks; }
        /** A tick of the world's clock at which it runs. */
        public long first() { return unit.timed() ? Clock.tick(hour, minute) + (day - 1L) * Clock.DAY : 0; }
    }
    /** Whenever the computer starts. */
    public record Boot() implements When {}
    /** Whenever a host begins to get a redstone signal. */
    public record Lit(String host) implements When {}
    /** Whenever a computer sends this word. */
    public record Heard(String word) implements When {}

    public sealed interface Step {}
    public record Do(Command command) implements Step {}
    public record Branch(Test test, List<Step> yes, List<Step> no) implements Step {}
    /** A note for people. The computer skips it. */
    public record Note(String text) implements Step {}

    public sealed interface Command {}
    public record Move(long amount, What what, Place from, Place to) implements Command {}
    public record Craft(long amount, What what) implements Command {}
    /** Tops a place up: a host from storage, and storage by crafting. */
    public record Keep(long amount, What what, Place in) implements Command {}
    public record Signal(String host, boolean on) implements Command {}
    public record Say(String text, boolean warning) implements Command {}
    /** Writes to the people at another computer. {@code to} is a contact or an address, as in {@link Send}. */
    public record Mail(String to, String text) implements Command {}
    /** Starts the jobs of another computer that wait for a word. */
    public record Send(String to, String word) implements Command {}

    public sealed interface Test {}
    public record Count(What what, Place in, Compare compare, long amount) implements Test {}
    public record HasSignal(String host, boolean on) implements Test {}
    /** How the command before it went. */
    public record Went(boolean well) implements Test {}

    public enum Compare {
        LESS("<"), MORE(">"), AT_MOST("<="), AT_LEAST(">="), SAME("="), NOT("!=");
        public final String sign;
        Compare(String sign) { this.sign = sign; }
        public boolean test(long a, long b) {
            return switch (this) { case LESS -> a < b; case MORE -> a > b; case AT_MOST -> a <= b; case AT_LEAST -> a >= b; case SAME -> a == b; case NOT -> a != b; };
        }
    }

    public enum Match { ANY, MOD, TAG, ID }
    /** Which things a command is about. {@code name} is an id, the id of a tag, or the name of a mod. */
    public record What(boolean fluid, Match match, String name) {
        /** As it is written in a script. */
        public String word() {
            String id = switch (match) {
                case ANY -> "*";
                case MOD -> name + ":*";
                case TAG -> "#" + (name.startsWith("c:") ? name.substring(2) : name);
                case ID -> name.startsWith("minecraft:") ? name.substring(10) : name;
            };
            return fluid ? "fluid " + id : id;
        }
    }
    /** A host and a side of it, or the storage of the network if {@code host} is empty. Without a side it is the one the plate is on. */
    public record Place(String host, String side) {
        public static final Place STORE = new Place("", "");
        public boolean store() { return host.isEmpty(); }
        public String word() { return store() ? Task.STORE : side.isEmpty() ? host : host + ":" + side; }
    }

    /** The most one command moves. */
    public static final long MOST = 1_000_000;
    /** The fewest ticks between two runs, so that a job cannot be a burden. */
    public static final int LEAST = 5;
    /** How many conditions can lie inside one another. */
    public static final int DEEP = 6;
    public static final String STORE = "store";
    private static final Set<String> SIDES = Set.of("top", "bottom", "north", "south", "east", "west");

    /** The most letters in a word that one computer sends to another. */
    public static final int WORD = 32;

    /** The name by which programs know a device the player has named. */
    public static String host(String name) { return name.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s:#]+", "-"); }

    // ------------------------------------------------------------------ writing
    /** The whole script, with what lies inside a condition set in. */
    public String script() {
        StringBuilder out = new StringBuilder(line(when)).append('\n');
        write(out, steps, 1);
        return out.append("end").toString();
    }
    private static void write(StringBuilder out, List<Step> steps, int deep) {
        String in = "  ".repeat(deep);
        for (Step s : steps) {
            out.append(in).append(line(s)).append('\n');
            if (!(s instanceof Branch b)) continue;
            write(out, b.yes, deep + 1);
            if (!b.no.isEmpty()) {
                out.append(in).append("else\n");
                write(out, b.no, deep + 1);
            }
            out.append(in).append("end\n");
        }
    }

    public static String line(When when) {
        return switch (when) {
            case Boot b -> "when computer starts do";
            case Lit l -> "when signal " + l.host + " do";
            case Heard h -> "when message " + h.word + " do";
            case Every e -> "every " + (e.count == 1 ? e.unit.word() : e.count + " " + e.unit.word() + "s") + (e.unit == Unit.WEEK ? " on day " + e.day : "")
                    + (e.unit.timed() ? String.format(Locale.ROOT, " at %d:%02d", e.hour, e.minute) : "") + " do";
        };
    }
    /** The line a step starts with. */
    public static String line(Step step) {
        return switch (step) {
            case Note n -> "# " + n.text;
            case Branch b -> "if " + switch (b.test) {
                case Count c -> c.what.word() + " in " + c.in.word() + " " + c.compare.sign + " " + c.amount;
                case HasSignal s -> "signal " + s.host + (s.on ? " on" : " off");
                case Went w -> w.well ? "worked" : "failed";
            } + " then";
            case Do d -> switch (d.command) {
                case Move m -> "move " + amount(m.amount) + " " + m.what.word() + " from " + m.from.word() + " to " + m.to.word();
                case Craft c -> "craft " + c.amount + " " + c.what.word();
                case Keep k -> "keep " + k.amount + " " + k.what.word() + " in " + k.in.word();
                case Signal s -> "signal " + s.host + (s.on ? " on" : " off");
                case Say s -> (s.warning ? "warn " : "echo ") + s.text;
                case Mail m -> "mail " + m.to + " " + m.text;
                case Send s -> "send " + s.to + " " + s.word;
            };
        };
    }
    private static String amount(long n) { return n == MOST ? "all" : Long.toString(n); }

    // ------------------------------------------------------------------ reading
    /** Reads a script. Gives nothing for an empty one and for one that is all notes. */
    public static Optional<Task> parse(String script) throws Problem {
        Lines in = new Lines(script.split("\\R", -1));
        List<Step> steps = new ArrayList<>();
        while (in.next() && in.line().startsWith("#")) steps.add(note(in.line()));
        if (in.done()) return Optional.empty();
        try {
            When when = trigger(in.line());
            if (block(in, steps, 1).equals("else")) throw new Problem("else", "");
            return Optional.of(new Task(when, List.copyOf(steps)));
        } catch (Problem p) {
            throw p.at(in.number());
        }
    }

    /** One step on its own. A condition comes back with nothing inside it. */
    public static Step step(String line) throws Problem {
        String text = line.strip();
        return text.startsWith("#") ? note(text) : step(new Reader(text));
    }
    /** The line that says when a job runs. */
    public static When trigger(String line) throws Problem {
        Reader r = new Reader(line);
        When when = when(r);
        r.skip("do");
        r.end();
        return when;
    }

    private static Note note(String line) { return new Note(line.substring(1).strip()); }

    /** Reads steps up to the word that closes them, and gives that word back. The script itself may end without one. */
    private static String block(Lines in, List<Step> out, int deep) throws Problem {
        if (deep > DEEP + 1) throw new Problem("deep", Integer.toString(DEEP));
        while (in.next()) {
            if (in.line().startsWith("#")) { out.add(note(in.line())); continue; }
            Reader r = new Reader(in.line());
            String first = r.peek().toLowerCase(Locale.ROOT);
            if (first.equals("end") || first.equals("else")) {
                r.skip(first);
                r.end();
                if (deep == 1 && first.equals("end")) while (in.next()) {
                    if (!in.line().startsWith("#")) throw new Problem("after_end", in.line());
                    out.add(note(in.line()));
                }
                return first;
            }
            Step s = step(r);
            if (s instanceof Branch b) {
                List<Step> yes = new ArrayList<>(), no = new ArrayList<>();
                if (block(in, yes, deep + 1).equals("else") && block(in, no, deep + 1).equals("else")) throw new Problem("else", "");
                s = new Branch(b.test, List.copyOf(yes), List.copyOf(no));
            }
            out.add(s);
        }
        if (deep > 1) throw new Problem("no_end", "");
        return "end";
    }

    private static When when(Reader r) throws Problem {
        String first = r.word("schedule").toLowerCase(Locale.ROOT);
        if (first.equals("every")) return every(r);
        if (!first.equals("when")) throw new Problem("schedule", first);
        String what = r.word("when").toLowerCase(Locale.ROOT);
        if (what.equals("computer")) {
            r.expect("starts");
            return new Boot();
        }
        if (what.equals("message")) return new Heard(message(r));
        if (!what.equals("signal")) throw new Problem("when", what);
        return new Lit(named(r));
    }

    private static When every(Reader r) throws Problem {
        int count = 1;
        String word = r.word("every").toLowerCase(Locale.ROOT);
        if (word.matches("\\d{1,5}")) {
            count = Integer.parseInt(word);
            word = r.word("unit").toLowerCase(Locale.ROOT);
        }
        String unit = word.endsWith("s") ? word.substring(0, word.length() - 1) : word;
        for (Unit u : Unit.values()) {
            if (!u.word().equals(unit) && !(u == Unit.SECOND && unit.equals("sec"))) continue;
            if (count < 1) throw new Problem("number", "0");
            if ((long) count * u.ticks < LEAST) throw new Problem("too_fast", Integer.toString(LEAST));
            int day = 1, hour = 0, minute = 0;
            if (u == Unit.WEEK && r.skip("on")) {
                r.expect("day");
                String at = r.word("day");
                if (!at.matches("[1-7]")) throw new Problem("day", at);
                day = Integer.parseInt(at);
            }
            if (u.timed() && r.skip("at")) {
                String at = r.word("time");
                if (!at.matches("([01]?\\d|2[0-3])(:[0-5]\\d)?")) throw new Problem("time", at);
                String[] parts = at.split(":");
                hour = Integer.parseInt(parts[0]);
                minute = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            }
            return new Every(count, u, day, hour, minute);
        }
        throw new Problem("unit", word);
    }

    private static Step step(Reader r) throws Problem {
        String word = r.word("command").toLowerCase(Locale.ROOT);
        Step out = switch (word) {
            case "move" -> {
                Amount n = amount(r);
                r.expect("from");
                Place from = place(r);
                r.expect("to");
                Place to = place(r);
                if (from.equals(to)) throw new Problem("same", r.last());
                yield new Do(new Move(n.amount, n.what, from, to));
            }
            case "craft" -> {
                Amount n = amount(r);
                exact(r, n.what);
                yield new Do(new Craft(n.amount, n.what));
            }
            case "keep" -> {
                Amount n = amount(r);
                r.expect("in");
                Place in = place(r);
                if (in.store()) exact(r, n.what);
                yield new Do(new Keep(n.amount, n.what, in));
            }
            case "if" -> {
                Test test = test(r);
                r.expect("then");
                yield new Branch(test, List.of(), List.of());
            }
            case "signal" -> new Do(new Signal(named(r), onOff(r)));
            case "echo", "warn" -> {
                String said = r.rest();
                if (said.isEmpty()) throw new Problem("text", word);
                yield new Do(new Say(said, word.equals("warn")));
            }
            case "mail" -> {
                String to = contact(r), text = r.rest();
                if (text.isEmpty()) throw new Problem("text", to);
                yield new Do(new Mail(to, text));
            }
            case "send" -> new Do(new Send(contact(r), message(r)));
            case "every", "when" -> throw new Problem("second", word);
            default -> throw new Problem("command", word);
        };
        r.end();
        return out;
    }

    private static boolean onOff(Reader r) throws Problem {
        String to = r.word("on_off").toLowerCase(Locale.ROOT);
        if (!to.equals("on") && !to.equals("off")) throw new Problem("on_off", to);
        return to.equals("on");
    }

    private static Test test(Reader r) throws Problem {
        if (r.skip("failed")) return new Went(false);
        if (r.skip("worked")) return new Went(true);
        if (r.skip("signal")) {
            String host = named(r);
            return new HasSignal(host, r.peek().equalsIgnoreCase("then") || onOff(r));
        }
        What what = what(r);
        Place in = r.skip("in") ? place(r) : Place.STORE;
        String sign = r.word("compare");
        for (Compare c : Compare.values()) if (c.sign.equals(sign)) return new Count(what, in, c, number(r.word("number"), 0));
        throw new Problem("compare", sign);
    }

    private record Amount(long amount, What what) {}
    private static Amount amount(Reader r) throws Problem {
        String first = r.peek();
        long n = -1;
        if (first.equalsIgnoreCase("all")) n = MOST;
        else if (first.matches("-?\\d+")) n = number(first, 1);
        if (n >= 0) r.word("thing");
        What what = what(r);
        return new Amount(n >= 0 ? n : what.fluid ? 1_000 : 64, what);
    }
    private static long number(String text, long least) throws Problem {
        if (!text.matches("\\d{1,9}")) throw new Problem("number", text);
        long n = Long.parseLong(text);
        if (n < least || n > MOST) throw new Problem("number", text);
        return n;
    }

    private static What what(Reader r) throws Problem {
        String word = r.word("thing").toLowerCase(Locale.ROOT);
        boolean fluid = word.equals("fluid");
        if (fluid) word = r.word("thing").toLowerCase(Locale.ROOT);
        if (word.equals("*")) return new What(fluid, Match.ANY, "");
        if (word.matches("[a-z0-9_.-]+:\\*")) return new What(fluid, Match.MOD, word.substring(0, word.length() - 2));
        boolean tag = word.startsWith("#");
        String id = tag ? word.substring(1) : word;
        // An item can have a number at its end that tells its kinds apart: wool:14, minecraft:wool:14.
        if (!id.matches(tag ? "([a-z0-9_.-]+:)?[a-z0-9_./-]+" : "([a-z0-9_.-]+:)?[a-z0-9_./-]+(:\\d+)?")) throw new Problem("thing", word);
        boolean owned = id.contains(":") && (tag || !id.matches("[^:]+:\\d+"));
        return new What(fluid, tag ? Match.TAG : Match.ID, owned ? id : (tag ? "c:" : "minecraft:") + id);
    }
    private static void exact(Reader r, What what) throws Problem {
        if (what.match != Match.ID) throw new Problem("exact", r.last());
    }

    private static Place place(Reader r) throws Problem {
        String word = r.word("host").toLowerCase(Locale.ROOT);
        if (word.equals(STORE)) return Place.STORE;
        int colon = word.indexOf(':');
        if (colon < 0) return new Place(valid(word), "");
        String side = word.substring(colon + 1);
        if (!SIDES.contains(side)) throw new Problem("side", side);
        return new Place(valid(word.substring(0, colon)), side);
    }
    private static String named(Reader r) throws Problem {
        String word = r.word("host").toLowerCase(Locale.ROOT);
        if (word.contains(":")) throw new Problem("host", word);
        return valid(word);
    }
    /** A contact or an address. A contact cannot look like an address, or nobody could tell who is meant. */
    private static String contact(Reader r) throws Problem {
        String word = r.word("contact").toLowerCase(Locale.ROOT);
        if (Address.like(word) ? Address.number(word) < 0 : !contact(word)) throw new Problem(Address.like(word) ? "address" : "contact", word);
        return word;
    }
    /** Whether a contact can have this name. */
    public static boolean contact(String name) { return !name.isEmpty() && name.equals(host(name)) && !name.equals(STORE) && !Address.like(name); }
    private static String message(Reader r) throws Problem {
        String word = r.word("message").toLowerCase(Locale.ROOT);
        if (!message(word)) throw new Problem("message", word);
        return word;
    }
    /** Whether one computer can send this word to another. */
    public static boolean message(String word) { return word.length() <= WORD && word.matches("[a-z0-9_-]+"); }
    private static String valid(String host) throws Problem {
        if (host.isEmpty() || host.equals(STORE)) throw new Problem("host", host);
        return host;
    }

    /** The lines of a script that have something on them. */
    private static final class Lines {
        private final String[] all;
        private int at = -1;
        Lines(String[] all) { this.all = all; }
        boolean next() {
            do at++; while (at < all.length && all[at].isBlank());
            return !done();
        }
        boolean done() { return at >= all.length; }
        String line() { return all[at].strip(); }
        /** The line at hand, or the last one at the end. */
        int number() { return Math.min(at + 1, all.length); }
    }

    private static final class Reader {
        private final String[] words;
        private int at;
        Reader(String line) { words = line.isBlank() ? new String[0] : line.strip().split("\\s+"); }
        boolean done() { return at >= words.length; }
        String peek() { return done() ? "" : words[at]; }
        String last() { return at == 0 ? "" : words[at - 1]; }
        /** @param wanted what is missing if the line ends here */
        String word(String wanted) throws Problem {
            if (done()) throw new Problem("ends." + wanted, last());
            return words[at++];
        }
        void expect(String word) throws Problem {
            if (done()) throw new Problem("ends.word", word);
            if (!words[at++].equalsIgnoreCase(word)) throw new Problem("expected." + word, last());
        }
        /** Steps over a word if it comes next. */
        boolean skip(String word) {
            if (!peek().equalsIgnoreCase(word)) return false;
            at++;
            return true;
        }
        String rest() {
            StringBuilder out = new StringBuilder();
            while (!done()) out.append(out.isEmpty() ? "" : " ").append(words[at++]);
            return out.toString();
        }
        void end() throws Problem { if (!done()) throw new Problem("extra", peek()); }
    }
}
