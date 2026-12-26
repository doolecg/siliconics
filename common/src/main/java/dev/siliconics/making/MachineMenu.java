package dev.siliconics.making;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The menu of a machine with slots and an energy buffer. */
public abstract class MachineMenu extends SyncedMenu {
    private final Container inside;
    /** Null on the client, which only shows what the server says. */
    private final @Nullable MachineEntity machine;

    public long stored, capacity;

    protected MachineMenu(MenuType<?> type, int id, Inventory inventory, Container inside, @Nullable MachineEntity machine) {
        super(type, id, inventory);
        this.inside = inside;
        this.machine = machine;
    }

    protected final boolean may(Right right) { return machine == null || player instanceof ServerPlayer p && machine.allows(p, right); }

    protected final void machineSlot(int index, int x, int y, Slot.Section section, Predicate<ItemStack> takes) {
        addSlot(new Slot(inside, index, x, y, section) {
            @Override public boolean mayPlace(ItemStack stack) { return takes.test(stack) && may(Right.INSERT); }
            @Override public boolean mayPickup(Player who) { return may(Right.TAKE); }
        });
    }

    @Override public boolean stillValid(Player player) { return inside.stillValid(player); }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
