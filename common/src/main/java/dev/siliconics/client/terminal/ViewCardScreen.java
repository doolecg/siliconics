package dev.siliconics.client.terminal;

import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.ViewCardMenu;
import net.minecraft.entity.player.InventoryPlayer;

/** Sample slots of a view filter card above the player's inventory. */
final class ViewCardScreen extends SyncedScreen<ViewCardMenu> {
    ViewCardScreen(ViewCardMenu menu, InventoryPlayer inventory, Component title) { super(menu, inventory, title, ViewCardMenu.WIDTH, Layout.height(ViewCardMenu.PLAYER_Y)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
