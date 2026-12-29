package dev.siliconics.menu;

import dev.siliconics.Packets;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Sides;
import dev.siliconics.block.Upgrades;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BaseMenu;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.DataSlot;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.Menus;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import org.jspecify.annotations.Nullable;

/**
 * A menu whose screen shows more than slots. The server writes the whole view with {@link #write}, and it is sent only when it
 * differs from what the player last got. The client answers with numbered actions.
 */
public abstract class SyncedMenu extends BaseMenu {
    private static final int SYNC_EVERY = 4;
    /** Actions that every machine with {@link Sides} has. Those of a menu itself start at 0. */
    private static final int TURN_SIDE = -1, RESET_SIDES = -2;
    /** The speaker in the title bar, which every window of a block has. */
    private static final int MUTE = -3;

    public final EntityPlayer player;
    /** Client side: the screen was opened from another one and offers the way back. */
    public boolean back;
    private byte[] sent;
    private int age;
    private int firstPlayerSlot = -1;
    private @Nullable Upgrades upgrades;
    private int firstUpgrade;
    private @Nullable MachineEntity sided;
    private @Nullable DataSlot sides;
    /** Server side: the block this window belongs to, or null for that of an item. */
    private @Nullable MachineEntity block;
    private final DataSlot speaker;
    private static final int NO_SPEAKER = 0, HEARD = 1, MUTED = 2, LOCKED = 4;

    protected SyncedMenu(MenuType<?> type, int id, InventoryPlayer inventory) {
        super(type, id, inventory);
        this.player = inventory.player;
        speaker = addDataSlot(new DataSlot() {
            private int told;
            @Override public int get() { return block == null ? told : (block.muted() ? MUTED : HEARD) | (mayMute(player) ? 0 : LOCKED); }
            @Override public void set(int value) { told = value; }
        });
    }

    /** Server side: says which block the window that a player has just opened belongs to. */
    public static void opened(EntityPlayerMP player, @Nullable TileEntity at) { if (player.openContainer instanceof SyncedMenu menu && at instanceof MachineEntity m) menu.block = m; }
    /** The same for the window of a device, which may be one of several in its block. */
    public static void opened(EntityPlayerMP player, NetDevice device) { opened(player, device.level().getTileEntity(device.pos())); }

    /** Whether the window belongs to a block that can be silenced. */
    public final boolean speaks() { return speaker.get() != NO_SPEAKER; }
    public final boolean muted() { return (speaker.get() & MUTED) != 0; }
    /** Whether this player may switch the speaker, which changes the block for everybody. */
    public final boolean mayMute() { return (speaker.get() & LOCKED) == 0; }
    private boolean mayMute(EntityPlayer who) { return who instanceof EntityPlayerMP p && block.allows(p, Right.MANAGE); }
    /** Client side: silences the block, or lets it be heard again. */
    public final void mute() { send(MUTE); }

    public static void register() {
        Packets.onServer("menu", (player, buf) -> {
            int id = buf.readVarInt(), action = buf.readVarInt();
            if (!(player.openContainer instanceof SyncedMenu menu) || menu.windowId != id || !menu.canInteractWith(player)) return;
            if (action == TURN_SIDE || action == RESET_SIDES) menu.side(player, action, buf);
            else if (action == MUTE) { if (menu.block != null && menu.mayMute(player)) menu.block.mute(!menu.block.muted()); }
            else menu.action(player, action, buf);
        });
    }

    /** Whether what goes into or out of this slot is heard to click into place. */
    protected boolean seats(int slot) { return upgrades != null && slot >= firstUpgrade && slot < firstUpgrade + Upgrades.SLOTS; }
    private List<ItemStack> seated() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < inventorySlots.size(); i++) if (seats(i)) out.add(inventorySlots.get(i).getStack().copy());
        return out;
    }
    // Compared around the whole click, so that a swap, a shift-click and a drag are each heard once.
    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer who) {
        if (!(who instanceof EntityPlayerMP to)) {
            super.clicked(slot, button, input, who);
            return;
        }
        List<ItemStack> before = seated();
        super.clicked(slot, button, input, who);
        if (!Stacks.listMatches(before, seated())) Sounds.tell(to, Sounds.SEAT);
    }

    /** Server side: everything the screen shows that is not a slot. */
    protected abstract void write(RegistryFriendlyByteBuf buf);
    /** Client side: the same values in the same order. */
    public abstract void read(RegistryFriendlyByteBuf buf);
    /** Server side. Check rights and ranges here: the player may have sent anything. */
    protected abstract void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf);

    /** Client side: asks the server to do something. */
    public final void send(int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.sendToServer(Entities.registryAccess(player), "menu", buf -> { buf.writeVarInt(windowId); buf.writeVarInt(action); extra.accept(buf); });
    }
    public final void send(int action) { send(action, buf -> {}); }

    /** Sends the view at the next tick instead of waiting for the usual gap. */
    protected final void syncSoon() { age = 0; }

    @Override public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!(player instanceof EntityPlayerMP to) || age++ % SYNC_EVERY != 0) return;
        byte[] now = Packets.pack(Entities.registryAccess(to), this::write);
        if (Arrays.equals(now, sent)) return;
        sent = now;
        Packets.send(to, "menu", buf -> { buf.writeVarInt(windowId); buf.writeBytes(now); });
    }

    /**
     * Adds the module slots of a machine, in a strip beside the right edge of a window of this width.
     *
     * @param machine null on the client, whose slots are filled by the server
     * @param powered whether the machine takes efficiency modules
     */
    protected final void upgradeSlots(@Nullable MachineEntity machine, int width, boolean powered) {
        upgrades = machine == null ? new Upgrades(powered, () -> {}) : machine.upgrades();
        firstUpgrade = inventorySlots.size();
        // A section of their own: the game lays one group over all slots of a section, and this one must not reach over the window.
        for (int i = 0; i < Upgrades.SLOTS; i++) {
            addSlotToContainer(new Only(upgrades, i, width + Layout.UPGRADES_IN + 1, Layout.UPGRADES_Y + Layout.UPGRADES_PAD + i * Layout.SLOT + 1) {
                private boolean may() { return machine == null || player instanceof EntityPlayerMP p && machine.allows(p, Right.MANAGE); }
                @Override public boolean isItemValid(ItemStack stack) { return may() && super.isItemValid(stack); }
                @Override public boolean canTakeStack(EntityPlayer who) { return may(); }
            });
        }
    }
    /** The modules in the strip, or null for a menu without one. */
    public final @Nullable Upgrades upgrades() { return upgrades; }

    /** Lets the screen show and change what the machine does at its sides. {@code machine} is null on the client. */
    protected final void sides(@Nullable MachineEntity machine) {
        sided = machine;
        sides = addDataSlot(machine == null ? DataSlot.standalone() : new DataSlot() {
            @Override public int get() { return machine.sides().packed(); }
            @Override public void set(int value) {}
        });
    }
    public final Sides.Mode side(Sides.Face face) { return Sides.unpack(sides.get(), face); }
    /** Client side: asks for the next mode of a side, or the one before it. */
    public final void turnSide(Sides.Face face, boolean back) { send(TURN_SIDE, buf -> { buf.writeEnum(face); buf.writeBoolean(back); }); }
    public final void resetSides() { send(RESET_SIDES); }
    private void side(EntityPlayerMP by, int action, RegistryFriendlyByteBuf buf) {
        if (sided == null || !sided.allows(by, Right.MANAGE)) return;
        if (action == RESET_SIDES) sided.sides().reset();
        else sided.sides().turn(buf.readEnum(Sides.Face.class), buf.readBoolean());
    }

    /** Adds the player's slots. Call this after the machine's own slots. */
    protected final void playerSlots(InventoryPlayer inventory, int left, int top) {
        firstPlayerSlot = inventorySlots.size();
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inventory, 9 + row * 9 + col, left + col * 18, top + row * 18));
        for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inventory, col, left + col * 18, top + 58));
    }

    /** Shift-click: from the machine to the player, and from the player to the first machine slot that takes the item. */
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (firstPlayerSlot < 0 || !slot.getHasStack() || !slot.canTakeStack(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack(), before = stack.copy();
        boolean moved = index < firstPlayerSlot
                ? mergeItemStack(stack, firstPlayerSlot, inventorySlots.size(), true)
                : firstPlayerSlot > 0 && moveIntoMachine(stack);
        if (!moved || stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) Menus.setByPlayer(slot, ItemStack.EMPTY, before);
        else slot.onSlotChanged();
        slot.onTake(player, stack);
        return before;
    }

    /** Vanilla {@link #moveItemStackTo} skips {@link Slot#mayPlace} when merging into a non-empty slot, so check it per slot. */
    private boolean moveIntoMachine(ItemStack stack) {
        boolean moved = false;
        // A machine may take modules as material too, but whoever brings one to a machine with a slot for it means the slot.
        for (int i = firstUpgrade; upgrades != null && i < firstUpgrade + Upgrades.SLOTS && !stack.isEmpty(); i++) {
            Slot target = inventorySlots.get(i);
            if (!target.getHasStack() && target.isItemValid(stack) && mergeItemStack(stack, i, i + 1, false)) moved = true;
        }
        for (boolean empty : new boolean[] {false, true}) {
            for (int i = 0; i < firstPlayerSlot && !stack.isEmpty(); i++) {
                Slot target = inventorySlots.get(i);
                if (target.getHasStack() != empty && target.isItemValid(stack) && mergeItemStack(stack, i, i + 1, false)) moved = true;
            }
        }
        return moved;
    }

    /** A slot that takes only what its container allows. */
    public static class Only extends Slot {
        public Only(IInventory container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean isItemValid(ItemStack stack) { return inventory.isItemValidForSlot(getSlotIndex(), stack); }
        @Override public int getItemStackLimit(ItemStack stack) { return Math.min(Containers.maxStackSize(inventory, stack), stack.getMaxStackSize()); }
    }

    /** A slot the player can only take from. */
    public static class Output extends Slot {
        public Output(IInventory container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean isItemValid(ItemStack stack) { return false; }
    }
}
