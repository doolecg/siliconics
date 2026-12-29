package dev.siliconics.practice;

import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.LayState;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Tiles;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** The place one chapter is played in, and what stands on it. Places in it count from its north-west corner. */
public final class Room extends Builder {
    public static final int WIDE = 17, DEEP = 13, TALL = 7;
    private final BlockPos origin;
    /** Something a step wants to remember while it lasts. */
    long note;

    public Room(EntityPlayerMP p, BlockPos origin) { super(p); this.origin = origin; }

    public BlockPos spot(int x, int y, int z) { return origin.add(x, y, z); }
    public BlockPos spot(int x, int z) { return spot(x, 0, z); }
    private AxisAlignedBB bounds() { return new AxisAlignedBB(origin.getX(), origin.getY() - 1, origin.getZ(), origin.getX() + WIDE, origin.getY() + TALL, origin.getZ() + DEEP); }
    public boolean loaded() { return Stream.of(spot(0, 0), spot(WIDE, 0), spot(0, DEEP), spot(WIDE, DEEP)).allMatch(level::isBlockLoaded); }

    /** Takes everything away, with what falls out of it, and lays the floor again. */
    public void clear() {
        empty(spot(0, 0, 0), spot(WIDE - 1, TALL - 1, DEEP - 1));
        fill(Flat.state("smooth_stone"), 0, -1, 0, WIDE - 1, -1, DEEP - 1);
        fill(Flat.state("polished_andesite"), 0, -1, DEEP - 1, WIDE - 1, -1, DEEP - 1);
        fill(Flat.state("gray_concrete"), 0, 0, 0, WIDE - 1, 3, 0);
    }
    public void fill(IBlockState state, int x0, int y0, int z0, int x1, int y1, int z1) {
        fill(state, spot(x0, y0, z0), spot(x1, y1, z1));
    }

    // ------------------------------------------------------------------ what is here now
    public Stream<NetDevice> devices() {
        AxisAlignedBB in = bounds();
        return List.copyOf(networks.loaded()).stream().filter(d -> d.host.getWorld() == level && in.contains(Positions.atCenterOf(d.pos())));
    }
    public <T> Optional<T> device(Class<T> type) { return devices().filter(type::isInstance).map(type::cast).findFirst(); }
    public Optional<NetDevice> host(String block) {
        return devices().filter(d -> BuiltInRegistries.BLOCK.getKey(Tiles.getBlockState(d.host).getBlock()).getPath().equals(block)).findFirst();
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
        for (EnumFacing d : EnumFacing.values()) {
            if (level.getTileEntity(block.offset(d)) instanceof CableEntity c && c.part(d.getOpposite()) instanceof PortPlate p) return p;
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
        power(side(gen, EnumFacing.NORTH), side(tower, EnumFacing.NORTH), side(sw, EnumFacing.NORTH));
        wire(11, side(tower, EnumFacing.EAST), side(sw, EnumFacing.WEST));
    }
    public void wire(int colour, LayState.Point... points) { data(CableType.CAT5E, colour, points); }
    /** A desk screen, joined to the switch. */
    public void screen(String name, int x) {
        machine(name, spot(x, 3));
        wire(4, side(spot(x, 3), EnumFacing.NORTH), side(spot(7, 3), EnumFacing.NORTH));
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
