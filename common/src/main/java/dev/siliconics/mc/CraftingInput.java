package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;

/** A crafting grid trimmed to what lies in it, as newer versions hand it to a recipe. */
public record CraftingInput(int width, int height, List<ItemStack> items) implements RecipeInput, CraftingContainer {
    /** The trimmed grid and where its first cell was. */
    public record Positioned(CraftingInput input, int left, int top) {}

    public static CraftingInput of(int width, int height, List<ItemStack> items) { return ofPositioned(width, height, items).input(); }

    public static Positioned ofPositioned(int width, int height, List<ItemStack> items) {
        int left = width, right = -1, top = height, bottom = -1;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) if (!items.get(y * width + x).isEmpty()) {
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
        }
        if (right < 0) return new Positioned(new CraftingInput(0, 0, List.of()), 0, 0);
        List<ItemStack> cut = new ArrayList<>();
        for (int y = top; y <= bottom; y++) for (int x = left; x <= right; x++) cut.add(items.get(y * width + x));
        return new Positioned(new CraftingInput(right - left + 1, bottom - top + 1, cut), left, top);
    }

    @Override public int size() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int index) { return index < 0 || index >= items.size() ? ItemStack.EMPTY : items.get(index); }
    @Override public int getWidth() { return width; }
    @Override public int getHeight() { return height; }
    @Override public List<ItemStack> getItems() { return items; }
    @Override public void fillStackedContents(StackedContents contents) { items.forEach(contents::accountSimpleStack); }
}
