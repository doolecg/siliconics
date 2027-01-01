package dev.siliconics.client.security;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.security.AccessMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A row for each player and team with a switch for each right, and the log on a second tab. */
final class AccessScreen extends SyncedScreen<AccessMenu> {
    private static final int WIDTH = 232, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, ROWS = 7, LINES = 10, TOP = Layout.TOP, ROW = Layout.BUTTON + Layout.SPLIT,
            SWITCH = 16, STEP = SWITCH + Layout.SPLIT, REMOVE_X = LEFT + WIDE - 2 - Layout.SPLIT - Layout.BUTTON, SWITCH_X = REMOVE_X - Layout.GAP - 6 * STEP + Layout.SPLIT, NAME = SWITCH_X - Layout.GAP - Layout.WORDS,
            ADD = 46, ADD_Y = TOP + ROWS * ROW - Layout.SPLIT + Layout.GAP;

    private boolean logTab;
    private int rowsFrom, linesFrom;
    private TextField name;

    AccessScreen(AccessMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, ADD_Y + Layout.BUTTON + Layout.MARGIN); }

    @Override protected void build() {
        tab(0, Text.of("access.tab.rights"), () -> logTab = false).on(() -> !logTab);
        tab(1, Text.of("access.tab.log"), () -> logTab = true).on(() -> logTab);
        Right[] rights = Right.values();
        for (int i = 0; i < ROWS; i++) {
            int at = i, y = TOP + i * ROW;
            for (int r = 0; r < rights.length; r++) {
                Right right = rights[r];
                String key = "right." + right.name().toLowerCase(Locale.ROOT);
                button(SWITCH_X + r * STEP, y, SWITCH, Layout.BUTTON, Text.of(key + ".short"), () -> toggle(at, right))
                        .shown(() -> !logTab && row(at) != null && row(at).type() != AccessMenu.OWNER)
                        .on(() -> row(at) != null && row(at).has(right))
                        .tip(() -> row(at) == null ? List.of() : List.of(Text.of(key), Text.of(row(at).has(right) ? "access.on" : "access.off")));
            }
            button(REMOVE_X, y, Layout.BUTTON, Layout.BUTTON, Component.literal("x"), () -> remove(at)).danger()
                    .shown(() -> !logTab && removable(at))
                    .tip(() -> List.of(Text.of("access.remove")));
        }
        name = field(LEFT, ADD_Y, WIDE - ADD - Layout.GAP, Text.of("access.name"));
        name.setMaxLength(16);
        name.setHint(Text.of("access.name"));
        button(LEFT + WIDE - ADD, ADD_Y, ADD, Layout.BUTTON, Text.of("access.add"), this::add).shown(() -> !logTab);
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

    @Override public boolean mouseScrolled(double x, double y, double down) {
        double across = 0;
        int step = down > 0 ? -1 : 1;
        if (logTab) linesFrom = Math.max(0, Math.min(menu.log.size() - LINES, linesFrom + step));
        else rowsFrom = Math.max(0, Math.min(menu.rows.size() - ROWS, rowsFrom + step));
        return true;
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        rowsFrom = Math.max(0, Math.min(rowsFrom, menu.rows.size() - ROWS));
        linesFrom = Math.max(0, Math.min(linesFrom, menu.log.size() - LINES));
        if (logTab) {
            Theme.draw(g, "inset", LEFT, TOP, WIDE, ADD_Y + Layout.BUTTON - TOP);
            if (menu.log.isEmpty()) Theme.text(g, font, Text.of("access.log.empty"), LEFT + Layout.PAD, logTop(0), Theme.DIM);
            for (int i = 0; i < LINES && linesFrom + i < menu.log.size(); i++) {
                Theme.text(g, font, Theme.fit(font, menu.log.get(linesFrom + i).line(), WIDE - 2 * Layout.PAD), LEFT + Layout.PAD, logTop(i), Theme.TEXT);
            }
        } else {
            for (int i = 0; i < ROWS && row(i) != null; i++) Theme.text(g, font, Theme.fit(font, row(i).name(), NAME), Layout.WORDS, TOP + 3 + i * ROW, Theme.TEXT);
            // The owner's rights cannot change, so that row has words in place of switches.
            for (int i = 0; i < ROWS && row(i) != null; i++) if (row(i).type() == AccessMenu.OWNER) Theme.text(g, font, Text.of("access.owner.row"), SWITCH_X, TOP + 3 + i * ROW, Theme.DIM);
            thumb(g, menu.rows.size(), ROWS, rowsFrom, TOP, ROWS * ROW - Layout.SPLIT);
        }
    }

    private static int logTop(int line) { return TOP + Layout.PAD + line * Layout.LINE; }
    private void thumb(GuiGraphicsExtractor g, int all, int shown, int from, int y, int height) {
        if (all <= shown) return;
        int right = LEFT + WIDE;
        g.fill(right - 2, y, right, y + height, Theme.SLOT);
        g.fill(right - 2, y + height * from / all, right, y + height * (from + shown) / all, Theme.IRON);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (logTab) {
            for (int i = 0; i < LINES && linesFrom + i < menu.log.size(); i++) {
                if (!over(LEFT, logTop(i) - 1, WIDE, Layout.LINE)) continue;
                AccessMenu.LogLine line = menu.log.get(linesFrom + i);
                tip(g, List.of(line.line(), Text.of("access.log.ago", line.minutesAgo()), Text.of("access.log.at", line.pos().getX(), line.pos().getY(), line.pos().getZ())));
            }
        } else {
            for (int i = 0; i < ROWS && row(i) != null; i++) {
                if (!over(Layout.WORDS, TOP + i * ROW, NAME, Layout.BUTTON)) continue;
                AccessMenu.Row row = row(i);
                tip(g, row.type() == AccessMenu.OWNER ? List.of(row.name(), Text.of("access.owner")) : List.of(row.name()));
            }
        }
    }
}
