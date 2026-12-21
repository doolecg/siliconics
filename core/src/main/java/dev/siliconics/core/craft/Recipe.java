package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import java.util.List;

/**
 * One run of a recipe. {@code extras} are by-products and returned containers. A {@code fabricated} recipe is made
 * by a fabricator in the network; any other is made by the group of machine cards named {@code maker}.
 */
public record Recipe(String id, ResAmount result, List<Ingredient> inputs, List<ResAmount> extras, String maker,
        boolean fabricated) {
    public Recipe {
        inputs = List.copyOf(inputs);
        extras = List.copyOf(extras);
        if (result.amount() <= 0) throw new IllegalArgumentException("Recipe " + id + " makes nothing");
    }
}
