package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.QuantumMenu;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/** The capacitor and the coolant as tanks, the cold parts, and one row for each world. */
final class QuantumScreen extends SyncedScreen<QuantumMenu> {
    private static final int WIDTH = QuantumMenu.WIDTH, RIGHT = WIDTH - Layout.MARGIN, TANK_X = Layout.MARGIN, COOLANT_X = TANK_X + 12 + Layout.GAP, TANK_Y = Layout.TOP, LEFT = QuantumMenu.QPU_X - 1;
    /** A row: the disk, then a strip with the world, the steps of its priority and its switch. */
    private static final int STRIP_X = QuantumMenu.WORLD_X - 1 + Layout.SLOT + Layout.SPLIT, SWITCH = 34, SWITCH_X = RIGHT - 2 - SWITCH,
            STEP = Layout.BUTTON, NUMBER = 20, STEPS = 2 * STEP + NUMBER, STEPS_X = SWITCH_X - Layout.GAP - STEPS, WORDS_X = STRIP_X + 15, QUBITS = 124,
            REMOTE_X = QuantumMenu.DRIVES_X - 1 + 4 * Layout.SLOT + 3, REMOTE = 44;

    QuantumScreen(QuantumMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.height(QuantumMenu.PLAYER_Y)); }

    @Override protected boolean quantum() { return true; }
    private static int rowTop(int world) { return QuantumMenu.WORLD_Y - 1 + world * QuantumMenu.ROW; }
    private Theme.Level level() { return menu.started ? Theme.Level.QUANTUM : menu.cold ? Theme.Level.WARN : Theme.Level.OFF; }

    @Override protected void build() {
        light(Text.of("quantum.light"), this::level, () -> List.of(line()));
        button(REMOTE_X, QuantumMenu.SLOT_Y + 1, REMOTE, Layout.BUTTON, Text.of("quantum.remote"), () -> menu.send(QuantumMenu.REMOTE)).on(() -> menu.remote)
                .tip(() -> List.of(Text.of("quantum.remote.tip", Wifi.REMOTE_QUBITS.get())));
        for (int i = 0; i < QuantumMenu.WORLDS; i++) {
            int world = i, y = rowTop(i) + (Layout.SLOT - Layout.BUTTON) / 2;
            button(SWITCH_X, y, SWITCH, Layout.BUTTON, Component.empty(), () -> menu.send(world))
                    .label(() -> Text.of(menu.on[world] ? "quantum.on" : "quantum.off")).on(() -> menu.on[world]).shown(() -> !menu.disk(world).isEmpty());
            for (int by : new int[] {-1, 1}) {
                button(STEPS_X + (by < 0 ? 0 : STEP + NUMBER), y, STEP, Layout.BUTTON, Component.literal(by < 0 ? "-" : "+"),
                        () -> menu.send(QuantumMenu.PRIORITY, buf -> { buf.writeVarInt(world); buf.writeInt(menu.priority[world] + by); })).shown(() -> !menu.disk(world).isEmpty());
            }
        }
    }

    private Component line() {
        if (!menu.formed) return Text.of("quantum.broken");
        if (menu.rated == 0) return Text.of("quantum.no_qpu");
        if (!menu.powered) return Text.of("quantum.no_power");
        if (!menu.clean) return Text.of("quantum.not_clean");
        if (menu.coolant < 1) return Text.of("quantum.no_coolant");
        if (!menu.cold) return Text.of("cryostat.cooling");
        return menu.started ? Text.of("quantum.running") : Text.of("quantum.charging", Text.brief(menu.stored), Text.brief(menu.start));
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TANK_Y, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
        Diagram.water(g, COOLANT_X, TANK_Y, menu.tank <= 0 ? 0 : (double) menu.coolant / menu.tank);
        int words = TANK_Y + 1, right = WIDTH - Layout.WORDS;
        Theme.text(g, font, Text.of("cryostat.slot_qpu"), QuantumMenu.QPU_X, words, Theme.DIM);
        Theme.text(g, font, Text.of("cryostat.slot_drives"), QuantumMenu.DRIVES_X, words, Theme.DIM);
        if (menu.rated > 0) Theme.textRight(g, font, Theme.fit(font, qubits(), QUBITS), right, words, Theme.QUANTUM);
        Theme.textRight(g, font, Text.of("cryostat.kelvin", Text.number(menu.kelvin)), right, QuantumMenu.SLOT_Y + 4, menu.cold ? Theme.LINK : Theme.TEXT);
        Diagram.COOLANT.draw(g, LEFT, TANK_Y + Layout.GAUGE - 16, 1 - menu.kelvin / Cryostat.WARM);
        status(g, TANK_X, QuantumMenu.STATUS_Y, RIGHT - TANK_X, level(), line(), menu.started ? Theme.OK : Theme.WARN, null);
        for (int i = 0; i < QuantumMenu.WORLDS; i++) world(g, i, rowTop(i));
    }

    @Override protected List<Component> emptySlot(Slot slot) {
        return slot.index >= Cryostat.SLOTS ? List.of() : List.of(Text.of(slot.index == Cryostat.QPU ? "fits.qpu" : slot.index < Cryostat.WORLDS ? "fits.cold_drive" : "fits.world"));
    }

    private Component qubits() { return Text.of("quantum.qubits", Text.count(menu.total - menu.free), Text.count(menu.total)); }
    private static Component status(WorldBay.Status s) { return Text.of("world." + s.name().toLowerCase(Locale.ROOT)); }
    private static Component used(Component by, int qubits) { return Text.of("quantum.used_by", by, Text.count(qubits)).copy().withStyle(ChatFormatting.GRAY); }
    private @Nullable Component size(int i) {
        Pocket p = menu.disk(i).get(Pockets.WORLD.get());
        return p == null ? null : menu.inside[i] > 0 ? Text.of("world.size_people", p.width(), p.depth(), p.height(), menu.inside[i]) : Text.of("world.size", p.width(), p.depth(), p.height());
    }

    private void world(GuiGraphicsExtractor g, int i, int y) {
        int wide = RIGHT - STRIP_X;
        if (menu.disk(i).isEmpty()) {
            Theme.emptyRow(g, STRIP_X, y, wide, Layout.SLOT, false);
            Theme.text(g, font, Text.of("world.empty"), STRIP_X + Layout.PAD, y + 5, Theme.MUTED);
            return;
        }
        WorldBay.Status s = menu.status[i];
        boolean running = s == WorldBay.Status.RUNNING, off = s == WorldBay.Status.OFF;
        Theme.row(g, STRIP_X, y, wide, Layout.SLOT, running ? Theme.QUANTUM : Theme.IRON, false);
        Theme.led(g, running ? Theme.Level.QUANTUM : off ? Theme.Level.OFF : Theme.Level.WARN, STRIP_X + Layout.PAD, y + 6);
        Component first = Component.literal(Integer.toString(menu.priority[i])), size = size(i);
        Theme.text(g, font, first, STEPS_X + (STEPS - font.width(first)) / 2, y + 5, Theme.TEXT);
        // What keeps a world from running matters more than its size, which the pointer shows too.
        Component words = size == null ? Text.of("world_disk.blank") : running || off ? size : status(s);
        Theme.text(g, font, Theme.fit(font, words, STEPS_X - Layout.GAP - WORDS_X), WORDS_X, y + 5, size == null || off ? Theme.DIM : running ? Theme.TEXT : Theme.WARN);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (over(COOLANT_X, TANK_Y, 12, Layout.GAUGE) && !menu.getCarried().isEmpty()) { menu.send(QuantumMenu.POUR); return true; }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TANK_Y, 12, Layout.GAUGE)) tip(g, List.of(Text.of("quantum.capacitor"), Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity))));
        if (over(COOLANT_X, TANK_Y, 12, Layout.GAUGE)) tip(g, List.of(Text.of("quantum.coolant"), Text.of("quantum.coolant_held", Text.count(menu.coolant), Text.count(menu.tank)), Text.of("quantum.coolant_bucket"), Text.of("quantum.coolant_network")));
        if (menu.rated > 0 && over(WIDTH - Layout.WORDS - QUBITS, TANK_Y, QUBITS, Layout.LINE)) {
            List<Component> lines = new ArrayList<>(List.of(qubits()));
            if (menu.worldQubits > 0) lines.add(used(Text.of("quantum.worlds"), menu.worldQubits));
            for (QuantumMenu.Use u : menu.uses) lines.add(used(u.name(), u.qubits()));
            lines.add(Text.of("quantum.never_lent").copy().withStyle(ChatFormatting.GRAY));
            tip(g, lines);
        }
        for (int i = 0; i < QuantumMenu.WORLDS; i++) {
            Pocket p = menu.disk(i).get(Pockets.WORLD.get());
            int row = rowTop(i);
            if (!menu.disk(i).isEmpty() && over(STEPS_X, row, STEPS, Layout.SLOT)) tip(g, List.of(Text.of("world.priority", menu.priority[i]), Text.of("world.priority.tip")));
            if (p == null || !over(STRIP_X, row, STEPS_X - STRIP_X, Layout.SLOT)) continue;
            List<Component> lines = new ArrayList<>(List.of(size(i), status(menu.status[i])));
            lines.add(Text.of("world_disk.needs", Text.count(p.qubits()), Text.size(p.ramMb() * 1_000), Text.count(p.running())));
            lines.addAll(menu.ports.get(i));
            tip(g, lines);
        }
    }
}
