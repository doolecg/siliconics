package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Base of the mod's windows, with the calls of newer versions on top of those of 1.12.2. */
public abstract class BaseMenu extends net.minecraft.inventory.Container {
    private final @Nullable MenuType<?> type;
    protected final InventoryPlayer carrier;
    private final List<DataSlot> data = new ArrayList<>();
    private ItemStack clicked = ItemStack.EMPTY;

    protected BaseMenu(@Nullable MenuType<?> type, int id, InventoryPlayer carrier) { this.type = type; this.carrier = carrier; windowId = id; }

    public @Nullable MenuType<?> getType() { return type; }
    protected DataSlot addDataSlot(DataSlot slot) { data.add(slot); return slot; }

    public ItemStack getCarried() { return carrier.getItemStack(); }
    public void setCarried(ItemStack stack) {
        carrier.setItemStack(stack);
        if (carrier.player instanceof EntityPlayerMP p) p.updateHeldItem();
    }

    /** A click, whose answer the game compares with the client's own. */
    public void clicked(int slot, int button, ClickType input, EntityPlayer who) { clicked = super.slotClick(slot, button, input, who); }
    @Override public final ItemStack slotClick(int slot, int button, ClickType input, EntityPlayer who) {
        clicked = ItemStack.EMPTY;
        clicked(slot, button, input, who);
        return clicked;
    }

    /** What is held goes back to the inventory, and to the ground only when there is no room. */
    @Override public void onContainerClosed(EntityPlayer player) {
        ItemStack held = getCarried();
        if (!held.isEmpty() && player instanceof EntityPlayerMP p && p.isEntityAlive() && !p.hasDisconnected()) {
            setCarried(ItemStack.EMPTY);
            Players.giveBack(p.inventory, held);
        }
        super.onContainerClosed(player);
    }

    // The game sends sixteen bits at a time, so each number takes two of its places.
    @Override public void addListener(IContainerListener listener) {
        super.addListener(listener);
        for (int i = 0; i < data.size(); i++) { data.get(i).sent = data.get(i).get(); send(listener, i); }
    }
    @Override public void detectAndSendChanges() {
        super.detectAndSendChanges();
        for (int i = 0; i < data.size(); i++) {
            DataSlot d = data.get(i);
            if (d.sent == d.get()) continue;
            d.sent = d.get();
            for (IContainerListener l : listeners) send(l, i);
        }
    }
    private void send(IContainerListener to, int i) { to.sendWindowProperty(this, i * 2, data.get(i).sent & 0xFFFF); to.sendWindowProperty(this, i * 2 + 1, data.get(i).sent >>> 16); }
    @Override public void updateProgressBar(int place, int value) {
        if (place < 0 || place / 2 >= data.size()) return;
        DataSlot d = data.get(place / 2);
        d.sent = place % 2 == 0 ? d.sent & 0xFFFF0000 | value & 0xFFFF : d.sent & 0xFFFF | value << 16;
        d.set(d.sent);
    }
}
