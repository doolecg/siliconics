package dev.siliconics.mc;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.World;

/** The names of the registries. */
public final class Registries {
    private Registries() {}

    private static <T> ResourceKey<Registry<T>> key(String name) { return ResourceKey.createRegistryKey(new ResourceLocation(name)); }
    public static final ResourceKey<Registry<Block>> BLOCK = key("block");
    public static final ResourceKey<Registry<Item>> ITEM = key("item");
    public static final ResourceKey<Registry<Fluid>> FLUID = key("fluid");
    public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPE = key("entity_type");
    public static final ResourceKey<Registry<World>> DIMENSION = key("dimension");
    public static final ResourceKey<Registry<SoundEvent>> SOUND_EVENT = key("sound_event");
    public static final ResourceKey<Registry<ResourceLocation>> STRUCTURE = key("worldgen/structure");
    public static final ResourceKey<Registry<BlockEntityType<?>>> BLOCK_ENTITY_TYPE = key("block_entity_type");
    public static final ResourceKey<Registry<MenuType<?>>> MENU = key("menu");
    public static final ResourceKey<Registry<DataComponentType<?>>> DATA_COMPONENT_TYPE = key("data_component_type");
    public static final ResourceKey<Registry<RecipeType<?>>> RECIPE_TYPE = key("recipe_type");
    public static final ResourceKey<Registry<RecipeSerializer<?>>> RECIPE_SERIALIZER = key("recipe_serializer");
    public static final ResourceKey<Registry<CreativeModeTab>> CREATIVE_MODE_TAB = key("creative_mode_tab");

    @SuppressWarnings("unchecked")
    static <T> Registry<T> named(ResourceKey<? extends Registry<T>> key) {
        for (Registry<?> r : List.of(BuiltInRegistries.ITEM, BuiltInRegistries.BLOCK, BuiltInRegistries.FLUID, BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.RECIPE_TYPE))
            if (r.name.equals(key.location())) return (Registry<T>) r;
        throw new IllegalArgumentException("No registry " + key.location());
    }
}
