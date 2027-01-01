package dev.siliconics.client.sensor;

import dev.siliconics.core.Maths;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.sensor.Survey;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.sensor.QuantumSensor.Status;
import dev.siliconics.sensor.SensorMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** What was found at the left, and at the right a map of one kind of it, seen from above with north at the top. */
final class SensorScreen extends SyncedScreen<SensorMenu> {
    private static final int WIDTH = SensorMenu.WIDTH, LEFT = Layout.MARGIN, RIGHT = WIDTH - Layout.MARGIN, TOP = Layout.TOP, MAP = SensorMenu.MAP, MAP_X = RIGHT - MAP,
            LIST = MAP_X - Layout.GAP - LEFT, IN = 2, ROWS = 6, ROW = 21, STEP = ROW + Layout.SPLIT, BAR = 10, WIDE = LIST - 3 * IN - BAR, BAR_X = LEFT + LIST - IN - BAR, THUMB = 30, NAME = 23,
            BUTTON_Y = TOP + MAP + Layout.GAP, PLUS_X = LEFT + Layout.BUTTON + Layout.SPLIT, WORDS_X = PLUS_X + Layout.BUTTON + Layout.GAP, SCAN = 60, STATUS_Y = BUTTON_Y + Layout.BUTTON + Layout.GAP;
    /** Pixels between two lines of a hatched chunk, and how far the cross at the sensor reaches from its middle. */
    private static final int HATCH = 3, CROSS = 3;

    private int scroll;

    SensorScreen(SensorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, SensorMenu.HEIGHT); }

    @Override protected boolean quantum() { return true; }

    @Override protected void build() {
        light(Text.of("light.power"), () -> menu.stored <= 0 ? Theme.Level.OFF : level(), () -> List.of(Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity))));
        for (int by : new int[] {-1, 1}) {
            button(by < 0 ? LEFT : PLUS_X, BUTTON_Y, Layout.BUTTON, Layout.BUTTON, Component.literal(by < 0 ? "-" : "+"), () -> menu.send(SensorMenu.RANGE, buf -> buf.writeVarInt(Math.max(1, menu.range + by))))
                    .usable(() -> !menu.scanning && (by < 0 ? menu.range > 1 : menu.range < menu.most));
        }
        button(RIGHT - SCAN, BUTTON_Y, SCAN, Layout.BUTTON, Component.empty(), () -> menu.send(menu.scanning ? SensorMenu.STOP : SensorMenu.SCAN))
                .label(() -> Text.of(menu.scanning ? "sensor.stop" : "sensor.scan")).usable(() -> menu.scanning || menu.status != Status.SWITCHED_OFF);
    }

    // ------------------------------------------------------------------ names
    private static @Nullable Block block(String kind) {
        ResourceLocation id = ResourceLocation.tryParse(kind);
        if (id == null) return null;
        // Ores with a tag of their own go by that tag, and it is called what its first block is called.
        for (var holder : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, id))) return holder.value();
        return BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
    }
    private static Component name(String kind) {
        if (kind.equals(Survey.OPEN)) return Text.of("sensor.open");
        if ((Object) block(kind) instanceof Block b) return b.getName();
        ResourceLocation id = new ResourceLocation(kind);
        return Component.translatableWithFallback("structure." + id.getNamespace() + "." + id.getPath(), id.getPath().replace('_', ' '));
    }
    private static ItemStack icon(String kind) { return new ItemStack(kind.equals(Survey.OPEN) ? Items.TORCH : (Object) block(kind) instanceof Block b ? b.asItem() : Items.MAP); }
    private static boolean structure(String kind) { return !kind.equals(Survey.OPEN) && block(kind) == null; }

    private Theme.Level level() {
        return switch (menu.status) { case WORKING -> Theme.Level.QUANTUM; case DONE -> Theme.Level.OK; case IDLE -> Theme.Level.OFF; default -> Theme.Level.WARN; };
    }
    private Component words() {
        return menu.status == Status.DONE && menu.missing > 0 ? Text.of("sensor.done_missing", Text.count(menu.missing)) : Text.of("sensor.status." + menu.status.name().toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ drawing
    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        list(g);
        Theme.draw(g, "inset", MAP_X, TOP, MAP, MAP);
        if (menu.side > 0) map(g);
        Component range = menu.range == 1 ? Text.of("sensor.range_one", Text.count(menu.qubits)) : Text.of("sensor.range", menu.range, Text.count(menu.qubits));
        Theme.text(g, font, Theme.fit(font, range, RIGHT - SCAN - Layout.GAP - WORDS_X), WORDS_X, BUTTON_Y + 3, Theme.TEXT);
        Component figure = menu.chunks == 0 ? null : Text.of("sensor.progress", Text.count(menu.done), Text.count(menu.chunks));
        status(g, LEFT, STATUS_Y, RIGHT - LEFT, level(), words(), Theme.colour(level()), figure);
    }

    private int most() { return Math.max(0, menu.finds.size() - ROWS); }
    private static int rowTop(int row) { return TOP + IN + row * STEP; }
    /** The find in the row under the pointer, or null. */
    private SensorMenu.@Nullable Find under() {
        for (int i = 0; i < ROWS && i + scroll < menu.finds.size(); i++) if (over(LEFT + IN, rowTop(i), WIDE, ROW)) return menu.finds.get(i + scroll);
        return null;
    }
    private void list(GuiGraphicsExtractor g) {
        Theme.draw(g, "inset", LEFT, TOP, LIST, MAP);
        scroll = Math.min(scroll, most());
        SensorMenu.Find under = under();
        for (int i = 0; i < ROWS && i + scroll < menu.finds.size(); i++) {
            SensorMenu.Find f = menu.finds.get(i + scroll);
            boolean shown = f.kind().equals(menu.kind);
            int x = LEFT + IN, y = rowTop(i);
            Theme.row(g, x, y, WIDE, ROW, shown ? Theme.QUANTUM : Theme.IRON, shown || f == under);
            g.item(icon(f.kind()), x + 5, y + 2);
            Theme.text(g, font, Theme.fit(font, name(f.kind()), WIDE - NAME - 1), x + NAME, y + 2, Theme.TEXT);
            Theme.text(g, font, Component.literal(Text.brief(f.total())), x + NAME, y + 11, shown ? Theme.QUANTUM : Theme.DIM);
        }
        int most = most(), high = MAP - 2 * IN;
        Theme.draw(g, "scrollbar_track", BAR_X, TOP + IN, BAR, high);
        Theme.draw(g, most == 0 ? "scrollbar_thumb_disabled" : "scrollbar_thumb", BAR_X + 2, TOP + IN + 2 + (most == 0 ? 0 : (high - 4 - THUMB) * scroll / most), BAR - 4, THUMB);
    }

    /** Whole pixels for each square, as many as fit. */
    private int cell() { return Math.max(1, (MAP - 2 * IN) / menu.side); }
    private int mapX() { return MAP_X + (MAP - cell() * menu.side) / 2; }
    private int mapY() { return TOP + (MAP - cell() * menu.side) / 2; }

    private void map(GuiGraphicsExtractor g) {
        int cell = cell(), x0 = mapX(), y0 = mapY(), side = menu.side, chunk = 16 / Survey.CELL * cell, wide = side * Survey.CELL / 16;
        g.fill(x0, y0, x0 + side * cell, y0 + side * cell, Theme.PANEL);
        int highest = 1;
        for (Survey.Spot s : menu.squares) if (s != null) highest = Math.max(highest, s.count());
        for (int row = 0; row < side; row++) {
            // Neighbours of one colour are drawn in one piece, because there may be thousands of squares.
            for (int from = 0, to; from < side; from = to) {
                int tone = tone(row * side + from, highest);
                for (to = from + 1; to < side && tone(row * side + to, highest) == tone; ) to++;
                if (tone >= 0) g.fill(x0 + from * cell, y0 + row * cell, x0 + to * cell, y0 + (row + 1) * cell, Theme.violet(tone));
            }
        }
        for (int i = menu.gaps.nextSetBit(0); i >= 0; i = menu.gaps.nextSetBit(i + 1)) {
            int x = x0 + i % wide * chunk, y = y0 + i / wide * chunk;
            g.fill(x, y, x + chunk, y + chunk, Theme.SLOT);
            for (int dy = 0; dy < chunk; dy++) for (int dx = Math.floorMod(-dy, HATCH); dx < chunk; dx += HATCH) g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, Theme.EDGE);
        }
        int middle = (side * Survey.CELL - 16) / 2, x = x0 + (middle + (menu.at.getX() & 15)) * cell / Survey.CELL, y = y0 + (middle + (menu.at.getZ() & 15)) * cell / Survey.CELL;
        g.fill(x - CROSS, y, x + CROSS + 1, y + 1, Theme.GOLD);
        g.fill(x, y - CROSS, x + 1, y + CROSS + 1, Theme.GOLD);
    }
    /** From 0 to 3, the stronger the more there is in the square, or -1 for nothing. */
    private int tone(int square, int highest) { return menu.squares[square] == null ? -1 : Math.min(3, (menu.squares[square].count() * 4 - 1) / highest); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if ((Object) under() instanceof SensorMenu.Find f) tip(g, List.of(name(f.kind()), Text.of(structure(f.kind()) ? "sensor.places" : "sensor.blocks", Text.count(f.total()))));
        if (menu.side == 0 || !over(mapX(), mapY(), menu.side * cell(), menu.side * cell())) return;
        int column = Maths.clamp((mouseX - mapX()) / cell(), 0, menu.side - 1), row = Maths.clamp((mouseY - mapY()) / cell(), 0, menu.side - 1), perChunk = 16 / Survey.CELL;
        if (menu.gaps.get(row / perChunk * (menu.side / perChunk) + column / perChunk)) { tip(g, List.of(Text.of("sensor.gap"))); return; }
        Survey.Spot s = menu.squares[row * menu.side + column];
        if (s == null) return;
        boolean structure = structure(menu.kind);
        tip(g, List.of(structure ? name(menu.kind) : Text.of("sensor.spot", Text.count(s.count()), name(menu.kind)), Text.of(structure ? "sensor.middle" : "sensor.highest", s.x(), s.y(), s.z())));
    }

    // ------------------------------------------------------------------ the pointer
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (event.isLeftMouse() && (Object) under() instanceof SensorMenu.Find f) {
            menu.send(SensorMenu.SHOW, buf -> buf.writeUtf(f.kind()));
            return true;
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        scroll = Maths.clamp(scroll - (int) Math.signum(scrollY), 0, most());
        return true;
    }
}
