package dev.siliconics.client.rack;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.rack.PatchMenu;
import dev.siliconics.rack.PatchPanel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Twenty-four ports in two columns. A left click moves a port to the next unit, a right click to the one before. */
final class PatchScreen extends SyncedScreen<PatchMenu> {
    private static final int LEFT = 8, TOP = 24, ROW = 14, COLUMN = 128, ROWS = PatchPanel.PORTS / 2;

    PatchScreen(PatchMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, LEFT * 2 + COLUMN * 2, TOP + ROWS * ROW + 8); }

    private static int x(int port) { return LEFT + port / ROWS * COLUMN; }
    private static int y(int port) { return TOP + port % ROWS * ROW; }
    private int portAt(double x, double y) {
        for (int i = 0; i < PatchPanel.PORTS; i++) if (x >= x(i) && x < x(i) + COLUMN - 2 && y >= y(i) && y < y(i) + ROW - 1) return i;
        return -1;
    }

    private PatchMenu.@Nullable Choice choice(int unit) {
        for (PatchMenu.Choice c : menu.choices) if (c.at() == unit) return c;
        return null;
    }
    private static Component name(PatchMenu.Choice c) {
        return c.name().isEmpty() ? Component.translatable(c.type().item().getDescriptionId()) : Component.literal(c.name());
    }
    private Component label(int unit) {
        PatchMenu.Choice c = choice(unit);
        return c == null ? Text.of("patch.none") : Text.of("patch.unit", c.at() + 1, name(c));
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int hovered = portAt(mouseX, mouseY);
        for (int i = 0; i < PatchPanel.PORTS; i++) {
            PatchMenu.Port port = menu.ports.get(i);
            int x = x(i), y = y(i);
            g.fill(x, y, x + COLUMN - 2, y + ROW - 1, Theme.SLOT);
            g.outline(x, y, COLUMN - 2, ROW - 1, i == hovered ? Theme.TEXT : Theme.EDGE);
            String number = Integer.toString(i + 1);
            Theme.text(g, font, Component.literal(number), x + 14 - font.width(number), y + 3, Theme.DIM);
            Theme.led(g, port.state() == PatchMenu.THROUGH ? Theme.Level.OK : port.state() == PatchMenu.WAITING ? Theme.Level.WARN : Theme.Level.OFF, x + 17, y + 4);
            Theme.text(g, font, Theme.fit(font, label(port.unit()), COLUMN - 29), x + 25, y + 3, port.unit() < 0 ? Theme.DIM : Theme.TEXT);
        }
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int i = portAt(mouseX, mouseY);
        if (i < 0) return;
        PatchMenu.Port port = menu.ports.get(i);
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("patch.port", i + 1));
        lines.add(label(port.unit()));
        lines.add(Text.of(port.state() == PatchMenu.THROUGH ? "patch.through" : port.state() == PatchMenu.EMPTY ? "patch.empty" : port.unit() < 0 ? "patch.unlinked" : "patch.waiting"));
        lines.add(Text.of("patch.click"));
        tip(g, lines);
    }

    /** The unit after or before the one linked now, with "none" between the last and the first. */
    private int next(int unit, int step) {
        List<Integer> all = new ArrayList<>(List.of(-1));
        for (PatchMenu.Choice c : menu.choices) all.add(c.at());
        return all.get(Math.floorMod(Math.max(0, all.indexOf(unit)) + step, all.size()));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int port = portAt(event.x() - leftPos, event.y() - topPos);
        if (port >= 0) {
            int unit = next(menu.ports.get(port).unit(), event.button() == InputConstants.MOUSE_BUTTON_LEFT ? 1 : -1);
            menu.send(PatchMenu.LINK, buf -> { buf.writeVarInt(port); buf.writeVarInt(unit + 1); });
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
