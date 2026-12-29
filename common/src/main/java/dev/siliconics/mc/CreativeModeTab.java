package dev.siliconics.mc;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

public final class CreativeModeTab extends CreativeTabs {
    private final Component title;
    private final Supplier<ItemStack> icon;
    private final Consumer<Consumer<ItemStack>> items;
    public CreativeModeTab(String name, Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items) { super(name); this.title = title; this.icon = icon; this.items = items; }
    @Override public ItemStack createIcon() { return icon.get(); }
    @Override public String getTranslationKey() { return title.getString(); }
    @Override public void displayAllRelevantItems(NonNullList<ItemStack> out) { items.accept(out::add); }
}
