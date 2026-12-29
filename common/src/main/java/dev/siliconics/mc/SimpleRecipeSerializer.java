package dev.siliconics.mc;

import com.mojang.serialization.MapCodec;

/** A recipe serializer made of its two codecs. */
public record SimpleRecipeSerializer<T extends Recipe<?>>(MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) implements RecipeSerializer<T> {}
