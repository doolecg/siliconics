package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.CryostatMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The slots of a cryostat without a whole shell, and what is missing. */
final class CryostatScreen extends SyncedScreen<CryostatMenu> {
    private static final int LEFT = 8, WIDE = 160;

    CryostatScreen(CryostatMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 176); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.text(g, font, Text.of("cryostat.slot_qpu"), CryostatMenu.QPU_X, CryostatMenu.SLOT_Y - 11, Theme.DIM);
        Theme.text(g, font, Text.of("cryostat.slot_drives"), CryostatMenu.DRIVES_X, CryostatMenu.SLOT_Y - 11, Theme.DIM);
        // The further the coolant has run, the colder it is.
        Diagram.COOLANT.draw(g, LEFT, 55, 1 - menu.kelvin / Cryostat.WARM);
        Theme.text(g, font, Text.of("cryostat.kelvin", Text.number(menu.kelvin)), LEFT, 68, Theme.TEXT);
        int y = 79;
        for (var line : font.split(menu.fault, WIDE).stream().limit(1).toList()) g.text(font, line, LEFT, y, Theme.WARN, false);
    }
}
