package dev.siliconics.menu;

import dev.siliconics.Packets;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A menu whose screen shows more than slots. The server writes the whole view with {@link #write}, and it is sent only when it
 * differs from what the player last got. The client answers with numbered actions.
 */
public abstract class SyncedMenu extends AbstractContainerMenu {
    private static final int SYNC_EVERY = 4;

    public final Player player;
    /** Client side: the screen was opened from another one and offers the way back. */
    public boolean back;
    private byte[] sent;
    private int age;
    private int firstPlayerSlot = -1;

    protected SyncedMenu(MenuType<?> type, int id, Inventory inventory) {
        super(type, id);
        this.player = inventory.player;
    }

    public static void register() {
        Packets.onServer("menu", (player, buf) -> {
            int id = buf.readVarInt(), action = buf.readVarInt();
            if (player.containerMenu instanceof SyncedMenu menu && menu.containerId == id && menu.stillValid(player)) menu.action(player, action, buf);
        });
    }

    /** Server side: everything the screen shows that is not a slot. */
    protected abstract void write(RegistryFriendlyByteBuf buf);
    /** Client side: the same values in the same order. */
    public abstract void read(RegistryFriendlyByteBuf buf);
    /** Server side. Check rights and ranges here: the player may have sent anything. */
    protected abstract void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf);

    /** Client side: asks the server to do something. */
    public final void send(int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.sendToServer(player.registryAccess(), "menu", buf -> { buf.writeVarInt(containerId); buf.writeVarInt(action); extra.accept(buf); });
    }
    public final void send(int action) { send(action, buf -> {}); }

    /** Sends the view at the next tick instead of waiting for the usual gap. */
    protected final void syncSoon() { age = 0; }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (!(player instanceof ServerPlayer to) || age++ % SYNC_EVERY != 0) return;
        byte[] now = Packets.pack(to.registryAccess(), this::write);
        if (Arrays.equals(now, sent)) return;
        sent = now;
        Packets.send(to, "menu", buf -> { buf.writeVarInt(containerId); buf.writeBytes(now); });
    }

    /** Adds the player's slots. Call this after the machine's own slots. */
    protected final void playerSlots(Inventory inventory, int left, int top) {
        firstPlayerSlot = slots.size();
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, 9 + row * 9 + col, left + col * 18, top + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, left + col * 18, top + 58));
    }

    /** Shift-click: from the machine to the player, and from the player to the first machine slot that takes the item. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (firstPlayerSlot < 0 || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        boolean moved = index < firstPlayerSlot
                ? moveItemStackTo(stack, firstPlayerSlot, slots.size(), true)
                : firstPlayerSlot > 0 && moveIntoMachine(stack);
        if (!moved || stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, before);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }

    /** Vanilla {@link #moveItemStackTo} skips {@link Slot#mayPlace} when merging into a non-empty slot, so check it per slot. */
    private boolean moveIntoMachine(ItemStack stack) {
        boolean moved = false;
        for (boolean empty : new boolean[] {false, true}) {
            for (int i = 0; i < firstPlayerSlot && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);
                if (target.hasItem() != empty && target.mayPlace(stack) && moveItemStackTo(stack, i, i + 1, false)) moved = true;
            }
        }
        return moved;
    }

    /** A slot that takes only what its container allows. */
    public static class Only extends Slot {
        public Only(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return container.canPlaceItem(getContainerSlot(), stack); }
        @Override public int getMaxStackSize(ItemStack stack) { return Math.min(container.getMaxStackSize(stack), stack.getMaxStackSize()); }
    }

    /** A slot the player can only take from. */
    public static class Output extends Slot {
        public Output(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }
}
