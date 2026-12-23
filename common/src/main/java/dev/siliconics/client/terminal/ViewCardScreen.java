package dev.siliconics.client.terminal;

import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.ViewCardMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Sample slots of a view filter card above the player's inventory. */
final class ViewCardScreen extends SyncedScreen<ViewCardMenu> {
    ViewCardScreen(ViewCardMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, ViewCardMenu.WIDTH, Layout.height(ViewCardMenu.PLAYER_Y)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
