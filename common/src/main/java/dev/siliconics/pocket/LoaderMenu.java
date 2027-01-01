package dev.siliconics.pocket;

import dev.siliconics.mc.GameCodecs;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

/** The disk in a world loader, its energy, and the pad seen from above. */
public final class LoaderMenu extends SyncedMenu {
    public static final int STORE = 0, LOAD = 1, TOGGLE = 2, HEIGHT = 3, SEND = 4, FETCH = 5, QUBITS = 6;
    public static final int WIDTH = 194, SLOT_X = 24, SLOT_Y = Layout.TOP + 1, MAP = 66, NOTE_Y = Layout.TOP + MAP + Layout.GAP, PLAYER_Y = Layout.playerY(NOTE_Y + Layout.note(2));
    private static final int LOOK_EVERY = 20;

    private final @Nullable WorldLoader loader;
    private int age;
    private byte[] seen = {};

    public long stored, capacity, cost;
    /** The part of the pad that the favoured ore gets, from 0 to 1. */
    public double share;
    public int height, width, depth;
    public boolean on, lost;
    /** Whether a quantum computer is on the same network, and whether it has started. */
    public boolean computer, started;
    /** The disks in that computer. */
    public List<ItemStack> worlds = List.of();
    /** What is wrong with the pad, or empty. */
    public String fault = "";
    public WorldLoader.Status status = WorldLoader.Status.IDLE;
    public @Nullable String note;
    public boolean good;
    public @Nullable BlockPos noteAt;
    /** The map colour of the highest block over each plate, row by row. */
    public byte[] map = {};

    public LoaderMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(1), null);
        extra.readBlockPos();
    }
    LoaderMenu(int id, Inventory inventory, WorldLoader loader) { this(id, inventory, loader, loader); }

    private LoaderMenu(int id, Inventory inventory, Container held, @Nullable WorldLoader loader) {
        super(Pockets.LOADER_MENU.get(), id, inventory);
        this.loader = loader;
        addSlot(new Slot(held, 0, SLOT_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return mayChange() && WorldLoader.fits(stack); }
            @Override public boolean mayPickup(Player who) { return mayChange(); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        });
        upgradeSlots(loader, WIDTH, true);
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean mayChange() { return loader == null || player instanceof ServerPlayer p && loader.allows(p, Right.MANAGE); }
    public ItemStack disk() { return slots.get(0).getItem(); }

    @Override public boolean stillValid(Player player) { return loader == null || loader.stillValid(player); }

    @Override public void broadcastChanges() {
        if (loader != null && loader.getLevel() instanceof ServerLevel level && age++ % LOOK_EVERY == 0) look(level);
        super.broadcastChanges();
    }
    private void look(ServerLevel level) {
        loader.look(level);
        cost = loader.cost(level);
        share = loader.share(level);
        Pad p = loader.pad().pad();
        seen = new byte[p == null ? 0 : p.width() * p.depth()];
        for (int i = 0; i < seen.length; i++) {
            for (int y = loader.height() - 1; y >= 0; y--) {
                BlockPos at = p.low().offset(i % p.width(), y, i / p.width());
                BlockState s = level.getBlockState(at);
                if (s.isAir()) continue;
                // Glass, cables and some machines of other mods have no colour on a map, but they are there.
                int colour = s.getMapColor(level, at).id;
                seen[i] = (byte) (colour == 0 ? MapColor.METAL.id : colour);
                break;
            }
        }
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarLong(loader.energy().stored());
        buf.writeVarLong(loader.energy().capacity());
        buf.writeVarLong(cost);
        buf.writeDouble(share);
        buf.writeVarInt(loader.height());
        Pad p = loader.pad().pad();
        buf.writeVarInt(p == null ? 0 : p.width());
        buf.writeVarInt(p == null ? 0 : p.depth());
        buf.writeUtf(loader.pad().fault());
        buf.writeBoolean(loader.on());
        buf.writeBoolean(loader.lost());
        buf.writeEnum(loader.status());
        WorldLoader.Note n = loader.note();
        buf.writeNullable(n, (b, note) -> {
            b.writeUtf(note.key());
            b.writeBoolean(note.good());
            b.writeNullable(note.at(), GameCodecs.BLOCK_POS_STREAM::encode);
        });
        buf.writeByteArray(seen);
        Pockets.Keeper with = loader.computer();
        buf.writeBoolean(with != null);
        buf.writeBoolean(with != null && with.started());
        for (int i = 0; i < WorldBay.SLOTS; i++) GameCodecs.STACK_STREAM.encode(buf, with == null ? ItemStack.EMPTY : with.worlds().disk(i));
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
        cost = buf.readVarLong();
        share = buf.readDouble();
        height = buf.readVarInt();
        width = buf.readVarInt();
        depth = buf.readVarInt();
        fault = buf.readUtf();
        on = buf.readBoolean();
        lost = buf.readBoolean();
        status = buf.readEnum(WorldLoader.Status.class);
        note = null;
        noteAt = null;
        if (buf.readBoolean()) {
            note = buf.readUtf();
            good = buf.readBoolean();
            noteAt = buf.readNullable(GameCodecs.BLOCK_POS_STREAM::decode);
        }
        map = buf.readByteArray();
        computer = buf.readBoolean();
        started = buf.readBoolean();
        List<ItemStack> there = new ArrayList<>();
        for (int i = 0; i < WorldBay.SLOTS; i++) there.add(GameCodecs.STACK_STREAM.decode(buf));
        worlds = there;
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (loader == null || !loader.allows(player, Right.MANAGE)) return;
        switch (action) {
            case STORE -> loader.store(player.serverLevel(), player.getUUID());
            case LOAD -> loader.load(player.serverLevel(), player.getUUID());
            case TOGGLE -> loader.toggle();
            case HEIGHT -> loader.height(buf.readVarInt());
            case SEND -> loader.send(player);
            case FETCH -> loader.fetch(player, buf.readVarInt());
            case QUBITS -> loader.qubits(buf.readVarInt());
            default -> { return; }
        }
        age = 0;
        syncSoon();
    }
}
