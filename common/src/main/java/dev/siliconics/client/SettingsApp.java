package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.comms.Comms;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.computer.PcMenu;
import dev.siliconics.core.comms.Level;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.menu.Layout;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;

/** The name of a computer, the drive that all of this is on, and whose messages it takes. */
final class SettingsApp extends App {
    /** Ticks in which a second click erases the drive. */
    private static final int SURE = 60;
    private @Nullable TextField name;
    private @Nullable String typed;
    private int sure, scroll;
    /** Rows of blocked players. */
    private static final int ROW = 16;

    SettingsApp(DesktopScreen os) { super(os); }

    @Override Component figure() { return Component.literal(menu.address); }

    /** The settings for messages have the right half, on a server that has them. */
    private boolean messages() { return Comms.MODE.get() != Comms.Mode.OFF; }
    private int left() { return messages() ? (w - 2 * Layout.GAP) / 2 : w; }
    private int rightX() { return x + left() + 2 * Layout.GAP; }
    private int rightW() { return x + w - rightX(); }
    private int listY() { return y + 2 * Layout.LINE + 2 * Layout.BUTTON + Layout.SPLIT + Layout.GAP; }
    private int seen() { return Math.max(1, (y + h - listY() - 3) / ROW); }

    @Override void build() {
        Component save = Text.of("os.settings.save");
        int wide = Fonts.width(font, save) + 12, room = messages() ? left() : Math.min(w, 220);
        name = os.type(x, y + Layout.LINE, room - wide - Layout.SPLIT, Text.of("os.settings.name"));
        name.setMaxLength(32);
        name.setHint(Text.of("os.settings.name.hint"));
        name.setValue(typed == null ? menu.given : typed);
        name.setResponder(text -> typed = text);
        os.put(x + room - wide, y + Layout.LINE, wide, Layout.BUTTON, save, this::rename).usable(() -> typed != null && !typed.strip().equals(menu.given));
        os.put(x, y + h - Layout.BUTTON, messages() ? left() : Math.min(w, 140), Layout.BUTTON, Text.of("os.settings.erase"), this::erase).danger()
                .label(() -> Text.of(sure > 0 ? "os.settings.erase.sure" : "os.settings.erase")).tip(() -> List.of(Text.of("os.settings.erase.tip")));
        if (!messages()) return;
        level(0, false);
        level(1, true);
        int unblock = Fonts.width(font, Text.of("comms.unblock")) + 10;
        for (int i = 0; i < seen(); i++) {
            int row = i;
            os.put(x + w - 3 - unblock, listY() + 3 + i * ROW, unblock, Layout.BUTTON, Text.of("comms.unblock"), () -> { if (menu.disk != null) menu.send(DesktopMenu.UNBLOCK, buf -> { buf.writeUUID(menu.disk); buf.writeUUID(menu.blocked.get(row + scroll).id()); }); })
                    .shown(() -> row + scroll < menu.blocked.size());
        }
    }
    private static String key(Level level) { return "comms.level." + level.name().toLowerCase(Locale.ROOT); }
    /** A button that goes through the levels. Only operators see their own. */
    private void level(int row, boolean signals) {
        int label = Math.max(Fonts.width(font, Text.of("comms.mail")), Fonts.width(font, Text.of("comms.signals"))) + 2 * Layout.GAP;
        Supplier<Level> now = () -> signals ? menu.signalLevel : menu.mailLevel;
        os.put(rightX() + label, y + Layout.LINE + row * (Layout.BUTTON + Layout.SPLIT), rightW() - label, Layout.BUTTON, Component.empty(), () -> {
            List<Level> all = Arrays.stream(Level.values()).filter(l -> l != Level.ADMIN || menu.operator).toList();
            Level next = all.get(Math.floorMod(all.indexOf(now.get()) + (GuiScreen.isShiftKeyDown() ? -1 : 1), all.size()));
            if (menu.disk != null) menu.send(DesktopMenu.LEVEL, buf -> { buf.writeUUID(menu.disk); buf.writeBoolean(signals); buf.writeEnum(next); });
        }).label(() -> Text.of(key(now.get()))).usable(() -> now.get() != Level.ADMIN || menu.operator)
                .tip(() -> List.of(Text.of(signals ? "comms.signals.tip" : "comms.mail.tip"), Text.of(key(now.get()) + ".tip").copy().withStyle(TextFormatting.GRAY)));
    }
    @Override boolean scrolled(double mx, double my, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, menu.blocked.size() - seen()));
        return true;
    }

    private void rename() {
        menu.send(PcMenu.RENAME, buf -> buf.writeUtf(typed.strip(), 32));
        menu.given = typed.strip();
    }
    private void erase() {
        if (sure == 0) sure = SURE;
        else if (menu.disk != null) menu.send(DesktopMenu.ERASE, buf -> buf.writeUUID(menu.disk));
    }

    @Override void tick() { if (sure > 0) sure--; }
    @Override boolean key(KeyEvent event) {
        if (name == null || !name.isFocused() || !event.isConfirmation() || typed == null) return false;
        rename();
        return true;
    }

    @Override void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.text(g, font, Text.of("os.settings.name"), x + 1, y, Theme.DIM);
        int top = y + Layout.LINE + Layout.BUTTON + 2 * Layout.GAP;
        int w = left();
        Theme.draw(g, "inset", x, top, w, Layout.note(4));
        Theme.text(g, font, Text.of("os.drive"), x + Layout.PAD, top + Layout.PAD, Theme.GOLD);
        Theme.text(g, font, Theme.fit(font, menu.drive, w - 2 * Layout.PAD), x + Layout.PAD, top + Layout.PAD + Layout.LINE, Theme.TEXT);
        Theme.text(g, font, Text.of("os.address", menu.address), x + Layout.PAD, top + Layout.PAD + 2 * Layout.LINE, Theme.DIM);
        Theme.text(g, font, Text.of("os.holds", menu.written, menu.mails), x + Layout.PAD, top + Layout.PAD + 3 * Layout.LINE, Theme.DIM);
        if (messages()) access(g);
    }

    private void access(GuiGraphicsExtractor g) {
        int left = rightX(), high = y + h - listY();
        Theme.text(g, font, Text.of("comms.access"), left + 1, y, Theme.DIM);
        Theme.text(g, font, Text.of("comms.mail"), left + 1, y + Layout.LINE + 3, Theme.TEXT);
        Theme.text(g, font, Text.of("comms.signals"), left + 1, y + Layout.LINE + Layout.BUTTON + Layout.SPLIT + 3, Theme.TEXT);
        Theme.text(g, font, Text.of("comms.blocked_players"), left + 1, listY() - Layout.LINE, Theme.DIM);
        Theme.draw(g, "inset", left, listY(), rightW(), high);
        scroll = Math.clamp(scroll, 0, Math.max(0, menu.blocked.size() - seen()));
        if (menu.blocked.isEmpty()) os.lines(g, left + Layout.PAD, listY() + Layout.PAD, rightW() - 2 * Layout.PAD, Math.max(1, (high - 2 * Layout.PAD) / Layout.LINE), Text.of("comms.blocked.none"), Theme.MUTED);
        int room = rightW() - Fonts.width(font, Text.of("comms.unblock")) - 10 - 2 * Layout.PAD;
        for (int i = 0; i < seen() && i + scroll < menu.blocked.size(); i++) Theme.text(g, font, Theme.fit(font, Component.literal(menu.blocked.get(i + scroll).name()), room), left + Layout.PAD, listY() + 3 + i * ROW + 3, Theme.TEXT);
    }
}
