package dev.siliconics.computer;

import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.Advice;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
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

/** The inside of a computer: its board, the parts on it, and how it runs. */
public final class ComputerMenu extends SyncedMenu {
    public static final int POWER = 0, RESET = 1, RENAME = 2, PRIORITY = 3, TASKS = 4, TAKE = 5;
    /** Where the board starts in the window, and where each slot is on it. */
    public static final int LEFT = 8, TOP = 24, WIDTH = 196, HEIGHT = 116;
    public static final int[][] AT = {
            {174, 96}, {40, 20}, {8, 20}, {168, 20},
            {80, 20}, {99, 20}, {118, 20}, {137, 20},
            {8, 57}, {8, 76}, {8, 95}, {100, 57}, {100, 76},
            {156, 57}, {175, 57}, {156, 76}, {175, 76}};

    private final Container parts;
    private final @Nullable Computer computer;

    private int labelled;

    public String name = "", problem = "", advice = "", pulled = "";
    public boolean switched, running;
    public int priority, take;
    public double celsius, throttleFrom, watts, wants, supply, cooling, operations, operationsNeeded, ramMb, ramNeeded, usedKb, capacityKb, speed;

    public ComputerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Computer.SLOTS), null);
        extra.readBlockPos();
    }
    public ComputerMenu(int id, Inventory inventory, Computer computer) { this(id, inventory, computer, computer); }

    private ComputerMenu(int id, Inventory inventory, Container parts, @Nullable Computer computer) {
        super(Hardware.COMPUTER_MENU.get(), id, inventory);
        this.parts = parts;
        this.computer = computer;
        for (int i = 0; i < Computer.SLOTS; i++) addSlot(new PartSlot(i, LEFT + AT[i][0] + 1, TOP + AT[i][1] + 1));
        playerSlots(inventory, 26, TOP + HEIGHT + 27);
    }

    private final class PartSlot extends Slot {
        PartSlot(int index, int x, int y) { super(parts, index, x, y, Section.CONTAINER); }
        @Override public boolean mayPlace(ItemStack stack) {
            PartSpec p = Part.of(player.registryAccess(), stack);
            return p != null && mayChange() && Computer.fits(getContainerSlot(), p, board());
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
    private boolean allows(Right right) { return player instanceof ServerPlayer p && Networks.of(p.level().getServer()).allows(p, computer.id(), right); }
    public @Nullable PartSpec board() { return Part.of(player.registryAccess(), parts.getItem(Computer.BOARD)); }
    // The right to view is checked again here, so that taking it away closes the screen.
    @Override public boolean stillValid(Player player) { return computer == null ? parts.stillValid(player) : Remote.stillValid(player, computer) && (!(player instanceof ServerPlayer) || allows(Right.VIEW)); }

    @Override public void broadcastChanges() {
        if (computer != null && labelled++ % 20 == 0) computer.bay().label(computer.contents());
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Network n = computer.network();
        Advice worst = computer.advice();
        buf.writeUtf(computer.name().getString());
        buf.writeUtf(computer.stats().on() ? "" : computer.stats().problem());
        buf.writeUtf(worst == null ? "" : worst.suggestion());
        buf.writeUtf(computer.pulled());
        buf.writeBoolean(computer.switched());
        buf.writeBoolean(computer.on());
        buf.writeInt(computer.priority());
        buf.writeInt(computer.take());
        for (double v : new double[] {Math.round(computer.celsius()), computer.networks().sim().throttleFromCelsius(), Math.round(computer.watts()), Math.round(computer.wants()), computer.stats().supplyWatts(),
                computer.coolingWatts(), n == null ? computer.stats().operationsPerTick() : Math.round(n.operations()), n == null ? 0 : Math.round(n.demand().operations()),
                n == null ? computer.stats().ramMb() : n.ramMb(), n == null ? 0 : n.demand().ramMb(), computer.usedKb(), computer.capacityKb(), n == null ? 0 : Math.round(n.speed() * 100) / 100.0}) buf.writeDouble(v);
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf(); problem = buf.readUtf(); advice = buf.readUtf(); pulled = buf.readUtf();
        switched = buf.readBoolean(); running = buf.readBoolean(); priority = buf.readInt(); take = buf.readInt();
        celsius = buf.readDouble(); throttleFrom = buf.readDouble(); watts = buf.readDouble(); wants = buf.readDouble(); supply = buf.readDouble(); cooling = buf.readDouble();
        operations = buf.readDouble(); operationsNeeded = buf.readDouble(); ramMb = buf.readDouble(); ramNeeded = buf.readDouble();
        usedKb = buf.readDouble(); capacityKb = buf.readDouble(); speed = buf.readDouble();
    }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == TASKS) {
            if (allows(Right.VIEW)) Remote.turn(player, () -> computer.openTasks(player));
            return;
        }
        if (!allows(Right.MANAGE)) return;
        switch (action) {
            case POWER -> computer.switched(!computer.switched());
            case RESET -> computer.restart();
            case RENAME -> computer.rename(buf.readUtf(32));
            case PRIORITY -> computer.priority(buf.readInt());
            case TAKE -> computer.take(buf.readInt());
            default -> { return; }
        }
        syncSoon();
    }
}
