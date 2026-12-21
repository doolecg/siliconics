package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Small recipe books and stocks for the tests. */
final class Books {
    final List<Recipe> recipes = new ArrayList<>();
    private final Map<ResKey, List<Recipe>> byResult = new HashMap<>();

    static ResKey key(String id) { return ResKey.item(id); }
    static ResAmount amount(String id, long n) { return new ResAmount(key(id), n); }
    static Ingredient in(long count, String... options) {
        return new Ingredient(Arrays.stream(options).map(Books::key).toList(), count);
    }

    Recipe add(Recipe recipe) {
        recipes.add(recipe);
        byResult.computeIfAbsent(recipe.result().key(), k -> new ArrayList<>()).add(recipe);
        return recipe;
    }

    Recipe craft(String id, String result, long made, Ingredient... inputs) {
        return add(new Recipe(id, amount(result, made), List.of(inputs), List.of(), "", true));
    }

    Recipe machine(String id, String maker, String result, long made, Ingredient... inputs) {
        return add(new Recipe(id, amount(result, made), List.of(inputs), List.of(), maker, false));
    }

    RecipeBook book() { return k -> byResult.getOrDefault(k, List.of()); }

    static Map<ResKey, Long> map(Object... pairs) {
        Map<ResKey, Long> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put(key((String) pairs[i]), ((Number) pairs[i + 1]).longValue());
        return map;
    }

    static Stock stock(Map<ResKey, Long> map) { return k -> map.getOrDefault(k, 0L); }
    static Stock stock(Object... pairs) { return stock(map(pairs)); }
}
