package dev.siliconics.automation;

import dev.siliconics.Packets;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Network;
import dev.siliconics.terminal.FileRow;
import dev.siliconics.terminal.TerminalStatus;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The sticks of a memory reader and the recipes on the drives of its network. */
public final class MemoryReaderMenu extends SyncedMenu {
    public static final int INSTALL = 0, REMOVE = 1;
    /** From one slot for a stick to the next: the slot, its light and a gap. */
    public static final int STEP = Layout.SLOT + 9, STICKS_WIDE = 3 * STEP - 3;
    public static final int WIDTH = 230, LIST_X = Layout.MARGIN + STICKS_WIDE + 8, INSTALL_Y = Layout.TOP + 3 * (Layout.SLOT + Layout.GAP), LIST_FOOT = INSTALL_Y + Layout.BUTTON + Layout.GAP + Layout.note(2),
            PLAYER_Y = Layout.playerY(LIST_FOOT);

    private final @Nullable MemoryReader reader;

    /** Client side. */
    public final MemoryReader.Slot[] lights = new MemoryReader.Slot[MemoryReader.STICKS];
    public List<FileRow> files = List.of();
    public boolean connected, full, mayInstall, mayRemove;
    public long usedKb, capacityKb;

    /** Server side: the rows as last packed, because there can be hundreds of them. */
    private @Nullable List<RecipeFiles.File> packedFrom;
    private byte[] packed = {};

    public MemoryReaderMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(MemoryReader.STICKS), null);
        extra.readBlockPos();
    }
    public MemoryReaderMenu(int id, InventoryPlayer inventory, MemoryReader reader) { this(id, inventory, reader.sticks(), reader); }

    private MemoryReaderMenu(int id, InventoryPlayer inventory, SimpleContainer sticks, @Nullable MemoryReader reader) {
        super(Automation.MEMORY_READER_MENU.get(), id, inventory);
        this.reader = reader;
        java.util.Arrays.fill(lights, MemoryReader.Slot.EMPTY);
        for (int i = 0; i < MemoryReader.STICKS; i++) {
            addSlotToContainer(new Slot(sticks, i, Layout.MARGIN + i % 3 * STEP + 1, Layout.TOP + i / 3 * (Layout.SLOT + Layout.GAP) + 1) {
                @Override public boolean isItemValid(ItemStack stack) { return may(Right.CRAFT) && RecipeStick.read(stack) != null; }
                @Override public boolean canTakeStack(EntityPlayer who) { return may(Right.CRAFT); }
                @Override public int getSlotStackLimit() { return 1; }
            });
        }
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean may(Right right) { return reader == null || player instanceof EntityPlayerMP p && reader.allows(p, right); }

    @Override public boolean canInteractWith(EntityPlayer player) {
        return reader == null || !reader.isInvalid() && Players.canInteractWithBlock(player, reader.getPos(), 4);
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        reader.look();
        for (int i = 0; i < MemoryReader.STICKS; i++) buf.writeEnum(reader.shown(i));
        Network n = reader.device().network();
        TerminalStatus status = TerminalStatus.of(n);
        buf.writeBoolean(n != null && n.hasComputer());
        buf.writeVarLong(status.usedKb());
        buf.writeVarLong(status.capacityKb());
        buf.writeBoolean(may(Right.INSERT) && may(Right.CRAFT));
        buf.writeBoolean(may(Right.TAKE) && may(Right.CRAFT));
        List<RecipeFiles.File> now = n == null ? List.of() : RecipeFiles.of(n);
        // The list of files stays the same object until one of them changes.
        if (now != packedFrom) {
            packed = Packets.pack(Entities.registryAccess(player), b -> FileRow.write(b, n == null ? List.of() : FileRow.onDrives(n)));
            packedFrom = now;
        }
        buf.writeBytes(packed);
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        for (int i = 0; i < MemoryReader.STICKS; i++) lights[i] = buf.readEnum(MemoryReader.Slot.class);
        connected = buf.readBoolean();
        usedKb = buf.readVarLong();
        capacityKb = buf.readVarLong();
        mayInstall = buf.readBoolean();
        mayRemove = buf.readBoolean();
        files = FileRow.read(buf);
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        Network n = reader.device().network();
        if (n == null) return;
        switch (action) {
            case INSTALL -> { if (may(Right.INSERT) && may(Right.CRAFT)) reader.install(); }
            case REMOVE -> {
                String name = buf.readUtf();
                RecipeFiles.File file = RecipeFiles.find(n, name);
                if (file != null && may(Right.TAKE) && may(Right.CRAFT)) RecipeFiles.delete(n, file.key());
            }
            default -> {}
        }
        syncSoon();
    }
}
