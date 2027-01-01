package dev.siliconics.client.gear;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.automation.CardItem;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.gear.Gear;
import dev.siliconics.gear.Switch;
import dev.siliconics.gear.SwitchMenu;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/** The front of the switch: one square with a light for each port, lit by how busy it is. */
final class SwitchScreen extends SyncedScreen<SwitchMenu> {
    private static final int LEFT = Layout.MARGIN, WIDE = SwitchMenu.WIDTH - 2 * LEFT, DOWN_X = 49, VALUE_X = DOWN_X + Layout.BUTTON + Layout.SPLIT, VALUE = 48, UP_X = VALUE_X + VALUE + Layout.SPLIT,
            LABEL_X = UP_X + Layout.BUTTON + Layout.GAP;

    private int selected = -1;
    private @Nullable TextField label;
    /** True while the text box is filled from the port, which must not count as typing. */
    private boolean filling;

    SwitchScreen(SwitchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SwitchMenu.WIDTH, SwitchMenu.height(menu.model));
    }

    @Override protected void build() {
        tab(0, Text.of("switch.map"), () -> menu.send(SwitchMenu.MAP));
        if (menu.model == Switch.Model.ROUTER) tab(1, Text.of("switch.access"), () -> menu.send(SwitchMenu.ACCESS)).shown(() -> menu.hasAccess);
        light(Text.of("light.power"), () -> menu.running ? Theme.Level.OK : Theme.Level.BAD,
                () -> List.of(Text.of(menu.running ? "switch.on" : "switch.off")));
        label = null;
        if (menu.model.managed()) {
            int y = SwitchMenu.editorTop(menu.model);
            button(DOWN_X, y, Layout.BUTTON, Layout.BUTTON, Component.literal("<"), () -> vlan(-1)).shown(() -> selected >= 0);
            button(UP_X, y, Layout.BUTTON, Layout.BUTTON, Component.literal(">"), () -> vlan(1)).shown(() -> selected >= 0);
            label = field(LABEL_X, y, LEFT + WIDE - LABEL_X, Text.of("switch.label"));
            label.setMaxLength(24);
            label.setHint(Text.of("switch.label"));
            label.setResponder(text -> {
                if (!filling && selected >= 0) menu.send(SwitchMenu.LABEL, buf -> { buf.writeVarInt(selected); buf.writeUtf(text); });
            });
            label.setVisible(false);
            if (selected >= 0) select(selected);
        }
        if (menu.model == Switch.Model.ROUTER) {
            for (int i = 0; i < 16; i++) {
                int vlan = i + 1;
                button(LEFT + Layout.PAD + Layout.part(i % 8, 8, WIDE - 2 * Layout.PAD), SwitchMenu.vlansTop(menu.model) + Layout.PAD + i / 8 * (Layout.DENSE + Layout.SPLIT), Layout.partWidth(i % 8, 8, WIDE - 2 * Layout.PAD), Layout.DENSE, Component.literal(Integer.toString(vlan)),
                        () -> menu.send(SwitchMenu.JOIN, buf -> buf.writeVarInt(vlan))).on(() -> (menu.joins >> vlan & 1) != 0);
            }
        }
    }

    private void vlan(int step) {
        if (selected < 0) return;
        int port = selected, next = Math.floorMod(menu.ports.get(port).vlan() + step, 17);
        menu.send(SwitchMenu.VLAN, buf -> { buf.writeVarInt(port); buf.writeVarInt(next); });
    }

    private void select(int port) {
        selected = port;
        if (label == null) return;
        filling = true;
        label.setValue(menu.ports.get(port).label());
        filling = false;
        label.setVisible(true);
    }

    private int portLeft(int port) {
        int columns = SwitchMenu.columns(menu.model), step = SwitchMenu.portWidth(menu.model) + Layout.SPLIT;
        return (imageWidth - columns * step + Layout.SPLIT) / 2 + port % columns * step;
    }
    private int portTop(int port) { return SwitchMenu.GRID_TOP + port / SwitchMenu.columns(menu.model) * (SwitchMenu.portHeight(menu.model) + Layout.SPLIT); }
    private int portAt(double x, double y) {
        int w = SwitchMenu.portWidth(menu.model), h = SwitchMenu.portHeight(menu.model);
        for (int i = 0; i < menu.ports.size(); i++) if (x >= portLeft(i) && x < portLeft(i) + w && y >= portTop(i) && y < portTop(i) + h) return i;
        return -1;
    }

    private static Theme.Level use(SwitchMenu.Port port) {
        if (!port.linked()) return Theme.Level.OFF;
        return port.load() >= Gear.BUSY_SHARE.get() * 100 ? Theme.Level.BAD : port.load() >= 50 ? Theme.Level.WARN : Theme.Level.OK;
    }

    @Override protected List<Component> emptySlot(Slot slot) { return slot.index < menu.model.slots() ? List.of(Text.of(slot.index < menu.model.fibre ? "fits.fibre" : "fits.firewall")) : List.of(); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int w = SwitchMenu.portWidth(menu.model), h = SwitchMenu.portHeight(menu.model), hovered = menu.model.managed() ? portAt(mouseX, mouseY) : -1;
        Theme.draw(g, "inset", LEFT, Layout.TOP, WIDE, SwitchMenu.gridHeight(menu.model));
        for (int i = 0; i < menu.ports.size(); i++) {
            int x = portLeft(i), y = portTop(i);
            boolean fibre = i >= menu.model.copper;
            g.fill(x, y, x + w, y + h, i == selected ? Theme.SLOT : i == hovered ? Theme.EDGE : Theme.PLATE);
            g.outline(x, y, w, h, i == selected ? Theme.WARN : Theme.SLOT);
            Theme.led(g, use(menu.ports.get(i)), x + (w - 6) / 2, y + (SwitchMenu.numbered(menu.model) ? 3 : 2));
            // Fibre ports are blue. Where there is no room for a number a socket stands under the light, as on the front of the block.
            int colour = i == selected ? Theme.GOLD : fibre ? Theme.LINK : Theme.TEXT;
            Component number = Component.literal(Integer.toString(i + 1));
            if (SwitchMenu.numbered(menu.model)) Theme.text(g, font, number, x + (w + 1 - font.width(number)) / 2, y + 13, colour);
            else g.fill(x + 3, y + 9, x + w - 3, y + 10, colour);
        }
        if (menu.model.managed()) {
            int y = SwitchMenu.editorTop(menu.model);
            if (selected >= 0) {
                SwitchMenu.Port port = menu.ports.get(selected);
                Theme.text(g, font, Text.of("switch.port", selected + 1), Layout.WORDS, y + 3, Theme.TEXT);
                Component vlan = port.vlan() == 0 ? Text.of("switch.any.short") : Text.of("switch.vlan", port.vlan());
                Theme.draw(g, "search_box", VALUE_X, y, VALUE, Layout.BUTTON);
                Theme.text(g, font, vlan, VALUE_X + (VALUE - font.width(vlan)) / 2, y + 3, Theme.GOLD);
                if (port.vlan() != 0) g.fill(VALUE_X + 1, y + Layout.BUTTON - 2, VALUE_X + VALUE - 1, y + Layout.BUTTON - 1, Theme.dye(port.vlan() - 1));
            } else Theme.text(g, font, Text.of("switch.pick"), Layout.WORDS, y + 3, Theme.DIM);
        }
        if (menu.model == Switch.Model.ROUTER) {
            int y = SwitchMenu.joinsTop(menu.model);
            Theme.text(g, font, Text.of(menu.joins == 0 ? "switch.joins_all" : "switch.joins"), Layout.WORDS, y + 1, Theme.DIM);
            Theme.draw(g, "inset", LEFT, SwitchMenu.vlansTop(menu.model), WIDE, SwitchMenu.VLANS_HIGH);
            for (int i = 0; i < menu.devices.size(); i++) g.fill(deviceLeft(i), deviceTop(i), deviceLeft(i) + 5, deviceTop(i) + 5, Theme.LINK);
        }
    }

    private int deviceLeft(int i) { return Layout.WORDS + i % 32 * 5 + i % 32 / 8 * 3; }
    private int deviceTop(int i) { return SwitchMenu.devicesTop(menu.model) + i / 32 * 6; }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int hovered = portAt(mouseX, mouseY);
        if (hovered >= 0) tip(g, describe(hovered));
        if (menu.model == Switch.Model.ROUTER) for (int i = 0; i < menu.devices.size(); i++) {
            if (!over(deviceLeft(i), deviceTop(i), 5, 6)) continue;
            SwitchMenu.Listed device = menu.devices.get(i);
            tip(g, List.of(Gear.name(device.name(), device.kind()), Component.literal(device.address())));
        }
    }

    private List<Component> describe(int i) {
        SwitchMenu.Port port = menu.ports.get(i);
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of(i < menu.model.copper ? "switch.port" : "switch.fibre", i + 1));
        if (!port.label().isEmpty()) lines.add(Component.literal(port.label()));
        if (port.linked()) {
            lines.add(Gear.name(port.name(), port.kind()));
            lines.add(Component.literal(port.address()));
            lines.add(Text.of("switch.speed", Text.number(port.gb()), Text.percent(port.load() / 100.0)));
        } else lines.add(Text.of("switch.empty"));
        if (menu.model.managed()) lines.add(port.vlan() == 0 ? Text.of("switch.any") : Text.of("switch.vlan", port.vlan()));
        // Cards know the same channels by colour.
        if (port.vlan() != 0) lines.add(Text.of("plate.channel", CardItem.channel(port.vlan())));
        return lines;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int port = event.button() == InputConstants.MOUSE_BUTTON_LEFT && menu.model.managed() ? portAt(event.x() - leftPos, event.y() - topPos) : -1;
        if (port >= 0) {
            select(port);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
