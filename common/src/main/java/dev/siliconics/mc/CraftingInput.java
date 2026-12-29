package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;

/** What lies in a crafting grid, without the empty rows and columns around it. */
public record CraftingInput(int width, int height, List<ItemStack> items) implements RecipeInput {
    public record Positioned(CraftingInput input, int left, int top) {}
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public int size() { return items.size(); }
    public static Positioned ofPositioned(int width, int height, List<ItemStack> cells) {
        int left = width, right = -1, top = height, bottom = -1;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) if (!cells.get(y * width + x).isEmpty()) { left = Math.min(left, x); right = Math.max(right, x); top = Math.min(top, y); bottom = Math.max(bottom, y); }
        if (right < 0) return new Positioned(new CraftingInput(0, 0, List.of()), 0, 0);
        List<ItemStack> out = new ArrayList<>();
        for (int y = top; y <= bottom; y++) for (int x = left; x <= right; x++) out.add(cells.get(y * width + x));
        return new Positioned(new CraftingInput(right - left + 1, bottom - top + 1, out), left, top);
    }
    static CraftingInput of(InventoryCrafting grid) {
        List<ItemStack> cells = new ArrayList<>();
        for (int i = 0; i < grid.getSizeInventory(); i++) cells.add(grid.getStackInSlot(i));
        return ofPositioned(grid.getWidth(), grid.getHeight(), cells).input;
    }
    /** The same in a grid of the game, three by three. */
    InventoryCrafting grid() {
        InventoryCrafting out = new InventoryCrafting(new net.minecraft.inventory.Container() {
            @Override public boolean canInteractWith(EntityPlayer player) { return false; }
            @Override public void onCraftMatrixChanged(IInventory box) {}
        }, 3, 3);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) out.setInventorySlotContents(y * 3 + x, items.get(y * width + x).copy());
        return out;
    }
}
