package dev.siliconics.core.craft;

/**
 * Runs of one recipe. In a plan every ingredient of {@code recipe} has exactly one option, the one chosen, and the
 * same key may appear in more than one ingredient.
 */
public record Step(Recipe recipe, long times) {
}
