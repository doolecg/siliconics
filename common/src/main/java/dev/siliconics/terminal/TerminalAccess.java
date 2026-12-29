package dev.siliconics.terminal;

import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What a terminal screen works on. A block, a part on a cable and later a hand-held terminal each offer one. */
public interface TerminalAccess {
    /** View filter cards the terminal has room for. */
    int CARDS = 3;
    /** Slots of the crafting container: the grid, then the blank recipe sticks and the written one of a pattern terminal. */
    int GRID = 9, STICK = 9, WRITTEN = 10, CRAFTING_SLOTS = 11;

    /** The network to show, or null while there is none. */
    @Nullable Network network();
    /** The device that rights are checked against, or null while there is none. */
    @Nullable NetDevice device();
    TerminalKind screen();
    IInventory cards();
    /** {@link #CRAFTING_SLOTS} slots, or null for a plain terminal. */
    @Nullable IInventory grid();
    /** The recipe being put together, or null for any terminal but a pattern terminal. */
    default @Nullable Draft draft() { return null; }
    boolean stillValid(EntityPlayer player);
    /** Whether this stack is the item the screen works from. It stays where it is while the screen is open. */
    default boolean isOpener(ItemStack stack) { return false; }
    /** Whether the crafting grid takes this stack at all. */
    default boolean accepts(ItemStack stack) { return true; }
}
