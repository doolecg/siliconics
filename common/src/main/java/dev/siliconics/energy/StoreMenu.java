package dev.siliconics.energy;

import dev.siliconics.menu.SyncedMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** What a store of energy holds, what comes and goes, and what it holds together with those that touch it. */
public final class StoreMenu extends SyncedMenu {
    private static final int COUNT_EVERY = 20;
    private final @Nullable EnergyStore store;
    private int age;

    public long stored, capacity, in, out, allStored, allCapacity;
    public int units;

    public StoreMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (EnergyStore) null);
        extra.readBlockPos();
    }
    StoreMenu(int id, Inventory inventory, @Nullable EnergyStore store) {
        super(Energy.MENU.get(), id, inventory);
        this.store = store;
    }

    @Override public boolean stillValid(Player player) { return store == null || Container.stillValidBlockEntity(store, player); }
    @Override public void broadcastChanges() {
        if (store != null && age++ % COUNT_EVERY == 0) {
            allStored = allCapacity = units = 0;
            for (EnergyStore s : store.shared()) { units++; allStored += s.energy().stored(); allCapacity += s.energy().capacity(); }
        }
        super.broadcastChanges();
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
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
