package dev.siliconics.wifi;

import dev.siliconics.Text;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.Lending;
import dev.siliconics.terminal.TerminalAccess;
import dev.siliconics.terminal.TerminalKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import org.jspecify.annotations.Nullable;

/**
 * What the screen of one portable terminal works on. Range and charge are asked again for every action, so a message a player
 * sends after walking away does nothing. The cards and the grid are written to the item at once, so closing loses nothing.
 */
final class PortableAccess implements TerminalAccess {
    private static final int SECOND = 20;

    private final EntityPlayerMP owner;
    private final ItemStack stack;
    private final SimpleContainer cards, grid;
    private int paidUntil;
    private boolean told;
    /** What the terminal reached its network through when that was last asked: an access point or a port of a quantum computer. */
    private @Nullable NetDevice way;
    private @Nullable NetDevice near;

    PortableAccess(EntityPlayerMP owner, ItemStack stack) {
        this.owner = owner;
        this.stack = stack;
        NonNullList<ItemStack> kept = NonNullList.withSize(CARDS + CRAFTING_SLOTS, ItemStack.EMPTY);
        Stacks.getOrDefault(stack, Wifi.CONTENTS.get(), ItemContainerContents.EMPTY).copyInto(kept);
        cards = part(CARDS);
        grid = part(CRAFTING_SLOTS);
        for (int i = 0; i < CARDS; i++) cards.getItems().set(i, kept.get(i));
        for (int i = 0; i < CRAFTING_SLOTS; i++) grid.getItems().set(i, kept.get(CARDS + i));
    }

    private SimpleContainer part(int size) {
        return new SimpleContainer(size) {
            @Override public void markDirty() {
                super.markDirty();
                keep();
            }
        };
    }

    private void keep() {
        List<ItemStack> all = new ArrayList<>(cards.getItems());
        all.addAll(grid.getItems());
        Stacks.set(stack, Wifi.CONTENTS.get(), ItemContainerContents.fromItems(all));
    }

    /** The translation key of why the terminal does not work now, empty if it is no longer carried, or null if it works. */
    @Nullable String problem() {
        if (!carried()) return "";
        if (!Stacks.has(stack, Wifi.LINK.get())) return "portable.not_linked";
        if (now() >= paidUntil && PortableTerminalItem.energy(stack) < PortableTerminalItem.secondCost()) return "portable.flat";
        way = point();
        return way == null ? remote() : null;
    }

    private int now() { return owner.world.getMinecraftServer().getTickCounter(); }

    private boolean carried() {
        if (stack.isEmpty()) return false;
        for (ItemStack one : PortableTerminalItem.carriedBy(owner)) if (one == stack) return true;
        return false;
    }

    /** The nearest powered access point in range that is cabled to what the terminal is linked to. */
    private AccessPoint.@Nullable Radio point() {
        Long link = Stacks.get(stack, Wifi.LINK.get());
        if (link == null) return null;
        for (AccessPoint.Radio radio : Coverage.around(owner)) {
            if (radio.networks().graph().networkOf(link).contains(radio.id())) return radio;
        }
        return null;
    }

    /** Looks for a quantum computer at home that reaches out here, and takes qubits from it. Returns what is wrong as {@link #problem} does. */
    private @Nullable String remote() {
        Network n = home();
        List<Pockets.Keeper> all = n == null ? List.of() : Lending.seats(n).stream().map(Pockets.Seat::keeper).toList();
        if (all.isEmpty()) return "portable.no_signal";
        // Before anything else, or a stranger could use up qubits by trying.
        if (!all.getFirst().allows(owner, Right.VIEW)) return "refused.view";
        all = all.stream().filter(Pockets.Keeper::remote).toList();
        if (all.isEmpty()) return "portable.no_signal";
        all = all.stream().filter(k -> k.started() && k.hub() != null).toList();
        if (all.isEmpty()) return "portable.computer_off";
        Pockets.Keeper by = Lending.lend(all, owner.getUniqueID(), Players.displayName(owner), Wifi.REMOTE_QUBITS.get());
        if (by == null) return "portable.no_qubits";
        way = by.hub();
        return null;
    }
    /** The loaded part of the network this terminal is linked to, or null. A device of it is remembered, because this is asked several times a tick. */
    private @Nullable Network home() {
        Networks all = Networks.of(owner.world.getMinecraftServer());
        Set<Long> members = all.graph().networkOf(Stacks.get(stack, Wifi.LINK.get()));
        if (near == null || all.device(near.id()) != near || near.network() == null || !members.contains(near.id())) {
            near = null;
            for (long id : members) if (all.device(id) instanceof NetDevice d && d.network() != null) { near = d; break; }
        }
        return near == null ? null : near.network();
    }

    /** Energy is taken a second ahead, so that opening and closing quickly is never free. */
    void pay() {
        int now = now();
        if (now < paidUntil) return;
        PortableTerminalItem.setEnergy(stack, PortableTerminalItem.energy(stack) - PortableTerminalItem.secondCost());
        paidUntil = now + SECOND;
    }

    @Override public @Nullable Network network() {
        NetDevice d = device();
        return d == null ? null : d.network();
    }
    @Override public @Nullable NetDevice device() { return problem() == null ? way : null; }
    @Override public TerminalKind screen() { return TerminalKind.CRAFTING; }
    @Override public IInventory cards() { return cards; }
    @Override public IInventory grid() { return grid; }

    @Override public boolean stillValid(EntityPlayer player) {
        if (player != owner) return false;
        String problem = problem();
        if (problem == null) {
            pay();
            return true;
        }
        if (!told && !problem.isEmpty()) {
            told = true;
            Players.displayClientMessage(owner, Text.of(problem), true);
        }
        return false;
    }

    @Override public boolean isOpener(ItemStack other) { return other == stack; }
    /** A terminal inside a terminal would make an item that grows without end. */
    @Override public boolean accepts(ItemStack other) { return !Stacks.is(other, Wifi.PORTABLE.get()); }
}
