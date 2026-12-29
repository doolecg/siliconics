package dev.siliconics.energy;

import dev.siliconics.mc.Containers;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import org.jspecify.annotations.Nullable;

/** What a capacitor holds, what comes and goes, and what it holds together with the stores that touch it. */
public final class StoreMenu extends SyncedMenu {
    private static final int COUNT_EVERY = 20;
    private final @Nullable CapacitorEntity store;
    private int age;

    public long stored, capacity, in, out, allStored, allCapacity;
    public int units;

    public StoreMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (CapacitorEntity) null);
        extra.readBlockPos();
    }
    StoreMenu(int id, InventoryPlayer inventory, @Nullable CapacitorEntity store) {
        super(Energy.MENU.get(), id, inventory);
        this.store = store;
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return store == null || Containers.stillValidBlockEntity(store, player); }
    @Override public void detectAndSendChanges() {
        if (store != null && age++ % COUNT_EVERY == 0) {
            allStored = allCapacity = units = 0;
            for (EnergyStore s : store.shared()) { long[] stake = s.stake(); units++; allStored += stake[0]; allCapacity += stake[1]; }
        }
        super.detectAndSendChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        long[] flow = store.flow();
        for (long n : new long[] {store.energy().stored(), store.energy().capacity(), flow[0], flow[1], allStored, allCapacity}) buf.writeVarLong(n);
        buf.writeVarInt(units);
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        stored = buf.readVarLong(); capacity = buf.readVarLong(); in = buf.readVarLong(); out = buf.readVarLong();
        allStored = buf.readVarLong(); allCapacity = buf.readVarLong();
        units = buf.readVarInt();
    }
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
