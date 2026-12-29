package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.jspecify.annotations.Nullable;

/** Every recipe: those of the game's crafting table, and those of the mod's machines, which are read from its jar and the config folder. */
public final class RecipeManager {
    public static final RecipeManager INSTANCE = new RecipeManager();
    private final Map<RecipeType<?>, List<RecipeHolder<?>>> own = new LinkedHashMap<>();
    private volatile @Nullable List<RecipeHolder<?>> all;
    private RecipeManager() {}

    /** Puts these in place of what was there of this kind. */
    public synchronized void fill(RecipeType<?> type, List<RecipeHolder<?>> recipes) { own.put(type, List.copyOf(recipes)); all = null; }
    /** Forgets what was gathered, for when the game's recipes changed. */
    public void changed() { all = null; }

    /** The same object until a recipe changes, so that others may remember what they made of it. */
    public Collection<RecipeHolder<?>> getRecipes() {
        List<RecipeHolder<?>> now = all;
        if (now != null) return now;
        synchronized (this) {
            List<RecipeHolder<?>> out = new ArrayList<>();
            for (IRecipe r : ForgeRegistries.RECIPES.getValuesCollection()) out.add(new RecipeHolder<>(r.getRegistryName(), r instanceof OwnRecipe o ? o.of : GameRecipe.wrap(r)));
            own.values().forEach(out::addAll);
            return all = Collections.unmodifiableList(out);
        }
    }
    public Optional<RecipeHolder<?>> byKey(ResourceLocation id) { return getRecipes().stream().filter(h -> h.id().equals(id)).findFirst(); }
    @SuppressWarnings("unchecked")
    public <T extends Recipe<?>> List<RecipeHolder<T>> getAllRecipesFor(RecipeType<T> type) {
        if (type == RecipeType.CRAFTING) return (List<RecipeHolder<T>>) (List<?>) getRecipes().stream().filter(h -> h.value().getType() == type).toList();
        return (List<RecipeHolder<T>>) (List<?>) own.getOrDefault(type, List.of());
    }
    @SuppressWarnings("unchecked")
    public <I extends RecipeInput, T extends Recipe<I>> Optional<RecipeHolder<T>> getRecipeFor(RecipeType<T> type, I in, World level) {
        if (type == RecipeType.CRAFTING) {
            IRecipe found = in.isEmpty() ? null : CraftingManager.findMatchingRecipe(((CraftingInput) (Object) in).grid(), level);
            return found == null ? Optional.empty() : Optional.of(new RecipeHolder<>(found.getRegistryName(), (T) (Object) (found instanceof OwnRecipe o ? o.of : GameRecipe.wrap(found))));
        }
        for (RecipeHolder<T> h : getAllRecipesFor(type)) if (h.value().matches(in, level)) return Optional.of(h);
        return Optional.empty();
    }
    /** Remembers the last recipe that fitted, which is nearly always the next one too. */
    public interface CachedCheck<I extends RecipeInput, T extends Recipe<I>> { Optional<RecipeHolder<T>> getRecipeFor(I in, World level); }
    public static <I extends RecipeInput, T extends Recipe<I>> CachedCheck<I, T> createCheck(RecipeType<T> type) {
        return new CachedCheck<>() {
            private @Nullable RecipeHolder<T> last;
            @Override public Optional<RecipeHolder<T>> getRecipeFor(I in, World level) {
                if (last != null && INSTANCE.getAllRecipesFor(type).contains(last) && last.value().matches(in, level)) return Optional.of(last);
                Optional<RecipeHolder<T>> found = INSTANCE.getRecipeFor(type, in, level);
                last = found.orElse(null);
                return found;
            }
        };
    }
}
