package dev.siliconics.mc;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.jspecify.annotations.Nullable;

/** The registries of the game and of Forge under the names of newer versions. */
public final class BuiltInRegistries {
    private BuiltInRegistries() {}

    private static class Forge<T extends IForgeRegistryEntry<T>> extends Registry<T> {
        private final Supplier<IForgeRegistry<T>> of;
        private final @Nullable Supplier<T> none;
        Forge(String name, Supplier<IForgeRegistry<T>> of, @Nullable Supplier<T> none) { super(new ResourceLocation(name)); this.of = of; this.none = none; }
        @Override public @Nullable ResourceLocation getKey(T value) { return value.getRegistryName(); }
        @Override public Optional<T> getOptional(ResourceLocation id) { return of.get().containsKey(id) ? Optional.of(of.get().getValue(id)) : Optional.empty(); }
        @Override public Set<ResourceLocation> keySet() { return of.get().getKeys(); }
        @Override protected @Nullable T fallback() { return none == null ? null : none.get(); }
    }

    public static final Registry<Item> ITEM = new Forge<>("item", () -> ForgeRegistries.ITEMS, () -> Items.AIR);
    public static final Registry<Block> BLOCK = new Forge<>("block", () -> ForgeRegistries.BLOCKS, () -> Blocks.AIR);
    public static final Registry<EntityType<?>> ENTITY_TYPE = new Registry<EntityType<?>>(new ResourceLocation("entity_type")) {
        @Override public ResourceLocation getKey(EntityType<?> value) { return value.id(); }
        @Override public Optional<EntityType<?>> getOptional(ResourceLocation id) { return ForgeRegistries.ENTITIES.containsKey(id) ? Optional.of(new EntityType<>(id)) : Optional.empty(); }
        @Override public Set<ResourceLocation> keySet() { return ForgeRegistries.ENTITIES.getKeys(); }
    };
    public static final Registry<Fluid> FLUID = new Registry<>(new ResourceLocation("fluid")) {
        @Override public ResourceLocation getKey(Fluid value) { return value.id(); }
        @Override public Optional<Fluid> getOptional(ResourceLocation id) { return Fluid.byId(id); }
        @Override public Set<ResourceLocation> keySet() { return Fluid.ids(); }
        @Override protected Fluid fallback() { return Fluids.EMPTY; }
    };
    /** What the mod registers itself, of kinds that 1.12.2 has no registry for. */
    public static final class Own<T> extends Registry<T> {
        private final Map<ResourceLocation, T> byId = new LinkedHashMap<>();
        private final Map<T, ResourceLocation> ids = new IdentityHashMap<>();
        Own(String name) { super(new ResourceLocation(name)); }
        public void register(ResourceLocation id, T value) { byId.put(id, value); ids.put(value, id); }
        @Override public @Nullable ResourceLocation getKey(T value) { return ids.get(value); }
        @Override public Optional<T> getOptional(ResourceLocation id) { return Optional.ofNullable(byId.get(id)); }
        @Override public Set<ResourceLocation> keySet() { return Collections.unmodifiableSet(byId.keySet()); }
    }
    public static final Own<BlockEntityType<?>> BLOCK_ENTITY_TYPE = new Own<>("block_entity_type");
    public static final Own<RecipeType<?>> RECIPE_TYPE = new Own<>("recipe_type");
    public static final Own<MenuType<?>> MENU = new Own<>("menu");
    public static final Own<DataComponentType<?>> DATA_COMPONENT_TYPE = new Own<>("data_component_type");
    public static final Own<RecipeSerializer<?>> RECIPE_SERIALIZER = new Own<>("recipe_serializer");
    static { RECIPE_TYPE.register(new ResourceLocation("crafting"), RecipeType.CRAFTING); }
}
