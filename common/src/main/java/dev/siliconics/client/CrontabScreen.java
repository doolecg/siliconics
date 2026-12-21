package dev.siliconics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.automation.Crontab;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.CrontabMenu;
import dev.siliconics.core.cron.Edit;
import dev.siliconics.core.cron.Problem;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.cron.Typing;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/**
 * The jobs of a computer. The chosen one is shown as nodes or as a script. Both change the same text, so a job can be started
 * with nodes and finished by hand. Below are the fields of the chosen node, what it does in plain words, and the log.
 */
final class CrontabScreen extends SyncedScreen<CrontabMenu> {
    private static final int WIDTH = 400, HEIGHT = 272, LIST_Y = 24, ROW = 15, LIST_W = 92,
            VIEW_X = 104, VIEW_Y = 24, VIEW_W = 288, VIEW_H = 134, FORM_Y = 162, READ_Y = 208, LOG_Y = 231,
            HOST_ROW = 11, HOST_ROWS = 20;
    /** Ticks without a key before a script is sent, and how long after that the server may still show the old one. */
    private static final int PAUSE = 10, HOLD = 40;
    private static final int UNDO = 50;
    private static final String FIRST = "every 10 seconds do\nend";
    private static final String[] EXAMPLES = {
            "# Stock the workshop\nevery day at 6:30 do\n  move 64 iron_ingot from store to chest1\n  if failed then\n    warn Out of iron\n  end\nend",
            "# Empty the chest\nevery 10 seconds do\n  move all * from chest1 to store\nend",
            "# Coal for the furnace\nevery 5 seconds do\n  if coal in furnace1 < 8 then\n    move 16 coal from store to furnace1\n  else\n    echo Enough coal\n  end\nend",
            "# Lamp by lever\nwhen signal lever1 do\n  signal lamp1 on\nend"};
    /** A new node of each kind. %s becomes a host of the network. */
    private static final String[][] KINDS = {{"move", "move 64 iron_ingot from store to %s"}, {"craft", "craft 16 torch"}, {"keep", "keep 64 torch in %s"},
            {"if", "if iron_ingot in store < 64 then"}, {"signal", "signal %s on"}, {"say", "echo Done"}, {"note", "# Note"}};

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
    private int hostScroll;
    private @Nullable ReadKey saidKey;
    private Component saidLine = Component.empty();

    CrontabScreen(CrontabMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        for (int i = 0; i < jobs.length; i++) jobs[i] = new Draft();
    }

    @Override protected Component heading() { return Text.of("tasks.heading", menu.name, JobWords.clock(menu.clock)); }
    private Draft job() { return jobs[chosen]; }

    // ------------------------------------------------------------------ widgets
    @Override protected void build() {
        tab(0, Text.of("tasks.board"), () -> { flush(); menu.send(CrontabMenu.BOARD); });
        tab(1, Text.of("tasks.nodes"), () -> view(false)).on(() -> !script).tip(() -> List.of(Text.of("tasks.nodes.tip")));
        tab(2, Text.of("tasks.script"), () -> view(true)).on(() -> script).tip(() -> List.of(Text.of("tasks.script.tip")));
        tab(3, Text.of("tasks.example"), this::insert).usable(() -> free() >= 0).tip(() -> List.of(Text.of("tasks.example.tip")));
        tab(4, Text.of("tasks.hosts"), () -> { drawerOpen = !drawerOpen; flush(); rebuildWidgets(); }).on(() -> drawerOpen).tip(() -> List.of(Text.of("tasks.hosts.tip")));
        tab(5, Text.of("tasks.help"), () -> { flush(); GuideClient.open(script ? "first_script" : "tasks"); }).tip(() -> List.of(Text.of("tasks.help.tip")));

        int under = LIST_Y + jobs.length * ROW + 4;
        button(8, under, LIST_W, 15, Text.of("tasks.run"), () -> { flush(); menu.send(CrontabMenu.RUN, buf -> buf.writeVarInt(chosen)); })
                .usable(() -> menu.running && job().task.isPresent() && job().problem.isEmpty()).tip(() -> List.of(Text.of("tasks.run.tip")));
        button(8, under + 17, LIST_W / 2 - 1, 15, Text.of("tasks.undo"), this::undo).usable(() -> !job().before.isEmpty());
        button(8 + LIST_W / 2 + 1, under + 17, LIST_W / 2 - 1, 15, Text.of("tasks.clear"), () -> { change(""); choose(null, false); }).usable(() -> !job().text.isEmpty());

        suggest = null;
        box = null;
        form = null;
        if (script) {
            box = addRenderableWidget(new ScriptBox(font, leftPos + VIEW_X, topPos + VIEW_Y, VIEW_W, VIEW_H, Text.of("tasks.script"), Text.of("tasks.script.hint"), Crontab.LENGTH,
                    text -> { if (!text.equals(job().text)) write(text); }, this::suggest, job().text));
            kinds(this::type);
            return;
        }
        if (job().text.isBlank()) {
            button(VIEW_X + VIEW_W / 2 - 40, VIEW_Y + VIEW_H / 2 - 8, 80, 16, Text.of("tasks.new"), () -> { change(FIRST); choose(List.of(), false); });
            return;
        }
        if (flow == null || at == null) return;
        if (adding) {
            kinds(this::add);
            return;
        }
        Task task = job().task.orElseThrow();
        form = at.isEmpty() ? JobForm.of(task.when(), host()) : JobForm.of(Edit.at(task, at), host());
        fields();
        if (at.isEmpty()) return;
        int place = at.getLast(), last = Edit.beside(task, at).size() - 1;
        button(VIEW_X, FORM_Y + 27, 48, 15, Text.of("tasks.up"), () -> shift(-1)).usable(() -> place > 0);
        button(VIEW_X + 50, FORM_Y + 27, 48, 15, Text.of("tasks.down"), () -> shift(1)).usable(() -> place < last);
        button(VIEW_X + 100, FORM_Y + 27, 48, 15, Text.of("tasks.delete"), this::remove);
    }

    /** A button for each kind of step, which gives its line of the script. */
    private void kinds(Consumer<String> press) {
        for (int i = 0; i < KINDS.length; i++) {
            String[] kind = KINDS[i];
            button(VIEW_X + i * 41, FORM_Y + 9, 40, 15, Text.of("tasks.kind." + kind[0]), () -> press.accept(kind[1])).tip(() -> List.of(Text.of("tasks.kind." + kind[0] + ".tip")));
        }
    }

    private void fields() {
        int x = VIEW_X;
        for (JobForm.Cell c : form.cells) {
            if (!c.options.isEmpty()) {
                button(x, FORM_Y + 9, c.width, 15, Component.empty(), () -> {
                    int step = hasShiftDown() ? -1 : 1;
                    c.value = c.options.get(Math.floorMod(c.options.indexOf(c.value) + step, c.options.size()));
                    // Another unit or condition can have other fields.
                    if (apply()) rebuildWidgets();
                }).label(() -> option(c));
            } else {
                EditBox box = new EditBox(font, leftPos + x, topPos + FORM_Y + 9, c.width, 15, Text.of("tasks.field." + c.label));
                box.setMaxLength(200);
                box.setValue(c.value);
                box.moveCursorToStart(false);
                box.setTextColor(Theme.TEXT);
                box.setResponder(text -> {
                    c.value = text;
                    apply();
                    if (c.hint != JobForm.Hint.NONE) suggest(box, c.hint);
                });
                addRenderableWidget(box);
            }
            x += c.width + 4;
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
        rebuildWidgets();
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
            if (put(Edit.insert(job().task.orElseThrow(), path, Task.step(line.formatted(host()))))) {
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
        Typing.Edited to = Typing.insert(empty ? FIRST : box.text(), empty ? 0 : box.cursor(), line.formatted(host()));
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
        menu.send(CrontabMenu.WRITE, buf -> { buf.writeVarInt(i); buf.writeUtf(d.text, Crontab.LENGTH); });
    }
    private void flush() { for (int i = 0; i < jobs.length; i++) if (jobs[i].waiting > 0) send(i); }

    @Override public void onClose() {
        flush();
        super.onClose();
    }

    @Override protected void containerTick() {
        super.containerTick();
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
            default -> new Typing.Next(Typing.Slot.HOST, List.of(), typed);
        };
        suggest = suggest(next, field.getX(), field.getY() - 1, field.getBottom() + 1, word -> {
            boolean more = !fluid && word.equals("fluid");
            field.setValue(fluid ? "fluid " + word : more ? "fluid " : word);
            if (!more) suggest = null;
        });
    }
    private @Nullable Suggest suggest(Typing.Next next, int x, int top, int bottom, Consumer<String> take) {
        return Suggest.of(next, menu.hosts, take, font, x, top, bottom, width - 2, height - 2);
    }

    // ------------------------------------------------------------------ keys and mouse
    @Override protected boolean typing(GuiEventListener focused) {
        return super.typing(focused) || focused == box && box != null && box.isFocused() && box.visible;
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (suggest != null) {
            if (event.isEscape()) {
                suggest = null;
                return true;
            }
            if (suggest.key(event, box == null)) return true;
            // Any other key either types, which asks anew, or goes somewhere else.
            suggest = null;
        }
        if (event.key() == InputConstants.KEY_DELETE && !script && !(getFocused() instanceof EditBox) && at != null && !at.isEmpty() && !adding) {
            remove();
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    private boolean onView(double x, double y) { return !script && flow != null && x >= leftPos + VIEW_X && x < leftPos + VIEW_X + VIEW_W && y >= topPos + VIEW_Y && y < topPos + VIEW_Y + VIEW_H; }
    private double flowX(double x) { return x - leftPos - VIEW_X - panX; }
    private double flowY(double y) { return y - topPos - VIEW_Y - panY; }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (suggest != null) {
            if (suggest.over(event.x(), event.y())) {
                suggest.click(event.y());
                return true;
            }
            suggest = null;
        }
        for (int i = 0; i < jobs.length; i++) {
            if (!event.isLeftMouse() || !over(8, LIST_Y + i * ROW, LIST_W, ROW)) continue;
            if (i != chosen) { flush(); open(i); }
            return true;
        }
        if (!event.isLeftMouse() || !onView(event.x(), event.y())) {
            boolean done = super.mouseClicked(event.x(), event.y(), event.button());
            if (written && box != null) setFocused(box);
            written = false;
            return done;
        }
        JobFlow.Plus plus = flow.plusAt(flowX(event.x()), flowY(event.y()));
        JobFlow.Box box = flow.boxAt(flowX(event.x()), flowY(event.y()));
        if (plus != null) choose(plus.path(), true);
        else if (box != null) choose(box.path(), false);
        else {
            setFocused(null);
            panning = true;
        }
        return true;
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (!panning) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        pan(dx, dy);
        return true;
    }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        panning = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }
    private boolean onDrawer(double x, double y) {
        return drawerOpen && x >= leftPos + imageWidth - 2 && x < leftPos + imageWidth - 2 + DRAWER
                && y >= topPos + TITLE + 2 && y < topPos + TITLE + 2 + drawerHeight();
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (suggest != null && suggest.over(x, y)) {
            suggest.scroll(scrollY);
            return true;
        }
        if (onDrawer(x, y) && menu.hosts.size() > HOST_ROWS) {
            hostScroll = Math.clamp(hostScroll - (int) Math.signum(scrollY), 0, menu.hosts.size() - HOST_ROWS);
            return true;
        }
        if (!onView(x, y)) return super.mouseScrolled(x, y, scrollX, scrollY);
        if (hasShiftDown()) pan(scrollY * 16, 0);
        else pan(scrollX * 16, scrollY * 16);
        return true;
    }
    private void pan(double dx, double dy) {
        if (flow == null) return;
        panX = Math.clamp(panX + dx, Math.min(0, VIEW_W - flow.width), 0.0);
        panY = Math.clamp(panY + dy, Math.min(0, VIEW_H - flow.height), 0.0);
    }
    /** Moves the page so that a node and what comes after it can be seen. */
    private void show(List<Integer> path) {
        for (JobFlow.Box b : flow.boxes) {
            if (!b.path().equals(path)) continue;
            int left = b.x() - 8, right = b.x() + JobFlow.W + 8, top = b.y() - 12, bottom = b.y() + JobFlow.H + 26;
            pan(Math.max(-left - panX, 0) + Math.min(VIEW_W - right - panX, 0), Math.max(-top - panY, 0) + Math.min(VIEW_H - bottom - panY, 0));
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

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(7, LIST_Y - 1, 9 + LIST_W, LIST_Y + jobs.length * ROW + 1, Theme.SLOT);
        for (int i = 0; i < jobs.length; i++) {
            int y = LIST_Y + i * ROW;
            if (i == chosen) g.fill(8, y, 8 + LIST_W, y + ROW, Theme.EDGE);
            Theme.led(g, level(state(i)), 11, y + 4);
            Theme.text(g, font, Theme.fit(font, label(i), LIST_W - 18), 23, y + 4, i == chosen ? Theme.TEXT : Theme.DIM);
        }

        g.fill(VIEW_X - 1, VIEW_Y - 1, VIEW_X + VIEW_W + 1, VIEW_Y + VIEW_H + 1, Theme.SLOT);
        Draft d = job();
        if (!script && flow != null) {
            g.enableScissor(VIEW_X, VIEW_Y, VIEW_X + VIEW_W, VIEW_Y + VIEW_H);
            g.pose().pushMatrix();
            g.pose().translate((float) Math.round(panX) + VIEW_X, (float) Math.round(panY) + VIEW_Y);
            boolean on = onView(mouseX + leftPos, mouseY + topPos);
            flow.draw(g, font, at, adding, on ? mouseX - VIEW_X - panX : -1, on ? mouseY - VIEW_Y - panY : -1);
            g.pose().popMatrix();
            g.disableScissor();
            bar(g, flow.height, VIEW_H, panY, true);
            bar(g, flow.width, VIEW_W, panX, false);
        } else if (!script && d.problem.isPresent()) g.textWithWordWrap(font, Text.of("tasks.cannot_draw"), VIEW_X + 10, VIEW_Y + 10, VIEW_W - 20, Theme.DIM, false);

        if (form != null) {
            int x = VIEW_X;
            for (JobForm.Cell c : form.cells) {
                Theme.text(g, font, Theme.fit(font, Text.of("tasks.field." + c.label), c.width), x, FORM_Y, Theme.DIM);
                x += c.width + 4;
            }
        } else if (script || adding) Theme.text(g, font, Text.of("tasks.add"), VIEW_X, FORM_Y, Theme.DIM);

        if (box != null) box.wrong = d.problem.map(Problem::line).orElse(0);
        Component said = reading(d);
        boolean wrong = formProblem != null || d.problem.isPresent() || d.unknown.isPresent();
        int y = READ_Y;
        for (var line : font.split(said, WIDTH - 16).stream().limit(2).toList()) {
            g.text(font, line, 8, y, wrong ? Theme.WARN : Theme.TEXT, false);
            y += 10;
        }

        g.fill(7, LOG_Y, WIDTH - 7, HEIGHT - 7, Theme.SLOT);
        for (int i = 0; i < menu.log.size(); i++) {
            Crontab.Entry e = menu.log.get(i);
            Theme.text(g, font, Theme.fit(font, Text.of("tasks.log", JobWords.clock(e.time()), e.job(), e.text()), WIDTH - 24), 11, LOG_Y + 2 + i * 10, e.bad() ? Theme.WARN : Theme.DIM);
        }
        if (menu.log.isEmpty()) Theme.text(g, font, Text.of(menu.running ? "tasks.log.empty" : "tasks.off"), 11, LOG_Y + 2, Theme.DIM);
    }

    /** A thin bar along the edge of the view while the page is larger than it. */
    private static void bar(GuiGraphicsExtractor g, int page, int view, double pan, boolean down) {
        if (page <= view) return;
        int length = Math.max(8, view * view / page), from = (int) Math.round(-pan * (view - length) / (page - view));
        if (down) g.fill(VIEW_X + VIEW_W - 2, VIEW_Y + from, VIEW_X + VIEW_W, VIEW_Y + from + length, Theme.DIM);
        else g.fill(VIEW_X + from, VIEW_Y + VIEW_H - 2, VIEW_X + from + length, VIEW_Y + VIEW_H, Theme.DIM);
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

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (suggest != null) {
            g.pose().pushMatrix();
            g.pose().translate(-leftPos, -topPos);
            suggest.draw(g, font, mouseX + leftPos, mouseY + topPos);
            g.pose().popMatrix();
            return;
        }
        for (int i = 0; i < menu.jobs.size(); i++) {
            if (!over(8, LIST_Y + i * ROW, LIST_W, ROW)) continue;
            List<Component> lines = new ArrayList<>(List.of(label(i), Text.of("tasks.state." + state(i).name().toLowerCase(Locale.ROOT))));
            if (menu.jobs.get(i).next() != Long.MIN_VALUE) lines.add(Text.of("tasks.next", JobWords.clock(menu.jobs.get(i).next())));
            tip(g, lines);
        }
    }

    @Override protected int drawerHeight() { return 20 + HOST_ROW * Math.clamp(menu.hosts.size(), 3, HOST_ROWS); }
    @Override protected void drawDrawer(GuiGraphicsExtractor g) {
        if (menu.hosts.isEmpty()) {
            g.textWithWordWrap(font, Text.of("tasks.hosts.none"), 8, 7, DRAWER - 14, Theme.DIM, false);
            return;
        }
        int all = menu.hosts.size();
        hostScroll = Math.clamp(hostScroll, 0, Math.max(0, all - HOST_ROWS));
        int shown = Math.min(HOST_ROWS, all), textW = DRAWER - (all > HOST_ROWS ? 20 : 14);
        for (int i = 0; i < shown; i++) {
            Theme.text(g, font, Theme.fit(font, Component.literal(menu.hosts.get(hostScroll + i)), textW), 8, 8 + i * HOST_ROW, Theme.TEXT);
        }
        if (all > HOST_ROWS) {
            int y = 8, h = HOST_ROWS * HOST_ROW;
            g.fill(DRAWER - 6, y, DRAWER - 4, y + h, Theme.EDGE);
            g.fill(DRAWER - 6, y + h * hostScroll / all, DRAWER - 4, y + h * (hostScroll + HOST_ROWS) / all, Theme.TEXT);
        }
    }
}
