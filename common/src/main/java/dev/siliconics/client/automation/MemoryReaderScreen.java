package dev.siliconics.client.automation;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.MemoryReaderMenu;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.FileRow;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Nine sticks with a light each, and the recipes on the drives of the network. */
public final class MemoryReaderScreen extends SyncedScreen<MemoryReaderMenu> {
    private static final int LEFT = Layout.MARGIN, LIST_X = MemoryReaderMenu.LIST_X, LIST_W = MemoryReaderMenu.WIDTH - Layout.MARGIN - LIST_X, BAR = 10, THUMB = 16;
    private static final int SEARCH_Y = Layout.TOP + Layout.LINE, LIST_Y = SEARCH_Y + Layout.BUTTON + Layout.GAP, ROW = 16, ROW_STEP = ROW + 1, ROWS = (MemoryReaderMenu.LIST_FOOT - LIST_Y + 1) / ROW_STEP;
    private static final int ROW_W = LIST_W - BAR - Layout.SPLIT, CROSS = 12;

    private @Nullable TextField search;
    private int scroll;
    private boolean dragging;
    /** The recipe whose cross was pressed once. */
    private String sure = "";
    private List<FileRow> from = List.of(), shown = List.of();
    private String filtered = "";

    public MemoryReaderScreen(MemoryReaderMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, MemoryReaderMenu.WIDTH, Layout.height(MemoryReaderMenu.PLAYER_Y)); }

    private Component name(FileRow row) {
        Recipe r = RecipeStick.read(row.stack());
        Component made = Keys.in(minecraft.level.registryAccess()).name(r.result().key());
        return r.fabricated() ? made : Text.of("memory_reader.machine", made, r.maker());
    }
    private long count(MemoryReader.Slot what) { return java.util.Arrays.stream(menu.lights).filter(l -> l == what).count(); }

    @Override protected void build() {
        light(Text.of("light.network"), () -> menu.connected ? Theme.Level.OK : Theme.Level.BAD, () -> List.of(Text.of(menu.connected ? "memory_reader.connected" : "terminal.down.no_computer")));
        light(Text.of("light.disk"), () -> menu.capacityKb == 0 ? Theme.Level.BAD : Theme.Level.OK,
                () -> List.of(menu.capacityKb == 0 ? Text.of("terminal.disk.none") : Text.of("terminal.disk", Text.size(menu.usedKb), Text.size(menu.capacityKb))));
        String typed = search == null ? "" : search.getValue();
        search = field(LIST_X, SEARCH_Y, LIST_W, Text.of("memory_reader.search"));
        search.setMaxLength(64);
        search.setHint(Text.of("memory_reader.search"));
        search.setValue(typed);
        search.setResponder(text -> scroll = 0);
        button(LEFT, MemoryReaderMenu.INSTALL_Y, MemoryReaderMenu.STICKS_WIDE, Layout.BUTTON, Text.of("memory_reader.install"), () -> menu.send(MemoryReaderMenu.INSTALL))
                .usable(() -> menu.mayInstall && count(MemoryReader.Slot.NEW) + count(MemoryReader.Slot.NO_ROOM) > 0).tip(() -> List.of(Text.of("memory_reader.install.tip")));
    }

    private void filter() {
        String now = search == null ? "" : search.getValue().strip().toLowerCase(Locale.ROOT);
        if (from == menu.files && now.equals(filtered)) return;
        from = menu.files;
        filtered = now;
        shown = now.isEmpty() ? from : from.stream().filter(r -> name(r).getString().toLowerCase(Locale.ROOT).contains(now) || r.name().contains(now)).toList();
    }
    private int most() { return Math.max(0, shown.size() - ROWS); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < MemoryReader.STICKS; i++) {
            var slot = menu.slots.get(i);
            Theme.led(g, switch (menu.lights[i]) { case INSTALLED -> Theme.Level.OK; case NEW -> Theme.Level.WARN; case NO_ROOM -> Theme.Level.BAD; case EMPTY -> Theme.Level.OFF; }, slot.x + 18, slot.y - 1);
        }
        long fresh = count(MemoryReader.Slot.NEW), refused = count(MemoryReader.Slot.NO_ROOM), done = count(MemoryReader.Slot.INSTALLED);
        Component said = menu.capacityKb == 0 ? Text.of("memory_reader.no_drive") : refused > 0 ? Text.of("memory_reader.no_room") : fresh > 0 ? Text.of("memory_reader.new", fresh) : done > 0 ? Text.of("memory_reader.all") : Text.of("memory_reader.empty");
        note(g, LEFT, MemoryReaderMenu.INSTALL_Y + Layout.BUTTON + Layout.GAP, MemoryReaderMenu.STICKS_WIDE, 2, said, menu.capacityKb == 0 || refused > 0 ? Theme.BAD : fresh > 0 ? Theme.WARN : done > 0 ? Theme.OK : Theme.DIM);

        filter();
        scroll = Math.clamp(scroll, 0, most());
        Theme.text(g, font, Text.of("memory_reader.installed"), LIST_X + 1, Layout.TOP, Theme.TEXT);
        Theme.textRight(g, font, Component.literal(Text.count(menu.files.size())), LIST_X + LIST_W, Layout.TOP, Theme.DIM);
        for (int i = 0; i < ROWS; i++) {
            int y = LIST_Y + i * ROW_STEP;
            boolean under = mouseX >= LIST_X && mouseX < LIST_X + ROW_W && mouseY >= y && mouseY < y + ROW;
            if (i + scroll >= shown.size()) {
                Theme.emptyRow(g, LIST_X, y, ROW_W, ROW, false);
                continue;
            }
            FileRow row = shown.get(i + scroll);
            Theme.row(g, LIST_X, y, ROW_W, ROW, under);
            // Three quarters of its size, so that a row stays as high as a line with its rim.
            g.pose().pushMatrix();
            g.pose().translate(LIST_X + 5, y + 2);
            g.pose().scale(0.75f, 0.75f);
            FluidPicture.item(g, Keys.in(minecraft.level.registryAccess()).shown(RecipeStick.read(row.stack()).result().key()), 0, 0);
            g.pose().popMatrix();
            boolean cross = under && menu.mayRemove, asked = sure.equals(row.name());
            int text = LIST_X + 5 + 12 + Layout.GAP, room = LIST_X + ROW_W - 3 - (cross ? CROSS + 2 : 0) - text;
            Theme.text(g, font, Theme.fit(font, asked ? Text.of("memory_reader.sure") : name(row), room), text, y + 4, asked ? Theme.BAD : Theme.TEXT);
            if (cross) Theme.draw(g, onCross(mouseX) ? "close_hover" : "close", LIST_X + ROW_W - CROSS - 2, y + (ROW - Theme.height("close")) / 2);
            if (under) tip(g, onCross(mouseX) && cross ? List.of(Text.of("memory_reader.remove")) : Screen.getTooltipFromItem(minecraft, row.stack()));
        }
        int high = ROWS * ROW_STEP - 1, bar = LIST_X + LIST_W - BAR;
        Theme.draw(g, "scrollbar_track", bar, LIST_Y, BAR, high);
        Theme.draw(g, most() == 0 ? "scrollbar_thumb_disabled" : "scrollbar_thumb", bar + 2, LIST_Y + 2 + (most() == 0 ? 0 : (high - 4 - THUMB) * scroll / most()), BAR - 4, THUMB);
        if (shown.isEmpty()) words(g, LIST_X + Layout.PAD, LIST_Y + 4, ROW_W - 2 * Layout.PAD, 3, Text.of(menu.files.isEmpty() ? "memory_reader.none" : "memory_reader.not_found"), Theme.DIM);
    }
    private static boolean onCross(double x) { return x >= LIST_X + ROW_W - CROSS - 3; }

    // ------------------------------------------------------------------ the list under the pointer
    private void drag(double y) { scroll = (int) Math.round(Math.clamp((y - LIST_Y - 2 - THUMB / 2.0) / (ROWS * ROW_STEP - 5 - THUMB), 0, 1) * most()); }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        double x = event.x() - leftPos, y = event.y() - topPos;
        if (event.isLeftMouse() && y >= LIST_Y && y < LIST_Y + ROWS * ROW_STEP) {
            if (x >= LIST_X + LIST_W - BAR && x < LIST_X + LIST_W) {
                dragging = true;
                drag(y);
                return true;
            }
            int row = (int) (y - LIST_Y) / ROW_STEP + scroll;
            if (menu.mayRemove && onCross(x) && x < LIST_X + ROW_W && row < shown.size()) {
                String name = shown.get(row).name();
                if (sure.equals(name)) menu.send(MemoryReaderMenu.REMOVE, buf -> buf.writeUtf(name));
                sure = sure.equals(name) ? "" : name;
                return true;
            }
        }
        sure = "";
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (!dragging) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        drag(event.y() - topPos);
        return true;
    }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        dragging = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }
    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (x - leftPos < LIST_X || y - topPos < LIST_Y || y - topPos >= LIST_Y + ROWS * ROW_STEP) return super.mouseScrolled(x, y, scrollX, scrollY);
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, most());
        return true;
    }
    /** Without this the letter that opens the inventory would close the window while someone types it. */
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (search != null && search.isFocused() && !event.isEscape()) return search.keyPressed(event.key(), event.scancode(), event.modifiers()) || search.canConsumeInput();
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }
}
