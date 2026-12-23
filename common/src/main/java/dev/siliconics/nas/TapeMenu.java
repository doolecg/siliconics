package dev.siliconics.nas;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Remote;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The tapes of a library and how full they are. */
public final class TapeMenu extends SyncedMenu {
    public static final int WIDTH = 186, LEFT = (WIDTH - TapeLibraryEntity.TAPES * Layout.SLOT) / 2, STATUS_Y = Layout.TOP + Layout.SLOT + Layout.GAP, BAR_Y = STATUS_Y + Layout.STATUS + Layout.GAP,
            PLAYER_Y = Layout.playerY(BAR_Y + 8);

    private final Container tapes;
    private final @Nullable TapeLibraryEntity library;
    public boolean running;
    public int backups;
    public double usedKb, capacityKb;

    public TapeMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(TapeLibraryEntity.TAPES), null);
        extra.readBlockPos();
    }
    TapeMenu(int id, Inventory inventory, TapeLibraryEntity library) { this(id, inventory, library, library); }

    private TapeMenu(int id, Inventory inventory, Container tapes, @Nullable TapeLibraryEntity library) {
        super(NasFeature.TAPE_MENU.get(), id, inventory);
        this.tapes = tapes;
        this.library = library;
        for (int i = 0; i < TapeLibraryEntity.TAPES; i++) {
            addSlot(new Slot(tapes, i, LEFT + i * Layout.SLOT + 1, Layout.TOP + 1, Slot.Section.CONTAINER) {
                @Override public boolean mayPlace(ItemStack stack) { return stack.is(NasFeature.TAPE.get()) && mayChange(); }
                @Override public boolean mayPickup(Player who) { return mayChange(); }
                @Override public int getMaxStackSize() { return 1; }
                @Override public int getMaxStackSize(ItemStack stack) { return 1; }
            });
        }
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean mayChange() { return library == null || player instanceof ServerPlayer p && library.allows(p, Right.MANAGE) && Remote.near(p, library); }
    @Override public boolean stillValid(Player player) { return library == null ? tapes.stillValid(player) : Remote.stillValid(player, library.device()); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Backups store = Backups.of(player.level().getServer());
        var room = library.library().room();
        double used = 0;
        for (UUID id : room.keySet()) used += store.sizeKb(id);
        buf.writeBoolean(library.library().on());
        buf.writeVarInt(library.library().backups(store).size());
        buf.writeDouble(used);
        buf.writeDouble((double) room.size() * TapeLibrary.tapeKb());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        running = buf.readBoolean();
        backups = buf.readVarInt();
        usedKb = buf.readDouble();
        capacityKb = buf.readDouble();
    }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
