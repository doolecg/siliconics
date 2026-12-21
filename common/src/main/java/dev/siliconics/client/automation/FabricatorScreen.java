package dev.siliconics.client.automation;

import dev.siliconics.Text;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The nine recipe sticks of a fabricator. */
public final class FabricatorScreen extends SyncedScreen<FabricatorMenu> {
    public FabricatorScreen(FabricatorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 172); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.text(g, font, Theme.fit(font, Text.of("fabricator.sticks"), 52), 8, FabricatorMenu.TOP + 4, Theme.DIM);
    }
}
