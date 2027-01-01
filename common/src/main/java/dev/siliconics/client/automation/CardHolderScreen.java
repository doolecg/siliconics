package dev.siliconics.client.automation;

import dev.siliconics.Text;
import dev.siliconics.automation.CardHolder;
import dev.siliconics.automation.CardHolderMenu;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The slots of a card holder. */
public final class CardHolderScreen extends SyncedScreen<CardHolderMenu> {
    public CardHolderScreen(CardHolderMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, Layout.height(CardHolderMenu.PLAYER_Y)); }

    @Override protected List<Component> emptySlot(Slot slot) { return slot.index < CardHolder.SLOTS ? List.of(Text.of("fits.holder")) : List.of(); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
