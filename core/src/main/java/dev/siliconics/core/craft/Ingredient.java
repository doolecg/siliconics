package dev.siliconics.core.craft;

import dev.siliconics.core.ResKey;
import java.util.List;

/**
 * One input of a recipe. Any option will do, in order of preference, and options may be mixed.
 * {@code count} is the amount one run takes, in the units of the option (items, or thousandths of a bucket).
 */
public record Ingredient(List<ResKey> options, long count) {
    public Ingredient {
        options = List.copyOf(options);
        if (options.isEmpty() || count <= 0) throw new IllegalArgumentException("Empty ingredient: " + options + " x" + count);
    }
}
