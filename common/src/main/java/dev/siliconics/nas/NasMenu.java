package dev.siliconics.nas;

import dev.siliconics.core.Seq;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.computer.OsLabel;
import dev.siliconics.computer.Part;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The NAS manager. Every change needs the right to manage, checked here because the client may send anything. */
public final class NasMenu extends SyncedMenu {
    public static final int MAKE = 0, REMOVE = 1, SPARE = 2, SCHEDULE = 3, TARGET = 4, SNAPSHOT = 5, RESTORE = 6, PRIORITY = 7, TAKE = 8;
    public static final int WIDTH = 186, BAY_STEP = 27, LIGHT = Layout.SLOT + 1, SPARE_Y = LIGHT + 6 + 1, ROW = SPARE_Y + Layout.DENSE + Layout.GAP,
            METER_Y = Layout.TOP + 2 * ROW, STATUS_Y = METER_Y + 8 + Layout.GAP, FOOT_Y = STATUS_Y + Layout.STATUS + Layout.GAP, PLAYER_Y = Layout.playerY(FOOT_Y + Layout.BUTTON);

    public record BayView(Nas.Light light, int health, boolean spare) {}
    /** @param bay the bay holding each slot's drive, or -1 */
    public record ArrayView(UUID id, RaidLevel level, RaidArray.State state, int survives, double usedKb, double capacityKb, List<Integer> bay, List<RaidArray.Bay> slots, long ticksLeft) {}
    public record Choice(long id, String name) {}
    /** @param minutes age in real minutes */
    public record BackupView(UUID id, long minutes, String source, double sizeKb) {}

    public final int bays;
    private final Container drives;
    private final @Nullable Nas nas;
    private int labelled;

    /** Which tab the screen shows. Only the client changes it, to hide the bay slots on the other tabs. */
    public int tab;
    public String name = "", note = "";
    public boolean running;
    public int priority, take;
    public double usedKb, capacityKb, progress, heldKb;
    /** Backups that lie on this NAS. */
    public int held;
    public List<BayView> view = List.of();
    public List<ArrayView> arrayViews = List.of();
    public Nas.Schedule schedule = Nas.Schedule.OFF;
    public long target;
    public List<Choice> targets = List.of();
    public List<BackupView> backups = List.of();

    public NasMenu(int bays, int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(bays, id, inventory, new SimpleContainer(bays), null);
        extra.readBlockPos();
    }
    public NasMenu(int id, Inventory inventory, Nas nas) { this(nas.bays(), id, inventory, nas, nas); }

    private NasMenu(int bays, int id, Inventory inventory, Container drives, @Nullable Nas nas) {
        super(NasFeature.menu(bays).get(), id, inventory);
        this.bays = bays;
        this.drives = drives;
        this.nas = nas;
        for (int i = 0; i < bays; i++) addSlot(new BaySlot(i, bayX(bays, i) + 1, bayY(bays, i) + 1));
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    public static int bayX(int bays, int i) { return (WIDTH - Math.min(6, bays) * BAY_STEP) / 2 + i % 6 * BAY_STEP + (BAY_STEP - 18) / 2; }
    /** A single row stands in the middle of the room for two. */
    public static int bayY(int bays, int i) { return Layout.TOP + (bays > 6 ? i / 6 * ROW : ROW / 2); }

    private final class BaySlot extends Slot {
        BaySlot(int index, int x, int y) { super(drives, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) {
            PartSpec p = Part.of(player.level().registryAccess(), stack);
            return p != null && p.type() == PartType.DRIVE && p.stat("cold") == 0 && !OsLabel.on(stack) && mayChange();
        }
        @Override public boolean mayPickup(Player who) { return mayChange(); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        @Override public boolean isActive() { return tab == 0; }
    }

    private boolean mayChange() {
        return nas == null || player instanceof ServerPlayer p && Networks.of(p.level().getServer()).allows(p, nas.id(), Right.MANAGE) && Remote.near(p, nas.host);
    }
    @Override public boolean stillValid(Player player) { return nas == null ? drives.stillValid(player) : Remote.stillValid(player, nas); }

    @Override public void broadcastChanges() {
        // Keeps the figures in the drive tooltips up to date while the player looks.
        if (nas != null && labelled++ % 20 == 0) nas.label();
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(nas.name().getString());
        buf.writeUtf(nas.note());
        buf.writeBoolean(nas.on());
        buf.writeInt(nas.priority());
        buf.writeInt(nas.take());
        buf.writeDouble(nas.usedKb() + nas.heldKb());
        buf.writeDouble(nas.capacityKb());
        buf.writeVarInt(nas.held().size());
        buf.writeDouble(nas.heldKb());
        buf.writeDouble(Math.round(nas.progress() * 100) / 100.0);
        for (int i = 0; i < bays; i++) {
            Drive d = nas.drive(i);
            buf.writeEnum(nas.light(i));
            buf.writeVarInt(d == null ? 0 : (int) Math.round(d.health() * 100));
            buf.writeBoolean(nas.spare(i));
        }
        List<RaidArray> arrays = nas.arrays();
        buf.writeVarInt(arrays.size());
        for (RaidArray a : arrays) {
            GameCodecs.UUID_STREAM.encode(buf, a.id());
            buf.writeEnum(a.level());
            buf.writeEnum(a.state());
            buf.writeVarInt(nas.survives(a));
            buf.writeDouble(a.usedKb());
            buf.writeDouble(a.capacityKb());
            buf.writeVarInt(a.slots());
            long left = 0;
            for (int i = 0; i < a.slots(); i++) {
                buf.writeVarInt(nas.bayOf(a, i) + 1);
                buf.writeEnum(a.bay(i));
                left = Math.max(left, a.rebuildTicksLeft(i));
            }
            buf.writeVarLong(left);
        }
        buf.writeEnum(nas.schedule());
        buf.writeVarLong(nas.target());
        List<NetDevice> targets = nas.targets();
        buf.writeVarInt(targets.size());
        for (NetDevice d : targets) {
            buf.writeVarLong(d.id());
            buf.writeUtf(d.name().getString());
        }
        List<Backup> backups = nas.backups();
        buf.writeVarInt(backups.size());
        long now = nas.networks().now();
        for (Backup b : Seq.reversed(backups)) {
            GameCodecs.UUID_STREAM.encode(buf, b.id());
            // In whole minutes, so that the view is not sent again every tick.
            buf.writeVarLong(Math.max(0, now - b.taken()) / 1_200);
            buf.writeUtf(b.source());
            buf.writeDouble(b.sizeKb());
        }
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf(); note = buf.readUtf(); running = buf.readBoolean(); priority = buf.readInt(); take = buf.readInt();
        usedKb = buf.readDouble(); capacityKb = buf.readDouble(); held = buf.readVarInt(); heldKb = buf.readDouble(); progress = buf.readDouble();
        List<BayView> bayViews = new ArrayList<>();
        for (int i = 0; i < bays; i++) bayViews.add(new BayView(buf.readEnum(Nas.Light.class), buf.readVarInt(), buf.readBoolean()));
        view = bayViews;
        List<ArrayView> found = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) {
            UUID id = GameCodecs.UUID_STREAM.decode(buf);
            RaidLevel level = buf.readEnum(RaidLevel.class);
            RaidArray.State state = buf.readEnum(RaidArray.State.class);
            int survives = buf.readVarInt();
            double used = buf.readDouble(), capacity = buf.readDouble();
            List<Integer> at = new ArrayList<>();
            List<RaidArray.Bay> slots = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) {
                at.add(buf.readVarInt() - 1);
                slots.add(buf.readEnum(RaidArray.Bay.class));
            }
            found.add(new ArrayView(id, level, state, survives, used, capacity, at, slots, buf.readVarLong()));
        }
        arrayViews = found;
        schedule = buf.readEnum(Nas.Schedule.class);
        target = buf.readVarLong();
        List<Choice> choices = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) choices.add(new Choice(buf.readVarLong(), buf.readUtf()));
        targets = choices;
        List<BackupView> list = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) list.add(new BackupView(GameCodecs.UUID_STREAM.decode(buf), buf.readVarLong(), buf.readUtf(), buf.readDouble()));
        backups = list;
    }

    private static <E> @Nullable E pick(E[] all, int i) { return i >= 0 && i < all.length ? all[i] : null; }

    @Override public void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (nas == null || !Networks.of(player.level().getServer()).allows(player, nas.id(), Right.MANAGE)) return;
        switch (action) {
            case MAKE -> {
                RaidLevel level = pick(RaidLevel.values(), buf.readVarInt());
                int mask = buf.readVarInt();
                if (level == null) return;
                said(nas.makeArray(level, mask));
            }
            case REMOVE -> said(nas.removeArray(GameCodecs.UUID_STREAM.decode(buf), buf.readBoolean()));
            case SPARE -> {
                int bay = buf.readVarInt();
                if (bay < 0 || bay >= bays) return;
                said(nas.spare(bay, !nas.spare(bay)));
            }
            case SCHEDULE -> {
                Nas.Schedule next = pick(Nas.Schedule.values(), buf.readVarInt());
                if (next == null) return;
                nas.schedule(next);
            }
            case TARGET -> {
                long id = buf.readVarLong();
                if (id != 0 && nas.targets().stream().noneMatch(d -> d.id() == id)) return;
                nas.target(id);
            }
            case SNAPSHOT -> nas.snapshot();
            case RESTORE -> nas.restore(GameCodecs.UUID_STREAM.decode(buf));
            case PRIORITY -> nas.priority(buf.readInt());
            case TAKE -> nas.take(buf.readInt());
            default -> { return; }
        }
        syncSoon();
    }

    private void said(@Nullable String refusal) { nas.note(refusal == null ? "" : refusal); }
}
