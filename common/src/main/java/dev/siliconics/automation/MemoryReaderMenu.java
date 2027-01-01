package dev.siliconics.automation;

import net.minecraft.world.phys.Vec3;
import dev.siliconics.Packets;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Network;
import dev.siliconics.terminal.FileRow;
import dev.siliconics.terminal.TerminalStatus;
import java.util.List;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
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

    public MemoryReaderMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(MemoryReader.STICKS), null);
        extra.readBlockPos();
    }
    public MemoryReaderMenu(int id, Inventory inventory, MemoryReader reader) { this(id, inventory, reader.sticks(), reader); }

    private MemoryReaderMenu(int id, Inventory inventory, SimpleContainer sticks, @Nullable MemoryReader reader) {
        super(Automation.MEMORY_READER_MENU.get(), id, inventory);
        this.reader = reader;
        java.util.Arrays.fill(lights, MemoryReader.Slot.EMPTY);
        for (int i = 0; i < MemoryReader.STICKS; i++) {
            addSlot(new Slot(sticks, i, Layout.MARGIN + i % 3 * STEP + 1, Layout.TOP + i / 3 * (Layout.SLOT + Layout.GAP) + 1) {
                @Override public boolean mayPlace(ItemStack stack) { return may(Right.CRAFT) && RecipeStick.read(stack) != null; }
                @Override public boolean mayPickup(Player who) { return may(Right.CRAFT); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean may(Right right) { return reader == null || player instanceof ServerPlayer p && reader.allows(p, right); }

    @Override public boolean stillValid(Player player) {
        return reader == null || !reader.isRemoved() && may(Right.VIEW) && player.distanceToSqr(Vec3.atCenterOf(reader.getBlockPos())) <= 64;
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
            packed = Packets.pack(player.level().registryAccess(), b -> FileRow.write(b, n == null ? List.of() : FileRow.onDrives(n)));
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

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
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
