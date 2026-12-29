package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;

public record SimpleMenuProvider(MenuConstructor menu, Component title) implements MenuProvider {
    @Override public net.minecraft.inventory.Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return menu.createMenu(id, inventory, player); }
}
