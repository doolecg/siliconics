package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.CryostatMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The slots of a cryostat without a whole shell, and what is missing. */
final class CryostatScreen extends SyncedScreen<CryostatMenu> {
    private static final int WIDTH = 176;

    CryostatScreen(CryostatMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.height(CryostatMenu.PLAYER_Y)); }

    @Override protected boolean quantum() { return true; }

    @Override protected void build() { light(Text.of("light.cold"), () -> menu.kelvin < Cryostat.WARM ? Theme.Level.LINK : Theme.Level.OFF, () -> List.of(kelvin())); }
    private Component kelvin() { return Text.of("cryostat.kelvin", Text.number(menu.kelvin)); }

    @Override protected List<Component> emptySlot(Slot slot) { return slot.index < Cryostat.WORLDS ? List.of(Text.of(slot.index == Cryostat.QPU ? "fits.qpu" : "fits.cold_drive")) : List.of(); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.text(g, font, Text.of("cryostat.slot_qpu"), CryostatMenu.QPU_X, Layout.TOP + 1, Theme.DIM);
        Theme.text(g, font, Text.of("cryostat.slot_drives"), CryostatMenu.DRIVES_X, Layout.TOP + 1, Theme.DIM);
        Theme.textRight(g, font, kelvin(), WIDTH - Layout.WORDS, CryostatMenu.SLOT_Y + 4, Theme.TEXT);
        // The further the coolant has run, the colder it is.
        Diagram.COOLANT.draw(g, Layout.WORDS, CryostatMenu.COIL_Y, 1 - menu.kelvin / Cryostat.WARM);
        note(g, Layout.MARGIN, CryostatMenu.NOTE_Y, Layout.NINE, 2, menu.fault, Theme.WARN);
    }
}
