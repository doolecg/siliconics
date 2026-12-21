package dev.siliconics.client.security;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.security.Right;
import dev.siliconics.security.AccessMenu;
import java.util.List;
import java.util.Locale;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import dev.siliconics.mc.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A row for each player and team with a switch for each right, and the log on a second tab. */
final class AccessScreen extends SyncedScreen<AccessMenu> {
    private static final int ROWS = 7, LINES = 11, TOP = 24, ROW = 18, NAME = 92, SWITCH = 18;

    private boolean logTab;
    private int rowsFrom, linesFrom;
    private EditBox name;

    AccessScreen(AccessMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 232, 176); }

    @Override protected void build() {
        tab(0, Text.of("access.tab.rights"), () -> logTab = false).on(() -> !logTab);
        tab(1, Text.of("access.tab.log"), () -> logTab = true).on(() -> logTab);
        Right[] rights = Right.values();
        for (int i = 0; i < ROWS; i++) {
            int at = i, y = TOP + i * ROW;
            for (int r = 0; r < rights.length; r++) {
                Right right = rights[r];
                String key = "right." + right.name().toLowerCase(Locale.ROOT);
                button(8 + NAME + r * SWITCH, y, 17, 16, Text.of(key + ".short"), () -> toggle(at, right))
                        .shown(() -> !logTab && row(at) != null && row(at).type() != AccessMenu.OWNER)
                        .on(() -> row(at) != null && row(at).has(right))
                        .tip(() -> row(at) == null ? List.of() : List.of(Text.of(key), Text.of(row(at).has(right) ? "access.on" : "access.off")));
            }
            button(10 + NAME + rights.length * SWITCH, y, 14, 16, Component.literal("x"), () -> remove(at))
                    .shown(() -> !logTab && removable(at))
                    .tip(() -> List.of(Text.of("access.remove")));
        }
        name = new EditBox(font, leftPos + 9, topPos + TOP + ROWS * ROW + 5, 150, 16, Text.of("access.name"));
        name.setMaxLength(16);
        name.setHint(Text.of("access.name"));
        addRenderableWidget(name);
        button(164, TOP + ROWS * ROW + 5, 46, 16, Text.of("access.add"), this::add).shown(() -> !logTab);
    }

    private AccessMenu.Row row(int at) {
        int i = rowsFrom + at;
        return i < menu.rows.size() ? menu.rows.get(i) : null;
    }
    private boolean removable(int at) {
        AccessMenu.Row row = row(at);
        return row != null && (row.type() == AccessMenu.PLAYER || row.type() == AccessMenu.TEAM && row.rights() != 0);
    }

    private void toggle(int at, Right right) {
        AccessMenu.Row row = row(at);
        if (row == null) return;
        menu.send(AccessMenu.TOGGLE, buf -> { buf.writeByte(row.type()); buf.writeUtf(row.key()); buf.writeByte(right.ordinal()); });
    }
    private void remove(int at) {
        AccessMenu.Row row = row(at);
        if (row == null) return;
        menu.send(AccessMenu.REMOVE, buf -> { buf.writeByte(row.type()); buf.writeUtf(row.key()); });
    }
    private void add() {
        String typed = name.getValue().strip();
        if (typed.isEmpty()) return;
        menu.send(AccessMenu.ADD, buf -> buf.writeUtf(typed));
        name.setValue("");
    }

    @Override protected void containerTick() {
        super.containerTick();
        name.setVisible(!logTab);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (name.isFocused() && !event.isEscape()) {
            if (event.isConfirmation()) add();
            else name.keyPressed(event.key(), event.scancode(), event.modifiers());
            // The inventory key must reach the box and not close the screen.
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override public boolean mouseScrolled(double x, double y, double across, double down) {
        int step = down > 0 ? -1 : 1;
        if (logTab) linesFrom = Math.max(0, Math.min(menu.log.size() - LINES, linesFrom + step));
        else rowsFrom = Math.max(0, Math.min(menu.rows.size() - ROWS, rowsFrom + step));
        return true;
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        rowsFrom = Math.max(0, Math.min(rowsFrom, menu.rows.size() - ROWS));
        linesFrom = Math.max(0, Math.min(linesFrom, menu.log.size() - LINES));
        if (logTab) {
            Theme.draw(g, "inset", 6, TOP - 2, imageWidth - 12, LINES * 13 + 4);
            if (menu.log.isEmpty()) Theme.text(g, font, Text.of("access.log.empty"), 11, TOP + 3, Theme.DIM);
            for (int i = 0; i < LINES && linesFrom + i < menu.log.size(); i++) {
                Theme.text(g, font, Theme.fit(font, menu.log.get(linesFrom + i).line(), imageWidth - 22), 11, TOP + 2 + i * 13, Theme.TEXT);
            }
        } else {
            for (int i = 0; i < ROWS && row(i) != null; i++) Theme.text(g, font, Theme.fit(font, row(i).name(), NAME - 6), 9, TOP + 4 + i * ROW, Theme.TEXT);
            // The owner's rights cannot change, so that row has words in place of switches.
            for (int i = 0; i < ROWS && row(i) != null; i++) if (row(i).type() == AccessMenu.OWNER) Theme.text(g, font, Text.of("access.owner.row"), 10 + NAME, TOP + 4 + i * ROW, Theme.DIM);
            thumb(g, menu.rows.size(), ROWS, rowsFrom, TOP, ROWS * ROW);
        }
    }

    private void thumb(GuiGraphicsExtractor g, int all, int shown, int from, int y, int height) {
        if (all <= shown) return;
        g.fill(imageWidth - 6, y, imageWidth - 4, y + height, Theme.EDGE);
        g.fill(imageWidth - 6, y + height * from / all, imageWidth - 4, y + height * (from + shown) / all, Theme.TEXT);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (logTab) {
            for (int i = 0; i < LINES && linesFrom + i < menu.log.size(); i++) {
                if (!over(8, TOP + i * 13, imageWidth - 16, 13)) continue;
                AccessMenu.LogLine line = menu.log.get(linesFrom + i);
                tip(g, List.of(line.line(), Text.of("access.log.ago", line.minutesAgo()), Text.of("access.log.at", line.pos().getX(), line.pos().getY(), line.pos().getZ())));
            }
        } else {
            for (int i = 0; i < ROWS && row(i) != null; i++) {
                if (!over(8, TOP + i * ROW, NAME - 4, 16)) continue;
                AccessMenu.Row row = row(i);
                tip(g, row.type() == AccessMenu.OWNER ? List.of(row.name(), Text.of("access.owner")) : List.of(row.name()));
            }
        }
    }
}
