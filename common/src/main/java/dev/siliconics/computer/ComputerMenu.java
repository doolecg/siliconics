package dev.siliconics.computer;

import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.menu.Layout;
import dev.siliconics.network.Remote;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The inside of a computer: its board and the parts on it. */
public final class ComputerMenu extends PcMenu {
    /** Where the board starts in the window, and where each slot is on it. */
    public static final int LEFT = Layout.MARGIN, TOP = Layout.TOP, WIDTH = 196, HEIGHT = 116;
    /** The row under the board: the order of the storage, or what is wrong. */
    public static final int FOOT_Y = TOP + HEIGHT + Layout.GAP, WINDOW = WIDTH + 2 * LEFT, PLAYER_Y = Layout.playerY(FOOT_Y + Layout.STATUS);
    public static final int[][] AT = {
            {174, 96}, {47, 23}, {8, 20}, {165, 20},
            {84, 20}, {103, 20}, {122, 20}, {141, 20},
            {8, 57}, {8, 76}, {8, 95}, {100, 57}, {100, 76},
            {156, 57}, {175, 57}, {156, 76}, {175, 76}, {121, 96}};

    private final Container parts;
    private int labelled;
    private boolean shifting;

    public ComputerMenu(int id, Inventory inventory, @Nullable RegistryFriendlyByteBuf extra) { this(id, inventory, new SimpleContainer(Computer.SLOTS), null); }
    public ComputerMenu(int id, Inventory inventory, Computer computer) { this(id, inventory, computer, computer); }

    private ComputerMenu(int id, Inventory inventory, Container parts, @Nullable Computer computer) {
        super(Hardware.COMPUTER_MENU.get(), id, inventory, computer);
        this.parts = parts;
        for (int i = 0; i < Computer.SLOTS; i++) addSlot(new PartSlot(i, LEFT + AT[i][0] + 1, TOP + AT[i][1] + 1));
        playerSlots(inventory, Layout.playerX(WINDOW), PLAYER_Y);
    }

    private final class PartSlot extends Slot {
        PartSlot(int index, int x, int y) { super(parts, index, x, y, Section.CONTAINER); }
        @Override public boolean mayPlace(ItemStack stack) {
            PartSpec p = Part.of(player.registryAccess(), stack);
            // A drive becomes an OS drive only when it is put in that slot on purpose.
            if (shifting && getContainerSlot() == Computer.OS && !OsLabel.on(stack)) return false;
            return p != null && mayChange() && Computer.accepts(getContainerSlot(), stack, p, board());
        }
        @Override public boolean mayPickup(Player who) { return mayChange(); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        @Override public boolean isActive() {
            int group = Computer.group(getContainerSlot());
            return hasItem() || getContainerSlot() - group < Computer.open(board(), group);
        }
    }

    /** Parts are moved by hand, so not from a screen opened far away through the network map. */
    private boolean mayChange() { return computer == null || allows(Right.MANAGE) && Remote.near(player, computer.host); }
    public @Nullable PartSpec board() { return Part.of(player.registryAccess(), parts.getItem(Computer.BOARD)); }
    // The right to view is checked again here, so that taking it away closes the screen.
    @Override public boolean stillValid(Player player) { return computer == null ? parts.stillValid(player) : Remote.stillValid(player, computer) && (!(player instanceof ServerPlayer) || allows(Right.VIEW)); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        shifting = true;
        try {
            return super.quickMoveStack(player, index);
        } finally {
            shifting = false;
        }
    }

    @Override public void broadcastChanges() {
        if (computer != null && labelled++ % 20 == 0) computer.label();
        super.broadcastChanges();
    }
}
