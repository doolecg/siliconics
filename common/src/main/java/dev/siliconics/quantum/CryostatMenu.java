package dev.siliconics.quantum;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The parts in a cryostat whose shell is not whole, and what the shell lacks. */
public final class CryostatMenu extends SyncedMenu {
    public static final int QPU_X = 8, DRIVES_X = 44, SLOT_Y = Layout.TOP + Layout.LINE + 1, COIL_Y = SLOT_Y - 1 + Layout.SLOT + Layout.GAP, NOTE_Y = COIL_Y + 12 + Layout.GAP,
            PLAYER_Y = Layout.playerY(NOTE_Y + Layout.note(2));

    private final @Nullable Cryostat cryostat;
    private int labelled;

    public double kelvin = Cryostat.WARM;
    /** What the shell lacks, or nothing while it is not known. */
    public Component fault = Component.empty();

    public CryostatMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Cryostat.WORLDS), null);
        extra.readBlockPos();
    }
    CryostatMenu(int id, Inventory inventory, Cryostat cryostat) { this(id, inventory, cryostat, cryostat); }

    private CryostatMenu(int id, Inventory inventory, Container held, @Nullable Cryostat cryostat) {
        super(Quantum.CRYOSTAT_MENU.get(), id, inventory);
        this.cryostat = cryostat;
        for (int i = 0; i < Cryostat.WORLDS; i++) addSlot(new Held(held, i, i == Cryostat.QPU ? QPU_X : DRIVES_X + (i - Cryostat.DRIVES) * 18, SLOT_Y));
        playerSlots(inventory, 8, PLAYER_Y);
    }

    private final class Held extends Slot {
        private final Container from;
        Held(Container from, int index, int x, int y) { super(from, index, x, y, Section.CONTAINER); this.from = from; }
        @Override public boolean mayPlace(ItemStack stack) { return mayChange() && (cryostat == null || from.canPlaceItem(getContainerSlot(), stack)); }
        @Override public boolean mayPickup(Player who) { return mayChange(); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public int getMaxStackSize(ItemStack stack) { return 1; }
    }

    private boolean mayChange() { return cryostat == null || player instanceof ServerPlayer p && cryostat.allows(p, Right.MANAGE); }

    @Override public boolean stillValid(Player player) { return cryostat == null || cryostat.stillValid(player); }

    @Override public void broadcastChanges() {
        if (cryostat != null && labelled++ % 20 == 0) cryostat.label();
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(Math.round(cryostat.temperature() * 100) / 100.0);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, cryostat.fault() == null ? Component.empty() : cryostat.fault().text());
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        kelvin = buf.readDouble();
        fault = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
