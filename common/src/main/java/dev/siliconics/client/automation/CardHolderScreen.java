package dev.siliconics.client.automation;

import dev.siliconics.automation.CardHolderMenu;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import net.minecraft.entity.player.InventoryPlayer;

/** The slots of a card holder. */
public final class CardHolderScreen extends SyncedScreen<CardHolderMenu> {
    public CardHolderScreen(CardHolderMenu menu, InventoryPlayer inventory, Component title) { super(menu, inventory, title, 176, Layout.height(CardHolderMenu.PLAYER_Y)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
