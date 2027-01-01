package dev.siliconics.terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import dev.siliconics.mc.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

/** What the crafting grid makes now. */
record GridCraft(RecipeHolder<CraftingRecipe> recipe, ItemStack result, CraftingInput.Positioned placed) {
    static @Nullable GridCraft of(ServerLevel level, Container grid) { return of(level, grid, null); }

    /**
     * @param last what the grid made before. While the same kinds lie in it that recipe is tried first, as a search goes
     *             through every recipe there is, and a shift-click makes up to a stack one by one.
     */
    static @Nullable GridCraft of(ServerLevel level, Container grid, @Nullable GridCraft last) {
        List<ItemStack> cells = new ArrayList<>(TerminalAccess.GRID);
        for (int i = 0; i < TerminalAccess.GRID; i++) cells.add(grid.getItem(i).copy());
        CraftingInput.Positioned placed = CraftingInput.ofPositioned(3, 3, cells);
        if (placed.input().isEmpty()) return null;
        // A mod's recipe asks for a grid of this version, which the trimmed input is too.
        Optional<RecipeHolder<CraftingRecipe>> found = level.getRecipeManager()
                .<net.minecraft.world.inventory.CraftingContainer, CraftingRecipe>getRecipeFor(RecipeType.CRAFTING, placed.input(), level, last != null && last.holds(placed.input()) ? last.recipe.id() : null)
                .map(p -> new RecipeHolder<>(p.getFirst(), p.getSecond()));
        if (found.isEmpty()) return null;
        ItemStack result = found.get().value().assemble(placed.input(), level.registryAccess());
        return result.isEmpty() ? null : new GridCraft(found.get(), result, placed);
    }

    /** Whether the same kinds lie in the same places, in whatever number. */
    private boolean holds(CraftingInput now) {
        CraftingInput was = placed.input();
        if (was.width() != now.width() || was.height() != now.height()) return false;
        for (int i = 0; i < was.size(); i++) if (!ItemStack.isSameItemSameTags(was.getItem(i), now.getItem(i))) return false;
        return true;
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
