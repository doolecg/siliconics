package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.computer.PcMenu;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The name of a computer, and the drive that all of this is on. */
final class SettingsApp extends App {
    /** Ticks in which a second click erases the drive. */
    private static final int SURE = 60;
    private @Nullable TextField name;
    private @Nullable String typed;
    private int sure;

    SettingsApp(DesktopScreen os) { super(os); }

    @Override Component figure() { return Component.literal(menu.address); }

    @Override void build() {
        Component save = Text.of("os.settings.save");
        int wide = font.width(save) + 12, room = Math.min(w, 220);
        name = os.type(x, y + Layout.LINE, room - wide - Layout.SPLIT, Text.of("os.settings.name"));
        name.setMaxLength(32);
        name.setHint(Text.of("os.settings.name.hint"));
        name.setValue(typed == null ? menu.given : typed);
        name.setResponder(text -> typed = text);
        os.put(x + room - wide, y + Layout.LINE, wide, Layout.BUTTON, save, this::rename).usable(() -> typed != null && !typed.strip().equals(menu.given));
        os.put(x, y + h - Layout.BUTTON, Math.min(w, 140), Layout.BUTTON, Text.of("os.settings.erase"), this::erase).danger()
                .label(() -> Text.of(sure > 0 ? "os.settings.erase.sure" : "os.settings.erase")).tip(() -> List.of(Text.of("os.settings.erase.tip")));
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
        Theme.draw(g, "inset", x, top, w, Layout.note(4));
        Theme.text(g, font, Text.of("os.drive"), x + Layout.PAD, top + Layout.PAD, Theme.GOLD);
        Theme.text(g, font, Theme.fit(font, menu.drive, w - 2 * Layout.PAD), x + Layout.PAD, top + Layout.PAD + Layout.LINE, Theme.TEXT);
        Theme.text(g, font, Text.of("os.address", menu.address), x + Layout.PAD, top + Layout.PAD + 2 * Layout.LINE, Theme.DIM);
        Theme.text(g, font, Text.of("os.jobs", menu.written), x + Layout.PAD, top + Layout.PAD + 3 * Layout.LINE, Theme.DIM);
    }
}
