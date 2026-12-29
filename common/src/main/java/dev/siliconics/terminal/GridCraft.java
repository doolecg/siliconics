package dev.siliconics.terminal;

import dev.siliconics.mc.CraftingInput;
import dev.siliconics.mc.CraftingRecipe;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RecipeType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** What the crafting grid makes now. */
record GridCraft(RecipeHolder<CraftingRecipe> recipe, ItemStack result, CraftingInput.Positioned placed) {
    static @Nullable GridCraft of(WorldServer level, IInventory grid) {
        List<ItemStack> cells = new ArrayList<>(TerminalAccess.GRID);
        for (int i = 0; i < TerminalAccess.GRID; i++) cells.add(grid.getStackInSlot(i));
        CraftingInput.Positioned placed = CraftingInput.ofPositioned(3, 3, cells);
        if (placed.input().isEmpty()) return null;
        Optional<RecipeHolder<CraftingRecipe>> found = Levels.getRecipeManager(level).getRecipeFor(RecipeType.CRAFTING, placed.input(), level);
        if (found.isEmpty()) return null;
        ItemStack result = found.get().value().assemble(placed.input(), Levels.registryAccess(level));
        return result.isEmpty() ? null : new GridCraft(found.get(), result, placed);
    }

    /** What stays behind, one stack for each cell of the grid. */
    List<ItemStack> remainders() {
        List<ItemStack> out = new ArrayList<>(java.util.Collections.nCopies(TerminalAccess.GRID, ItemStack.EMPTY));
        CraftingInput input = placed.input();
        var left = recipe.value().getRemainingItems(input);
        for (int y = 0; y < input.height(); y++) for (int x = 0; x < input.width(); x++) {
            out.set((y + placed.top()) * 3 + x + placed.left(), left.get(y * input.width() + x));
        }
        return out;
    }
}
