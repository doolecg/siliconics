package dev.siliconics.terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

/** What the crafting grid makes now. */
record GridCraft(RecipeHolder<CraftingRecipe> recipe, ItemStack result, CraftingInput.Positioned placed) {
    static @Nullable GridCraft of(ServerLevel level, Container grid) {
        List<ItemStack> cells = new ArrayList<>(TerminalAccess.GRID);
        for (int i = 0; i < TerminalAccess.GRID; i++) cells.add(grid.getItem(i));
        CraftingInput.Positioned placed = CraftingInput.ofPositioned(3, 3, cells);
        if (placed.input().isEmpty()) return null;
        Optional<RecipeHolder<CraftingRecipe>> found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, placed.input(), level);
        if (found.isEmpty()) return null;
        ItemStack result = found.get().value().assemble(placed.input(), level.registryAccess());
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
