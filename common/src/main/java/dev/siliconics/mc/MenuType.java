package dev.siliconics.mc;

import net.minecraft.entity.player.InventoryPlayer;

/** A kind of window. */
public final class MenuType<M extends net.minecraft.inventory.Container> {
    private final dev.siliconics.platform.Platform.MenuFactory<M> make;
    public MenuType(dev.siliconics.platform.Platform.MenuFactory<M> make) { this.make = make; }
    /** Client side: the window, from what the server sent along. */
    public M create(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { return make.create(id, inventory, extra); }
}
