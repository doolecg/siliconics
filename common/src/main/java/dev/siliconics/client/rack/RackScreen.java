package dev.siliconics.client.rack;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackMenu;
import dev.siliconics.rack.UnitType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** The front view: twelve places from the top down, each unit as tall as it is in the rack, with its lights. */
final class RackScreen extends SyncedScreen<RackMenu> {
    private static final int LEFT = Layout.MARGIN + Layout.PAD, TOP = Layout.TOP + Layout.PAD, ROW = Layout.BUTTON + Layout.SPLIT, WIDE = Layout.NINE - 2 * Layout.PAD, BAY = RackEntity.UNITS * ROW - Layout.SPLIT + 2 * Layout.PAD,
            LIGHT_X = LEFT + 23, NAME_X = LIGHT_X + 10, VENTS = 23;

    RackScreen(RackMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, Layout.TOP + BAY + Layout.MARGIN); }

    private RackMenu.@Nullable View at(int place) {
        for (RackMenu.View v : menu.units) if (place >= v.at() && place < v.at() + v.type().height) return v;
        return null;
    }
    private int placeAt(double x, double y) {
        return x >= LEFT && x < LEFT + WIDE && y >= TOP && y < TOP + RackEntity.UNITS * ROW ? (int) (y - TOP) / ROW : -1;
    }

    private static Component name(RackMenu.View v) {
        return v.name().isEmpty() ? Component.translatable(v.type().item().getDescriptionId()) : Component.literal(v.name());
    }
    private static Theme.Level level(int light) {
        return switch (light) { case 1 -> Theme.Level.OK; case 2 -> Theme.Level.WARN; case 3 -> Theme.Level.BAD; default -> Theme.Level.OFF; };
    }
    /** Strips, batteries and fans have nothing to set, so a click on them does nothing. */
    private static boolean hasScreen(UnitType t) { return t != UnitType.POWER_STRIP && t != UnitType.BATTERY && t != UnitType.FAN; }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.draw(g, "inset", Layout.MARGIN, Layout.TOP, Layout.NINE, BAY);
        int hovered = placeAt(mouseX, mouseY);
        for (int i = 0; i < RackEntity.UNITS; i++) if (at(i) == null) {
            Theme.emptyRow(g, LEFT, TOP + i * ROW, WIDE, Layout.BUTTON, i == hovered);
            number(g, i, TOP + i * ROW + 3, Theme.MUTED);
        }
        for (RackMenu.View v : menu.units) {
            int y = TOP + v.at() * ROW, h = v.type().height * ROW - Layout.SPLIT, middle = y + (h - 8) / 2;
            Theme.row(g, LEFT, y, WIDE, h, hovered >= 0 && at(hovered) == v && hasScreen(v.type()));
            number(g, v.at(), middle, Theme.DIM);
            Theme.led(g, v.bars() == 0 ? Theme.Level.BAD : level(v.light()), LIGHT_X, middle + 1);
            Theme.text(g, font, Theme.fit(font, name(v), LEFT + WIDE - Layout.PAD - VENTS - Layout.GAP - NAME_X), NAME_X, middle, Theme.TEXT);
            // A battery shows its charge where the others have their vents.
            int right = LEFT + WIDE - Layout.PAD - VENTS;
            if (v.bars() >= 0) for (int i = 0; i < 3; i++) Theme.led(g, i < v.bars() ? Theme.Level.OK : Theme.Level.OFF, right + 3 + i * 7, middle + 1);
            else for (int i = 0; i < 6; i++) g.fill(right + 1 + i * 4, y + 3, right + 3 + i * 4, y + h - 3, Theme.SLOT);
        }
    }
    private void number(GuiGraphicsExtractor g, int place, int y, int colour) { Theme.textRight(g, font, Component.literal(Integer.toString(place + 1)), LIGHT_X - Layout.GAP, y, colour); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int place = placeAt(mouseX, mouseY);
        if (place < 0) return;
        RackMenu.View v = at(place);
        if (v == null) {
            tip(g, List.of(Text.of("rack.free_place"), Text.of("rack.free_hint")));
            return;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(name(v));
        if (v.type() == UnitType.PATCH_PANEL) lines.add(Text.of(v.light() == 2 ? "rack.patch_waiting" : v.light() == 1 ? "rack.patch_through" : "rack.patch_empty"));
        else if (v.bars() >= 0) lines.add(Text.of(v.bars() == 3 ? "rack.battery_full" : v.bars() == 0 ? "rack.battery_empty" : "rack.battery_part"));
        else lines.add(Text.of(v.light() == 0 ? "rack.off" : v.light() == 1 ? "rack.running" : "rack.fault"));
        if (hasScreen(v.type())) lines.add(Text.of("rack.open"));
        tip(g, lines);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int place = event.button() == InputConstants.MOUSE_BUTTON_LEFT ? placeAt(event.x() - leftPos, event.y() - topPos) : -1;
        RackMenu.View v = place < 0 ? null : at(place);
        if (v != null && hasScreen(v.type())) {
            menu.send(RackMenu.OPEN, buf -> buf.writeVarInt(v.at()));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
