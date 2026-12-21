package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.QuantumMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The capacitor and the coolant as tanks, the cold parts, and one row for each world. */
final class QuantumScreen extends SyncedScreen<QuantumMenu> {
    private static final int WIDTH = 248, TANK_X = 10, COOLANT_X = 27, TANK_Y = 26, LEFT = 50, BUTTON = 34, STEP = 12, NUMBER = 20, STEPS = 2 * STEP + NUMBER;

    private static final int STEPS_X = WIDTH - BUTTON - 13 - STEPS;

    QuantumScreen(QuantumMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, 272); }

    @Override protected void build() {
        light(Text.of("quantum.light"), () -> menu.started ? Theme.Level.OK : menu.cold ? Theme.Level.WARN : Theme.Level.OFF, () -> List.of(line()));
        for (int i = 0; i < QuantumMenu.WORLDS; i++) {
            int world = i;
            button(WIDTH - BUTTON - 9, QuantumMenu.WORLD_Y + 1 + i * QuantumMenu.ROW, BUTTON, 14, Component.empty(), () -> menu.send(world))
                    .label(() -> Text.of(menu.on[world] ? "quantum.on" : "quantum.off")).on(() -> menu.on[world]).shown(() -> !menu.disk(world).isEmpty());
            for (int by : new int[] {-1, 1}) {
                button(STEPS_X + (by < 0 ? 0 : STEP + NUMBER), QuantumMenu.WORLD_Y + 2 + i * QuantumMenu.ROW, STEP, 12, Component.literal(by < 0 ? "-" : "+"),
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
        Theme.text(g, font, Text.of("cryostat.slot_qpu"), QuantumMenu.QPU_X, QuantumMenu.SLOT_Y - 11, Theme.DIM);
        Theme.text(g, font, Text.of("cryostat.slot_drives"), QuantumMenu.DRIVES_X, QuantumMenu.SLOT_Y - 11, Theme.DIM);
        Theme.textRight(g, font, Text.of("cryostat.kelvin", Text.number(menu.kelvin)), WIDTH - 9, QuantumMenu.SLOT_Y - 2, menu.cold ? Theme.LINK : Theme.TEXT);
        if (menu.rated > 0) Theme.textRight(g, font, Text.of("quantum.free", Text.count(menu.free)), WIDTH - 9, QuantumMenu.SLOT_Y + 10, Theme.QUANTUM);
        Diagram.COOLANT.draw(g, LEFT, 59, 1 - menu.kelvin / Cryostat.WARM);
        Theme.text(g, font, Theme.fit(font, line(), WIDTH - LEFT - 9), LEFT, 75, menu.started ? Theme.OK : Theme.WARN);
        for (int i = 0; i < QuantumMenu.WORLDS; i++) world(g, i, QuantumMenu.WORLD_Y + i * QuantumMenu.ROW);
        Theme.text(g, font, Text.of("quantum.qubits", Text.count(menu.total - menu.free), Text.count(menu.total)), QuantumMenu.WORLD_X, QuantumMenu.PLAYER_Y - 14, Theme.DIM);
    }

    private static Component status(WorldBay.Status s) { return Text.of("world." + s.name().toLowerCase(Locale.ROOT)); }

    private void world(GuiGraphicsExtractor g, int i, int y) {
        int x = QuantumMenu.WORLD_X + 22, wide = STEPS_X - 4 - x;
        WorldBay.Status s = menu.status[i];
        if (menu.disk(i).isEmpty()) { Theme.text(g, font, Text.of("world.empty"), x, y + 4, Theme.DIM); return; }
        Component first = Component.literal(Integer.toString(menu.priority[i]));
        Theme.text(g, font, first, STEPS_X + (STEPS - font.width(first)) / 2, y + 4, Theme.TEXT);
        Pocket p = menu.disk(i).get(Pockets.WORLD.get());
        Component size = p == null ? Text.of("world_disk.blank") : menu.inside[i] > 0 ? Text.of("world.size_people", p.width(), p.depth(), p.height(), menu.inside[i]) : Text.of("world.size", p.width(), p.depth(), p.height());
        Theme.text(g, font, Theme.fit(font, size, wide), x, y, Theme.TEXT);
        Theme.text(g, font, Theme.fit(font, p == null ? Component.empty() : status(s), wide), x, y + 9, s == WorldBay.Status.RUNNING ? Theme.OK : s == WorldBay.Status.OFF ? Theme.DIM : Theme.WARN);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (over(COOLANT_X, TANK_Y, 12, 54) && !menu.getCarried().isEmpty()) { menu.send(QuantumMenu.POUR); return true; }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TANK_Y, 12, 54)) tip(g, List.of(Text.of("quantum.capacitor"), Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity))));
        if (over(COOLANT_X, TANK_Y, 12, 54)) tip(g, List.of(Text.of("quantum.coolant"), Text.of("quantum.coolant_held", Text.count(menu.coolant), Text.count(menu.tank)), Text.of("quantum.coolant_bucket"), Text.of("quantum.coolant_network")));
        for (int i = 0; i < QuantumMenu.WORLDS; i++) {
            Pocket p = menu.disk(i).get(Pockets.WORLD.get());
            int row = QuantumMenu.WORLD_Y + i * QuantumMenu.ROW;
            if (!menu.disk(i).isEmpty() && over(STEPS_X, row, STEPS, 18)) tip(g, List.of(Text.of("world.priority", menu.priority[i]), Text.of("world.priority.tip")));
            if (p == null || !over(QuantumMenu.WORLD_X + 20, row, STEPS_X - QuantumMenu.WORLD_X - 24, 18)) continue;
            List<Component> lines = new ArrayList<>(List.of(status(menu.status[i])));
            lines.add(Text.of("world_disk.needs", Text.count(p.qubits()), Text.size(p.ramMb() * 1_000), Text.count(p.running())));
            lines.addAll(menu.ports.get(i));
            tip(g, lines);
        }
    }
}
