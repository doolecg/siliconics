package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.ComputerMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The motherboard is the screen: each part goes in its own place on it. */
final class ComputerScreen extends SyncedScreen<ComputerMenu> {
    private static final int SILK = 0xFF9FD0B5, BARE = 0xFF2F7352, DATA = 0xFFDCB754, SUPPLY = 0xFFD68C57, PULSE = 0xFFFFF4C8;
    /** How long a pulse is on a trace, how far apart two are, in pixels. */
    private static final int DASH = 4, GAP = 26;

    /** A copper line between the sockets of two parts, through the corners given. Its runs are level, upright or diagonal. */
    private record Trace(int from, int to, int wide, int... corners) {}
    private static final List<Trace> TRACES = traces();

    private static List<Trace> traces() {
        List<Trace> t = new ArrayList<>();
        for (int i = 0; i < 4; i++) for (int y : new int[] {13 + 2 * i, 39 + 2 * i}) t.add(new Trace(Computer.CPU, Computer.RAM + i, 1, 67, y, 85 + 19 * i, y));
        for (int i = 0; i < 3; i++) for (int x : new int[] {42 + 8 * i, 44 + 8 * i}) t.add(new Trace(Computer.CPU, Computer.PCIE + i, 1, x, 47, x, 62 + 19 * i));
        // Everything slower goes by way of the chipset.
        for (int i = 0; i < 3; i++) t.add(new Trace(Computer.CPU, Computer.BOARD, 1, 62 + 2 * i, 47, 62 + 2 * i, 50, 72 + 2 * i, 60, 72 + 2 * i, 92 - 2 * i, 76 + 2 * i, 96 - 2 * i, 100, 96 - 2 * i));
        for (int i = 0; i < 2; i++) for (int x : new int[] {126 - 6 * i, 128 - 6 * i}) t.add(new Trace(Computer.BOARD, Computer.M2 + i, 1, x, 96, x, 67 + 19 * i));
        t.add(new Trace(Computer.BOARD, Computer.SATA, 1, 132, 98, 143, 98, 146, 95, 146, 64, 156, 64));
        t.add(new Trace(Computer.BOARD, Computer.SATA + 1, 1, 130, 95, 140, 95, 143, 92, 143, 55, 182, 55, 182, 57));
        t.add(new Trace(Computer.BOARD, Computer.SATA + 2, 1, 132, 100, 145, 100, 149, 96, 149, 85, 156, 85));
        t.add(new Trace(Computer.BOARD, Computer.SATA + 3, 1, 132, 102, 150, 102, 155, 97, 170, 97, 172, 95, 182, 95, 182, 94));
        t.add(new Trace(Computer.PSU, Computer.CPU, 2, 168, 24, 164, 20, 164, 10, 71, 10, 67, 14));
        t.add(new Trace(Computer.COOLER, Computer.CPU, 2, 27, 24, 32, 24));
        t.add(new Trace(Computer.COOLER, Computer.CPU, 2, 27, 32, 32, 32));
        return t;
    }

    ComputerScreen(ComputerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 212, 251); }

    @Override protected Component heading() { return Component.literal(menu.name); }

    @Override protected void build() {
        tab(0, Text.of("computer.power"), () -> menu.send(ComputerMenu.POWER)).on(() -> menu.switched);
        tab(1, Text.of("computer.reset"), () -> menu.send(ComputerMenu.RESET)).usable(() -> menu.running);
        tab(2, Text.of("computer.tasks"), () -> menu.send(ComputerMenu.TASKS)).tip(() -> List.of(Text.of("computer.tasks.tip")));
        priorities(ComputerMenu.LEFT, 118, ComputerMenu.TOP + ComputerMenu.HEIGHT + 10, () -> menu.priority, () -> menu.take,
                to -> menu.send(ComputerMenu.PRIORITY, buf -> buf.writeInt((int) to)), to -> menu.send(ComputerMenu.TAKE, buf -> buf.writeInt((int) to)), () -> true);
        light(Text.of("light.power"), this::power, () -> List.of(Text.of("computer.watts", Text.number(menu.watts), Text.number(menu.wants))));
        light(Text.of("light.heat"), this::heat, () -> List.of(Text.of("computer.celsius", Text.number(menu.celsius))));
        light(Text.of("light.cpu"), () -> level(menu.operations, menu.operationsNeeded), () -> List.of(Text.of("computer.operations", Text.number(menu.operationsNeeded), Text.number(menu.operations))));
        light(Text.of("light.ram"), () -> level(menu.ramMb, menu.ramNeeded), () -> List.of(Text.of("computer.memory", Text.size(menu.ramNeeded * 1_000), Text.size(menu.ramMb * 1_000))));
    }

    private Theme.Level power() { return !menu.running ? menu.switched ? Theme.Level.BAD : Theme.Level.OFF : menu.watts < menu.wants * 0.99 ? Theme.Level.WARN : Theme.Level.OK; }
    private Theme.Level heat() { return !menu.running ? Theme.Level.OFF : menu.celsius >= menu.throttleFrom ? Theme.Level.BAD : menu.celsius >= menu.throttleFrom - 15 ? Theme.Level.WARN : Theme.Level.OK; }
    private Theme.Level level(double have, double need) { return !menu.running ? Theme.Level.OFF : need > have ? Theme.Level.BAD : need > have * 0.8 ? Theme.Level.WARN : Theme.Level.OK; }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = ComputerMenu.LEFT, y = ComputerMenu.TOP, w = ComputerMenu.WIDTH, h = ComputerMenu.HEIGHT;
        var board = menu.board();
        Theme.draw(g, board == null ? "mb_tray" : "mb_board", x, y);
        if (board == null) {
            g.centeredText(font, Text.of("computer.fit_board"), x + w / 2, y + 48, Theme.TEXT);
        } else {
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            for (Trace t : TRACES) if (open(t.from) && open(t.to)) trace(g, t);
            for (int i = 0; i < Computer.SLOTS; i++) if (open(i)) socket(g, i, ComputerMenu.AT[i][0], ComputerMenu.AT[i][1]);
            g.pose().popMatrix();
            silk(g, "cpu", 40, 2, Computer.CPU);
            silk(g, "cooler", 8, 10, Computer.COOLER);
            silk(g, "ram", 82, 2, Computer.RAM);
            silk(g, "pcie", 8, 48, Computer.PCIE);
            silk(g, "m2", 100, 48, Computer.M2);
            silk(g, "sata", 156, 47, Computer.SATA);
            silk(g, "psu", 169, 3, Computer.PSU);
        }
        silk(g, "board", 172 - font.width(Text.of("slot.board")), 104, Computer.BOARD);
        Component line = !menu.pulled.isEmpty() ? Text.of("computer.pulled." + menu.pulled) : !menu.problem.isEmpty() && board != null ? Component.translatable(menu.problem) : menu.switched && !menu.running && menu.problem.isEmpty() ? Text.of("computer.no_power") : null;
        if (line != null) Theme.text(g, font, Theme.fit(font, line, w - 4), x + 2, y + h + 1, Theme.WARN);
    }

    private boolean open(int slot) { return slot - Computer.group(slot) < Computer.open(menu.board(), Computer.group(slot)); }
    private boolean fitted(int slot) { return menu.getSlot(slot).hasItem(); }

    /** What is soldered to the board round a slot. */
    private static void socket(GuiGraphicsExtractor g, int slot, int x, int y) {
        switch (Computer.group(slot)) {
            case Computer.CPU -> Theme.draw(g, "mb_cpu", x - 9, y - 9);
            case Computer.COOLER -> Theme.draw(g, "mb_cooler", x - 2, y - 2);
            case Computer.PSU -> Theme.draw(g, "mb_psu", x - 1, y - 9);
            case Computer.RAM -> Theme.draw(g, "mb_dimm", x, y - 8);
            case Computer.PCIE -> Theme.draw(g, "mb_pcie", x + 18, y + 4);
            case Computer.M2 -> Theme.draw(g, "mb_m2", x + 18, y + 3);
            case Computer.SATA -> Theme.draw(g, "mb_sata", x - 1, y - 1);
            default -> {}
        }
    }

    /** Draws a trace, bright once both of its ends are fitted. While the computer runs, pulses travel along it. */
    private void trace(GuiGraphicsExtractor g, Trace t) {
        boolean live = fitted(t.from) && fitted(t.to);
        int colour = !live ? BARE : t.wide > 1 ? SUPPLY : DATA, done = 0;
        for (int i = 0; i + 3 < t.corners.length; i += 2) {
            int x0 = t.corners[i], y0 = t.corners[i + 1], dx = t.corners[i + 2] - x0, dy = t.corners[i + 3] - y0, length = Math.max(Math.abs(dx), Math.abs(dy));
            run(g, x0, y0, dx, dy, 0, length, t.wide, colour);
            if (live && menu.running) {
                int shift = Math.floorMod(minecraft.gui.hud.getGuiTicks() - done, GAP);
                for (int at = shift - GAP; at <= length; at += GAP) run(g, x0, y0, dx, dy, Math.max(0, at), Math.min(length, at + DASH - 1), t.wide, PULSE);
            }
            done += length;
        }
    }
    /** The part of a straight run between two distances from its start. */
    private static void run(GuiGraphicsExtractor g, int x, int y, int dx, int dy, int from, int to, int wide, int colour) {
        if (to < from) return;
        int sx = Integer.signum(dx), sy = Integer.signum(dy);
        if (sx != 0 && sy != 0) {
            for (int i = from; i <= to; i++) g.fill(x + i * sx, y + i * sy, x + i * sx + wide, y + i * sy + wide, colour);
            return;
        }
        int ax = x + from * sx, ay = y + from * sy, bx = x + to * sx, by = y + to * sy;
        g.fill(Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx) + wide, Math.max(ay, by) + wide, colour);
    }

    private void silk(GuiGraphicsExtractor g, String name, int x, int y, int group) {
        if (Computer.open(menu.board(), group) == 0) return;
        g.pose().pushMatrix();
        g.pose().translate(ComputerMenu.LEFT + x, ComputerMenu.TOP + y);
        Theme.text(g, font, Text.of("slot." + name), 0, 0, SILK);
        g.pose().popMatrix();
    }

    @Override protected int drawerHeight() { return menu.advice.isEmpty() ? 72 : 108; }
    @Override protected void drawDrawer(GuiGraphicsExtractor g) {
        int y = 7;
        y = row(g, y, "drawer.power", Text.of("computer.watts", Text.number(menu.watts), Text.number(menu.wants)), menu.watts < menu.wants * 0.99 ? Theme.Level.WARN : Theme.Level.OK);
        y = row(g, y, "drawer.heat", Text.of("computer.celsius", Text.number(menu.celsius)), heat());
        y = row(g, y, "drawer.cpu", Component.literal(Text.number(menu.operationsNeeded) + " / " + Text.number(menu.operations)), level(menu.operations, menu.operationsNeeded));
        y = row(g, y, "drawer.ram", Component.literal(Text.size(menu.ramNeeded * 1_000) + " / " + Text.size(menu.ramMb * 1_000)), level(menu.ramMb, menu.ramNeeded));
        y = row(g, y, "drawer.disk", Component.literal(Text.size(menu.usedKb) + " / " + Text.size(menu.capacityKb)), level(menu.capacityKb, menu.usedKb));
        if (!menu.advice.isEmpty()) g.textWithWordWrap(font, Component.translatable(menu.advice), 8, y, DRAWER - 14, Theme.WARN, false);
    }
    private int row(GuiGraphicsExtractor g, int y, String key, Component value, Theme.Level level) {
        Theme.text(g, font, Text.of(key), 8, y, Theme.DIM);
        Theme.textRight(g, font, value, DRAWER - 7, y, level == Theme.Level.OK ? Theme.TEXT : Theme.colour(level));
        return y + 12;
    }
}
