package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.function.ToDoubleFunction;

/**
 * Turns a craft request into a {@link Plan}. The requested amount is always made new, even if some is stored.
 * Safe to call from any thread; interrupting that thread ends the call with a
 * {@link java.util.concurrent.CancellationException}.
 */
public final class Planner {
    private Planner() { }

    /** Takes recipes in book order. */
    public static Plan plan(ResKey want, long amount, Stock stock, RecipeBook book) {
        return better(new Search(new ResAmount(want, amount), stock, book, null).run(), stock, book, null);
    }

    /**
     * The search tries every way there is, but its work grows with the paths through the tree and it gives up on deep
     * ones. Where it gives up or falls short, a plan made from the totals may still do.
     */
    private static Plan better(Plan searched, Stock stock, RecipeBook book, ToDoubleFunction<Recipe> cost) {
        if (searched.canStart()) return searched;
        Plan totals;
        try {
            totals = Totals.plan(searched.want(), stock, book, cost);
        } catch (ArithmeticException e) {
            return searched;
        }
        if (totals == null) return searched;
        if (searched.gaveUp() || totals.canStart()) return totals;
        return shortfall(totals) < shortfall(searched) ? totals : searched;
    }

    /**
     * Tries the recipes that look cheapest first, {@code cost} being the price of one run. Never returns a plan
     * worse than {@link #plan}'s, but it is a greedy choice and not a proof that nothing cheaper exists.
     */
    public static Plan cheapest(ResKey want, long amount, Stock stock, RecipeBook book, ToDoubleFunction<Recipe> cost) {
        Plan byPrice = better(new Search(new ResAmount(want, amount), stock, book, cost).run(), stock, book, cost);
        Plan byBook = plan(want, amount, stock, book);
        if (byPrice.gaveUp() != byBook.gaveUp()) return byPrice.gaveUp() ? byBook : byPrice;
        int missing = Double.compare(shortfall(byPrice), shortfall(byBook));
        if (missing != 0) return missing < 0 ? byPrice : byBook;
        return price(byPrice, cost) <= price(byBook, cost) ? byPrice : byBook;
    }

    private static double shortfall(Plan plan) {
        return plan.missing().values().stream().mapToDouble(Long::doubleValue).sum();
    }

    private static double price(Plan plan, ToDoubleFunction<Recipe> cost) {
        return plan.steps().stream().mapToDouble(s -> cost.applyAsDouble(s.recipe()) * s.times()).sum();
    }
}
