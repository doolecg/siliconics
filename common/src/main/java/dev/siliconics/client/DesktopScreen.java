package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.comms.Comms;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.computer.PcMenu;
import dev.siliconics.mc.AbstractWidget;
import dev.siliconics.mc.Clients;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiEventListener;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import org.jspecify.annotations.Nullable;

/** The screen of a computer that runs from an OS drive: a wide monitor with the programs of SiliconOS on it. */
final class DesktopScreen extends PcScreen<DesktopMenu> {
    /** What the picture needs for the programs in a small window, and what it makes do with where there is no room for that. */
    private static final int WIDTH = 350, HEIGHT = 183, NARROWEST = 304, LOWEST = 171;
    /** What the frame adds at the sides, and at the top and foot together, and how far the switches of the case reach out. */
    private static final int SIDES = 2 * (Layout.MARGIN + 1), ENDS = Layout.TOP + Layout.MARGIN + 2, CASE = 30;
    /** The bars at the top and foot of the picture, the title bar of a program and how far its inside is from its edge. */
    private static final int STATUS_BAR = 14, TASK_BAR = 16, PROGRAM_BAR = 14, PROGRAM_EDGE = 2 + Layout.GAP;
    private static final int X = Layout.MARGIN + 1, Y = Layout.TOP + 1;
    private static final int BAR = 0xFF1E242B, BAR_EDGE = 0xFF0E1216, BAR_RIM = 0xFF393E45, DARK = 0xFF0E1216;
    /** A program on the desktop, with room for its picture and its name. */
    private static final int CELL_W = 58, CELL_H = 42, COLUMNS = 2;
    private static final List<DesktopMenu.App> PROGRAMS = List.of(DesktopMenu.App.JOBS, DesktopMenu.App.COMMS, DesktopMenu.App.STORAGE, DesktopMenu.App.SETTINGS);

    private enum State { BLANK, OFF, NO_DRIVE, ON }

    private final InventoryPlayer inventory;
    private final int wide, high;
    private State state = State.BLANK;
    private DesktopMenu.App open = DesktopMenu.App.HOME;
    private @Nullable App app;
    /** Whether the server has sent what is in the open program, so that it was laid out. */
    private boolean shown;

    DesktopScreen(DesktopMenu menu, InventoryPlayer inventory, Component title) { this(menu, inventory, title, wide(Clients.getWindow(Minecraft.getMinecraft()).getGuiScaledWidth()), high(Clients.getWindow(Minecraft.getMinecraft()).getGuiScaledHeight())); }
    private DesktopScreen(DesktopMenu menu, InventoryPlayer inventory, Component title, int wide, int high) {
        super(menu, inventory, title, wide + SIDES, high + ENDS, true);
        this.inventory = inventory;
        this.wide = wide;
        this.high = high;
    }
    private static int wide(int width) { return Math.max(Layout.share(width) - SIDES, Math.clamp(width - SIDES - 2 * CASE, NARROWEST, WIDTH)); }
    private static int high(int height) { return Math.max(Layout.share(height) - ENDS, Math.clamp(height - ENDS - 4, LOWEST, HEIGHT)); }

    // ------------------------------------------------------------------ for the programs
    UiButton put(int x, int y, int w, int h, Component label, Runnable press) { return button(x, y, w, h, label, press); }
    TextField type(int x, int y, int w, Component label) { return field(x, y, w, label); }
    <W extends AbstractWidget> W add(W widget) { return addRenderableWidget(widget); }
    void rebuild() { rebuildWidgets(); }
    void show(DesktopMenu.App next) { open(next); }
    void focus(GuiEventListener on) { setFocused(on); }
    int left() { return guiLeft; }
    int top() { return guiTop; }
    boolean at(int x, int y, int w, int h) { return over(x, y, w, h); }
    void say(GuiGraphicsExtractor g, List<Component> lines) { tip(g, lines); }
    void lines(GuiGraphicsExtractor g, int x, int y, int w, int lines, Component words, int colour) { words(g, x, y, w, lines, words, colour); }
    void order(int x, int steps, int y) {
        priorities(x, steps, y, () -> menu.priority, () -> menu.take, to -> menu.send(PcMenu.PRIORITY, buf -> buf.writeInt((int) to)), to -> menu.send(PcMenu.TAKE, buf -> buf.writeInt((int) to)), () -> true);
    }

    // ------------------------------------------------------------------ opening and closing
    private void open(DesktopMenu.App next) {
        if (app != null) app.leave();
        open = next;
        shown = false;
        app = switch (next) {
            case HOME -> null;
            case JOBS -> new JobsApp(this);
            case COMMS -> new CommsApp(this);
            case STORAGE -> new StorageApp(this);
            case SETTINGS -> new SettingsApp(this);
        };
        menu.send(DesktopMenu.OPEN, buf -> buf.writeEnum(next));
        rebuildWidgets();
    }
    private static Component name(DesktopMenu.App a) { return Text.of("os.app." + a.name().toLowerCase(java.util.Locale.ROOT)); }

    @Override protected void build() {
        if (wide(width) != wide || high(height) != high) {
            // The game's window has another size now, and the size of a screen cannot change.
            if (app != null) app.leave();
            minecraft.addScheduledTask(() -> {
                if (minecraft.currentScreen != this) return;
                DesktopScreen next = new DesktopScreen(menu, inventory, title, wide(width), high(height));
                Clients.setScreen(minecraft, next);
                next.open(open);
            });
            return;
        }
        super.build();
        if (state == State.NO_DRIVE) {
            Component words = Text.of("os.to_hardware");
            int w = Fonts.width(font, words) + 12;
            button(X + (wide - w) / 2, Y + high / 2 + Layout.LINE + Layout.GAP, w, Layout.BUTTON, words, () -> menu.send(PcMenu.TURN));
        }
        if (state != State.ON) return;
        button(X + Layout.GAP, Y + high - TASK_BAR + 3, 27, 11, Component.literal("OS"), () -> open(DesktopMenu.App.HOME)).start().tip(() -> List.of(Text.of("os.home")));
        if (app == null) {
            List<DesktopMenu.App> all = PROGRAMS.stream().filter(a -> a != DesktopMenu.App.COMMS || Comms.MODE.get() != Comms.Mode.OFF).toList();
            for (int i = 0; i < all.size(); i++) {
                DesktopMenu.App a = all.get(i);
                button(X + 6 + i % COLUMNS * CELL_W, Y + STATUS_BAR + 8 + i / COLUMNS * (CELL_H + 8), CELL_W, CELL_H, name(a), () -> open(a))
                        .program(() -> "app_" + a.name().toLowerCase(java.util.Locale.ROOT)).label(() -> a == DesktopMenu.App.COMMS && menu.unread > 0 ? Text.of("os.app.comms.new", menu.unread) : name(a)).tip(() -> List.of(Text.of("os.app." + a.name().toLowerCase(java.util.Locale.ROOT) + ".tip")));
            }
            return;
        }
        app.x = X + Layout.GAP + PROGRAM_EDGE;
        app.y = Y + STATUS_BAR + Layout.GAP + PROGRAM_BAR + Layout.GAP;
        app.w = wide - 2 * (Layout.GAP + PROGRAM_EDGE);
        app.h = high - STATUS_BAR - TASK_BAR - 2 * Layout.GAP - PROGRAM_BAR - Layout.GAP - PROGRAM_EDGE;
        button(X + wide - Layout.GAP - 3 - 9, Y + STATUS_BAR + Layout.GAP + 3, 9, 9, Text.of("os.close"), () -> open(DesktopMenu.App.HOME)).cross();
        if (menu.app == open) app.build();
    }

    @Override protected void leaving() { if (app != null) app.leave(); }
    @Override public void onClose() {
        leaving();
        super.onClose();
    }

    @Override protected void containerTick() {
        super.containerTick();
        State now = !menu.ready ? State.BLANK : !menu.running ? State.OFF : menu.disk == null ? State.NO_DRIVE : State.ON;
        boolean show = menu.app == open;
        if (now != state) {
            state = now;
            if (now != State.ON && open != DesktopMenu.App.HOME) open(DesktopMenu.App.HOME);
            else rebuildWidgets();
        } else if (show != shown) rebuildWidgets();
        shown = show;
        if (app != null && show) app.tick();
    }
    private boolean active() { return app != null && state == State.ON && shown && menu.app == open; }

    // ------------------------------------------------------------------ keys and mouse
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) { KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers); return active() && app.key(event) || super.keyPressed(event.key(), event.scancode(), event.modifiers()); }
    @Override protected boolean typing(GuiEventListener focused) { return super.typing(focused) || focused instanceof ScriptBox box && box.isFocused() && box.visible; }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (active() && app.clicked(event)) return true;
        boolean done = super.mouseClicked(event.x(), event.y(), event.button());
        if (active()) app.clickedElsewhere();
        return done;
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) { return active() && app.dragged(dx, dy) || super.mouseDragged(mouseX, mouseY, button, dx, dy); }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (app != null) app.released();
        return super.mouseReleased(event.x(), event.y(), event.button());
    }
    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) { return active() && app.scrolled(x, y, scrollX, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY); }

    // ------------------------------------------------------------------ drawing
    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.draw(g, mouseX, mouseY);
        Theme.draw(g, "inset", X - 1, Y - 1, wide + 2, high + 2);
        if (state != State.ON) {
            g.fill(X, Y, X + wide, Y + high, DARK);
            if (state == State.OFF) {
                Component why = wrong();
                middle(g, Text.of("os.off"), 0, Theme.DIM);
                middle(g, why != null ? why : Text.of("os.off.press"), 1, why != null ? Theme.WARN : Theme.MUTED);
            } else if (state == State.NO_DRIVE) {
                middle(g, Text.of("os.no_drive"), 0, Theme.TEXT);
                middle(g, Text.of("os.no_drive.fit"), 1, Theme.DIM);
            }
            return;
        }
        Theme.wallpaper(g, X, Y, wide, high);
        g.fill(X, Y, X + wide, Y + STATUS_BAR - 1, BAR);
        g.fill(X, Y + STATUS_BAR - 1, X + wide, Y + STATUS_BAR, BAR_EDGE);
        Theme.led(g, Theme.Level.OK, X + Layout.GAP, Y + 4);
        Theme.text(g, font, Text.of("os.name"), X + Layout.GAP + 10, Y + 3, Theme.TEXT);
        Component heat = Text.of("computer.celsius", Text.number(menu.celsius)), power = Text.of("os.watts", Text.number(menu.watts));
        Theme.textRight(g, font, heat, X + wide - Layout.GAP, Y + 3, Theme.colour(heat()));
        Theme.textRight(g, font, power, X + wide - Layout.GAP - 34, Y + 3, Theme.LINK);
        int foot = Y + high - TASK_BAR;
        g.fill(X, foot, X + wide, foot + 1, BAR_RIM);
        g.fill(X, foot + 1, X + wide, Y + high, BAR);
        if (app == null) return;
        Component name = name(open);
        int pill = X + Layout.GAP + 27 + Layout.GAP, pillW = Fonts.width(font, name) + 10;
        g.fill(pill, foot + 3, pill + pillW, foot + 14, Theme.SLOT);
        g.fill(pill + 1, foot + 4, pill + pillW - 1, foot + 13, Theme.HEADER);
        g.fill(pill + 1, foot + 12, pill + pillW - 1, foot + 13, Theme.WARN);
        Theme.text(g, font, name, pill + 5, foot + 4, Theme.GOLD);
        int left = X + Layout.GAP, top = Y + STATUS_BAR + Layout.GAP, w = wide - 2 * Layout.GAP;
        Theme.draw(g, "app", left, top, w, high - STATUS_BAR - TASK_BAR - 2 * Layout.GAP);
        Theme.text(g, font, name, left + PROGRAM_EDGE, top + 4, Theme.TEXT);
        if (!active()) return;
        Theme.textRight(g, font, app.figure(), left + w - 3 - 9 - Layout.GAP, top + 4, Theme.DIM);
        app.draw(g, mouseX, mouseY);
    }
    private void middle(GuiGraphicsExtractor g, Component words, int line, int colour) {
        Theme.text(g, font, words, X + (wide - Fonts.width(font, words)) / 2, Y + high / 2 + (line - 1) * (Layout.LINE + 1), colour);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.drawOver(g, mouseX, mouseY);
        if (active()) app.drawOver(g, mouseX, mouseY);
    }
}
