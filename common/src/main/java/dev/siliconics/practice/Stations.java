package dev.siliconics.practice;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.Mode;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.LayState;
import dev.siliconics.comms.CommsData;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.Dishes;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.sensor.QuantumSensor;
import dev.siliconics.whole.ReactorEntity;
import dev.siliconics.whole.Structure;
import dev.siliconics.whole.TunnelEnd;
import dev.siliconics.whole.Tunnels;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The example stations of the practice world: a street with a bay for each thing the mod can do, all running, with labels and a
 * book. On the left is how to build it, and on the right what to use it for. Each bay counts its places from its own middle line.
 */
public final class Stations extends Builder {
    /**
     * A bay from one place to another along its front. Those that face the other way are built by the same code, turned round.
     * A {@code deep} one has room behind the machines.
     */
    private record Bay(String id, boolean left, int from, int to, boolean deep, Consumer<Stations> build) {
        int wide() { return to - from + 1; }
    }
    private static Bay bay(String id, boolean left, int from, int to, boolean deep, Consumer<Stations> build) { return new Bay(id, left, from, to, deep, build); }
    /** Where the street begins and how far its middle is from the kerb. The front of a bay is at 3 in its own places. */
    private static final int GATE = -60, KERB = 5, FRONT = 3, WALL_AT = -3, DEEP_AT = -13, LINTEL = Y + 4, HIGH_LINTEL = Y + 6, ROOF = Y + 8, PIER = 1, BEAM = GATE - 4;
    /** From the gate on, first those on the left and then those on the right. */
    private static final List<Bay> BAYS = List.of(
            bay("starter", true, -27, -19, false, Stations::starter),
            bay("chips", true, -41, -32, false, Stations::chips),
            bay("base", true, -17, 21, false, s -> { s.base(); s.automation(); }),
            bay("rack", true, 20, 33, false, Stations::rack),
            bay("relay", true, 50, 62, false, Stations::relay),
            bay("messages", true, 0, 17, false, Stations::messages),
            bay("quantum", true, 32, 71, true, s -> { s.quantum(); s.reactor(); s.tunnel(); }),
            bay("worlds", true, 78, 131, true, s -> { s.worlds(); s.pads(); }),
            bay("jobs", false, 0, 12, false, s -> s.uses.jobs()),
            bay("ore", false, 0, 12, false, s -> s.uses.ore()),
            bay("sorting", false, 0, 18, false, s -> s.uses.sorting()),
            bay("farm", false, 0, 12, false, s -> s.uses.farm()),
            bay("endless", false, 0, 13, false, s -> s.uses.endless()),
            bay("water", false, 0, 12, false, s -> s.uses.water()),
            bay("matter", false, 0, 14, false, s -> s.uses.matter()),
            bay("storage", false, 0, 14, false, s -> s.uses.storage()),
            bay("repair", false, 0, 12, false, s -> s.uses.repair()),
            bay("channels", false, 0, 13, false, s -> s.uses.channels()),
            bay("power", false, 0, 12, false, s -> s.uses.power()),
            bay("nether", false, 0, 12, false, s -> s.uses.nether()));
    /** The stages in the order they are built. The last ones need networks that have settled. */
    public static final List<String> STAGES = Stream.of(Stream.of("ground", "clear"), IntStream.range(0, Land.strips(GATE, GATE + length())).mapToObj(i -> "land" + i), Stream.of("trees", "gate"),
            BAYS.stream().map(Bay::id), Stream.of("fill", "stock", "wall", "show", "load", "done")).flatMap(s -> s).toList();
    /** A name over the front of a bay, and what it stands over. */
    private record Stop(String id, Bay bay, double x) {}
    private static final List<Stop> PLACES = BAYS.stream().flatMap(b -> switch (b.id) {
        // These show more than one thing each.
        case "base" -> Stream.of(new Stop("base", b, -4), new Stop("cards", b, 14));
        case "quantum" -> Stream.of(new Stop("quantum", b, 41), new Stop("reactor", b, 55), new Stop("tunnel", b, 65));
        case "worlds" -> Stream.of(new Stop("worlds", b, 95), new Stop("pads", b, 121));
        default -> Stream.of(new Stop(b.id, b, (b.from + b.to) / 2.0));
    }).toList();
    /** What the list of the practice world takes its player to. */
    public static final List<String> STOPS = PLACES.stream().map(Stop::id).toList();
    /** Goes up with each change to the stations, so that worlds with older ones build them again. */
    static final int VERSION = 11;

    private static final int EAST = GATE + length();
    /** Where the player begins, looking down the street, and the loader of the pad beside it that the jump pad leads to. */
    static final BlockPos START = new BlockPos(GATE - 13, Y, 0), ARRIVALS = new BlockPos(GATE - 9, Y, -4);

    private static int length() { return Math.max(length(true), length(false)); }
    private static int length(boolean left) { return PIER + BAYS.stream().filter(b -> b.left == left).mapToInt(b -> b.wide() + PIER).sum(); }
    /** How far along the street the first place of a bay is. */
    private static int along(Bay bay) {
        int at = GATE + PIER;
        for (Bay b : BAYS) {
            if (b == bay) return at;
            if (b.left == bay.left) at += b.wide() + PIER;
        }
        throw new IllegalArgumentException(bay.id);
    }
    private static Bay named(String id) { return BAYS.stream().filter(b -> b.id.equals(id)).findFirst().orElseThrow(); }

    public Stations(ServerPlayer p) { super(p); }

    /** Counts places from the middle line of a bay from now on. */
    final void into(Bay bay) {
        // A bay on the right is turned round, so its first place is at its far end.
        int x = bay.left ? along(bay) - bay.from : along(bay) + bay.to;
        from(new BlockPos(x, 0, bay.left ? -KERB - 1 - FRONT : KERB + 1 + FRONT), !bay.left);
    }
    final void into(String bay) { into(named(bay)); }

    /** Where someone stands to look at a stop of the list, and which way they look. */
    static BlockPos before(int stop) {
        Bay bay = PLACES.get(stop).bay;
        int x = (int) PLACES.get(stop).x;
        return new BlockPos(bay.left ? along(bay) + x - bay.from : along(bay) + bay.to - x, Y, bay.left ? -KERB + 1 : KERB - 1);
    }
    static float facing(int stop) { return PLACES.get(stop).bay.left ? 180 : 0; }

    public void stage(String name) {
        from(BlockPos.ZERO, false);
        switch (name) {
            case "ground" -> ground();
            // Older stations or trees may stand here, and nothing can be built into them.
            case "clear" -> empty(land.low(), land.high());
            case "trees" -> land.trees();
            case "gate" -> gate();
            case "load" -> load();
            case "done" -> keep("remove");
            case "fill" -> { fill(); uses.fill(); }
            case "stock" -> { stock(); uses.stock(); }
            case "wall" -> wall();
            case "show" -> { show(); uses.show(); }
            case "check" -> check();
            default -> {
                if (name.startsWith("land")) {
                    land.strip(Integer.parseInt(name.substring(4)));
                    return;
                }
                Bay bay = named(name);
                into(bay);
                shell(bay);
                bay.build.accept(this);
            }
        }
    }
    private final Uses uses = new Uses(this);
    private final Land land = new Land(this, BAYS.stream().map(Stations::plot).toList(), GATE, EAST, KERB, ROOF, woods("relay", AWAY.east(4)), woods("quantum", FAR_RING));
    /** The ground of a bay in the world. */
    private static Land.Plot plot(Bay bay) {
        int west = along(bay) - PIER, east = west + bay.wide() + 2 * PIER - 1, front = KERB + 1, back = front + FRONT - (bay.deep ? DEEP_AT : WALL_AT);
        return bay.left ? new Land.Plot(west, east, -back, -front, true) : new Land.Plot(west, east, front, back, false);
    }
    /** Where in the world a place lies that belongs to a bay on the left but stands far behind it. */
    private static BlockPos woods(String id, BlockPos at) {
        Bay bay = named(id);
        return new BlockPos(along(bay) + at.getX() - bay.from, Y, at.getZ() - KERB - 1 - FRONT);
    }
    /** The same at another place of the world, for tests with several bases. */
    public void baseAt(BlockPos origin) {
        from(origin, false);
        baseAtOrigin();
    }
    /** A base and what cards do for it, in the places they count from, for tests that need a network at work. */
    public void baseAtOrigin() {
        base();
        automation();
    }

    // ------------------------------------------------------------------ the street
    private static final BlockState POST = block("minecraft:stripped_spruce_log"), BOARDS = block("minecraft:dark_oak_planks"), TRIM = block("minecraft:waxed_cut_copper"), FLOOR = block("minecraft:smooth_stone"),
            DECK = block("minecraft:spruce_planks"), BACK = block("minecraft:white_concrete"), LAMP = block("minecraft:ochre_froglight");

    private static BlockPos pos(int x, int y, int z) { return new BlockPos(x, y, z); }

    /** Keeps all of it loaded while it is built, however far the player sees. */
    private void keep(String how) { run("forceload %s %d %d %d %d".formatted(how, land.low().getX(), land.low().getZ(), land.high().getX(), land.high().getZ())); }
    private void ground() {
        keep("add");
        noWords();
        // Plants grow while someone looks at them.
        run("gamerule random_tick_speed 60");
        run("setworldspawn %d %d %d".formatted(START.getX(), Y, START.getZ()));
    }
    /** Two posts and a beam over the street, with what is on either side, and before it the pad that the jump pad leads to. */
    private void gate() {
        for (int z : new int[] {-KERB, KERB}) fill(POST, pos(BEAM, Y, z), pos(BEAM, ROOF, z));
        fill(BOARDS, pos(BEAM, LINTEL + 1, -KERB + 1), pos(BEAM, ROOF - 1, KERB - 1));
        fill(TRIM, pos(BEAM, LINTEL, -KERB + 1), pos(BEAM, LINTEL, KERB - 1));
        board(BEAM - 0.03, LINTEL + 1.6, 0.5, 3, "gate");
        board(BEAM - 0.03, LINTEL + 1.7, -3.3, 1.7, "gate.left");
        board(BEAM - 0.03, LINTEL + 1.7, 4.3, 1.7, "gate.right");
        fill(block("jump_glass"), ARRIVALS.offset(-2, -1, 0), ARRIVALS.offset(2, -1, 4));
        fill(block("quantum_plate"), ARRIVALS.offset(-1, -1, 1), ARRIVALS.offset(1, -1, 3));
        machine("world_loader", ARRIVALS);
        // A lantern before each wall between two bays.
        for (Bay bay : BAYS) land.lantern(along(bay) - PIER, bay.left ? 1 - KERB : KERB - 1);
    }

    /** The floor, walls and roof of a bay, with its name over the front. */
    private void shell(Bay bay) {
        int west = bay.from - PIER, east = bay.to + PIER, back = bay.deep ? DEEP_AT : WALL_AT;
        // Only a clean room needs all of the height.
        int ceiling = bay.deep ? ROOF : LINTEL + 1, lintel = bay.deep ? HIGH_LINTEL : LINTEL;
        fill(FLOOR, pos(bay.from, Y - 1, back), pos(bay.to, Y - 1, FRONT));
        fill(BACK, pos(west, Y, back), pos(east, ceiling - 1, back));
        fill(BOARDS, pos(west, ceiling, back), pos(east, ROOF, FRONT));
        for (int x : new int[] {west, east}) {
            fill(BACK, pos(x, Y, back), pos(x, ceiling - 1, FRONT - 1));
            fill(POST, pos(x, Y - 1, FRONT), pos(x, ROOF, FRONT));
        }
        fill(BOARDS, pos(bay.from, lintel + 1, FRONT), pos(bay.to, ROOF, FRONT));
        fill(TRIM, pos(bay.from, lintel, FRONT), pos(bay.to, lintel, FRONT));
        for (int z = FRONT - 2; z > back; z -= 3) for (int x = bay.from + 1; x <= bay.to; x += 3) fill(LAMP, pos(x, ceiling, z), pos(x, ceiling, z));
        // The lamps up there are too far away to light what stands at the back.
        if (bay.deep) for (int z : new int[] {-2, -9}) for (int x = bay.from + 2; x <= bay.to; x += 4) fill(LAMP, pos(x, Y - 1, z), pos(x, Y - 1, z));
        for (Stop stop : PLACES) {
            if (stop.bay != bay) continue;
            title(stop.x + 0.5, lintel + 1.55, FRONT + 1.03, 2.4, "bay." + stop.id);
            title(stop.x + 0.5, lintel + 1.12, FRONT + 1.03, 1.2, "bay." + stop.id + ".sub");
        }
    }

    // ------------------------------------------------------------------ making the parts
    private void chips() {
        BlockPos litho = at(-38), bench = at(-34);
        machine("lithography", litho);
        put(litho, 0, "wafer", 32);
        put(litho, 1, "minecraft:redstone", 64);
        put(litho, 2, "mask_basic", 1);
        fuel(at(-37));
        machine("recovery_bench", bench);
        fuel(at(-33));
        sign(-38, "lithography", 4);
        high(-37, "generator", 3);
        sign(-34, "recovery_bench", 4);
        chest(at(-36), "quartz", 64, "redstone", 64, "copper_ingot", 64, "iron_ingot", 64, "gold_ingot", 64, "diamond", 32, "siliconics:raw_silicon", 64, "siliconics:silicon", 64, "siliconics:wafer", 64,
                "siliconics:mask_basic", 1, "siliconics:mask_advanced", 1, "siliconics:mask_elite", 1, "siliconics:chip_basic", 64, "siliconics:chip_advanced", 64, "siliconics:chip_elite", 64);
        sign(-36, "materials", 4);
        book(-40, "making_parts_book", 2);
    }

    // ------------------------------------------------------------------ the first computer
    private void starter() {
        BlockPos gen = at(-24), tower = at(-22), screen = at(-20);
        fuel(gen);
        machine("tower_case", tower);
        parts(tower, "motherboard", "cpu_dual", "cooler", "psu", "ram_4", "hdd");
        put(tower, Computer.OS, "hdd", 1);
        machine("terminal", screen);
        power(side(gen, Direction.EAST), side(tower, Direction.WEST));
        data(CableType.CAT5E, -1, side(tower, Direction.EAST), side(screen, Direction.NORTH));
        sign(-24, "fuel_generator", 4);
        sign(-22, "tower_case", 4);
        sign(-20, "terminal", 4);
        book(-26, "your_first_computer_book", 2);
    }

    // ------------------------------------------------------------------ a base that lasts
    private static final int B = -14;
    /** West of the five places on the cable between the switches that hold a part. */
    private static final BlockPos WALL = new BlockPos(2, Y + 1, -1);
    private void base() {
        for (int i = 0; i < 3; i++) fuel(at(B + i));
        BlockPos tower = at(B + 4), sw = at(B + 6), nas = at(B + 8), tape = at(B + 10), router = at(B + 12), screen = at(B + 14), pattern = at(B + 15), jobs = at(B + 16), warn = at(B + 17), small = at(8);
        machine("tower_case", tower);
        parts(tower, "motherboard_server", "cpu_octo", "cooler_liquid", "psu_gold", "ram_16", null);
        put(tower, Computer.OS, "hdd", 1);
        put(tower, Computer.RAM + 1, "ram_16", 1);
        put(tower, Computer.PCIE, "nic_10g", 1);
        put(tower, Computer.PCIE + 1, "gpu", 1);
        // It stores nothing itself, so that everything lands on the NAS.
        machine("switch_24", sw);
        machine("nas_8", nas);
        for (int i = 0; i < 7; i++) put(nas, i, "hdd_16", 1);
        machine("tape_library", tape);
        put(tape, 0, "backup_tape", 1);
        machine("router", router);
        machine("crafting_terminal", screen);
        machine("pattern_terminal", pattern);
        ((dev.siliconics.terminal.TerminalEntity) entity(pattern)).terminal().grid().setItem(dev.siliconics.terminal.TerminalAccess.STICK, stack("recipe_stick", 16));
        machine("job_monitor", jobs);
        machine("warning_monitor", warn);
        machine("switch_24", small);
        // One power cable along the back serves every machine it passes.
        power(List.of(at(B), at(B + 1), at(B + 2), tower, sw, nas, tape, router, small).stream().map(b -> side(b, Direction.NORTH)).toArray(LayState.Point[]::new));
        // Before the others, so that it can run at the height where the parts on it are easy to reach.
        List<LayState.Point> way = new ArrayList<>(List.of(side(small, Direction.UP)));
        for (int x = 5; x >= 1; x--) way.add(new LayState.Point(WALL.east(x), Optional.empty(), 0.5));
        way.add(side(sw, Direction.UP));
        data(CableType.CAT6A, 3, way.toArray(LayState.Point[]::new));
        for (int i = 0; i < 2; i++) data(CableType.CAT6A, 11, side(tower, Direction.EAST), side(sw, Direction.WEST));
        for (int i = 0; i < 2; i++) data(CableType.CAT6A, 5, side(nas, Direction.WEST), side(sw, Direction.EAST));
        data(CableType.CAT6A, 14, side(tape, Direction.UP), side(sw, Direction.UP));
        data(CableType.CAT6A, 1, side(router, Direction.UP), side(sw, Direction.UP));
        data(CableType.CAT6A, 4, side(screen, Direction.NORTH), side(sw, Direction.UP));
        data(CableType.CAT6A, 4, side(pattern, Direction.NORTH), side(sw, Direction.UP));
        data(CableType.CAT6A, 0, side(jobs, Direction.NORTH), side(small, Direction.WEST));
        data(CableType.CAT6A, 0, side(warn, Direction.NORTH), side(small, Direction.WEST));
        sign(B + 1, "generators", 4);
        sign(B + 4, "server_computer", 4);
        sign(B + 6, "port_switch", 4);
        sign(B + 8, "bay_nas", 4);
        sign(B + 10, "tape_library", 4);
        sign(B + 12, "router", 3);
        sign(B + 14, "crafting_terminal", 4);
        high(B + 15, "pattern_terminal", 4);
        high(B + 17, "warning_monitor", 4);
        sign(B + 16, "job_monitor", 3);
        sign(5, "on_the_cable", 4);
        book(B - 2, "the_best_base_book", 6);
    }

    // ------------------------------------------------------------------ cards and crafting
    private void automation() {
        BlockPos sw = at(8), reader = at(10), fab = at(11), second = at(12), in = at(14), furnace = at(16), stock = at(18), store = at(20);
        machine("memory_reader", reader);
        ItemStack[] sticks = {stick("oak_planks", 4, "", "oak_log", 1), stick("stick", 4, "", "oak_planks", 2), stick("chest", 1, "", "oak_planks", 8), stick("iron_pickaxe", 1, "", "iron_ingot", 3, "stick", 2),
                stick("hopper", 1, "", "iron_ingot", 5, "chest", 1), stick("torch", 4, "", "coal", 1, "stick", 1), stick("bread", 1, "", "wheat", 3)};
        for (int i = 0; i < sticks.length; i++) ((MemoryReader) entity(reader)).sticks().setItem(i, sticks[i]);
        machine("fabricator", fab);
        machine("fabricator", second);
        ((Fabricator) entity(second)).upgrades().setItem(0, stack("speed_module", 1));
        chest(in);
        chest(stock);
        stand(Blocks.FURNACE, furnace);
        stand(Blocks.BARREL, store);
        // One cable from machine to machine would do for the data as well, but a switch port each keeps the drawing clear.
        for (BlockPos to : List.of(reader, fab, second)) data(CableType.CAT6A, 9, side(sw, Direction.NORTH), side(to, Direction.NORTH));
        data(CableType.CAT6A, 13, side(sw, Direction.UP), side(in, Direction.UP));
        data(CableType.CAT6A, 14, side(sw, Direction.UP), side(furnace, Direction.UP));
        data(CableType.CAT6A, 10, side(sw, Direction.UP), side(stock, Direction.UP));
        data(CableType.CAT6A, 2, side(sw, Direction.UP), side(store, Direction.UP));
        plate(in).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.IMPORT), "stack_module"));
        ItemStack smelt = stack("machine_card", 1);
        CardItem.setSticks(smelt, List.of(stick("iron_ingot", 1, "Furnace", "raw_iron", 1), stick("glass", 1, "Furnace", "sand", 1)));
        plate(furnace).fit(smelt);
        // The game takes fuel at the side of a furnace, not at its top.
        plate(furnace).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(key("coal"))).withAmount(16).withSide(Optional.of(on(Direction.EAST)))));
        plate(stock).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(key("torch"), key("bread"))).withAmount(64)));
        plate(store).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STORE)));
        put(store, 0, "minecraft:emerald", 48);
        put(store, 1, "minecraft:name_tag", 5);
        sign(8, "port_switch_2", 4);
        sign(10, "memory_reader", 4);
        high(11, "fabricator", 4);
        sign(14, "import_chest", 4);
        sign(16, "furnace", 4);
        sign(18, "stock_chest", 4);
        sign(20, "store_barrel", 4);
        book(21, "automation_book", 4);
    }

    // ------------------------------------------------------------------ the same in a rack
    private void rack() {
        BlockPos at = at(28), screen = at(31);
        for (int i = 0; i < 3; i++) fuel(at(23 + i));
        machine("server_rack", at);
        RackEntity rack = (RackEntity) entity(at);
        String[] units = {"rack_server", "0", "fan_unit", "2", "nas_8", "3", "router", "5", "switch_48", "6", "patch_panel", "8", "battery_backup", "9", "power_strip", "11"};
        for (int i = 0; i < units.length; i += 2) fine(rack.fit(p, stack(units[i], 1), Integer.parseInt(units[i + 1])));
        Computer c = (Computer) rack.covering(0).device();
        String[] parts = {"motherboard_server", "cpu_server", "cooler_liquid", "psu_server", "ram_64"};
        for (int i = 0; i < parts.length; i++) c.setItem(i, stack(parts[i], 1));
        c.setItem(Computer.OS, stack("hdd", 1));
        c.setItem(Computer.PCIE, stack("nic_10g", 1));
        c.setItem(Computer.PCIE + 1, stack("gpu_server", 1));
        Nas nas = (Nas) rack.covering(3).device();
        for (int i = 0; i < 8; i++) nas.setItem(i, stack("ssd", 1));
        machine("crafting_terminal", screen);
        power(side(at(23), Direction.NORTH), side(at(24), Direction.NORTH), side(at(25), Direction.NORTH), entry(at, Direction.WEST, CableType.POWER));
        for (int unit : new int[] {0, 3, 5, RackEntity.SOCKET}) lead(at, unit, 6);
        data(CableType.CAT6A, 4, side(screen, Direction.NORTH), entry(at, Direction.EAST, CableType.CAT6A));
        sign(24, "generators_2", 3);
        sign(28, "server_rack", 4);
        sign(31, "crafting_terminal_2", 3);
        book(21, "racks_book", 3);
    }

    // ------------------------------------------------------------------ the clean room
    private static final int ROOM = 37;
    private static final BlockPos CLEAN = new BlockPos(ROOM, Y - 1, -7);
    private void quantum() {
        int x = ROOM;
        BlockPos roof = CLEAN.offset(3, 6, 3), port = CLEAN.offset(2, 1, 2), wire = CLEAN.offset(0, 1, 1), mains = CLEAN.offset(0, 1, 2);
        quantumRoom(CLEAN, true);
        put(core(CLEAN), Cryostat.DRIVES, "quantum_drive", 1);
        charge(CLEAN.offset(3, 4, 3));
        // The controller and its 24 filters draw 490 W, so one generator is not enough.
        BlockPos west = roof.above().west(2), east = roof.above().east(2);
        fuel(west);
        fuel(east);
        power(side(west, Direction.EAST), side(roof, Direction.UP), side(east, Direction.WEST));
        // The tower stands before any cable is laid, so that the cables go round it rather than under it.
        BlockPos tower = new BlockPos(x - 2, Y, -8), screen = new BlockPos(x - 2, Y, 0);
        fuel(tower.west());
        machine("tower_case", tower);
        BlockPos bank = new BlockPos(x - 2, Y, -5), copy = new BlockPos(x + 5, Y, -4), second = new BlockPos(x + 5, Y, -7);
        machine("battery_bank", bank);
        charge(bank);
        machine("replicator", copy);
        // The replicator has its own cable: it takes all the power it can get, and the quantum computer must never go short.
        machine("wall_socket", second);
        machine("battery_bank", SPARE);
        charge(SPARE);
        data(CableType.HEAVY, -1, side(bank, Direction.EAST), side(mains, Direction.WEST));
        data(CableType.HEAVY, -1, side(mains, Direction.EAST), side(port, Direction.WEST));
        power(side(SPARE, Direction.WEST), side(second, Direction.NORTH));
        power(side(second, Direction.SOUTH), side(copy, Direction.NORTH));
        parts(tower, "motherboard_server", "cpu_server", "cooler_liquid", "psu_gold", "ram_64", "ssd");
        put(tower, Computer.OS, "hdd", 1);
        put(tower, Computer.PCIE, "nic_10g", 1);
        machine("crafting_terminal", screen);
        data(CableType.CAT6A, 10, side(tower, Direction.EAST), side(wire, Direction.WEST));
        data(CableType.CAT6A, 10, side(wire, Direction.EAST), side(port, Direction.NORTH));
        data(CableType.CAT6A, 4, side(tower, Direction.SOUTH), side(screen, Direction.NORTH));
        BlockPos crush = at(x + 8), scan = at(x + 10);
        machine("matter_condenser", crush);
        put(crush, 0, "minecraft:cobblestone", 64);
        fuel(at(x + 9));
        machine("scanner", scan);
        put(scan, 0, "minecraft:diamond", 64);
        chest(at(x + 12), "siliconics:clean_suit_helmet", 1, "siliconics:clean_suit_chestplate", 1, "siliconics:clean_suit_leggings", 1, "siliconics:clean_suit_boots", 1);
        post(x + 8, "condenser", 3);
        post(x + 10, "scanner", 4);
        post(x + 12, "clean_suit", 3);
        post(x + 1, "clean_room", 4);
        post(x - 2, "crafting_terminal_3", 4);
        book(x + 6, "quantum_book", 4);
    }

    // ------------------------------------------------------------------ the reactor that feeds it, and the tunnel into the woods
    /** The battery bank for the replicator, the core of the reactor and its port. */
    private static final BlockPos SPARE = new BlockPos(ROOM + 9, Y, -9), REACTOR = new BlockPos(55, Y + 2, -7), OUTLET = new BlockPos(52, Y, -9);
    /** The cores of both ends of the tunnel, and their ports. */
    private static final BlockPos RING = new BlockPos(65, Y + 3, -6), RING_PORT = new BlockPos(63, Y, -8), FAR_RING = new BlockPos(65, Y + 3, -56), FAR_PORT = new BlockPos(67, Y, -58);
    private void reactor() {
        structure(Structure.REACTOR, "reactor_core", REACTOR, OUTLET);
        // One cable along the back wall for both battery banks.
        data(CableType.HEAVY, -1, side(OUTLET, Direction.WEST), side(SPARE, Direction.NORTH), side(new BlockPos(ROOM - 2, Y, -5), Direction.NORTH));
        chest(at(51), "siliconics:reactor_cell", 2);
        post(51, "reactor_cells", 4);
        foot(55, "reactor", 4);
        book(59, "reactor_book", 3);
    }
    private void tunnel() {
        BlockPos tower = new BlockPos(ROOM - 2, Y, -8), screen = FAR_PORT.east(4);
        structure(Structure.TUNNEL, "tunnel_broadcaster", RING, RING_PORT);
        data(CableType.HEAVY, -1, side(OUTLET, Direction.NORTH), side(RING_PORT, Direction.NORTH));
        data(CableType.CAT6A, 10, side(tower, Direction.NORTH), side(RING_PORT, Direction.WEST));
        foot(65, "tunnel", 4);
        book(70, "tunnel_book", 3);
        // The other end stands in the woods, on the network and the power of this one.
        structure(Structure.TUNNEL, "tunnel_receiver", FAR_RING, FAR_PORT);
        machine("crafting_terminal", screen);
        data(CableType.CAT6A, 4, side(FAR_PORT, Direction.EAST), side(screen, Direction.NORTH));
        away(screen, "tunnel_far", 4);
    }

    /** A row of generators behind a station, on one cable to the backs of what they feed. */
    private void generators(int x, int count, BlockPos... feeds) {
        List<LayState.Point> points = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            BlockPos g = new BlockPos(x + i, Y, -11);
            fuel(g);
            points.add(side(g, Direction.SOUTH));
        }
        for (BlockPos feed : feeds) points.add(side(feed, Direction.NORTH));
        power(points.toArray(LayState.Point[]::new));
    }

    // ------------------------------------------------------------------ worlds on disks
    /** The lowest corner of the clean room, and of the space over each pad. */
    private static final BlockPos LAB = new BlockPos(88, Y - 1, -9), FACTORY = new BlockPos(98, Y, -6), MINE = new BlockPos(107, Y, -6);
    private static final int PAD = 3;
    private void worlds() {
        quantumRoom(LAB, true);
        BlockPos roof = LAB.offset(3, 6, 3), west = roof.above().west(2), east = roof.above().east(2);
        fuel(west);
        fuel(east);
        power(side(west, Direction.EAST), side(roof, Direction.UP), side(east, Direction.WEST));
        // A second port on the other side of the shell serves the pads.
        machine("quantum_port", LAB.offset(4, 1, 2));
        machine("wall_socket", LAB.offset(6, 1, 1), Direction.EAST);
        BlockPos tower = new BlockPos(83, Y, -8), sw = tower.east(2), screen = new BlockPos(82, Y, -2), bank = new BlockPos(86, Y, -5);
        fuel(tower.east());
        machine("tower_case", tower);
        parts(tower, "motherboard_workstation", "cpu_octo", "cooler", "psu", "ram_16", "ssd");
        put(tower, Computer.OS, "hdd", 1);
        put(tower, Computer.PCIE, "nic_10g", 1);
        machine("switch_8", sw);
        machine("crafting_terminal", screen);
        machine("battery_bank", bank);
        charge(bank);
        charge(LAB.offset(3, 4, 3));
        generators(79, 8, sw, bank);
        data(CableType.CAT6A, 11, side(tower, Direction.NORTH), side(sw, Direction.NORTH));
        data(CableType.CAT6A, 4, side(screen, Direction.NORTH), side(sw, Direction.SOUTH));
        data(CableType.CAT6A, 10, side(sw, Direction.EAST), side(LAB.offset(0, 1, 1), Direction.WEST));
        data(CableType.CAT6A, 10, side(LAB.offset(0, 1, 1), Direction.EAST), side(LAB.offset(2, 1, 2), Direction.NORTH));
        data(CableType.HEAVY, -1, side(bank, Direction.EAST), side(LAB.offset(0, 1, 2), Direction.WEST));
        data(CableType.HEAVY, -1, side(LAB.offset(0, 1, 2), Direction.EAST), side(LAB.offset(2, 1, 2), Direction.WEST));

        BlockPos store = new BlockPos(103, Y, -8), join = new BlockPos(100, Y, -10), make = FACTORY.offset(-1, 0, 1), mine = MINE.offset(-1, 0, 1);
        machine("battery_bank", store);
        charge(store);
        machine("switch_8", join);
        generators(102, 4, store, join);
        for (BlockPos pad : List.of(FACTORY, MINE)) fill(block("quantum_plate"), pad.below(), pad.offset(PAD - 1, -1, PAD - 1));
        for (BlockPos loader : List.of(make, mine)) {
            machine("world_loader", loader);
            charge(loader);
        }
        data(CableType.CAT6A, 10, side(LAB.offset(4, 1, 2), Direction.NORTH), side(LAB.offset(6, 1, 1), Direction.WEST));
        data(CableType.CAT6A, 10, side(LAB.offset(6, 1, 1), Direction.EAST), side(join, Direction.WEST));
        // Round the pads, or they would end up on a disk.
        data(CableType.CAT6A, 2, side(make, Direction.NORTH), past(make.north(3)), side(join, Direction.SOUTH));
        data(CableType.CAT6A, 1, side(mine, Direction.NORTH), past(mine.north(3)), side(join, Direction.EAST));
        data(CableType.HEAVY, -1, side(store, Direction.WEST), past(make.offset(-1, 0, -2)), side(make, Direction.WEST));
        data(CableType.HEAVY, -1, side(store, Direction.SOUTH), side(mine, Direction.WEST));
        furnaces();
        post(83, "world_network", 4);
        post(91, "quantum_computer", 4);
        post(97, "world_loader", 4);
        post(100, "furnace_world", 4);
        post(107, "ore_pad", 4);
        book(95, "worlds_book", 4);
    }
    // ------------------------------------------------------------------ what else pads and qubits do
    private static final BlockPos FIELD = new BlockPos(115, Y, -6), LEAP = new BlockPos(122, Y, -6), GROW = FIELD.offset(-1, 0, 1), JUMP = LEAP.offset(-1, 0, 1), SENSOR = new BlockPos(128, Y, -4);
    private static final int FIELD_QUBITS = 64, SENSOR_RANGE = 3;
    /** A field that grows fast, a way back to the gate and a map of the ground, all on the quantum computer of the stored worlds. */
    private void pads() {
        BlockPos join = new BlockPos(100, Y, -10), bank = new BlockPos(118, Y, -8);
        fill(block("jump_glass"), LEAP.offset(-1, -1, -1), LEAP.offset(PAD, -1, PAD));
        for (BlockPos pad : List.of(FIELD, LEAP)) fill(block("quantum_plate"), pad.below(), pad.offset(PAD - 1, -1, PAD - 1));
        fill(Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7), FIELD, FIELD.offset(PAD - 1, 0, PAD - 1));
        fill(Blocks.WATER, FIELD.offset(1, 0, 1), FIELD.offset(1, 0, 1));
        machine("battery_bank", bank);
        charge(bank);
        for (BlockPos loader : List.of(GROW, JUMP)) {
            machine("world_loader", loader);
            charge(loader);
        }
        machine("quantum_sensor", SENSOR);
        charge(SENSOR);
        generators(116, 4, bank);
        generators(123, 5, SENSOR);
        data(CableType.HEAVY, -1, side(bank, Direction.WEST), past(bank.offset(-4, 0, 0)), side(GROW, Direction.NORTH));
        data(CableType.HEAVY, -1, side(bank, Direction.EAST), past(bank.offset(2, 0, 0)), side(JUMP, Direction.WEST));
        // Along the wall behind the generators, and down beside each machine.
        BlockPos behind = join.north(2);
        data(CableType.CAT6A, 13, side(join, Direction.NORTH), past(behind), past(along(behind, 112)), past(GROW.west(2)), side(GROW, Direction.WEST));
        data(CableType.CAT6A, 2, side(join, Direction.NORTH), past(behind), past(along(behind, JUMP.getX())), side(JUMP, Direction.NORTH));
        data(CableType.CAT6A, 9, side(join, Direction.NORTH), past(behind), past(along(behind, SENSOR.getX() + 2)), past(SENSOR.east(2)), side(SENSOR, Direction.EAST));
        // Something for the sensor to find.
        String[] ores = {"iron", "iron", "copper", "gold", "coal", "redstone", "diamond"};
        int[] where = {98, -14, 133, 17, 121, -20, 141, -9, 109, 21, 88, 4, 126, 9};
        for (int i = 0; i < ores.length; i++) fill(block("minecraft:deepslate_" + ores[i] + "_ore"), new BlockPos(where[2 * i], Y - 3, where[2 * i + 1]), new BlockPos(where[2 * i] + 1 + i % 3, Y - 2, where[2 * i + 1] + 2));
        chest(at(113), "wheat_seeds", 64);
        post(116, "growth_pad", 4);
        post(123, "jump_pad", 4);
        post(128, "sensor", 4);
        book(119, "pads_book", 4);
    }
    private static BlockPos along(BlockPos at, int x) { return new BlockPos(x, at.getY(), at.getZ()); }
    /** Whether the light of the lamps has reached the field, which takes a while in a new bay. Wheat falls out where it is dark. */
    public boolean lit() {
        into("worlds");
        return BlockPos.betweenClosedStream(FIELD.above(), FIELD.offset(PAD - 1, 1, PAD - 1)).allMatch(at -> level.getRawBrightness(on(at), 0) >= 9);
    }
    /** Plants the field, puts the disks into the pads and lets the sensor look. */
    private void work() {
        for (int x = 0; x < PAD; x++) for (int z = 0; z < PAD; z++) if (x != 1 || z != 1) fill(Blocks.WHEAT, FIELD.offset(x, 1, z), FIELD.offset(x, 1, z));
        ItemStack grow = stack("growth_disk", 1), jump = stack("jump_disk", 1);
        grow.set(Pockets.PAD_QUBITS.get(), FIELD_QUBITS);
        jump.set(Pockets.JUMP.get(), GlobalPos.of(level.dimension(), ARRIVALS));
        ((WorldLoader) entity(GROW)).setItem(0, grow);
        ((WorldLoader) entity(JUMP)).setItem(0, jump);
        QuantumSensor sensor = (QuantumSensor) entity(SENSOR);
        sensor.range(SENSOR_RANGE);
        sensor.scan();
    }

    /** Two furnaces with ore on top and fuel at the back. The ports for their ingots share the space between them. */
    private void furnaces() {
        for (int x = 0; x < PAD; x += 2) {
            BlockPos furnace = FACTORY.offset(x, 0, 1);
            stand(Blocks.FURNACE, furnace);
            port(furnace.above(), Direction.DOWN, PortMode.INPUT, "ore", "raw_iron");
            port(furnace.north(), Direction.SOUTH, PortMode.INPUT, "fuel", "coal");
            port(FACTORY.offset(1, 0, 1), x == 0 ? Direction.WEST : Direction.EAST, PortMode.OUTPUT, "iron").face(Direction.DOWN);
        }
    }
    /** Puts the furnaces on a disk and lets the computer run them, and then builds them once more on the pad to look at. */
    private void load() {
        into("worlds");
        WorldLoader loader = (WorldLoader) entity(FACTORY.offset(-1, 0, 1));
        loader.setItem(0, stack("world_disk", 1));
        loader.height(PAD);
        if (!loader.store(level, p.getUUID()) || !loader.send(p)) throw new IllegalStateException("the furnace world was refused: " + loader.said());
        furnaces();
        ((WorldLoader) entity(MINE.offset(-1, 0, 1))).setItem(0, stack("ore_disk", 1));
        work();
    }

    // ------------------------------------------------------------------ two bases joined by radio
    private static final BlockPos NEAR = new BlockPos(54, Y, 0), AWAY = new BlockPos(54, Y, -52);
    private void relayEnd(BlockPos tower, String drive) {
        fuel(tower.west());
        machine("tower_case", tower);
        parts(tower, "motherboard_workstation", "cpu_octo", "cooler", "psu", "ram_16", drive);
        put(tower, Computer.OS, "hdd", 1);
        put(tower, Computer.PCIE, "radio_card_basic", 1);
        put(tower, Computer.PCIE + 1, "nic", 1);
        BlockPos dish = tower.east(3), screen = tower.east(6);
        use(stack("dish", 1), dish.below(), Direction.UP);
        machine("terminal", screen);
        data(CableType.CAT5E, -1, side(tower, Direction.EAST), side(dish, Direction.WEST));
        data(CableType.CAT5E, 4, side(tower, Direction.NORTH), side(screen, Direction.NORTH));
    }
    private void relay() {
        fill(DECK, AWAY.offset(-3, -1, -3), AWAY.offset(8, -1, 3));
        fill(Blocks.AIR, AWAY.offset(-3, 0, -3), AWAY.offset(8, 2, 3));
        relayEnd(NEAR, "hdd");
        relayEnd(AWAY, "ssd");
        sign(54, "relay_computer", 4);
        sign(57, "dish", 4);
        sign(60, "terminal_2", 3);
        book(51, "far_bases_book", 1);
    }

    // ------------------------------------------------------------------ two bases that share nothing and write to each other
    private static final BlockPos WORKSHOP = at(2), BAKERY = at(15), ASKS = at(7), ANSWERS = at(11);
    private Computer writer(BlockPos tower, BlockPos generator, BlockPos dish, String name) {
        fuel(generator);
        machine("tower_case", tower);
        parts(tower, "motherboard_workstation", "cpu_octo", "cooler", "psu", "ram_16", "hdd");
        put(tower, Computer.OS, "hdd", 1);
        put(tower, Computer.PCIE, "radio_card_basic", 1);
        put(tower, Computer.PCIE + 1, "nic_10g", 1);
        use(stack("dish", 1), dish.below(), Direction.UP);
        data(CableType.CAT6A, 4, side(tower, Direction.NORTH), side(dish, Direction.NORTH));
        Computer computer = (Computer) device(tower);
        computer.rename(name);
        return computer;
    }
    private void messages() {
        BlockPos button = at(4), lamp = at(5), chest = at(13);
        stand(Blocks.IRON_BLOCK, button);
        stand(Blocks.STONE_BUTTON, button.south());
        stand(Blocks.REDSTONE_LAMP, lamp);
        chest(chest);
        Computer workshop = writer(WORKSHOP, at(1), ASKS, "Workshop"), bakery = writer(BAKERY, at(16), ANSWERS, "Bakery");
        data(CableType.CAT6A, 5, side(WORKSHOP, Direction.UP), side(button, Direction.UP));
        data(CableType.CAT6A, 1, side(WORKSHOP, Direction.UP), side(lamp, Direction.UP));
        data(CableType.CAT6A, 13, side(BAKERY, Direction.UP), side(chest, Direction.UP));
        plate(button).device().rename("button1");
        plate(lamp).device().rename("lamp1");
        plate(chest).device().rename("chest1");
        workshop.os().mail().contacts().put("bakery", bakery.address());
        bakery.os().mail().contacts().put("workshop", workshop.address());
        workshop.tasks().write(0, "# Ask for bread\nwhen signal button1 do\n  send bakery bread\n  if failed then\n    warn The bakery does not answer\n  end\nend");
        workshop.tasks().write(1, "# Bread is ready\nwhen message ready do\n  signal lamp1 on\nend");
        workshop.tasks().write(2, "# Lamp off\nevery 30 seconds do\n  signal lamp1 off\nend");
        bakery.tasks().write(0, "# Bread was asked for\nwhen message bread do\n  move 16 bread from store to chest1\n  if failed then\n    mail workshop There is no bread left\n  else\n    send workshop ready\n    mail workshop 16 bread are in the chest\n  end\nend");
        bakery.tasks().write(1, "# Clear the chest\nevery 90 seconds do\n  move all bread from chest1 to store\nend");
        // Something to read before the button was pressed.
        workshop.os().mail().add(new Mail(0, p.getUUID(), p.getScoreboardName(), "Bakery", bakery.address(), 1, workshop.tasks().clock(), "Press the button beside your computer, and I will put 16 bread in the chest.", false), p.getUUID(), 1);
        sign(2, "messages_workshop", 4);
        high(4, "messages_button", 4);
        sign(9, "messages_dishes", 4);
        sign(13, "messages_chest", 3);
        high(15, "messages_bakery", 4);
        book(0, "messages_book", 4);
    }

    // ------------------------------------------------------------------ what needs the networks to have settled
    private void fill() {
        into("base");
        Nas nas = ((NasEntity) entity(at(B + 8))).nas();
        fine(nas.makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5));
        fine(nas.spare(6, true));
        nas.target(device(at(B + 10)).id());
        nas.schedule(Nas.Schedule.DAILY);
        into("rack");
        fine(((Nas) ((RackEntity) entity(at(28))).covering(3).device()).makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5, 6, 7));
        into("quantum");
        cool(CLEAN);
        put(REACTOR, ReactorEntity.CELL, "reactor_cell", 1);
        fine(Tunnels.link(p, (TunnelEnd) entity(RING), GlobalPos.of(level.dimension(), on(FAR_RING))));
        into("worlds");
        cool(LAB);
        into("relay");
        fine(Dishes.pair(p, dish(NEAR.east(3)), dish(AWAY.east(3)).id()));
        into("messages");
        CommsData.of(level.getServer()).add(new CommsData.MessageLink(networks.newRunId(), true, dish(ASKS).id(), dish(ANSWERS).id()));
    }
    private void cool(BlockPos room) {
        Cryostat core = (Cryostat) entity(core(room));
        for (int i = 0; i < 4; i++) core.pour(stack("minecraft:water_bucket", 1));
        ((CleanController) entity(room.offset(3, 6, 3))).cleanliness(100);
        core.temperature(0.1);
    }
    private DishEntity.Dish dish(BlockPos at) { return ((DishEntity) entity(at)).dish(); }

    private void stock() {
        into("base");
        // The array has only now told its network how much room there is.
        if (((MemoryReader) entity(at(10))).install() == 0) throw new IllegalStateException("no recipe went on the drives");
        into("starter");
        into(device(at(-22)).network(), "oak_log", 64, "cobblestone", 400, "iron_ingot", 80, "bread", 20, "torch", 32);
        into("base");
        into(device(at(B + 4)).network(), "oak_log", 900, "cobblestone", 6_000, "raw_iron", 700, "coal", 1_200, "wheat", 600, "sand", 500, "iron_ingot", 120, "gold_ingot", 90, "diamond", 40, "redstone", 800,
                "copper_ingot", 400, "quartz", 300, "torch", 200, "bread", 200, "glass", 200, "white_wool", 128, "ender_pearl", 32, "obsidian", 64, "leather", 100, "string", 200, "gunpowder", 60, "bone", 90);
        fine(((NasEntity) entity(at(B + 8))).nas().snapshot());
        into("relay");
        into(device(NEAR).network(), "oak_log", 100, "diamond", 12, "gold_ingot", 200, "netherrack", 1_500);
        into("messages");
        into(device(BAKERY).network(), "bread", 200);
        into("rack");
        into(((RackEntity) entity(at(28))).covering(0).device().network(), "deepslate", 5_000, "lapis_lazuli", 600, "amethyst_shard", 300, "blaze_rod", 120, "slime_ball", 64);
        into("worlds");
        Network lab = device(new BlockPos(83, Y, -8)).network();
        into(lab, "raw_iron", 2_000, "coal", 600);
        lab.insert(null, 0, Keys.in(level.registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY), 16_000, true);
        into("quantum");
        into(device(new BlockPos(ROOM - 2, Y, -8)).network(), "netherite_ingot", 9, "stone", 20_000, "emerald", 300);
    }
    private void wall() {
        into("base");
        String[] parts = {"wifi_ap", "item_display", "item_display", "wall_terminal", "crafting_wall_terminal"};
        for (int i = 0; i < parts.length; i++) use(stack(parts[i], 1), WALL.east(i + 1), Direction.SOUTH);
    }
    private void show() {
        into("base");
        String[] items = {"siliconics:range_module", "minecraft:iron_ingot", "minecraft:diamond"};
        for (int i = 0; i < items.length; i++) {
            BlockPos at = WALL.east(i + 1);
            if (!(entity(at) instanceof CableEntity c) || !(c.part(on(Direction.SOUTH)) instanceof CablePart part)) throw new IllegalStateException("no part at " + at);
            part.use(p, stack(items[i], 1), new BlockHitResult(Vec3.atCenterOf(on(at)), on(Direction.SOUTH), on(at), false));
        }
    }
    void into(Network n, Object... items) {
        for (int i = 0; i < items.length; i += 2) {
            long want = (int) items[i + 1], got = n.insert(null, 0, key((String) items[i]), want, true);
            if (got != want) throw new IllegalStateException("only " + got + " of " + want + " " + items[i] + " went in");
        }
    }

    /** How much of an item or a fluid the small network of a bay on the right holds, for tests. */
    public long stored(String bay, ResKey what) {
        into(bay);
        Network n = device(at(1)).network();
        return n == null ? 0 : n.count(what);
    }

    /** What the pads and the sensor of the last bay on the left are doing, for tests. */
    public List<String> atWork() {
        into("worlds");
        return List.of(((WorldLoader) entity(GROW)).status().name(), ((WorldLoader) entity(JUMP)).status().name(), ((QuantumSensor) entity(SENSOR)).status().name());
    }

    /** What the reactor and both ends of the tunnel are doing, for tests. */
    public List<String> powerAndTunnel() {
        into("quantum");
        return List.of(((ReactorEntity) entity(REACTOR)).status().name(), ((TunnelEnd) entity(RING)).status().name(), ((TunnelEnd) entity(FAR_RING)).status().name());
    }
    /** Presses the button of the bay with the messages, for tests. */
    public void askForBread() {
        into("messages");
        BlockPos button = on(at(4).south());
        ((ButtonBlock) Blocks.STONE_BUTTON).press(level.getBlockState(button), level, button, p);
    }
    /** What the inbox beside that button holds, for tests. */
    public List<String> letters() {
        into("messages");
        return ((Computer) device(WORKSHOP)).os().mail().mails().stream().map(Mail::text).toList();
    }

    /** The chest at a place of a bay, for tests. */
    public net.minecraft.world.Container chest(String bay, int x) {
        into(bay);
        return container(at(x));
    }

    /** Says how each device is doing, for the log. */
    private void check() {
        for (NetDevice d : networks.loaded()) System.out.printf("EXAMPLE %s at %s wants %.0f W, has %.0f%%%n", d.kind(), d.host.getBlockPos().toShortString(), d.wants(), d.power() * 100);
    }
}
