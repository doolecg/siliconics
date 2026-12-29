package dev.siliconics.nas;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Remote;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The tapes of a library and how full they are. */
public final class TapeMenu extends SyncedMenu {
    public static final int WIDTH = 186, LEFT = (WIDTH - TapeLibraryEntity.TAPES * Layout.SLOT) / 2, STATUS_Y = Layout.TOP + Layout.SLOT + Layout.GAP, BAR_Y = STATUS_Y + Layout.STATUS + Layout.GAP,
            PLAYER_Y = Layout.playerY(BAR_Y + 8);

    private final IInventory tapes;
    private final @Nullable TapeLibraryEntity library;
    public boolean running;
    public int backups;
    public double usedKb, capacityKb;

    public TapeMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(TapeLibraryEntity.TAPES), null);
        extra.readBlockPos();
    }
    TapeMenu(int id, InventoryPlayer inventory, TapeLibraryEntity library) { this(id, inventory, library, library); }

    private TapeMenu(int id, InventoryPlayer inventory, IInventory tapes, @Nullable TapeLibraryEntity library) {
        super(NasFeature.TAPE_MENU.get(), id, inventory);
        this.tapes = tapes;
        this.library = library;
        for (int i = 0; i < TapeLibraryEntity.TAPES; i++) {
            addSlotToContainer(new Slot(tapes, i, LEFT + i * Layout.SLOT + 1, Layout.TOP + 1) {
                @Override public boolean isItemValid(ItemStack stack) { return Stacks.is(stack, NasFeature.TAPE.get()) && mayChange(); }
                @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
                @Override public int getSlotStackLimit() { return 1; }
                @Override public int getItemStackLimit(ItemStack stack) { return 1; }
            });
        }
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean mayChange() { return library == null || player instanceof EntityPlayerMP p && library.allows(p, Right.MANAGE) && Remote.near(p, library); }
    @Override public boolean canInteractWith(EntityPlayer player) { return library == null ? tapes.isUsableByPlayer(player) : Remote.stillValid(player, library.device()); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Backups store = Backups.of(player.world.getMinecraftServer());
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
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
