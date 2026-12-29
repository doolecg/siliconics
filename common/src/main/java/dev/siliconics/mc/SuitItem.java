package dev.siliconics.mc;

import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/** A piece of the clean suit. It protects as little as leather and is mended with what a tag names. */
public final class SuitItem extends ItemArmor {
    private static final ItemArmor.ArmorMaterial SUIT = net.minecraftforge.common.util.EnumHelper.addArmorMaterial("SILICONICS_CLEAN_SUIT", "siliconics:clean_suit", 8, new int[] {1, 1, 2, 1}, 8,
            net.minecraft.init.SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0);
    private final TagKey<Item> mends;
    public SuitItem(EntityEquipmentSlot slot, TagKey<Item> mends) { super(SUIT, 0, slot); this.mends = mends; }
    @Override public boolean getIsRepairable(ItemStack suit, ItemStack with) { return Stacks.is(with, mends); }
    @Override public String getTranslationKey() { ResourceLocation id = getRegistryName(); return id == null ? super.getTranslationKey() : "item." + id.getNamespace() + "." + id.getPath(); }
    @Override public String getTranslationKey(ItemStack stack) { return getTranslationKey(); }
    @Override public String getItemStackDisplayName(ItemStack stack) { return Component.translatable(getTranslationKey()).getString(); }
}
