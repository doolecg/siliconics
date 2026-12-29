package dev.siliconics.mc;

import net.minecraft.block.Block;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/** The item of the clean door, which takes two blocks. */
public final class DoorItem extends ItemDoor {
    public DoorItem(Block door) { super(door); }
    @Override public String getTranslationKey() { ResourceLocation id = getRegistryName(); return id == null ? super.getTranslationKey() : "block." + id.getNamespace() + "." + id.getPath(); }
    @Override public String getTranslationKey(ItemStack stack) { return getTranslationKey(); }
    @Override public String getItemStackDisplayName(ItemStack stack) { return Component.translatable(getTranslationKey()).getString(); }
}
