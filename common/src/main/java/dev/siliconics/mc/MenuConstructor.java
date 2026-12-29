package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import org.jspecify.annotations.Nullable;

@FunctionalInterface
public interface MenuConstructor { net.minecraft.inventory.@Nullable Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player); }
