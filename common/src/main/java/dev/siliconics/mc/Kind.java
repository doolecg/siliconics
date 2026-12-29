package dev.siliconics.mc;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * What newer versions call an item. Here one item can stand for several things, told apart by a number, such as the sixteen colours of
 * wool. Its id has that number at its end, {@code minecraft:wool:14}, unless it is 0.
 */
public record Kind(Item item, int data) {
    public static final Kind NONE = new Kind(Items.AIR, 0);

    public static Kind of(ItemStack s) { return s.isEmpty() ? NONE : new Kind(s.getItem(), s.getItem().getHasSubtypes() ? s.getMetadata() : 0); }
    /** The kind with this id, or {@link #NONE} when the game has none. */
    public static Kind of(ResourceLocation id) {
        String path = id.getPath();
        int colon = path.lastIndexOf(':'), data = 0;
        if (colon > 0) {
            try {
                data = Integer.parseInt(path.substring(colon + 1));
            } catch (NumberFormatException e) {
                return NONE;
            }
            id = new ResourceLocation(id.getNamespace(), path.substring(0, colon));
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        return item == Items.AIR || data != 0 && !item.getHasSubtypes() ? NONE : new Kind(item, data);
    }
    public boolean isEmpty() { return item == Items.AIR; }
    public ResourceLocation id() {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return data == 0 ? id : new ResourceLocation(id.getNamespace(), id.getPath() + ":" + data);
    }
    public ItemStack stack(int count) { return isEmpty() ? ItemStack.EMPTY : new ItemStack(item, count, data); }
    public boolean is(ItemStack s) { return equals(of(s)); }
}
