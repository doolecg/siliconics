package dev.siliconics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.automation.Crontab;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.core.cron.Edit;
import dev.siliconics.core.cron.Problem;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.cron.Typing;
import dev.siliconics.menu.Layout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The jobs of a computer. The chosen one is shown as nodes or as a script. Both change the same text, so a job can be started
 * with nodes and finished by hand. Below are the fields of the chosen node, what it does in plain words, and the log.
 */
final class JobsApp extends App {
    /** The row of a field has its words above it. */
    private static final int WORDS = 9, FORM = WORDS + Layout.BUTTON;
    /** Ticks without a key before a script is sent, and how long after that the server may still show the old one. */
    private static final int PAUSE = 10, HOLD = 40;
    private static final int UNDO = 50;
    private static final String FIRST = "every 10 seconds do\nend";
    private static final String[] EXAMPLES = {
            "# Stock the workshop\nevery day at 6:30 do\n  move 64 iron_ingot from store to chest1\n  if failed then\n    warn Out of iron\n  end\nend",
            "# Empty the chest\nevery 10 seconds do\n  move all * from chest1 to store\nend",
            "# Coal for the furnace\nevery 5 seconds do\n  if coal in furnace1 < 8 then\n    move 16 coal from store to furnace1\n  else\n    echo Enough coal\n  end\nend",
            "# Lamp by lever\nwhen signal lever1 do\n  signal lamp1 on\nend",
            "# Ask for iron\nevery 300 seconds do\n  if iron_ingot in store < 64 then\n    send ironfarm restock\n  end\nend",
            "# Iron was asked for\nwhen message restock do\n  signal lever1 on\nend"};
    /** A new node of each kind. %s becomes a host of the network, or a contact. */
    private static final String[][] KINDS = {{"move", "move 64 iron_ingot from store to %s"}, {"craft", "craft 16 torch"}, {"keep", "keep 64 torch in %s"},
            {"if", "if iron_ingot in store < 64 then"}, {"signal", "signal %s on"}, {"say", "echo Done"}, {"send", "send %s restock"}, {"note", "# Note"}};

    /** One job as it stands on this screen. */
    private static final class Draft {
        String text = "";
        Optional<Task> task = Optional.empty();
        Optional<Problem> problem = Optional.empty();
        Optional<Task.What> unknown = Optional.empty();
        /** Ticks until it is sent, or 0, and ticks in which the server's older text is let pass. */
        int waiting, hold;
        final Deque<String> before = new ArrayDeque<>();
    }

    private record ReadKey(int job, String text, boolean script, @Nullable List<Integer> at, boolean adding, long next, @Nullable Component formProblem) {}

    private final Draft[] jobs = new Draft[Crontab.JOBS];
    /** The OS drive that the drafts belong to, or null without one. */
    private @Nullable UUID disk;
    private int chosen, example;
    private boolean script;
    /** The path of the chosen node, or of the plus a step is added at. */
    private @Nullable List<Integer> at;
    private boolean adding;
    private @Nullable JobFlow flow;
    private @Nullable JobForm form;
    /** What is wrong with the fields, while the script still holds the last step that could be read. */
    private @Nullable Component formProblem;
    private @Nullable ScriptBox box;
    /** Whether the click at hand wrote a step. The keys then go to the script, or Enter would press the button again. */
    private boolean written;
    /** What the word at hand could become, or null while there is nothing to offer. */
    private @Nullable Suggest suggest;
    private double panX, panY;
    private boolean panning;
    /** Whether the list shows the hosts instead of the jobs, and how far either is scrolled. */
    private boolean hosts;
    private int scroll;
    private @Nullable ReadKey saidKey;
    private Component saidLine = Component.empty();

    /** The list at the left, and the view beside it without its frame. */
    private int listW, bodyY, listH, rowH, viewX, viewW, viewH, formY, noteY;

    JobsApp(DesktopScreen os) {
        super(os);
        for (int i = 0; i < jobs.length; i++) jobs[i] = new Draft();
    }

    @Override Component figure() { return JobWords.clock(menu.clock); }
    private Draft job() { return jobs[chosen]; }

    // ------------------------------------------------------------------ widgets
    private void measure() {
        listW = w < 320 ? 84 : 92;
        bodyY = y + Layout.BUTTON + Layout.GAP;
        listH = y + h - 2 * Layout.BUTTON - Layout.SPLIT - Layout.GAP - bodyY;
        rowH = Math.clamp((listH - 4) / jobs.length, Layout.LINE, 14);
        noteY = y + h - Layout.note(2);
        boolean fields = script || form != null || adding;
        formY = noteY - Layout.GAP - FORM;
        viewX = x + listW + Layout.GAP + 1;
        viewW = w - listW - Layout.GAP - 2;
        viewH = (fields ? formY : noteY) - Layout.GAP - bodyY - 2;
    }
    private int viewY() { return bodyY + 1; }
    private int rows() { return Math.min(hosts ? menu.hosts.size() : jobs.length, (listH - 4) / rowH); }

    private int bar;
    /** The next button of the row at the top, as wide as its words. */
    private dev.siliconics.client.ui.UiButton tool(String words, Runnable press) {
        Component label = Text.of("tasks." + words);
        int wide = font.width(label) + 10;
        var made = os.put(bar, y, wide, Layout.BUTTON, label, press);
        bar += wide + Layout.SPLIT;
        return made;
    }

    @Override void build() {
        suggest = null;
        box = null;
        form = null;
        Task task = job().task.orElse(null);
        boolean step = !script && flow != null && at != null && !adding && task != null;
        if (step) form = at.isEmpty() ? JobForm.of(task.when(), host()) : JobForm.of(Edit.at(task, at), host());
        measure();
        bar = x;
        tool("nodes", () -> view(false)).on(() -> !script).tip(() -> List.of(Text.of("tasks.nodes.tip")));
        tool("script", () -> view(true)).on(() -> script).tip(() -> List.of(Text.of("tasks.script.tip")));
        bar += Layout.GAP;
        if (step && !at.isEmpty()) {
            int place = at.getLast(), last = Edit.beside(task, at).size() - 1;
            tool("up", () -> shift(-1)).usable(() -> place > 0);
            tool("down", () -> shift(1)).usable(() -> place < last);
            tool("delete", this::remove).danger();
        } else {
            tool("example", this::insert).usable(() -> free() >= 0).tip(() -> List.of(Text.of("tasks.example.tip")));
            tool("hosts", () -> { hosts = !hosts; scroll = 0; }).on(() -> hosts).tip(() -> List.of(Text.of("tasks.hosts.tip")));
            tool("help", () -> { leave(); GuideClient.open(script ? "first_script" : "tasks"); }).tip(() -> List.of(Text.of("tasks.help.tip")));
        }

        int under = y + h - Layout.BUTTON;
        os.put(x, under - Layout.SPLIT - Layout.BUTTON, listW, Layout.BUTTON, Text.of("tasks.run"), () -> { leave(); menu.send(DesktopMenu.RUN, buf -> { buf.writeUUID(disk); buf.writeVarInt(chosen); }); })
                .usable(() -> disk != null && job().task.isPresent() && job().problem.isEmpty()).tip(() -> List.of(Text.of("tasks.run.tip")));
        os.put(x, under, Layout.partWidth(0, 2, listW), Layout.BUTTON, Text.of("tasks.undo"), this::undo).usable(() -> !job().before.isEmpty());
        os.put(x + Layout.part(1, 2, listW), under, Layout.partWidth(1, 2, listW), Layout.BUTTON, Text.of("tasks.clear"), () -> { change(""); choose(null, false); }).usable(() -> !job().text.isEmpty());

        if (script) {
            box = os.add(new ScriptBox(font, os.left() + viewX, os.top() + viewY(), viewW, viewH, Text.of("tasks.script"), Text.of("tasks.script.hint"), Crontab.LENGTH,
                    text -> { if (!text.equals(job().text)) write(text); }, this::suggest, job().text));
            kinds(this::type);
            return;
        }
        if (job().text.isBlank()) {
            Component words = Text.of("tasks.new");
            int wide = font.width(words) + 20;
            os.put(viewX + (viewW - wide) / 2, viewY() + (viewH - Layout.BUTTON) / 2, wide, Layout.BUTTON, words, () -> { change(FIRST); choose(List.of(), false); });
        } else if (adding && flow != null) kinds(this::add);
        else if (form != null) fields();
    }

    /** A button for each kind of step, which gives its line of the script. */
    private void kinds(Consumer<String> press) {
        // Each as wide as its word, with what is left shared among them, so that the long words are not cut.
        int left = viewX - 1, words = 0;
        for (String[] kind : KINDS) words += font.width(Text.of("tasks.kind." + kind[0]));
        int spare = viewW + 2 - words - Layout.SPLIT * (KINDS.length - 1);
        for (int i = 0; i < KINDS.length; i++) {
            String[] kind = KINDS[i];
            int wide = font.width(Text.of("tasks.kind." + kind[0])) + spare * (i + 1) / KINDS.length - spare * i / KINDS.length;
            os.put(left, formY + WORDS, wide, Layout.BUTTON, Text.of("tasks.kind." + kind[0]), () -> press.accept(kind[1])).tip(() -> List.of(Text.of("tasks.kind." + kind[0] + ".tip")));
            left += wide + Layout.SPLIT;
        }
    }

    /** How wide each field of the form is here: narrower than it asks if there is no room for all. */
    private int[] widths() {
        int gaps = Layout.SPLIT * (form.cells.size() - 1), wanted = form.cells.stream().mapToInt(c -> c.width).sum(), room = viewW + 2 - gaps;
        return form.cells.stream().mapToInt(c -> wanted <= room ? c.width : c.width * room / wanted).toArray();
    }
    private void fields() {
        int left = viewX - 1;
        int[] widths = widths();
        for (int i = 0; i < widths.length; i++) {
            JobForm.Cell c = form.cells.get(i);
            if (!c.options.isEmpty()) {
                os.put(left, formY + WORDS, widths[i], Layout.BUTTON, Component.empty(), () -> {
                    int step = Minecraft.getInstance().hasShiftDown() ? -1 : 1;
                    c.value = c.options.get(Math.floorMod(c.options.indexOf(c.value) + step, c.options.size()));
                    // Another unit or condition can have other fields.
                    if (apply()) os.rebuild();
                }).label(() -> option(c));
            } else {
                TextField field = os.type(left, formY + WORDS, widths[i], Text.of("tasks.field." + c.label));
                field.setMaxLength(200);
                field.setValue(c.value);
                field.moveCursorToStart(false);
                field.setResponder(text -> {
                    c.value = text;
                    apply();
                    if (c.hint != JobForm.Hint.NONE) suggest(field, c.hint);
                });
            }
            left += widths[i] + Layout.SPLIT;
        }
    }
    /** Signs and numbers stand for themselves. */
    private static Component option(JobForm.Cell c) {
        return switch (c.label) {
            case "compare" -> Component.literal(c.value);
            case "day" -> Component.literal(c.value);
            default -> Text.of("tasks.option." + c.value);
        };
    }

    // ------------------------------------------------------------------ changing a job
    private void view(boolean asScript) {
        script = asScript;
        choose(null, false);
    }
    private void choose(@Nullable List<Integer> path, boolean add) {
        at = path;
        adding = add;
        formProblem = null;
        os.rebuild();
    }
    private void open(int job) {
        chosen = job;
        panX = panY = 0;
        read();
        choose(null, false);
    }

    /** Takes over text that was typed or put together. */
    private void write(String text) {
        Draft d = job();
        d.text = text;
        d.waiting = PAUSE;
        read();
    }
    /** Like {@link #write}, but can be undone, since there is no cursor to go back with. */
    private void change(String text) {
        Draft d = job();
        if (text.equals(d.text)) return;
        d.before.push(d.text);
        if (d.before.size() > UNDO) d.before.removeLast();
        write(text);
    }
    private void undo() {
        write(job().before.pop());
        choose(null, false);
    }

    private void read() {
        check(job());
        flow = job().problem.isEmpty() ? job().task.map(JobFlow::new).orElse(null) : null;
        pan(0, 0);
    }
    private static void check(Draft d) {
        d.task = Optional.empty();
        d.problem = Optional.empty();
        d.unknown = Optional.empty();
        try {
            d.task = Task.parse(d.text);
            d.unknown = d.task.flatMap(t -> unknown(t.steps()));
        } catch (Problem p) {
            d.problem = Optional.of(p);
        }
    }
    /** The first thing in these steps that the game does not have. It may come back with its mod, so the script stays as it is. */
    private static Optional<Task.What> unknown(List<Task.Step> steps) {
        for (Task.Step s : steps) {
            Task.What w = JobWords.what(s);
            if (w != null && w.match() == Task.Match.ID && !JobWords.exists(w)) return Optional.of(w);
            if (!(s instanceof Task.Branch b)) continue;
            Optional<Task.What> inside = unknown(b.yes()).or(() -> unknown(b.no()));
            if (inside.isPresent()) return inside;
        }
        return Optional.empty();
    }

    /** Puts a changed job in the place of the old one, unless the computer could not read it back. */
    private boolean put(Task task) {
        String text = task.script();
        try {
            Task.parse(text);
            if (text.length() > Crontab.LENGTH) throw new Problem("long", Integer.toString(Crontab.LENGTH));
        } catch (Problem p) {
            formProblem = problem(p);
            return false;
        }
        formProblem = null;
        change(text);
        return true;
    }
    /** Reads the fields. While they make no sense the script keeps what it has. */
    private boolean apply() {
        String line = form.line();
        if (line == null) {
            formProblem = Text.of("tasks.problem.blank");
            return false;
        }
        Task task = job().task.orElseThrow();
        try {
            return put(at.isEmpty() ? Edit.when(task, Task.trigger(line)) : Edit.replace(task, at, Task.step(line)));
        } catch (Problem p) {
            formProblem = problem(p);
            return false;
        }
    }
    private void add(String line) {
        List<Integer> path = at;
        try {
            if (put(Edit.insert(job().task.orElseThrow(), path, Task.step(filled(line))))) {
                choose(path, false);
                show(path);
            }
        } catch (Problem p) {
            formProblem = problem(p);
        }
    }
    /** Writes a step below the cursor of the script. */
    private void type(String line) {
        boolean empty = job().text.isBlank();
        Typing.Edited to = Typing.insert(empty ? FIRST : box.text(), empty ? 0 : box.cursor(), filled(line));
        if (to.text().length() > Crontab.LENGTH) return;
        change(to.text());
        box.set(to);
        written = true;
    }
    private void shift(int by) {
        if (!put(Edit.move(job().task.orElseThrow(), at, by))) return;
        List<Integer> path = new ArrayList<>(at);
        path.set(path.size() - 1, path.getLast() + by);
        choose(List.copyOf(path), false);
        show(at);
    }
    private void remove() { if (put(Edit.remove(job().task.orElseThrow(), at))) choose(null, false); }

    /** The first host of the network, to write in new steps. */
    private String host() { return menu.hosts.isEmpty() ? "chest1" : menu.hosts.getFirst(); }

    private String filled(String line) { return line.formatted(!line.startsWith("send") ? host() : menu.contacts.isEmpty() ? "base2" : menu.contacts.keySet().iterator().next()); }

    private int free() {
        for (int i = 0; i < jobs.length; i++) if (jobs[(chosen + i) % jobs.length].text.isBlank()) return (chosen + i) % jobs.length;
        return -1;
    }
    /** Writes the next of the examples as the first empty job. */
    private void insert() {
        open(free());
        change(EXAMPLES[example++ % EXAMPLES.length]);
        choose(null, false);
    }

    // ------------------------------------------------------------------ to and from the computer
    private void send(int i) {
        Draft d = jobs[i];
        d.waiting = 0;
        d.hold = HOLD;
        if (disk != null) menu.send(DesktopMenu.WRITE, buf -> { buf.writeUUID(disk); buf.writeVarInt(i); buf.writeUtf(d.text, Crontab.LENGTH); });
    }
    /** Sends what was not sent yet. */
    @Override void leave() { for (int i = 0; i < jobs.length; i++) if (jobs[i].waiting > 0) send(i); }

    @Override void tick() {
        if (!Objects.equals(disk, menu.disk)) {
            // What was being written belongs to the drive that is gone.
            for (Draft d : jobs) d.waiting = d.hold = 0;
            disk = menu.disk;
        }
        for (int i = 0; i < jobs.length && i < menu.jobs.size(); i++) {
            Draft d = jobs[i];
            String theirs = menu.jobs.get(i).text();
            if (d.waiting > 0) {
                if (--d.waiting == 0) send(i);
            } else if (theirs.equals(d.text)) d.hold = 0;
            else if (d.hold > 0) d.hold--;
            else {
                // Another player changed it, or this one may not.
                d.text = theirs;
                d.before.clear();
                if (i == chosen) {
                    read();
                    choose(null, false);
                } else check(d);
            }
        }
    }

    // ------------------------------------------------------------------ the rest of a word
    /** Looks what the word at the cursor of the script could become. */
    private void suggest() {
        Typing.Next next = Typing.next(box.text(), box.cursor());
        int x = box.cursorX(next.typed().length()), y = box.cursorY();
        // In the middle of a word it would be in the way.
        boolean inside = box.cursor() < box.text().length() && !Character.isWhitespace(box.text().charAt(box.cursor()));
        suggest = inside ? null : suggest(next, x, y - 2, y + 10, word -> { suggest = null; box.finish(next.typed(), word); });
    }
    private void suggest(EditBox field, JobForm.Hint hint) {
        String typed = field.getValue().toLowerCase(Locale.ROOT);
        boolean fluid = typed.startsWith("fluid ");
        Typing.Next next = switch (hint) {
            case THING -> fluid ? new Typing.Next(Typing.Slot.FLUID, List.of(), typed.substring(6)) : new Typing.Next(Typing.Slot.ITEM, List.of("fluid"), typed);
            case PLACE -> new Typing.Next(Typing.Slot.PLACE, List.of(), typed);
            case CONTACT -> new Typing.Next(Typing.Slot.CONTACT, List.of(), typed);
            default -> new Typing.Next(Typing.Slot.HOST, List.of(), typed);
        };
        suggest = suggest(next, field.getX(), field.getY() - 1, field.getBottom() + 1, word -> {
            boolean more = !fluid && word.equals("fluid");
            field.setValue(fluid ? "fluid " + word : more ? "fluid " : word);
            if (!more) suggest = null;
        });
    }
    private @Nullable Suggest suggest(Typing.Next next, int x, int top, int bottom, Consumer<String> take) {
        return Suggest.of(next, menu.hosts, menu.contacts, menu.near, take, font, x, top, bottom, os.width - 2, os.height - 2);
    }

    // ------------------------------------------------------------------ keys and mouse
    @Override boolean key(KeyEvent event) {
        if (suggest != null) {
            if (event.isEscape()) {
                suggest = null;
                return true;
            }
            if (suggest.key(event, box == null)) return true;
            // Any other key either types, which asks anew, or goes somewhere else.
            suggest = null;
        }
        if (event.key() != InputConstants.KEY_DELETE || script || os.getFocused() instanceof EditBox || at == null || at.isEmpty() || adding) return false;
        remove();
        return true;
    }

    private boolean onView(double mx, double my) { return !script && flow != null && mx >= os.left() + viewX && mx < os.left() + viewX + viewW && my >= os.top() + viewY() && my < os.top() + viewY() + viewH; }
    private double flowX(double mx) { return mx - os.left() - viewX - panX; }
    private double flowY(double my) { return my - os.top() - viewY() - panY; }

    @Override boolean clicked(MouseButtonEvent event) {
        if (suggest != null) {
            if (suggest.over(event.x(), event.y())) {
                suggest.click(event.y());
                return true;
            }
            suggest = null;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (int i = 0; i < rows() && !hosts; i++) {
            if (!os.at(x + 2, bodyY + 2 + i * rowH, listW - 4, rowH)) continue;
            if (i + scroll != chosen) { leave(); open(i + scroll); }
            return true;
        }
        if (!onView(event.x(), event.y())) return false;
        JobFlow.Plus plus = flow.plusAt(flowX(event.x()), flowY(event.y()));
        JobFlow.Box node = flow.boxAt(flowX(event.x()), flowY(event.y()));
        if (plus != null) choose(plus.path(), true);
        else if (node != null) {
            choose(node.path(), false);
            // Its fields take room from the view, so the node could be hidden now.
            show(node.path());
        } else {
            os.setFocused(null);
            panning = true;
        }
        return true;
    }
    @Override void clickedElsewhere() {
        if (written && box != null) os.setFocused(box);
        written = false;
    }
    @Override boolean dragged(double dx, double dy) {
        if (panning) pan(dx, dy);
        return panning;
    }
    @Override void released() { panning = false; }
    @Override boolean scrolled(double mx, double my, double scrollX, double scrollY) {
        if (suggest != null && suggest.over(mx, my)) {
            suggest.scroll(scrollY);
            return true;
        }
        if (os.at(x, bodyY, listW, listH)) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, (hosts ? menu.hosts.size() : jobs.length) - rows()));
            return true;
        }
        if (!onView(mx, my)) return false;
        if (Minecraft.getInstance().hasShiftDown()) pan(scrollY * 16, 0);
        else pan(scrollX * 16, scrollY * 16);
        return true;
    }
    private void pan(double dx, double dy) {
        if (flow == null) return;
        panX = Math.clamp(panX + dx, Math.min(0, viewW - flow.width), 0.0);
        panY = Math.clamp(panY + dy, Math.min(0, viewH - flow.height), 0.0);
    }
    /** Moves the page so that a node and what comes after it can be seen. */
    private void show(List<Integer> path) {
        for (JobFlow.Box b : flow.boxes) {
            if (!b.path().equals(path)) continue;
            int left = b.x() - 8, right = b.x() + JobFlow.W + 8, top = b.y() - 12, bottom = b.y() + JobFlow.H + 26;
            pan(Math.max(-left - panX, 0) + Math.min(viewW - right - panX, 0), Math.max(-top - panY, 0) + Math.min(viewH - bottom - panY, 0));
        }
    }

    // ------------------------------------------------------------------ drawing
    private static Theme.Level level(Crontab.State state) {
        return switch (state) {
            case EMPTY, READY -> Theme.Level.OFF;
            case RUNNING -> Theme.Level.LINK;
            case DONE -> Theme.Level.OK;
            case FAILED -> Theme.Level.WARN;
            case BROKEN -> Theme.Level.BAD;
        };
    }
    private Crontab.State state(int i) { return jobs[i].problem.isPresent() ? Crontab.State.BROKEN : i < menu.jobs.size() ? menu.jobs.get(i).state() : Crontab.State.EMPTY; }

    /** A job is called what the note at its top says, or else by when it runs. */
    private Component label(int i) {
        Draft d = jobs[i];
        if (d.text.isBlank()) return Text.of("tasks.job.empty");
        if (d.task.isEmpty()) return Text.of("tasks.job", i + 1);
        Task t = d.task.get();
        return !t.steps().isEmpty() && t.steps().getFirst() instanceof Task.Note n && !n.text().isEmpty() ? Component.literal(n.text()) : JobWords.title(t.when());
    }

    private static Component problem(Problem p) {
        Component what = Text.of("tasks.problem." + p.key(), p.word());
        return p.line() == 0 ? what : Text.of("tasks.problem.line", p.line(), what);
    }

    @Override void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        list(g);
        Theme.draw(g, "inset", viewX - 1, bodyY, viewW + 2, viewH + 2);
        Draft d = job();
        if (!script && flow != null) {
            g.enableScissor(viewX, viewY(), viewX + viewW, viewY() + viewH);
            g.pose().pushMatrix();
            g.pose().translate((float) Math.round(panX) + viewX, (float) Math.round(panY) + viewY());
            boolean on = onView(mouseX + os.left(), mouseY + os.top());
            flow.draw(g, font, at, adding, on ? mouseX - viewX - panX : -1, on ? mouseY - viewY() - panY : -1);
            g.pose().popMatrix();
            g.disableScissor();
            bar(g, flow.height, viewH, panY, true);
            bar(g, flow.width, viewW, panX, false);
        } else if (!script && d.problem.isPresent()) os.lines(g, viewX + Layout.PAD, viewY() + Layout.PAD, viewW - 2 * Layout.PAD, 3, Text.of("tasks.cannot_draw"), Theme.DIM);

        if (form != null) {
            int left = viewX - 1;
            int[] widths = widths();
            for (int i = 0; i < widths.length; i++) {
                Theme.text(g, font, Theme.fit(font, Text.of("tasks.field." + form.cells.get(i).label), widths[i]), left + 1, formY, Theme.DIM);
                left += widths[i] + Layout.SPLIT;
            }
        } else if (script || adding) Theme.text(g, font, Text.of("tasks.add"), viewX, formY, Theme.DIM);

        if (box != null) box.wrong = d.problem.map(Problem::line).orElse(0);
        said(g, d);
    }

    /** The jobs, or the hosts they can name. */
    private void list(GuiGraphicsExtractor g) {
        Theme.draw(g, "inset", x, bodyY, listW, listH);
        int all = hosts ? menu.hosts.size() : jobs.length;
        scroll = Math.clamp(scroll, 0, Math.max(0, all - rows()));
        if (hosts && all == 0) os.lines(g, x + Layout.PAD, bodyY + Layout.PAD, listW - 2 * Layout.PAD, (listH - 2 * Layout.PAD) / Layout.LINE, Text.of("tasks.hosts.none"), Theme.DIM);
        for (int i = 0; i < rows(); i++) {
            int top = bodyY + 2 + i * rowH, job = i + scroll, words = top + (rowH - 8) / 2;
            if (hosts) {
                Theme.text(g, font, Theme.fit(font, Component.literal(menu.hosts.get(job)), listW - 2 * Layout.PAD), x + Layout.PAD, words, Theme.TEXT);
                continue;
            }
            boolean on = job == chosen;
            if (on) {
                g.fill(x + 2, top, x + listW - 2, top + rowH, Theme.PLATE);
                g.fill(x + 2, top, x + 4, top + rowH, Theme.WARN);
            }
            Theme.led(g, level(state(job)), x + 6, top + (rowH - 6) / 2);
            Theme.text(g, font, Theme.fit(font, label(job), listW - 19), x + 15, words, on ? Theme.TEXT : Theme.DIM);
        }
        bar(g, x + listW - 2, bodyY + 1, listH - 2, all, rows(), scroll);
    }
    private static void bar(GuiGraphicsExtractor g, int right, int top, int high, int all, int seen, int from) {
        if (all <= seen) return;
        int length = Math.max(6, high * seen / all), at = top + (high - length) * from / (all - seen);
        g.fill(right - 1, at, right + 1, at + length, Theme.DIM);
    }

    /** What the job does, or what is wrong with it, over the last line of the log. A long complaint takes both lines. */
    private void said(GuiGraphicsExtractor g, Draft d) {
        int left = viewX - 1, wide = viewW + 2, room = wide - 2 * Layout.PAD;
        Theme.draw(g, "inset", left, noteY, wide, Layout.note(2));
        Component said = reading(d);
        boolean wrong = formProblem != null || d.problem.isPresent() || d.unknown.isPresent();
        os.lines(g, left + Layout.PAD, noteY + Layout.PAD, room, wrong ? 2 : 1, said, wrong ? Theme.WARN : Theme.TEXT);
        if (wrong && font.width(said) > room) return;
        int low = noteY + Layout.PAD + Layout.LINE;
        if (menu.log.isEmpty()) {
            Theme.text(g, font, Text.of("tasks.log.empty"), left + Layout.PAD, low, Theme.MUTED);
            return;
        }
        Crontab.Entry last = menu.log.getLast();
        Theme.text(g, font, Theme.fit(font, line(last), room), left + Layout.PAD, low, last.bad() ? Theme.WARN : Theme.DIM);
        if (os.at(left, low - 1, wide, Layout.LINE)) os.say(g, menu.log.stream().map(JobsApp::line).toList());
    }
    private static Component line(Crontab.Entry e) { return Text.of("tasks.log", JobWords.clock(e.time()), e.job(), e.text()); }

    /** A thin bar along the edge of the view while the page is larger than it. */
    private void bar(GuiGraphicsExtractor g, int page, int view, double pan, boolean down) {
        if (page <= view) return;
        int length = Math.max(8, view * view / page), from = (int) Math.round(-pan * (view - length) / (page - view));
        if (down) g.fill(viewX + viewW - 2, viewY() + from, viewX + viewW, viewY() + from + length, Theme.DIM);
        else g.fill(viewX + from, viewY() + viewH - 2, viewX + from + length, viewY() + viewH, Theme.DIM);
    }

    private Component reading(Draft d) {
        long next = d.waiting == 0 && d.hold == 0 && chosen < menu.jobs.size() ? menu.jobs.get(chosen).next() : Long.MIN_VALUE;
        ReadKey key = new ReadKey(chosen, d.text, script, at, adding, next, formProblem);
        if (!key.equals(saidKey)) {
            saidKey = key;
            saidLine = describe(d, next);
        }
        return saidLine;
    }

    private Component describe(Draft d, long next) {
        if (formProblem != null) return formProblem;
        if (d.problem.isPresent()) return problem(d.problem.get());
        if (d.text.isBlank()) return Text.of("tasks.empty");
        if (d.task.isEmpty()) return Text.of("tasks.comment");
        if (d.unknown.isPresent()) return Text.of("tasks.problem.unknown", d.unknown.get().name());
        Task task = d.task.get();
        if (script || at == null || adding) return JobWords.says(task, next);
        return at.isEmpty() ? JobWords.says(task.when(), next) : JobWords.says(Edit.at(task, at));
    }

    @Override void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (suggest != null) {
            g.pose().pushMatrix();
            g.pose().translate(-os.left(), -os.top());
            suggest.draw(g, font, mouseX + os.left(), mouseY + os.top());
            g.pose().popMatrix();
            return;
        }
        for (int i = 0; i < rows() && !hosts; i++) {
            int job = i + scroll;
            if (job >= menu.jobs.size() || !os.at(x + 2, bodyY + 2 + i * rowH, listW - 4, rowH)) continue;
            List<Component> lines = new ArrayList<>(List.of(label(job), Text.of("tasks.state." + state(job).name().toLowerCase(Locale.ROOT))));
            if (menu.jobs.get(job).next() != Long.MIN_VALUE) lines.add(Text.of("tasks.next", JobWords.clock(menu.jobs.get(job).next())));
            os.say(g, lines);
        }
    }
}
