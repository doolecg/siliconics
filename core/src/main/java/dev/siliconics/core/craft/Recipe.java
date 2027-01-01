package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * One run of a recipe. {@code extras} are by-products and returned containers. A {@code fabricated} recipe is made
 * by a fabricator in the network; any other is made by the group of machine cards named {@code maker}.
 *
 * <p>{@code setting} is a number the machine is set to before the ingredients go in, such as a dial: more than 0 sets it, 0
 * sets it to none, and {@link #LEAVE} does not touch it. What stands for a setting is not an ingredient and is never planned.
 */
public record Recipe(String id, ResAmount result, List<Ingredient> inputs, List<ResAmount> extras, String maker,
        boolean fabricated, int setting) {
    public static final int LEAVE = -1;

    public Recipe {
        inputs = List.copyOf(inputs);
        extras = List.copyOf(extras);
        if (result.amount() <= 0) throw new IllegalArgumentException("Recipe " + id + " makes nothing");
    }

    public Recipe(String id, ResAmount result, List<Ingredient> inputs, List<ResAmount> extras, String maker, boolean fabricated) {
        this(id, result, inputs, extras, maker, fabricated, LEAVE);
    }

    /** The number the machine must be set to for the ingredients to make this, with 0 where it must be set to none. */
    public int asks() { return Math.max(0, setting); }

    /**
     * This recipe with what stands for a setting taken out of its inputs, and of what comes back, and its number noted
     * instead. One that names two different numbers is left as it is, as a machine can only be set to one.
     *
     * @param number the setting that a key stands for, or 0 if it is an ingredient like any other
     */
    public Recipe apart(ToIntFunction<ResKey> number) {
        int found = 0;
        List<Ingredient> kept = new ArrayList<>(inputs.size());
        List<ResAmount> back = new ArrayList<>(extras);
        for (Ingredient in : inputs) {
            ResKey key = in.options().getFirst();
            int n = number.applyAsInt(key);
            if (n <= 0) {
                kept.add(in);
                continue;
            }
            if (found != 0 && found != n) return this;
            found = n;
            long left = in.count();
            for (int i = 0; i < back.size() && left > 0; i++) {
                ResAmount extra = back.get(i);
                if (!extra.key().equals(key)) continue;
                long taken = Math.min(left, extra.amount());
                left -= taken;
                if (taken == extra.amount()) back.remove(i--);
                else back.set(i, new ResAmount(key, extra.amount() - taken));
            }
        }
        return new Recipe(id, result, kept, back, maker, fabricated, found);
    }
}
