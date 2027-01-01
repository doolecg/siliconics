package dev.siliconics.client.pocket;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import dev.siliconics.pocket.Disks;
import dev.siliconics.pocket.LoaderMenu;
import dev.siliconics.pocket.PadGrowth;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.MapColor;

/** The energy and the disk at the left, and the pad seen from above at the right. */
final class LoaderScreen extends SyncedScreen<LoaderMenu> {
    private static final int WIDTH = LoaderMenu.WIDTH, TANK_X = Layout.MARGIN, TOP = Layout.TOP, MAP = LoaderMenu.MAP, MAP_X = WIDTH - Layout.MARGIN - MAP,
            LEFT = LoaderMenu.SLOT_X - 1, WIDE = MAP_X - Layout.GAP - LEFT, TEXT_X = LEFT + Layout.SLOT + Layout.GAP, STEP = Layout.DENSE, HEIGHT_Y = TOP + Layout.LINE + 1,
            BUTTON_Y = TOP + MAP - Layout.BUTTON, ABOVE = BUTTON_Y - Layout.LINE - 1, QUBITS_Y = TOP + Layout.SLOT + Layout.GAP;

    LoaderScreen(LoaderMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.height(LoaderMenu.PLAYER_Y)); }

    @Override protected boolean quantum() { return true; }

    private boolean world() { return menu.disk().is(Pockets.DISK.get()); }
    private boolean fills() { return !menu.disk().isEmpty() && !world(); }
    private Pocket held() { return menu.lost ? null : menu.disk().get(Pockets.WORLD.get()); }

    @Override protected List<Component> emptySlot(Slot slot) { return slot.index == 0 ? List.of(Text.of("fits.disk")) : List.of(); }

    @Override protected void build() {
        light(Text.of("light.power"), () -> menu.stored <= 0 ? Theme.Level.OFF : fine() ? Theme.Level.QUANTUM : Theme.Level.WARN, () -> List.of(energy()));
        button(LEFT + WIDE - 2 * STEP - Layout.SPLIT, HEIGHT_Y, STEP, STEP, Component.literal("-"), () -> height(-1)).shown(() -> held() == null && !fills()).usable(() -> menu.height > 1);
        button(LEFT + WIDE - STEP, HEIGHT_Y, STEP, STEP, Component.literal("+"), () -> height(1)).shown(() -> held() == null && !fills()).usable(() -> menu.height < Pockets.MAX_HEIGHT.get());
        for (int by : new int[] {-Disks.STEP, Disks.STEP}) {
            button(LEFT + WIDE - (by < 0 ? 2 * STEP + Layout.SPLIT : STEP), QUBITS_Y, STEP, STEP, Component.literal(by < 0 ? "-" : "+"), () -> menu.send(LoaderMenu.QUBITS, buf -> buf.writeVarInt(Disks.next(menu.disk(), by))))
                    .shown(() -> Disks.tunes(menu.disk())).usable(() -> Disks.next(menu.disk(), by) != Disks.qubits(menu.disk()));
        }
        button(LEFT, BUTTON_Y, WIDE, Layout.BUTTON, Text.of("loader.store"), () -> menu.send(LoaderMenu.STORE)).shown(() -> world() && held() == null)
                .usable(() -> menu.started && menu.width > 0 && menu.stored >= menu.cost).tip(() -> List.of(Text.of("loader.store.tip")));
        button(LEFT + Layout.part(1, 2, WIDE), BUTTON_Y, Layout.partWidth(1, 2, WIDE), Layout.BUTTON, Text.of("loader.load"), () -> menu.send(LoaderMenu.LOAD)).shown(() -> world() && held() != null)
                .usable(() -> menu.started && menu.width > 0 && menu.stored >= menu.cost).tip(() -> List.of(Text.of("loader.load.tip")));
        button(LEFT, BUTTON_Y, Layout.partWidth(0, 2, WIDE), Layout.BUTTON, Text.of("loader.send"), () -> menu.send(LoaderMenu.SEND)).shown(() -> world() && held() != null)
                .usable(() -> menu.computer).tip(() -> List.of(Text.of("loader.send.tip")));
        for (int i = 0; i < WorldBay.SLOTS; i++) {
            int slot = i;
            button(LEFT + Layout.part(i, WorldBay.SLOTS, WIDE), BUTTON_Y, Layout.partWidth(i, WorldBay.SLOTS, WIDE), Layout.BUTTON, Component.literal(Integer.toString(i + 1)), () -> menu.send(LoaderMenu.FETCH, buf -> buf.writeVarInt(slot)))
                    .shown(() -> menu.disk().isEmpty() && menu.computer).usable(() -> slot < menu.worlds.size() && !menu.worlds.get(slot).isEmpty()).tip(() -> fetched(slot));
        }
        button(LEFT, BUTTON_Y, WIDE, Layout.BUTTON, Component.empty(), () -> menu.send(LoaderMenu.TOGGLE)).label(() -> Text.of(menu.on ? "quantum.on" : "quantum.off")).on(() -> menu.on).shown(this::fills);
    }
    private List<Component> fetched(int slot) {
        Pocket p = slot < menu.worlds.size() ? menu.worlds.get(slot).get(Pockets.WORLD.get()) : null;
        return p == null ? List.of(Text.of("loader.fetch.none")) : List.of(Text.of("world.size", p.width(), p.depth(), p.height()), Text.of("loader.fetch.tip"));
    }
    private void height(int by) { menu.send(LoaderMenu.HEIGHT, buf -> buf.writeVarInt(Math.max(1, menu.height + by))); }

    private Component line() {
        if (menu.note != null) return menu.noteAt == null ? Text.of("loader." + menu.note) : Text.of("loader." + menu.note, menu.noteAt.getX(), menu.noteAt.getY(), menu.noteAt.getZ());
        if (!menu.computer) return Text.of("loader.no_computer");
        if (!menu.started) return Text.of("loader.computer_off");
        if (menu.disk().isEmpty()) return Text.of("loader.insert");
        if (!menu.fault.isEmpty()) return Text.of("loader." + menu.fault);
        if (menu.lost) return Text.of("loader.lost");
        if (fills()) return Text.of("loader.status." + menu.status.name().toLowerCase(Locale.ROOT));
        if (menu.stored < menu.cost) return Text.of("loader.no_energy");
        return Text.of(held() == null ? "loader.ready_store" : "loader.ready_load");
    }
    private Component energy() { return Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity)); }
    private boolean fine() {
        if (menu.note != null) return menu.good;
        return menu.started && menu.fault.isEmpty() && !menu.lost && (fills() ? menu.status.good : menu.stored >= menu.cost);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
        Pocket p = held();
        int wide = LEFT + WIDE - TEXT_X;
        Theme.text(g, font, Theme.fit(font, p == null ? menu.width == 0 ? Text.of("loader.pad_none") : Text.of("loader.pad", menu.width, menu.depth) : Text.of("loader.world", p.width(), p.depth()), wide), TEXT_X, TOP + 1, Theme.TEXT);
        if (!fills()) Theme.text(g, font, Text.of("loader.height", p == null ? menu.height : p.height()), TEXT_X, HEIGHT_Y + 2, Theme.TEXT);
        if (menu.cost > 0 && world()) Theme.text(g, font, Theme.fit(font, Text.of("loader.cost", Text.brief(menu.cost)), WIDE - 1), LEFT + 1, ABOVE, menu.stored >= menu.cost ? Theme.DIM : Theme.WARN);
        if (menu.disk().isEmpty() && menu.computer) Theme.text(g, font, Theme.fit(font, Text.of("loader.fetch"), WIDE - 1), LEFT + 1, ABOVE, Theme.DIM);
        if ((Object) Disks.set(menu.disk()) instanceof Component set) {
            Theme.text(g, font, Theme.fit(font, set, wide), TEXT_X, HEIGHT_Y + 1, Theme.QUANTUM);
            Theme.text(g, font, Text.of("loader.qubits", Text.count(Disks.qubits(menu.disk()))), LEFT + 1, QUBITS_Y + 2, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, brings(), WIDE - 1), LEFT + 1, ABOVE, Theme.DIM);
        }
        map(g);
        note(g, Layout.MARGIN, LoaderMenu.NOTE_Y, WIDTH - 2 * Layout.MARGIN, 2, line(), fine() ? Theme.OK : Theme.WARN);
    }

    /** What the qubits of the disk do. */
    private Component brings() {
        ItemStack disk = menu.disk();
        int qubits = Disks.qubits(disk);
        if (disk.is(Pockets.GROWTH_DISK.get())) return Text.of("loader.growth", Text.number(PadGrowth.times(qubits, menu.upgrades().speed())));
        if (disk.is(Pockets.MOB_DISK.get())) return Text.of("loader.mobs", Text.count(qubits / Pockets.PAD_QUBITS_PER_MOB.get()), Text.number(menu.upgrades().ticks(Pockets.PAD_SECONDS.get() * 20) / 20.0));
        if ((Object) disk.get(Pockets.JUMP.get()) instanceof GlobalPos to) return Component.literal(to.pos().toShortString());
        double percent = menu.share * 100;
        return Text.of("loader.share", percent < 10 ? Text.number(percent) : Math.round(percent));
    }

    /** The pad seen from above, as large as it fits. */
    private void map(GuiGraphicsExtractor g) {
        Theme.draw(g, "inset", MAP_X, TOP, MAP, MAP);
        if (menu.width == 0 || menu.map.length != menu.width * menu.depth) return;
        int cell = (MAP - 4) / Math.max(4, Math.max(menu.width, menu.depth));
        int x0 = MAP_X + (MAP - cell * menu.width) / 2, y0 = TOP + (MAP - cell * menu.depth) / 2;
        for (int i = 0; i < menu.map.length; i++) {
            int x = x0 + i % menu.width * cell, y = y0 + i / menu.width * cell;
            g.fill(x, y, x + cell, y + cell, Theme.PANEL);
            int colour = menu.map[i] == 0 ? 0xFF3F2B5C : argb(MapColor.byId(menu.map[i] & 63).calculateRGBColor(MapColor.Brightness.HIGH));
            int line = cell > 4 ? 1 : 0;
            g.fill(x + line, y + line, x + cell, y + cell, colour);
        }
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TOP, 12, Layout.GAUGE)) tip(g, List.of(energy()));
    }

    /** The game gives map colours with red and blue the other way round, as its images keep them. */
    private static int argb(int abgr) { return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF; }
}
