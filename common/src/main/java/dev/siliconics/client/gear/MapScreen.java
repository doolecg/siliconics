package dev.siliconics.client.gear;

import dev.siliconics.core.Maths;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.net.MapLayout;
import dev.siliconics.core.net.Role;
import dev.siliconics.gear.Gear;
import dev.siliconics.gear.MapMenu;
import dev.siliconics.gear.MapView;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** The network as a tree. Line thickness shows speed, and colour appears only where something needs attention. */
final class MapScreen extends SyncedScreen<MapMenu> {
    private static final int WINDOW = 320, LEFT = Layout.MARGIN, TOP = Layout.TOP, WIDTH = WINDOW - 2 * LEFT, HEIGHT = 190;
    private static final int BOX_W = 104, BOX_H = 18, STEP_X = 112, STEP_Y = 40;

    private Map<Long, MapLayout.Point> places = Map.of();
    private int laidOut = -1;
    private double panX = 8, panY = 8, zoom = 1;
    private boolean pressed, dragged, moved;

    MapScreen(MapMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WINDOW, TOP + HEIGHT + Layout.MARGIN); }

    @Override protected void build() {
        light(Text.of("light.network"), () -> slow() > 0 || faults() > 0 ? Theme.Level.WARN : Theme.Level.OK,
                () -> List.of(Text.of("map.count", menu.devices.size()), Text.of("map.slow", slow()), Text.of("map.faults", faults())));
    }

    private long slow() { return menu.links.values().stream().filter(MapView.Link::slow).count(); }
    private long faults() { return menu.devices.values().stream().filter(n -> n.status() == MapView.Status.FAULT).count(); }

    private void lay() {
        if (laidOut == menu.revision) return;
        laidOut = menu.revision;
        List<long[]> pairs = new ArrayList<>();
        for (MapView.Link l : menu.links.values()) pairs.add(new long[] {l.a(), l.b()});
        places = MapLayout.of(menu.devices.keySet(), pairs, root());
        if (!moved && !places.isEmpty()) fit();
    }

    /** Shows the whole map, until the player moves it. */
    private void fit() {
        int right = 0, bottom = 0;
        for (MapLayout.Point p : places.values()) {
            right = Math.max(right, x(p) + BOX_W);
            bottom = Math.max(bottom, y(p) + BOX_H);
        }
        zoom = Maths.clamp(Math.min((WIDTH - 12.0) / right, (HEIGHT - 12.0) / bottom), 0.3, 1);
        panX = (WIDTH - right * zoom) / 2;
        panY = Math.min(12, (HEIGHT - bottom * zoom) / 2);
    }

    /** A router if there is one, and otherwise the switch with the most cables. */
    private long root() {
        long best = 0;
        int score = -1;
        for (MapView.Node n : menu.devices.values()) {
            int links = (int) menu.links.values().stream().filter(l -> l.a() == n.id() || l.b() == n.id()).count();
            int here = (n.role() == Role.ROUTER ? 2_000_000 : n.role() == Role.SWITCH ? 1_000_000 : 0) + links;
            if (here > score) { score = here; best = n.id(); }
        }
        return best;
    }

    // Positions on the unscaled map.
    private static int x(MapLayout.Point p) { return (int) Math.round(p.column() * STEP_X); }
    private static int y(MapLayout.Point p) { return p.row() * STEP_Y; }

    /** The corners of the line for a link: down from the upper box, across, and down into the lower one. */
    private int @Nullable [] route(MapView.Link link) {
        MapLayout.Point a = places.get(link.a()), b = places.get(link.b());
        if (a == null || b == null) return null;
        if (a.row() > b.row()) { MapLayout.Point swap = a; a = b; b = swap; }
        int ax = x(a) + BOX_W / 2, bx = x(b) + BOX_W / 2, ay = y(a) + BOX_H, by = y(b);
        int mid = a.row() == b.row() ? ay + 6 : by - 8;
        return new int[] {ax, ay, bx, mid, a.row() == b.row() ? by + BOX_H : by};
    }

    private static int width(double gb) { return gb >= 100 ? 5 : gb >= 10 ? 3 : 1; }

    private void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int thick, int colour) {
        int half = thick / 2;
        g.fill(Math.min(x0, x1) - half, Math.min(y0, y1) - half, Math.max(x0, x1) - half + thick, Math.max(y0, y1) - half + thick, colour);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        lay();
        Theme.draw(g, "inset", LEFT, TOP, WIDTH, HEIGHT);
        g.enableScissor(LEFT + 1, TOP + 1, LEFT + WIDTH - 1, TOP + HEIGHT - 1);
        g.pose().pushMatrix();
        g.pose().translate((float) (LEFT + panX), (float) (TOP + panY));
        g.pose().scale((float) zoom, (float) zoom);
        for (MapView.Link link : menu.links.values()) {
            int[] r = route(link);
            if (r == null) continue;
            int colour = link.slow() ? Theme.WARN : link.key().bridge() ? Theme.QUANTUM : 0xFF828A93;
            line(g, r[0], r[1], r[0], r[3], width(link.gb()), colour);
            line(g, r[0], r[3], r[2], r[3], width(link.gb()), colour);
            line(g, r[2], r[3], r[2], r[4], width(link.gb()), colour);
        }
        MapView.Node under = nodeAt(mouseX, mouseY);
        for (MapView.Node node : menu.devices.values()) {
            MapLayout.Point p = places.get(node.id());
            if (p == null) continue;
            int x = x(p), y = y(p);
            Theme.row(g, x, y, BOX_W, BOX_H, node.status() == MapView.Status.FAULT ? Theme.BAD : node.status() == MapView.Status.OFF ? Theme.WARN : Theme.IRON, node == under);
            shape(g, node, x + 6, y + 4);
            Theme.text(g, font, Theme.fit(font, Gear.name(node.name(), node.kind()), BOX_W - 20 - Layout.PAD), x + 20, y + 5,
                    node.status() == MapView.Status.OFF ? Theme.DIM : Theme.TEXT);
        }
        g.pose().popMatrix();
        g.disableScissor();
    }

    /** A small drawing that tells kinds of device apart. */
    private void shape(GuiGraphicsExtractor g, MapView.Node node, int x, int y) {
        int c = Theme.DIM;
        if (node.role() == Role.ROUTER) {
            g.fill(x, y + 5, x + 10, y + 9, c);
            g.fill(x + 1, y, x + 2, y + 5, c);
            g.fill(x + 8, y, x + 9, y + 5, c);
        } else if (node.role() == Role.SWITCH) {
            g.fill(x, y + 3, x + 10, y + 8, c);
            for (int i = 1; i < 9; i += 2) g.fill(x + i, y + 5, x + i + 1, y + 6, Theme.PLATE);
        } else if (node.kind().endsWith("computer")) {
            for (int i = 0; i < 3; i++) g.fill(x, y + i * 4, x + 10, y + i * 4 + 2, c);
        } else {
            g.outline(x, y, 10, 10, c);
        }
    }

    private double mapX(double windowX) { return (windowX - LEFT - panX) / zoom; }
    private double mapY(double windowY) { return (windowY - TOP - panY) / zoom; }
    private boolean onMap(double windowX, double windowY) { return windowX >= LEFT && windowX < LEFT + WIDTH && windowY >= TOP && windowY < TOP + HEIGHT; }

    private MapView.@Nullable Node nodeAt(double windowX, double windowY) {
        if (!onMap(windowX, windowY)) return null;
        double mx = mapX(windowX), my = mapY(windowY);
        for (MapView.Node node : menu.devices.values()) {
            MapLayout.Point p = places.get(node.id());
            if (p != null && mx >= x(p) && mx < x(p) + BOX_W && my >= y(p) && my < y(p) + BOX_H) return node;
        }
        return null;
    }

    private MapView.@Nullable Link linkAt(double windowX, double windowY) {
        if (!onMap(windowX, windowY)) return null;
        double mx = mapX(windowX), my = mapY(windowY);
        for (MapView.Link link : menu.links.values()) {
            int[] r = route(link);
            if (r == null) continue;
            // The part into the lower device first: the upper parts may be shared by several links.
            if (near(mx, my, r[2], r[3], r[2], r[4]) || near(mx, my, r[0], r[3], r[2], r[3]) || near(mx, my, r[0], r[1], r[0], r[3])) return link;
        }
        return null;
    }
    private static boolean near(double x, double y, int x0, int y0, int x1, int y1) {
        return x >= Math.min(x0, x1) - 3 && x <= Math.max(x0, x1) + 3 && y >= Math.min(y0, y1) - 3 && y <= Math.max(y0, y1) + 3;
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        MapView.Node node = nodeAt(mouseX, mouseY);
        if (node != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Gear.name(node.name(), node.kind()));
            lines.add(Component.literal(node.address()));
            if (!node.fault().isEmpty()) lines.add(Component.translatable(node.fault()));
            if (node.status() == MapView.Status.OFF) lines.add(Text.of("map.off"));
            lines.add(Text.of("map.open"));
            tip(g, lines);
            return;
        }
        MapView.Link link = linkAt(mouseX, mouseY);
        if (link == null) return;
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("map.link", name(link.a()), name(link.b())));
        lines.add(Text.of("map.use", Text.number(link.gb()), Text.percent(link.load() / 100.0)));
        if (link.slow() && !link.hint().isEmpty()) lines.add(Text.of("map.hint." + link.hint(), name(link.at())));
        tip(g, lines);
        history(g, link);
    }

    /** A bar for each recent step of the link, in a corner of the map so the tip beside the pointer leaves it in sight. */
    private void history(GuiGraphicsExtractor g, MapView.Link link) {
        List<Integer> steps = link.history();
        if (steps.isEmpty()) return;
        int bars = 28, w = steps.size() * 3 - 1 + 2 * Layout.PAD, h = bars + Layout.LINE + 2 * Layout.PAD, x = LEFT + Layout.GAP, y = TOP + HEIGHT - Layout.GAP - h;
        g.fill(x, y, x + w, y + h, Theme.PLATE);
        g.outline(x, y, w, h, Theme.RIM);
        Theme.text(g, font, Theme.fit(font, Text.of("map.history"), w - 2 * Layout.PAD), x + Layout.PAD, y + Layout.PAD, Theme.DIM);
        int base = y + h - Layout.PAD - 1;
        g.fill(x + Layout.PAD, base, x + w - Layout.PAD, base + 1, Theme.RIM);
        int busy = (int) Math.round(Gear.BUSY_SHARE.get() * 100);
        for (int i = 0; i < steps.size(); i++) {
            int share = steps.get(i), tall = Math.round(share * bars / 100f);
            if (tall > 0) g.fill(x + Layout.PAD + i * 3, base - tall, x + Layout.PAD + 2 + i * 3, base, share >= busy ? Theme.WARN : Theme.LINK);
        }
    }

    private Component name(long id) {
        MapView.Node n = menu.devices.get(id);
        return n == null ? Text.of("map.unknown") : Gear.name(n.name(), n.kind());
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (event.isLeftMouse() && onMap(event.x() - leftPos, event.y() - topPos)) {
            pressed = true;
            dragged = false;
            return true;
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (!pressed) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        moved = true;
        panX += dx;
        panY += dy;
        // A hand that trembles still clicks.
        if (Math.abs(dx) + Math.abs(dy) > 0.5) dragged = true;
        return true;
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (!pressed) return super.mouseReleased(event.x(), event.y(), event.button());
        pressed = false;
        MapView.Node node = dragged ? null : nodeAt(event.x() - leftPos, event.y() - topPos);
        if (node != null) menu.send(MapMenu.OPEN, buf -> buf.writeVarLong(node.id()));
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        double wx = x - leftPos, wy = y - topPos;
        if (!onMap(wx, wy)) return super.mouseScrolled(x, y, scrollY);
        moved = true;
        double atX = mapX(wx), atY = mapY(wy);
        zoom = Math.max(0.3, Math.min(2, zoom * Math.pow(1.2, scrollY)));
        // What is under the pointer stays there.
        panX = wx - LEFT - atX * zoom;
        panY = wy - TOP - atY * zoom;
        return true;
    }
}
