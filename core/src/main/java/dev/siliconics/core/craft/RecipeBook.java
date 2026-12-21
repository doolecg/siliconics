package dev.siliconics.core.craft;

import dev.siliconics.core.ResKey;
import java.util.List;

public interface RecipeBook {
    /** Recipes whose result is {@code key}, most preferred first. */
    List<Recipe> making(ResKey key);
}
