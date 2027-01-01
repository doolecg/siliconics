package dev.siliconics.practice;

import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.LayState;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The place one chapter is played in, and what stands on it. Places in it count from its north-west corner. */
public final class Room extends Builder {
    public static final int WIDE = 17, DEEP = 13, TALL = 7;
    private static final int CLEARING = 5;
    private final BlockPos origin;
    /** Something a step wants to remember while it lasts. */
    long note;

    public Room(ServerPlayer p, BlockPos origin) { super(p); this.origin = origin; }

    public BlockPos spot(int x, int y, int z) { return origin.offset(x, y, z); }
    public BlockPos spot(int x, int z) { return spot(x, 0, z); }
    private AABB bounds() { return new AABB(origin.getX(), origin.getY() - 1, origin.getZ(), origin.getX() + WIDE, origin.getY() + TALL, origin.getZ() + DEEP); }
    public boolean loaded() { return Stream.of(spot(0, 0), spot(WIDE, 0), spot(0, DEEP), spot(WIDE, DEEP)).allMatch(level::isLoaded); }

    /** Takes away the trees that stand over the room and close around it. */
    public void clearing() { empty(spot(-CLEARING, 0, -CLEARING), spot(WIDE + CLEARING, 3 * TALL, DEEP + CLEARING)); }
    /** Takes everything away, with what falls out of it, and lays the floor again. */
    public void clear() {
        empty(spot(0, 0, 0), spot(WIDE - 1, TALL - 1, DEEP - 1));
        fill(Blocks.SMOOTH_STONE.defaultBlockState(), 0, -1, 0, WIDE - 1, -1, DEEP - 1);
        fill(Blocks.POLISHED_ANDESITE.defaultBlockState(), 0, -1, DEEP - 1, WIDE - 1, -1, DEEP - 1);
        fill(Blocks.CONCRETE.gray().defaultBlockState(), 0, 0, 0, WIDE - 1, 3, 0);
    }
    public void fill(BlockState state, int x0, int y0, int z0, int x1, int y1, int z1) {
        fill(state, spot(x0, y0, z0), spot(x1, y1, z1));
    }

    // ------------------------------------------------------------------ what is here now
    public Stream<NetDevice> devices() {
        AABB in = bounds();
        return List.copyOf(networks.loaded()).stream().filter(d -> d.host.getLevel() == level && in.contains(Vec3.atCenterOf(d.pos())));
    }
    public <T> Optional<T> device(Class<T> type) { return devices().filter(type::isInstance).map(type::cast).findFirst(); }
    public Optional<NetDevice> host(String block) {
        return devices().filter(d -> BuiltInRegistries.BLOCK.getKey(d.host.getBlockState().getBlock()).getPath().equals(block)).findFirst();
    }
    public boolean computer(Predicate<Computer> is) { return device(Computer.class).filter(is).isPresent(); }
    /** The network of a block by its name, or null while it has none with a computer that runs. */
    public @Nullable Network network(String block) {
        Network n = host(block).map(NetDevice::network).orElse(null);
        return n != null && n.hasComputer() ? n : null;
    }
    public boolean joined(String a, String b) {
        Network n = network(a);
        return n != null && n == network(b);
    }
    public @Nullable Network computerNetwork() { return device(Computer.class).map(NetDevice::network).orElse(null); }
    public long stored(String item) {
        Network n = computerNetwork();
        return n == null ? 0 : n.count(key(item));
    }
    /** The plate that touches a block, or null. */
    public @Nullable PortPlate plateAt(BlockPos block) {
        for (Direction d : Direction.values()) {
            if (level.getBlockEntity(block.relative(d)) instanceof CableEntity c && c.part(d.getOpposite()) instanceof PortPlate p) return p;
        }
        return null;
    }
    /** How many data cables join two devices. */
    public long cables(NetDevice a, NetDevice b) {
        return networks.runs().stream().filter(r -> r.type().carriesData() && r.plugs().stream().anyMatch(p -> p.device() == a.id()) && r.plugs().stream().anyMatch(p -> p.device() == b.id())).count();
    }
    public List<BlockPos> places(String... blocks) {
        List<BlockPos> out = new ArrayList<>();
        for (String b : blocks) host(b).ifPresent(d -> out.add(d.pos()));
        return out;
    }

    // ------------------------------------------------------------------ what chapters start with
    /** A generator and a computer joined to a switch, all running. {@code drive} may be null. */
    public void base(String board, String cpu, String ram, @Nullable String drive, String switches) {
        BlockPos gen = spot(2, 3), tower = spot(4, 3), sw = spot(7, 3);
        fuel(gen);
        machine("tower_case", tower);
        parts(tower, board, cpu, "cooler", "psu", ram, drive);
        machine(switches, sw);
        power(side(gen, Direction.NORTH), side(tower, Direction.NORTH), side(sw, Direction.NORTH));
        wire(11, side(tower, Direction.EAST), side(sw, Direction.WEST));
    }
    public void wire(int colour, LayState.Point... points) { data(CableType.CAT5E, colour, points); }
    /** A desk screen, joined to the switch. */
    public void screen(String name, int x) {
        machine(name, spot(x, 3));
        wire(4, side(spot(x, 3), Direction.NORTH), side(spot(7, 3), Direction.NORTH));
    }
    /** Puts items in the network. Returns false, with nothing put in, if it is not ready to take them all. */
    public boolean stock(Object... items) {
        Network n = computerNetwork();
        if (n == null || !n.hasComputer()) return false;
        for (int i = 0; i < items.length; i += 2) if (n.insert(null, 0, key((String) items[i]), (int) items[i + 1], false) < (int) items[i + 1]) return false;
        for (int i = 0; i < items.length; i += 2) n.insert(null, 0, key((String) items[i]), (int) items[i + 1], true);
        return true;
    }
}
