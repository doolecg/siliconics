package dev.siliconics.overlay;

import dev.siliconics.core.security.Right;
import dev.siliconics.network.Networks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;

/** Who is looking, and at which spot. The spot tells apart things that share one block, such as the units in a rack. */
public record Look(ServerPlayer player, BlockHitResult hit) {
    public Networks networks() { return Networks.of(player.level().getServer()); }

    public boolean mayView(long device) { return networks().allows(player, device, Right.VIEW); }

    /** The name its owner gave a device, or only what kind of thing it is for someone without the right to view it. */
    public Component name(long device) {
        Networks.Entry entry = networks().entry(device);
        if (entry == null) return Component.translatable("siliconics.overlay.unknown_device");
        return entry.name().isEmpty() || !mayView(device) ? Component.translatable(entry.kind()) : Component.literal(entry.name());
    }
}
