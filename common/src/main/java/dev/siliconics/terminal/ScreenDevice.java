package dev.siliconics.terminal;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A small screen on the network. It draws a few watts and is dead without them. */
abstract class ScreenDevice extends NetDevice {
    private final Consumer<Boolean> look;
    private boolean lit;

    ScreenDevice(BlockEntity host, int slot, Consumer<Boolean> look) {
        super(host, slot);
        this.look = look;
    }

    @Override public boolean on() { return lit || wants() <= 0; }
    @Override public double wants() { return Terminals.WATTS.get(); }
    @Override public void powered(double watts) {
        boolean now = holds(watts, lit);
        if (now == lit) return;
        lit = now;
        changed();
        look.accept(now);
    }

    /** Opens a screen for someone who may look at this network. */
    final boolean show(ServerPlayer player, MenuConstructor menu, Consumer<RegistryFriendlyByteBuf> extra) {
        if (!networks().allows(player, id(), Right.VIEW)) {
            player.displayClientMessage(Component.translatable("siliconics.refused.view"), true);
            return true;
        }
        Platform.GET.openMenu(player, new SimpleMenuProvider(menu, name()), extra);
        SyncedMenu.opened(player, this);
        return true;
    }
}
