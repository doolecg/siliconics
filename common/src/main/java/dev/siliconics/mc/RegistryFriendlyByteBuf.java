package dev.siliconics.mc;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;

/** A packet buffer that knows the registries of the game it is for. */
public final class RegistryFriendlyByteBuf extends FriendlyByteBuf {
    private final RegistryAccess registries;

    public RegistryFriendlyByteBuf(ByteBuf data, RegistryAccess registries) {
        super(data);
        this.registries = registries;
    }

    public RegistryAccess registryAccess() { return registries; }
}
