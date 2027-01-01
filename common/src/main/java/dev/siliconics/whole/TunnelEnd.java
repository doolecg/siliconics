package dev.siliconics.whole;

import dev.siliconics.platform.Platform;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.Cell;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Bridges;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.network.Warning;
import dev.siliconics.pocket.PadJump;
import dev.siliconics.quantum.Lending;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One end of a Quantum Tunnel. The Broadcaster looks after all of its ways: it borrows their qubits and joins networks and power.
 * Players can walk through from both ends.
 */
public final class TunnelEnd extends CoreEntity {
    /** What keeps a way from working, or that it does. */
    public enum Status {
        OPEN, UNLINKED, AWAY, BROKEN, NO_QUBITS, NO_POWER;
        public Component text() { return Text.of("tunnel.status." + name().toLowerCase(Locale.ROOT)); }
    }

    private static final int LOOK_EVERY = 20;
    /** Often enough that nobody runs through the opening between two looks. */
    private static final int CARRY_EVERY = 2;

    private final NetDevice device = new Core() {
        // A switch passes traffic on to the other end.
        @Override public Role role() { return Role.SWITCH; }
        @Override public double wants() { return whole() && linked ? Wholes.TUNNEL_FE.get() * PowerGrid.WATTS_PER_FE.get() : 0; }
        @Override public void powered(double watts) {
            boolean now = holds(watts >= wants() * 0.99 ? watts : 0, powered);
            if (now != powered) waysChanged();
            powered = now;
        }
        @Override public List<NetDevice> powerLinks() {
            List<NetDevice> out = new ArrayList<>(super.powerLinks());
            if (receiver()) { if (from() != null) out.add(from.device); }
            else for (TunnelEnd e : joined) if (e.from() == TunnelEnd.this) out.add(e.device);
            return out;
        }
        @Override public List<Warning> warnings() {
            Status s = status();
            return !linked || s == Status.OPEN ? List.of() : List.of(new Warning(true, s.text()));
        }
    };

    private boolean linked, powered, keeping;
    /** Whether the chunks were asked for or let go since this loaded. What was saved may differ from what the game keeps, after a kill or a new link. */
    private boolean sure;
    private int nextLook;
    /** Of a Broadcaster: the Receiver that players go to, or 0 for the first. */
    private long exit;
    /** Of a Broadcaster: how its ways are, and the ends that share its power. */
    private final Map<Long, Status> ways = new HashMap<>();
    private List<TunnelEnd> joined = List.of();
    /** Of a Receiver: the Broadcaster that shares its power with it. */
    private @Nullable TunnelEnd from;
    /** Who stands in the opening and is not taken, because they have just come out of it or been told why not. */
    private final Set<UUID> inside = new HashSet<>();

    TunnelEnd(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public NetDevice device() { return device; }
    public boolean receiver() { return getBlockState().is(Wholes.RECEIVER.get()); }
    private @Nullable TunnelEnd from() { return from != null && !from.isRemoved() && from.joined.contains(this) ? from : null; }
    void waysChanged() { nextLook = 0; }

    /** How this end is as a whole. A Broadcaster is open while one of its ways is. */
    public Status status() {
        if (!linked) return Status.UNLINKED;
        if (!whole()) return Status.BROKEN;
        if (receiver()) {
            Tunnels.Way w = Tunnels.of(device.networks().server()).to(device.id());
            NetDevice d = w == null ? null : device.networks().device(w.from());
            return d != null && d.host instanceof TunnelEnd e ? e.ways.getOrDefault(device.id(), Status.AWAY) : Status.AWAY;
        }
        return ways.containsValue(Status.OPEN) ? Status.OPEN : ways.getOrDefault(exit(), Status.AWAY);
    }
    Status status(long receiver) { return ways.getOrDefault(receiver, Status.AWAY); }
    /** The Receiver that players go to from this Broadcaster, or 0. */
    long exit() {
        List<Tunnels.Way> all = Tunnels.of(device.networks().server()).from(device.id());
        return all.stream().anyMatch(w -> w.to() == exit) ? exit : all.isEmpty() ? 0 : all.get(0).to();
    }
    void exit(long receiver) { exit = receiver; setChanged(); }

    @Override protected Component state() { return status().text(); }
    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.TUNNEL_LOOP, Sounds.AS_MADE); }
    @Override protected Voice voice() { return new Voice(Sounds.TUNNEL_START, Sounds.TUNNEL_STOP); }

    // ------------------------------------------------------------------ the ways
    @Override protected void work(ServerLevel level) {
        if (nextLook-- <= 0) {
            nextLook = LOOK_EVERY;
            Tunnels all = Tunnels.of(level.getServer());
            linked = receiver() ? all.to(device.id()) != null : !all.from(device.id()).isEmpty();
            if (!receiver()) look(all);
            keep(level, linked && whole() && Wholes.TUNNEL_LOADS.get());
            Status s = status();
            glow(level, s == Status.OPEN ? Glow.ON : s == Status.UNLINKED ? Glow.OFF : Glow.FAULT);
        }
        if (whole() && linked && level.getGameTime() % CARRY_EVERY == 0) carry(level);
    }

    private void look(Tunnels all) {
        Networks n = device.networks();
        List<TunnelEnd> now = new ArrayList<>();
        Map<Long, Status> was = Map.copyOf(ways);
        ways.clear();
        for (Tunnels.Way w : all.from(device.id())) {
            NetDevice d = n.device(w.to());
            Status s = way(n, d, was.getOrDefault(w.to(), Status.AWAY));
            ways.put(w.to(), s);
            if (s == Status.OPEN || s == Status.NO_POWER) {
                TunnelEnd e = (TunnelEnd) d.host;
                now.add(e);
                e.from = this;
            }
            if (s == Status.OPEN) Bridges.join(n, w.bridge(), device, d, Wholes.TUNNEL_GB.get());
            else Bridges.cut(n, w.bridge());
            if (s != was.get(w.to()) && d != null && d.host instanceof TunnelEnd e) e.waysChanged();
        }
        if (now.equals(joined)) return;
        joined = now;
        device.changed();
    }
    private Status way(Networks n, @Nullable NetDevice d, Status was) {
        if (d == null || !(d.host instanceof TunnelEnd far) || far.isRemoved()) return Status.AWAY;
        if (!whole() || !far.whole()) return Status.BROKEN;
        Network here = device.network(), there = d.network();
        // Both are being put together again after a change, which takes a tick.
        if (here == null || there == null) return was;
        Tunnels.Loan holder = new Tunnels.Loan(d.id());
        Component use = Text.of("tunnel.use", d.name());
        // Either side may have the quantum computer.
        if (Lending.lend(here, holder, use, Wholes.TUNNEL_QUBITS.get()) == null && (there == here || Lending.lend(there, holder, use, Wholes.TUNNEL_QUBITS.get()) == null)) return Status.NO_QUBITS;
        return powered && far.powered ? Status.OPEN : Status.NO_POWER;
    }

    /** Somebody else asked for the chunks of this end. It decides at its next look whether it needs them. */
    void asked() { sure = false; }

    private void keep(ServerLevel level, boolean on) {
        if (keeping == on && sure) return;
        sure = true;
        keeping = on;
        setChanged();
        loadAround(level, getBlockPos(), on);
    }

    @Override protected void apart(ServerLevel level) {
        powered = false;
        for (Tunnels.Way w : Tunnels.of(level.getServer()).from(device.id())) Bridges.cut(device.networks(), w.bridge());
        joined = List.of();
        ways.replaceAll((id, s) -> Status.BROKEN);
        waysChanged();
    }
    @Override protected void breaking(ServerLevel level) {
        super.breaking(level);
        keep(level, false);
        Tunnels.part(level.getServer(), this);
    }

    // ------------------------------------------------------------------ players
    /** The plane of the ring lies this far behind the core, and its opening reaches this far from the middle. */
    private static final int RING = 2, REACH = 2;
    /** The light lies in the middle of the ring, and only who touches it is taken. */
    private static final double RIM = 0.3;

    private AABB mouth() {
        AABB all = AABB.of(BoundingBox.fromCorners(Structure.at(getBlockPos(), facing(), new Cell(-REACH, -REACH, RING)), Structure.at(getBlockPos(), facing(), new Cell(REACH, REACH, RING))));
        return facing().getAxis() == Direction.Axis.Z ? all.deflate(0, 0, RIM) : all.deflate(RIM, 0, 0);
    }

    private void carry(ServerLevel level) {
        AABB mouth = mouth();
        // Those who ride together go together.
        Map<Entity, List<ServerPlayer>> groups = new LinkedHashMap<>();
        Set<UUID> here = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            Entity root = p.getRootVehicle();
            if (!p.isAlive() || p.isSpectator() || !root.getBoundingBox().intersects(mouth)) continue;
            here.add(p.getUUID());
            if (!inside.contains(p.getUUID())) groups.computeIfAbsent(root, k -> new ArrayList<>()).add(p);
        }
        inside.retainAll(here);
        groups.forEach((root, who) -> {
            String no = go(level, root, who);
            if (no == null) return;
            for (ServerPlayer p : who) {
                p.displayClientMessage(Text.of("tunnel." + no), true);
                inside.add(p.getUUID());
            }
        });
    }

    /** Sends them to the other end. Returns why not, as the end of a translation key, or null when they are gone. */
    private @Nullable String go(ServerLevel level, Entity root, List<ServerPlayer> who) {
        Status s = receiver() ? status() : status(exit());
        TunnelEnd to = receiver() ? from() : joined.stream().filter(e -> e.device.id() == exit()).findFirst().orElse(null);
        if (s != Status.OPEN || to == null) return "status." + (s == Status.OPEN ? Status.AWAY : s).name().toLowerCase(Locale.ROOT);
        if (!who.stream().allMatch(p -> allows(p, Right.VIEW) && to.allows(p, Right.VIEW))) return "no_right";
        ServerLevel there = (ServerLevel) to.getLevel();
        Arrival at = to.arrival(there, root);
        if (at == null) return "no_room";
        for (ServerPlayer p : who) to.inside.add(p.getUUID());
        Vec3 left = root.position();
        Entity moved = Platform.GET.travel(root, there, at.pos, Vec3.ZERO, at.yaw, 0);
        if (moved == null) {
            // Another mod said no.
            for (ServerPlayer p : who) to.inside.remove(p.getUUID());
            return "refused";
        }
        moved.resetFallDistance();
        PadJump.sparks(level, left);
        PadJump.sparks(there, at.pos);
        Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
        Sounds.play(there, to.getBlockPos(), Sounds.QUANTUM_LINK);
        return null;
    }

    private record Arrival(Vec3 pos, float yaw) {}
    /** Heights to try, from the floor the ring stands on. */
    private static final int[] HEIGHTS = {0, 1, 2, -1, -2, -3};
    /** Beside the stand, which is in the middle in front of the ring. */
    private static final int[] ASIDE = {-1, 1, -2, 2, 0};

    /** A free place on firm ground in front of the ring, or else behind it, with the ring at their back. */
    private @Nullable Arrival arrival(ServerLevel level, Entity root) {
        AABB all = root.getBoundingBox();
        for (Entity e : root.getIndirectPassengers()) all = all.minmax(e.getBoundingBox());
        AABB size = all.move(root.position().scale(-1));
        for (int side : new int[] {-1, 1}) for (int far = 1; far <= 4; far++) for (int y : HEIGHTS) for (int x : ASIDE) {
            Vec3 at = Vec3.atBottomCenterOf(Structure.at(getBlockPos(), facing(), new Cell(x, y - REACH - 1, RING + side * far)));
            AABB box = size.move(at);
            if (level.noCollision(null, box) && !level.noCollision(null, box.move(0, -0.6, 0)) && !level.containsAnyLiquid(box)) return new Arrival(at, (side < 0 ? facing() : facing().getOpposite()).toYRot());
        }
        // Over a drop the ring itself is the only ground there is.
        for (int x : ASIDE) {
            Vec3 at = Vec3.atBottomCenterOf(Structure.at(getBlockPos(), facing(), new Cell(x, -REACH, RING)));
            if (level.noCollision(null, size.move(at))) return new Arrival(at, facing().toYRot());
        }
        return null;
    }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        out.putLong("exit", exit);
        out.putBoolean("keeping", keeping);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        exit = in.getLongOr("exit", 0);
        keeping = in.getBooleanOr("keeping", false);
    }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new TunnelMenu(id, inventory, this); }
}
