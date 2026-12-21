package dev.siliconics.wifi;

import dev.siliconics.Text;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.terminal.TerminalAccess;
import dev.siliconics.terminal.TerminalKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

/**
 * What the screen of one portable terminal works on. Range and charge are asked again for every action, so a message a player
 * sends after walking away does nothing. The cards and the grid are written to the item at once, so closing loses nothing.
 */
final class PortableAccess implements TerminalAccess {
    private static final int SECOND = 20;

    private final ServerPlayer owner;
    private final ItemStack stack;
    private final SimpleContainer cards, grid;
    private int paidUntil;
    private boolean told;

    PortableAccess(ServerPlayer owner, ItemStack stack) {
        this.owner = owner;
        this.stack = stack;
        NonNullList<ItemStack> kept = NonNullList.withSize(CARDS + CRAFTING_SLOTS, ItemStack.EMPTY);
        stack.getOrDefault(Wifi.CONTENTS.get(), ItemContainerContents.EMPTY).copyInto(kept);
        cards = part(CARDS);
        grid = part(CRAFTING_SLOTS);
        for (int i = 0; i < CARDS; i++) cards.getItems().set(i, kept.get(i));
        for (int i = 0; i < CRAFTING_SLOTS; i++) grid.getItems().set(i, kept.get(CARDS + i));
    }

    private SimpleContainer part(int size) {
        return new SimpleContainer(size) {
            @Override public void setChanged() {
                super.setChanged();
                keep();
            }
        };
    }

    private void keep() {
        List<ItemStack> all = new ArrayList<>(cards.getItems());
        all.addAll(grid.getItems());
        stack.set(Wifi.CONTENTS.get(), ItemContainerContents.fromItems(all));
    }

    /** The translation key of why the terminal does not work now, empty if it is no longer carried, or null if it works. */
    @Nullable String problem() {
        if (!carried()) return "";
        if (!stack.has(Wifi.LINK.get())) return "portable.not_linked";
        if (now() >= paidUntil && PortableTerminalItem.energy(stack) < PortableTerminalItem.secondCost()) return "portable.flat";
        return point() == null ? "portable.no_signal" : null;
    }

    private int now() { return owner.level().getServer().getTickCount(); }

    private boolean carried() {
        if (stack.isEmpty()) return false;
        for (ItemStack one : PortableTerminalItem.carriedBy(owner)) if (one == stack) return true;
        return false;
    }

    /** The nearest powered access point in range that is cabled to what the terminal is linked to. */
    private AccessPoint.@Nullable Radio point() {
        Long link = stack.get(Wifi.LINK.get());
        if (link == null) return null;
        for (AccessPoint.Radio radio : Coverage.around(owner)) {
            if (radio.networks().graph().networkOf(link).contains(radio.id())) return radio;
        }
        return null;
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
    @Override public @Nullable NetDevice device() { return problem() == null ? point() : null; }
    @Override public TerminalKind screen() { return TerminalKind.CRAFTING; }
    @Override public Container cards() { return cards; }
    @Override public Container grid() { return grid; }

    @Override public boolean stillValid(Player player) {
        if (player != owner) return false;
        String problem = problem();
        if (problem == null) {
            pay();
            return true;
        }
        if (!told && !problem.isEmpty()) {
            told = true;
            owner.displayClientMessage(Text.of(problem), true);
        }
        return false;
    }

    @Override public boolean isOpener(ItemStack other) { return other == stack; }
    /** A terminal inside a terminal would make an item that grows without end. */
    @Override public boolean accepts(ItemStack other) { return !other.is(Wifi.PORTABLE.get()); }
}
