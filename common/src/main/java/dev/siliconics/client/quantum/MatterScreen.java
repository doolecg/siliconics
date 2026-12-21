package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.quantum.MatterMenu;
import dev.siliconics.quantum.Quantum;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The condenser, the scanner and the replicator: slots, a drawing of the work and one line. */
final class MatterScreen extends SyncedScreen<MatterMenu> {
    private static final int LEFT = 8, WIDE = 160;

    MatterScreen(MatterMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 176); }

    @Override protected void build() {
        ejector(0, () -> menu.eject, () -> menu.send(MatterMenu.SIDE));
        if (menu.keeps) button(126, 70, 42, 16, Text.of("matter.eject"), () -> menu.send(MatterMenu.EJECT)).usable(() -> menu.held > 0);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int top = MatterMenu.SLOT_Y - 12;
        if (menu.getType() == Quantum.CONDENSER_MENU.get()) {
            Diagram.CONDENSER.draw(g, 43, top, menu.progress);
            // The jaws close until the matter is made, then open to let it out.
            int shut = (int) Math.round(5 * Math.clamp(menu.progress < 0.8 ? (menu.progress - 0.3) / 0.3 : (1 - menu.progress) / 0.2, 0, 1));
            Theme.draw(g, "jaw_top", 78, top + shut);
            Theme.draw(g, "jaw_bottom", 78, top + 30 - shut);
        } else (menu.getType() == Quantum.SCANNER_MENU.get() ? Diagram.SCANNER : Diagram.REPLICATOR).draw(g, 61, top, menu.progress);
        int colour = switch (menu.status) {
            case WORKING -> Theme.OK;
            case IDLE -> Theme.DIM;
            case REFUSED -> Theme.BAD;
            default -> Theme.WARN;
        };
        Theme.text(g, font, Theme.fit(font, Text.of("matter.status." + menu.status.name().toLowerCase(java.util.Locale.ROOT)), WIDE), LEFT, 60, colour);
        if (menu.needed > 0) {
            String key = menu.getType() == Quantum.REPLICATOR_MENU.get() ? "matter.pellets" : "matter.items";
            Theme.text(g, font, Text.of(key, Text.count(menu.held), Text.count(menu.needed)), LEFT, 74, Theme.TEXT);
        }
    }
}
