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
        return switch (when) {
            case Task.Every e -> Text.of("tasks.node.every" + (e.count() == 1 ? "" : "s"), unit(e), e.count());
            case Task.Boot b -> Text.of("tasks.node.boot");
            case Task.Lit l -> Text.of("tasks.node.lit");
            case Task.Heard h -> Text.of("tasks.node.heard");
        };
    }
    static Component detail(Task.When when) {
        return switch (when) {
            case Task.Every e when e.unit() == Task.Unit.WEEK -> Text.of("tasks.node.day_at", e.day(), time(e.hour(), e.minute()));
            case Task.Every e when e.unit().timed() -> Text.of("tasks.node.at", time(e.hour(), e.minute()));
            case Task.Lit l -> Component.literal(l.host());
            case Task.Heard h -> Component.literal(h.word());
            default -> Component.empty();
        };
    }
    private static Component unit(Task.Every e) { return Text.of("tasks.unit." + e.unit().word() + (e.count() == 1 ? "" : "s")); }

    static Component title(Task.Step step) {
        return switch (step) {
            case Task.Note n -> Text.of("tasks.kind.note");
            case Task.Branch b -> switch (b.test()) {
                case Task.Count c -> Text.of("tasks.node.if", c.compare().sign, amount(c.amount(), c.what().fluid()));
                case Task.HasSignal s -> Text.of(s.on() ? "tasks.node.if_on" : "tasks.node.if_off");
                case Task.Went w -> Text.of(w.well() ? "tasks.node.if_worked" : "tasks.node.if_failed");
            };
            case Task.Do d -> switch (d.command()) {
                case Task.Move m -> Text.of("tasks.node.move", amount(m.amount(), m.what().fluid()));
                case Task.Craft c -> Text.of("tasks.node.craft", amount(c.amount(), c.what().fluid()));
                case Task.Keep k -> Text.of("tasks.node.keep", amount(k.amount(), k.what().fluid()));
                case Task.Signal s -> Text.of(s.on() ? "tasks.node.on" : "tasks.node.off");
                case Task.Say s -> Text.of(s.warning() ? "tasks.node.warn" : "tasks.node.echo");
                case Task.Mail m -> Text.of("tasks.node.mail", m.to());
                case Task.Send s -> Text.of("tasks.node.send", s.word());
            };
        };
    }
    static Component detail(Task.Step step) {
        return switch (step) {
            case Task.Note n -> Component.literal(n.text());
            case Task.Branch b -> switch (b.test()) {
                case Task.Count c -> Text.of("tasks.node.in", place(c.in()));
                case Task.HasSignal s -> Component.literal(s.host());
                case Task.Went w -> Text.of("tasks.node.before");
            };
            case Task.Do d -> switch (d.command()) {
                case Task.Move m -> Text.of("tasks.node.way", place(m.from()), place(m.to()));
                case Task.Craft c -> name(c.what());
                case Task.Keep k -> Text.of("tasks.node.in", place(k.in()));
                case Task.Signal s -> Component.literal(s.host());
                case Task.Say s -> Component.literal(s.text());
                case Task.Mail m -> Component.literal(m.text());
                case Task.Send s -> Text.of("tasks.node.to", s.to());
            };
        };
    }

    private static final ItemStack CLOCK = new ItemStack(Items.CLOCK), LEVER = new ItemStack(Items.LEVER), SWITCH = new ItemStack(Items.REPEATER), HOPPER = new ItemStack(Items.HOPPER),
            TABLE = new ItemStack(Items.CRAFTING_TABLE), CHEST = new ItemStack(Items.CHEST), TORCH = new ItemStack(Items.REDSTONE_TORCH), BOOK = new ItemStack(Items.WRITABLE_BOOK),
            BELL = new ItemStack(Items.BELL), PAPER = new ItemStack(Items.PAPER), TEST = new ItemStack(Items.COMPARATOR), QUILL = new ItemStack(Items.FEATHER),
            DISH = new ItemStack(BuiltInRegistries.ITEM.get(Siliconics.id("dish")));
    static ItemStack icon(Task.When when) { return switch (when) { case Task.Every e -> CLOCK; case Task.Boot b -> SWITCH; case Task.Lit l -> LEVER; case Task.Heard h -> DISH; }; }
    static ItemStack icon(Task.Step step) {
        return switch (step) {
            case Task.Note n -> PAPER;
            case Task.Branch b -> TEST;
            case Task.Do d -> switch (d.command()) {
                case Task.Move m -> HOPPER;
                case Task.Craft c -> TABLE;
                case Task.Keep k -> CHEST;
                case Task.Signal s -> TORCH;
                case Task.Say s -> s.warning() ? BELL : BOOK;
                case Task.Mail m -> QUILL;
                case Task.Send s -> DISH;
            };
        };
    }
    /** The thing a step is about, or nothing if that is no single thing. */
    static ItemStack thing(Task.Step step) {
        Task.What w = what(step);
        if (w == null || w.match() != Task.Match.ID) return ItemStack.EMPTY;
        if (w.fluid()) {
            var fluid = Keys.fluid(ResKey.fluid(w.name()));
            return fluid == null ? ItemStack.EMPTY : java.util.Optional.of(fluid.getBucket()).filter(i -> i != net.minecraft.world.item.Items.AIR).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }
        Item item = Keys.item(ResKey.item(w.name()));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
    static Task.What what(Task.Step step) {
        return switch (step) {
            case Task.Branch b when b.test() instanceof Task.Count c -> c.what();
            case Task.Do d -> switch (d.command()) { case Task.Move m -> m.what(); case Task.Craft m -> m.what(); case Task.Keep m -> m.what(); default -> null; };
            default -> null;
        };
    }
    static boolean exists(Task.What what) { return what.fluid() ? Keys.fluid(ResKey.fluid(what.name())) != null : Keys.item(ResKey.item(what.name())) != null; }

    // ------------------------------------------------------------------ whole sentences
    /** @param next the tick of the next run, or the smallest number if it is not known */
    static Component says(Task.When when, long next) {
        Component time = switch (when) {
            case Task.Every e when e.unit() == Task.Unit.WEEK -> Text.of("tasks.when.week", title(when), e.day(), time(e.hour(), e.minute()));
            case Task.Every e when e.unit().timed() -> Text.of("tasks.when.day", title(when), time(e.hour(), e.minute()));
            case Task.Lit l -> Text.of("tasks.when.lit", l.host());
            case Task.Heard h -> Text.of("tasks.when.heard", h.word());
            default -> title(when);
        };
        return next == Long.MIN_VALUE ? time : Text.of("tasks.when.next", time, clock(next));
    }
    static Component says(Task.Step step) {
        return switch (step) {
            case Task.Note n -> Text.of("tasks.comment");
            case Task.Branch b -> switch (b.test()) {
                case Task.Count c -> Text.of("tasks.do.if." + c.compare().name().toLowerCase(Locale.ROOT), name(c.what()), place(c.in()), amount(c.amount(), c.what().fluid()));
                case Task.HasSignal s -> Text.of(s.on() ? "tasks.do.if.lit" : "tasks.do.if.dark", s.host());
                case Task.Went w -> Text.of(w.well() ? "tasks.do.if.worked" : "tasks.do.if.failed");
            };
            case Task.Do d -> switch (d.command()) {
                case Task.Move m -> Text.of("tasks.do.move", amount(m.amount(), m.what().fluid()), name(m.what()), place(m.from()), place(m.to()));
                case Task.Craft m -> Text.of("tasks.do.craft", amount(m.amount(), m.what().fluid()), name(m.what()));
                case Task.Keep m -> Text.of("tasks.do.keep", amount(m.amount(), m.what().fluid()), name(m.what()), place(m.in()));
                case Task.Signal m -> Text.of(m.on() ? "tasks.do.on" : "tasks.do.off", m.host());
                case Task.Say m -> Text.of(m.warning() ? "tasks.do.warn" : "tasks.do.echo", m.text());
                case Task.Mail m -> Text.of("tasks.do.mail", m.text(), m.to());
                case Task.Send m -> Text.of("tasks.do.send", m.word(), m.to());
            };
        };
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
