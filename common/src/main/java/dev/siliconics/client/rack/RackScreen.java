package dev.siliconics.client.rack;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackMenu;
import dev.siliconics.rack.UnitType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The front view: twelve places from the top down, each unit as tall as it is in the rack, with its lights. */
final class RackScreen extends SyncedScreen<RackMenu> {
    private static final int LEFT = 22, TOP = 24, ROW = 15, WIDE = 146;

    RackScreen(RackMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, TOP + RackEntity.UNITS * ROW + 8); }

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
        for (int i = 0; i < RackEntity.UNITS; i++) {
            String number = Integer.toString(i + 1);
            Theme.text(g, font, Component.literal(number), LEFT - 4 - font.width(number), TOP + i * ROW + 4, Theme.DIM);
            g.fill(LEFT, TOP + i * ROW, LEFT + WIDE, TOP + i * ROW + ROW - 1, Theme.SLOT);
        }
        int hovered = placeAt(mouseX, mouseY);
        for (RackMenu.View v : menu.units) {
            int y = TOP + v.at() * ROW, h = v.type().height * ROW - 1;
            boolean under = hovered >= 0 && at(hovered) == v && hasScreen(v.type());
            g.fill(LEFT, y, LEFT + WIDE, y + h, Theme.EDGE);
            g.outline(LEFT, y, WIDE, h, under ? Theme.TEXT : Theme.DARK);
            g.item(new ItemStack(v.type().item()), LEFT + 2, y + (h - 16) / 2);
            int lights = v.bars() >= 0 ? 3 : 1;
            Theme.text(g, font, Theme.fit(font, name(v), WIDE - 26 - lights * 7), LEFT + 21, y + (h - 8) / 2, Theme.TEXT);
            for (int i = 0; i < lights; i++) {
                Theme.Level lit = v.bars() < 0 ? level(v.light()) : i < v.bars() ? level(v.light()) : v.bars() == 0 && i == 0 ? Theme.Level.BAD : Theme.Level.OFF;
                Theme.led(g, lit, LEFT + WIDE - lights * 7 - 1 + i * 7, y + (h - 5) / 2);
            }
        }
    }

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
