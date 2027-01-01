package dev.siliconics.client;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.cron.Clock;
import dev.siliconics.core.cron.Task;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Says in plain words what a job does, and gives each of its steps a picture. */
final class JobWords {
    private JobWords() {}

    static Component clock(long tick) {
        Clock.Moment m = Clock.at(tick);
        return Text.of("tasks.clock", m.day(), time(m.hour(), m.minute()));
    }
    private static String time(int hour, int minute) { return String.format(Locale.ROOT, "%02d:%02d", hour, minute); }

    // ------------------------------------------------------------------ the two lines of a node
    static Component title(Task.When when) {
        if (when instanceof Task.Every e) return Text.of("tasks.node.every" + (e.count() == 1 ? "" : "s"), unit(e), e.count());
        if (when instanceof Task.Boot) return Text.of("tasks.node.boot");
        if (when instanceof Task.Lit) return Text.of("tasks.node.lit");
        return Text.of("tasks.node.heard");
    }
    static Component detail(Task.When when) {
        if (when instanceof Task.Every e && e.unit() == Task.Unit.WEEK) return Text.of("tasks.node.day_at", e.day(), time(e.hour(), e.minute()));
        if (when instanceof Task.Every e && e.unit().timed()) return Text.of("tasks.node.at", time(e.hour(), e.minute()));
        if (when instanceof Task.Lit l) return Component.literal(l.host());
        if (when instanceof Task.Heard h) return Component.literal(h.word());
        return Component.empty();
    }
    private static Component unit(Task.Every e) { return Text.of("tasks.unit." + e.unit().word() + (e.count() == 1 ? "" : "s")); }

    static Component title(Task.Step step) {
        if (step instanceof Task.Note) return Text.of("tasks.kind.note");
        if (step instanceof Task.Branch b) {
            if (b.test() instanceof Task.Count c) return Text.of("tasks.node.if", c.compare().sign, amount(c.amount(), c.what().fluid()));
            if (b.test() instanceof Task.HasSignal s) return Text.of(s.on() ? "tasks.node.if_on" : "tasks.node.if_off");
            return Text.of(((Task.Went) b.test()).well() ? "tasks.node.if_worked" : "tasks.node.if_failed");
        }
        Task.Command command = ((Task.Do) step).command();
        if (command instanceof Task.Move m) return Text.of("tasks.node.move", amount(m.amount(), m.what().fluid()));
        if (command instanceof Task.Craft c) return Text.of("tasks.node.craft", amount(c.amount(), c.what().fluid()));
        if (command instanceof Task.Keep k) return Text.of("tasks.node.keep", amount(k.amount(), k.what().fluid()));
        if (command instanceof Task.Signal s) return Text.of(s.on() ? "tasks.node.on" : "tasks.node.off");
        if (command instanceof Task.Say s) return Text.of(s.warning() ? "tasks.node.warn" : "tasks.node.echo");
        if (command instanceof Task.Mail m) return Text.of("tasks.node.mail", m.to());
        return Text.of("tasks.node.send", ((Task.Send) command).word());
    }
    static Component detail(Task.Step step) {
        if (step instanceof Task.Note n) return Component.literal(n.text());
        if (step instanceof Task.Branch b) {
            if (b.test() instanceof Task.Count c) return Text.of("tasks.node.in", place(c.in()));
            if (b.test() instanceof Task.HasSignal s) return Component.literal(s.host());
            return Text.of("tasks.node.before");
        }
        Task.Command command = ((Task.Do) step).command();
        if (command instanceof Task.Move m) return Text.of("tasks.node.way", place(m.from()), place(m.to()));
        if (command instanceof Task.Craft c) return name(c.what());
        if (command instanceof Task.Keep k) return Text.of("tasks.node.in", place(k.in()));
        if (command instanceof Task.Signal s) return Component.literal(s.host());
        if (command instanceof Task.Say s) return Component.literal(s.text());
        if (command instanceof Task.Mail m) return Component.literal(m.text());
        return Text.of("tasks.node.to", ((Task.Send) command).to());
    }

    private static final ItemStack CLOCK = new ItemStack(Items.CLOCK), LEVER = new ItemStack(Items.LEVER), SWITCH = new ItemStack(Items.REPEATER), HOPPER = new ItemStack(Items.HOPPER),
            TABLE = new ItemStack(Items.CRAFTING_TABLE), CHEST = new ItemStack(Items.CHEST), TORCH = new ItemStack(Items.REDSTONE_TORCH), BOOK = new ItemStack(Items.WRITABLE_BOOK),
            BELL = new ItemStack(Items.BELL), PAPER = new ItemStack(Items.PAPER), TEST = new ItemStack(Items.COMPARATOR), QUILL = new ItemStack(Items.FEATHER),
            DISH = new ItemStack(BuiltInRegistries.ITEM.get(Siliconics.id("dish")));
    static ItemStack icon(Task.When when) { return when instanceof Task.Every ? CLOCK : when instanceof Task.Boot ? SWITCH : when instanceof Task.Lit ? LEVER : DISH; }
    static ItemStack icon(Task.Step step) {
        if (step instanceof Task.Note) return PAPER;
        if (step instanceof Task.Branch) return TEST;
        Task.Command command = ((Task.Do) step).command();
        if (command instanceof Task.Move) return HOPPER;
        if (command instanceof Task.Craft) return TABLE;
        if (command instanceof Task.Keep) return CHEST;
        if (command instanceof Task.Signal) return TORCH;
        if (command instanceof Task.Say s) return s.warning() ? BELL : BOOK;
        if (command instanceof Task.Mail) return QUILL;
        return DISH;
    }
    /** The thing a step is about, or nothing if that is no single thing. */
    static ItemStack thing(Task.Step step) {
        Task.What w = what(step);
        if (w == null || w.match() != Task.Match.ID) return ItemStack.EMPTY;
        if (w.fluid()) return Keys.in(Minecraft.getInstance().level.registryAccess()).shown(ResKey.fluid(w.name()));
        Item item = Keys.item(ResKey.item(w.name()));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
    static Task.What what(Task.Step step) {
        if (step instanceof Task.Branch b && b.test() instanceof Task.Count c) return c.what();
        if (step instanceof Task.Do d) {
            if (d.command() instanceof Task.Move m) return m.what();
            if (d.command() instanceof Task.Craft m) return m.what();
            if (d.command() instanceof Task.Keep m) return m.what();
        }
        return null;
    }
    static boolean exists(Task.What what) { return what.fluid() ? Keys.fluid(ResKey.fluid(what.name())) != null : Keys.item(ResKey.item(what.name())) != null; }

    // ------------------------------------------------------------------ whole sentences
    /** @param next the tick of the next run, or the smallest number if it is not known */
    static Component says(Task.When when, long next) {
        Component time;
        if (when instanceof Task.Every e && e.unit() == Task.Unit.WEEK) time = Text.of("tasks.when.week", title(when), e.day(), time(e.hour(), e.minute()));
        else if (when instanceof Task.Every e && e.unit().timed()) time = Text.of("tasks.when.day", title(when), time(e.hour(), e.minute()));
        else if (when instanceof Task.Lit l) time = Text.of("tasks.when.lit", l.host());
        else if (when instanceof Task.Heard h) time = Text.of("tasks.when.heard", h.word());
        else time = title(when);
        return next == Long.MIN_VALUE ? time : Text.of("tasks.when.next", time, clock(next));
    }
    static Component says(Task.Step step) {
        if (step instanceof Task.Note) return Text.of("tasks.comment");
        if (step instanceof Task.Branch b) {
            if (b.test() instanceof Task.Count c) return Text.of("tasks.do.if." + c.compare().name().toLowerCase(Locale.ROOT), name(c.what()), place(c.in()), amount(c.amount(), c.what().fluid()));
            if (b.test() instanceof Task.HasSignal s) return Text.of(s.on() ? "tasks.do.if.lit" : "tasks.do.if.dark", s.host());
            return Text.of(((Task.Went) b.test()).well() ? "tasks.do.if.worked" : "tasks.do.if.failed");
        }
        Task.Command command = ((Task.Do) step).command();
        if (command instanceof Task.Move m) return Text.of("tasks.do.move", amount(m.amount(), m.what().fluid()), name(m.what()), place(m.from()), place(m.to()));
        if (command instanceof Task.Craft m) return Text.of("tasks.do.craft", amount(m.amount(), m.what().fluid()), name(m.what()));
        if (command instanceof Task.Keep m) return Text.of("tasks.do.keep", amount(m.amount(), m.what().fluid()), name(m.what()), place(m.in()));
        if (command instanceof Task.Signal m) return Text.of(m.on() ? "tasks.do.on" : "tasks.do.off", m.host());
        if (command instanceof Task.Say m) return Text.of(m.warning() ? "tasks.do.warn" : "tasks.do.echo", m.text());
        if (command instanceof Task.Mail m) return Text.of("tasks.do.mail", m.text(), m.to());
        Task.Send m = (Task.Send) command;
        return Text.of("tasks.do.send", m.word(), m.to());
    }
    static Component says(Task task, long next) {
        MutableComponent out = Component.empty().append(says(task.when(), next));
        add(out, task.steps());
        return out;
    }
    private static void add(MutableComponent out, List<Task.Step> steps) {
        for (Task.Step s : steps) {
            if (s instanceof Task.Note) continue;
            out.append(" ").append(says(s));
            if (!(s instanceof Task.Branch b)) continue;
            add(out, b.yes());
            if (b.no().isEmpty()) continue;
            out.append(" ").append(Text.of("tasks.otherwise"));
            add(out, b.no());
        }
    }

    private static Component name(Task.What w) {
        return switch (w.match()) {
            case ANY -> Text.of("tasks.what.any");
            case MOD -> Text.of("tasks.what.mod", w.name());
            case TAG -> Text.of("tasks.what.tag", w.name());
            case ID -> Keys.in(Minecraft.getInstance().level.registryAccess()).name(w.fluid() ? ResKey.fluid(w.name()) : ResKey.item(w.name()));
        };
    }
    private static Component place(Task.Place p) {
        return p.store() ? Text.of("tasks.place.store") : p.side().isEmpty() ? Component.literal(p.host()) : Text.of("tasks.place.side", p.host(), p.side());
    }
    private static Component amount(long n, boolean fluid) { return n == Task.MOST ? Text.of("tasks.all") : fluid ? Text.of("tasks.mb", Text.count(n)) : Component.literal(Text.count(n)); }
}
