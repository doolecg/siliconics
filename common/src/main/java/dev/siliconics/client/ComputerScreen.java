package dev.siliconics.client;

import static dev.siliconics.computer.ComputerMenu.*;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.ComputerMenu;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The inside of the case. The motherboard is the screen: each part goes in its own place on it. */
final class ComputerScreen extends PcScreen<ComputerMenu> {
    private static final int SILK = 0xFF9FD0B5, LINE = 0xFF7FB297, BARE = 0xFF2A5742, DATA = 0xFFDCB754, SUPPLY = 0xFFDA7420, BRIGHT = 0xFFF29E38, PULSE = 0xFFFFF4C8;
    /** How long a pulse is on a trace, how far apart two are, in pixels. */
    private static final int DASH = 4, GAP = 26;

    /** A copper line between the sockets of two parts, through the corners given. Its runs are level, upright or diagonal. It serves every slot up to {@code last}. */
    private record Trace(int from, int to, int last, int colour, int... corners) {}
    private static final List<Trace> TRACES = traces();

    private static List<Trace> traces() {
        List<Trace> t = new ArrayList<>();
        // The supply rail runs over the memory, and is two lines thick to show its round back.
        t.add(new Trace(Computer.PSU, Computer.CPU, Computer.CPU, SUPPLY, 164, 21, 160, 21, 160, 11, 74, 11, 71, 14));
        t.add(new Trace(Computer.PSU, Computer.CPU, Computer.CPU, BRIGHT, 164, 20, 161, 20, 161, 10, 74, 10, 71, 13));
        for (int y : new int[] {25, 32}) for (int i = 0; i < 2; i++) t.add(new Trace(Computer.COOLER, Computer.CPU, Computer.CPU, i == 0 ? BRIGHT : SUPPLY, 30, y + i, 32, y + i));
        // Behind the sockets, from each to the next
        for (int i = 0; i < 4; i++) for (int y : new int[] {14, 16, 39, 41}) t.add(new Trace(Computer.CPU, Computer.RAM + i, Computer.RAM + 3, DATA, i == 0 ? 71 : 74 + 19 * i, y, 92 + 19 * i, y));
        for (int i = 0; i < 3; i++) for (int x : new int[] {44 + 6 * i, 46 + 6 * i}) t.add(new Trace(Computer.CPU, Computer.PCIE + i, Computer.PCIE + i, DATA, x, 47, x, 60 + 19 * i));
        // Two lines go down to the chipset, and two round the battery to the M.2 drives.
        t.add(new Trace(Computer.CPU, Computer.BOARD, Computer.BOARD, DATA, 62, 47, 62, 53, 76, 67, 76, 95));
        t.add(new Trace(Computer.CPU, Computer.BOARD, Computer.BOARD, DATA, 64, 47, 64, 52, 78, 66, 78, 95));
        t.add(new Trace(Computer.CPU, Computer.M2, Computer.M2 + 1, DATA, 66, 47, 66, 51, 80, 65, 80, 82, 86, 88, 99, 88));
        t.add(new Trace(Computer.CPU, Computer.M2, Computer.M2 + 1, DATA, 68, 47, 68, 50, 82, 64, 82, 82, 86, 86, 99, 86));
        // Everything slower goes by way of the chipset, and under the bay of the system drive to the other drives.
        t.add(new Trace(Computer.BOARD, Computer.OS, Computer.OS, DATA, 103, 102, 120, 102));
        t.add(new Trace(Computer.BOARD, Computer.SATA, Computer.OS, DATA, 103, 100, 120, 100));
        t.add(new Trace(Computer.BOARD, Computer.SATA, Computer.SATA + 3, DATA, 140, 101, 147, 101, 153, 95));
        return t;
    }

    ComputerScreen(ComputerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WINDOW, Layout.height(PLAYER_Y), false); }

    @Override protected List<Component> emptySlot(Slot slot) {
        if (slot.index >= Computer.SLOTS) return List.of();
        return List.of(Text.of("fits." + switch (Computer.group(slot.index)) {
            case Computer.BOARD -> "board";
            case Computer.CPU -> "cpu";
            case Computer.COOLER -> "cooler";
            case Computer.PSU -> "psu";
            case Computer.RAM -> "ram";
            case Computer.PCIE -> "pcie";
            case Computer.M2 -> "m2";
            case Computer.SATA -> "sata";
            default -> "os";
        }));
    }

    @Override protected void build() {
        super.build();
        priorities(LEFT, LEFT + WIDTH - 86, FOOT_Y + (Layout.STATUS - Layout.BUTTON) / 2, () -> menu.priority, () -> menu.take,
                to -> menu.send(ComputerMenu.PRIORITY, buf -> buf.writeInt((int) to)), to -> menu.send(ComputerMenu.TAKE, buf -> buf.writeInt((int) to)), () -> wrong() == null);
    }

    /** The parts sit in sockets that are drawn with the board. */
    @Override protected boolean plain(Slot slot) { return slot.index >= Computer.SLOTS || !open(slot.index) && slot.index != Computer.BOARD; }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.draw(g, mouseX, mouseY);
        boolean board = menu.board() != null;
        g.pose().pushMatrix();
        g.pose().translate(LEFT, TOP);
        Theme.draw(g, board ? "mb_board" : "mb_tray", 0, 0);
        if (board) {
            outlines(g);
            for (Trace t : TRACES) if (open(t.from) && open(t.to)) trace(g, t);
            silk(g, "cpu", 43, 2, Computer.CPU);
            silk(g, "cooler", 6, 10, Computer.COOLER);
            silk(g, "ram", 83, 2, Computer.RAM);
            silk(g, "pcie", 8, 48, Computer.PCIE);
            silk(g, "m2", 100, 47, Computer.M2);
            silk(g, "sata", 156, 47, Computer.SATA);
            silk(g, "psu", 166, 2, Computer.PSU);
            g.text(font, Text.of("slot.os"), 108, 104, BRIGHT, false);
        } else g.centeredText(font, Text.of("computer.fit_board"), WIDTH / 2, 48, Theme.TEXT);
        for (int i = 0; i < Computer.SLOTS; i++) if (open(i)) socket(g, i, AT[i][0], AT[i][1]);
        g.text(font, Text.of("slot.board"), 172 - font.width(Text.of("slot.board")), 104, SILK, false);
        g.pose().popMatrix();
        Component wrong = wrong();
        if (wrong != null) status(g, LEFT, FOOT_Y, WIDTH, Theme.Level.BAD, wrong, Theme.WARN, null);
    }

    private boolean open(int slot) { return slot - Computer.group(slot) < Computer.open(menu.board(), Computer.group(slot)); }
    private boolean fitted(int from, int to) {
        for (int i = from; i <= to; i++) if (menu.getSlot(i).hasItem()) return true;
        return false;
    }

    /** The white lines printed round the groups of sockets. They leave room for the words. */
    private void outlines(GuiGraphicsExtractor g) {
        if (open(Computer.RAM)) {
            g.fill(80, 7, 81, 49, LINE);
            g.fill(103, 7, 163, 8, LINE);
            g.fill(162, 7, 163, 45, LINE);
            g.fill(80, 48, 98, 49, LINE);
            g.fill(119, 48, 147, 49, LINE);
        }
        if (open(Computer.M2)) g.outline(98, 55, 50, 41, LINE);
        if (open(Computer.SATA)) g.outline(154, 55, 41, 41, LINE);
    }

    /** The hardware a part goes in, with the slot in it. */
    private static void socket(GuiGraphicsExtractor g, int slot, int x, int y) {
        switch (Computer.group(slot)) {
            case Computer.BOARD -> Theme.draw(g, "mb_brd", x - 1, y - 1);
            case Computer.CPU -> Theme.draw(g, "mb_cpu", x - 14, y - 13);
            case Computer.COOLER -> Theme.draw(g, "mb_cooler", x - 2, y - 2);
            case Computer.PSU -> Theme.draw(g, "mb_psu", x, y - 11);
            case Computer.RAM -> Theme.draw(g, "mb_dimm", x, y - 8);
            case Computer.PCIE -> Theme.draw(g, "mb_pcie", x, y);
            case Computer.M2 -> Theme.draw(g, "mb_m2", x, y);
            case Computer.SATA -> Theme.draw(g, "mb_sata", x, y);
            case Computer.OS -> Theme.draw(g, "mb_os", x - 1, y - 1);
            default -> {}
        }
    }

    /** Draws a trace, bright once there is a part at both of its ends. While the computer runs, pulses travel along it. */
    private void trace(GuiGraphicsExtractor g, Trace t) {
        boolean live = fitted(t.from, t.from) && fitted(t.to, t.last);
        int colour = live ? t.colour : BARE, done = 0;
        for (int i = 0; i + 3 < t.corners.length; i += 2) {
            int x0 = t.corners[i], y0 = t.corners[i + 1], dx = t.corners[i + 2] - x0, dy = t.corners[i + 3] - y0, length = Math.max(Math.abs(dx), Math.abs(dy));
            run(g, x0, y0, dx, dy, 0, length, colour);
            if (live && menu.running) {
                int shift = Math.floorMod(minecraft.gui.hud.getGuiTicks() - done, GAP);
                for (int at = shift - GAP; at <= length; at += GAP) run(g, x0, y0, dx, dy, Math.max(0, at), Math.min(length, at + DASH - 1), PULSE);
            }
            done += length;
        }
    }
    /** The part of a straight run between two distances from its start. */
    private static void run(GuiGraphicsExtractor g, int x, int y, int dx, int dy, int from, int to, int colour) {
        if (to < from) return;
        int sx = Integer.signum(dx), sy = Integer.signum(dy);
        if (sx != 0 && sy != 0) {
            for (int i = from; i <= to; i++) g.fill(x + i * sx, y + i * sy, x + i * sx + 1, y + i * sy + 1, colour);
            return;
        }
        int ax = x + from * sx, ay = y + from * sy, bx = x + to * sx, by = y + to * sy;
        g.fill(Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx) + 1, Math.max(ay, by) + 1, colour);
    }

    /** Words printed on the board, which cast no shadow. */
    private void silk(GuiGraphicsExtractor g, String name, int x, int y, int group) {
        if (open(group)) g.text(font, Text.of("slot." + name), x, y, SILK, false);
    }

    @Override protected int drawerHeight() { return Layout.PAD + (menu.address.isEmpty() ? 5 : 6) * Layout.LINE + (menu.advice.isEmpty() ? 0 : Layout.GAP + 3 * Layout.LINE) + Layout.PAD; }
    @Override protected void drawDrawer(GuiGraphicsExtractor g) {
        int y = Layout.MARGIN;
        y = row(g, y, "drawer.power", Text.of("computer.watts", Text.number(menu.watts), Text.number(menu.wants)), menu.watts < menu.wants * 0.99 ? Theme.Level.WARN : Theme.Level.OK);
        y = row(g, y, "drawer.heat", Text.of("computer.celsius", Text.number(menu.celsius)), heat());
        y = row(g, y, "drawer.cpu", Component.literal(Text.number(menu.operationsNeeded) + " / " + Text.number(menu.operations)), level(menu.operations, menu.operationsNeeded));
        y = row(g, y, "drawer.ram", Component.literal(Text.size(menu.ramNeeded * 1_000) + " / " + Text.size(menu.ramMb * 1_000)), level(menu.ramMb, menu.ramNeeded));
        y = row(g, y, "drawer.disk", Component.literal(Text.size(menu.usedKb) + " / " + Text.size(menu.capacityKb)), level(menu.capacityKb, menu.usedKb));
        if (!menu.address.isEmpty()) y = row(g, y, "drawer.address", Component.literal(menu.address), Theme.Level.OK);
        if (!menu.advice.isEmpty()) words(g, Layout.WORDS, y + Layout.GAP, DRAWER - 2 * Layout.WORDS, 3, Component.translatable(menu.advice), Theme.WARN);
    }
    private int row(GuiGraphicsExtractor g, int y, String key, Component value, Theme.Level level) {
        Theme.text(g, font, Text.of(key), Layout.WORDS, y, Theme.DIM);
        Theme.textRight(g, font, value, DRAWER - Layout.WORDS, y, level == Theme.Level.OK ? Theme.TEXT : Theme.colour(level));
        return y + Layout.LINE;
    }
}
