package dev.siliconics.mc;

import com.mojang.serialization.MapCodec;

public interface RecipeSerializer<T extends Recipe<?>> { MapCodec<T> codec(); StreamCodec<RegistryFriendlyByteBuf, T> streamCodec(); }
