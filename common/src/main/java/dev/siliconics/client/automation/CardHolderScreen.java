package dev.siliconics.client.automation;

import dev.siliconics.automation.CardHolderMenu;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The slots of a card holder. */
public final class CardHolderScreen extends SyncedScreen<CardHolderMenu> {
    public CardHolderScreen(CardHolderMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, Layout.height(CardHolderMenu.PLAYER_Y)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
