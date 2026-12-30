package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;

/** How full the drives of a computer are, in what order they fill, and how worn they are. */
final class StorageApp extends App {
    private static final int ROW = 15, STEP = ROW + 1, METER = 60;
    private int scroll;

    StorageApp(DesktopScreen os) { super(os); }

    private int orderY() { return y + Layout.LINE + 8 + Layout.GAP; }
    private int listY() { return orderY() + Layout.BUTTON + Layout.GAP; }
    private int seen() { return Math.max(1, (y + h - listY() - 3) / STEP); }

    @Override void build() {
        int steps = x + w - 86;
        os.order(x, steps, orderY());
    }

    @Override Component figure() { return Text.of("os.storage.used", Text.size(menu.usedKb), Text.size(menu.capacityKb)); }

    @Override boolean scrolled(double mx, double my, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, menu.drives.size() - seen()));
        return true;
    }

    @Override void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        double share = menu.capacityKb <= 0 ? 0 : menu.usedKb / menu.capacityKb;
        Theme.text(g, font, menu.capacityKb <= 0 ? Text.of("os.storage.none") : Text.of("os.storage.share", Text.percent(share)), x + 1, y, Theme.TEXT);
        Theme.meter(g, share, share > 0.95 ? Theme.Level.BAD : share > 0.8 ? Theme.Level.WARN : Theme.Level.OK, x, y + Layout.LINE, w);
        int top = listY();
        Theme.draw(g, "inset", x, top, w, y + h - top);
        List<DesktopMenu.Fitted> all = menu.drives;
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() - seen()));
        for (int i = 0; i < seen(); i++) {
            int at = top + 2 + i * STEP;
            if (i + scroll >= all.size()) break;
            row(g, all.get(i + scroll), x + 2, at, w - 4, os.at(x + 2, at, w - 4, ROW));
        }
    }

    private void row(GuiGraphicsExtractor g, DesktopMenu.Fitted f, int left, int top, int wide, boolean under) {
        boolean system = f.slot() == Computer.OS;
        Theme.row(g, left, top, wide, ROW, system ? Theme.WARN : Theme.IRON, under);
        Theme.led(g, f.state() == Drive.State.FAILED ? Theme.Level.BAD : f.state() == Drive.State.WORN ? Theme.Level.WARN : Theme.Level.OK, left + 6, top + 4);
        Component place = system ? Text.of("slot.os") : f.slot() < Computer.SATA ? Text.of("os.storage.m2", f.slot() - Computer.M2 + 1) : Text.of("os.storage.sata", f.slot() - Computer.SATA + 1);
        Theme.text(g, font, place, left + 16, top + 4, system ? Theme.GOLD : Theme.TEXT);
        int name = left + 58, right = left + wide - 4;
        if (system || f.endless()) {
            Component what = Text.of(system ? "os.storage.system" : "os.storage.endless");
            Theme.textRight(g, font, what, right, top + 4, Theme.MUTED);
            Theme.text(g, font, Theme.fit(font, f.name(), right - name - Fonts.width(font, what) - Layout.GAP), name, top + 4, Theme.DIM);
            return;
        }
        Theme.meter(g, f.capacityKb() <= 0 ? 0 : (double) f.usedKb() / f.capacityKb(), f.state() == Drive.State.HEALTHY ? Theme.Level.OK : f.state() == Drive.State.FAILED ? Theme.Level.BAD : Theme.Level.WARN, right - METER, top + 4, METER);
        Component used = Text.of("os.storage.used", Text.size(f.usedKb()), Text.size(f.capacityKb()));
        int figures = right - METER - Layout.GAP;
        Theme.textRight(g, font, used, figures, top + 4, Theme.TEXT);
        Theme.text(g, font, Theme.fit(font, f.name(), figures - Fonts.width(font, used) - Layout.GAP - name), name, top + 4, Theme.DIM);
        if (!under) return;
        List<Component> lines = new ArrayList<>(List.of(f.name()));
        lines.add(f.state() == Drive.State.FAILED ? Text.of("drive.failed") : Text.of("drive.health", Text.percent(f.health())));
        os.say(g, lines);
    }
}
