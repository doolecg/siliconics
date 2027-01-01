package dev.siliconics.mc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/** A recipe serializer made of its two codecs, as newer lines build one. */
public record SimpleRecipeSerializer<T extends Recipe<?>>(MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) implements RecipeSerializer<T> {
    @Override public T fromJson(ResourceLocation id, JsonObject json) {
        T recipe = codec.codec().parse(JsonOps.INSTANCE, json).getOrThrow(false, e -> {});
        if (recipe == null) throw new JsonParseException("No recipe in " + id);
        OwnRecipe.IDS.put(recipe, id);
        return recipe;
    }
    @Override public T fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        T recipe = streamCodec.decode(new RegistryFriendlyByteBuf(buf, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
        OwnRecipe.IDS.put(recipe, id);
        return recipe;
    }
    @Override public void toNetwork(FriendlyByteBuf buf, T recipe) {
        streamCodec.encode(new RegistryFriendlyByteBuf(buf, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)), recipe);
    }
}
