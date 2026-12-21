package dev.siliconics.practice;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.Mode;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.LayState;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.Dishes;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.rack.RackEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The example stations of the practice world: one for each part of the mod, side by side, all running and explained on signs and in books. */
public final class Stations extends Builder {
    /** The parts in the order they are built. The last ones need networks that have settled. */
    public static final List<String> STAGES = List.of("ground", "chips", "starter", "base", "automation", "rack", "quantum", "relay", "worlds", "fill", "stock", "wall", "show", "load", "done");
    /** Goes up with each change to the stations, so that worlds with older ones build them again. */
    static final int VERSION = 4;
    private static final int WEST = -44, EAST = 112, NORTH = -14, SOUTH = 10, HIGH = Y + 10;

    public Stations(ServerPlayer p) { super(p); }

    public void stage(String name) {
        switch (name) {
            case "ground" -> ground();
            case "chips" -> chips();
            case "starter" -> starter();
            case "base" -> base();
            case "automation" -> automation();
            case "rack" -> rack();
            case "quantum" -> quantum();
            case "relay" -> relay();
            case "worlds" -> worlds();
            case "load" -> load();
            case "done" -> run("forceload remove %d %d %d %d".formatted(WEST, AWAY.getZ() - 8, EAST, SOUTH));
            case "fill" -> fill();
            case "stock" -> stock();
            case "wall" -> wall();
            case "show" -> show();
            case "check" -> check();
            default -> throw new IllegalArgumentException("no stage " + name);
        }
    }

    private void ground() {
        // The far ones have to come up as well, however far the player sees.
        run("forceload add %d %d %d %d".formatted(WEST, AWAY.getZ() - 8, EAST, SOUTH));
        // Older stations may stand here, and nothing can be built into them.
        empty(new BlockPos(WEST, Y, NORTH), new BlockPos(EAST, HIGH, SOUTH));
        empty(new BlockPos(50, Y, -60), new BlockPos(66, HIGH, -44));
        run("fill %d -61 %d %d -61 %d smooth_stone".formatted(WEST, NORTH, EAST, SOUTH));
        run("fill %d -61 4 %d -61 4 polished_andesite".formatted(WEST, EAST));
        // A wall behind the stations carries the signs.
        run("fill -42 -60 -3 33 -57 -3 gray_concrete");
        run("fill 50 -60 -3 66 -57 -3 gray_concrete");
        run("fill 50 -61 -60 66 -61 -44 smooth_stone");
        run("setworldspawn -20 -60 8");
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
        sign(-37, "generator", 3);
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
        machine("terminal", screen);
        power(side(gen, Direction.EAST), side(tower, Direction.WEST));
        data(CableType.CAT5E, -1, side(tower, Direction.EAST), side(screen, Direction.NORTH));
        sign(-24, "fuel_generator", 4);
        sign(-22, "tower_case", 4);
        sign(-20, "terminal", 4);
        book(-26, "your_first_computer_book", 4);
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
        put(tower, Computer.RAM + 1, "ram_16", 1);
        put(tower, Computer.PCIE, "nic_10g", 1);
        put(tower, Computer.PCIE + 1, "gpu", 1);
        // It has no drive of its own, so that everything lands on the NAS.
        machine("switch_24", sw);
        machine("nas_8", nas);
        for (int i = 0; i < 7; i++) put(nas, i, "hdd_16", 1);
        machine("tape_library", tape);
        put(tape, 0, "backup_tape", 1);
        machine("router", router);
        machine("crafting_terminal", screen);
        machine("pattern_terminal", pattern);
        ((dev.siliconics.terminal.TerminalEntity) level.getBlockEntity(pattern)).terminal().grid().setItem(dev.siliconics.terminal.TerminalAccess.STICK, stack("recipe_stick", 16));
        machine("job_monitor", jobs);
        machine("warning_monitor", warn);
        machine("switch_8", small);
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
        sign(B + 10, "tape_library", 3);
        sign(B + 12, "router", 3);
        sign(B + 14, "crafting_terminal", 4);
        sign(B + 15, "pattern_terminal", 4);
        sign(B + 17, "warning_monitor", 4);
        sign(B + 16, "job_monitor", 3);
        sign(5, "on_the_cable", 4);
        book(B - 2, "the_best_base_book", 7);
    }

    // ------------------------------------------------------------------ cards and crafting
    private void automation() {
        BlockPos sw = at(8), fab = at(10), in = at(12), furnace = at(14), stock = at(16), store = at(18);
        machine("fabricator", fab);
        Fabricator f = (Fabricator) level.getBlockEntity(fab);
        ItemStack[] sticks = {stick("oak_planks", 4, "", "oak_log", 1), stick("stick", 4, "", "oak_planks", 2), stick("chest", 1, "", "oak_planks", 8), stick("iron_pickaxe", 1, "", "iron_ingot", 3, "stick", 2),
                stick("hopper", 1, "", "iron_ingot", 5, "chest", 1), stick("torch", 4, "", "coal", 1, "stick", 1), stick("bread", 1, "", "wheat", 3)};
        for (int i = 0; i < sticks.length; i++) f.setItem(i, sticks[i]);
        chest(in);
        chest(stock);
        run("setblock %d %d 0 furnace[facing=south]".formatted(furnace.getX(), Y));
        run("setblock %d %d 0 barrel[facing=south]".formatted(store.getX(), Y));
        data(CableType.CAT6A, 9, side(sw, Direction.EAST), side(fab, Direction.WEST));
        data(CableType.CAT6A, 13, side(sw, Direction.UP), side(in, Direction.UP));
        data(CableType.CAT6A, 14, side(sw, Direction.UP), side(furnace, Direction.UP));
        data(CableType.CAT6A, 10, side(sw, Direction.UP), side(stock, Direction.UP));
        data(CableType.CAT6A, 2, side(sw, Direction.UP), side(store, Direction.UP));
        plate(in).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.IMPORT), "stack_module"));
        ItemStack smelt = stack("machine_card", 1);
        CardItem.setSticks(smelt, List.of(stick("iron_ingot", 1, "Furnace", "raw_iron", 1), stick("glass", 1, "Furnace", "sand", 1)));
        plate(furnace).fit(smelt);
        // The game takes fuel at the side of a furnace, not at its top.
        plate(furnace).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(key("coal"))).withAmount(16).withSide(Optional.of(Direction.EAST))));
        plate(stock).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(key("torch"), key("bread"))).withAmount(64)));
        plate(store).fit(card("item_card", CardSettings.DEFAULT.withMode(Mode.STORE)));
        put(store, 0, "minecraft:emerald", 48);
        put(store, 1, "minecraft:name_tag", 5);
        sign(8, "port_switch_2", 4);
        sign(10, "fabricator", 4);
        sign(12, "import_chest", 4);
        sign(14, "furnace", 4);
        sign(16, "stock_chest", 4);
        sign(18, "store_barrel", 4);
        book(20, "automation_book", 4);
    }

    // ------------------------------------------------------------------ the same in a rack
    private void rack() {
        BlockPos at = at(28), screen = at(31);
        for (int i = 0; i < 3; i++) fuel(at(23 + i));
        machine("server_rack", at);
        RackEntity rack = (RackEntity) level.getBlockEntity(at);
        String[] units = {"rack_server", "0", "fan_unit", "2", "nas_8", "3", "router", "5", "switch_48", "6", "patch_panel", "8", "battery_backup", "9", "power_strip", "11"};
        for (int i = 0; i < units.length; i += 2) fine(rack.fit(p, stack(units[i], 1), Integer.parseInt(units[i + 1])));
        Computer c = (Computer) rack.covering(0).device();
        String[] parts = {"motherboard_server", "cpu_server", "cooler_liquid", "psu_server", "ram_64"};
        for (int i = 0; i < parts.length; i++) c.setItem(i, stack(parts[i], 1));
        c.setItem(Computer.PCIE, stack("nic_10g", 1));
        c.setItem(Computer.PCIE + 1, stack("gpu_server", 1));
        Nas nas = (Nas) rack.covering(3).device();
        for (int i = 0; i < 8; i++) nas.setItem(i, stack("ssd", 1));
        machine("crafting_terminal", screen);
        power(side(at(23), Direction.NORTH), side(at(24), Direction.NORTH), side(at(25), Direction.NORTH), entry(at, Direction.WEST, CableType.POWER));
        for (int unit : new int[] {0, 3, 5, RackEntity.SOCKET}) lead(at, unit, 6);
        data(CableType.CAT6A, 4, side(screen, Direction.NORTH), entry(at, Direction.EAST, CableType.CAT6A));
        sign(24, 2, "generators_2", 3);
        sign(28, 3, "server_rack", 4);
        sign(31, 2, "crafting_terminal_2", 3);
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
        generators(x - 4, 6, bank);
        generators(x + 5, 5, second);
        data(CableType.HEAVY, -1, side(bank, Direction.EAST), side(mains, Direction.WEST));
        data(CableType.HEAVY, -1, side(mains, Direction.EAST), side(port, Direction.WEST));
        power(side(second, Direction.SOUTH), side(copy, Direction.NORTH));
        parts(tower, "motherboard_server", "cpu_server", "cooler_liquid", "psu_gold", "ram_64", "ssd");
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
        book(x + 6, "quantum_book", 5);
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
        book(95, "worlds_book", 6);
    }
    /** Two furnaces with ore on top and fuel at the back. The ports for their ingots share the space between them. */
    private void furnaces() {
        for (int x = 0; x < PAD; x += 2) {
            BlockPos furnace = FACTORY.offset(x, 0, 1);
            run("setblock %d %d %d furnace[facing=south]".formatted(furnace.getX(), furnace.getY(), furnace.getZ()));
            port(furnace.above(), Direction.DOWN, PortMode.INPUT, "ore", "raw_iron");
            port(furnace.north(), Direction.SOUTH, PortMode.INPUT, "fuel", "coal");
            port(FACTORY.offset(1, 0, 1), x == 0 ? Direction.WEST : Direction.EAST, PortMode.OUTPUT, "iron").face(Direction.DOWN);
        }
    }
    /** Puts the furnaces on a disk and lets the computer run them, and then builds them once more on the pad to look at. */
    private void load() {
        WorldLoader loader = (WorldLoader) level.getBlockEntity(FACTORY.offset(-1, 0, 1));
        loader.setItem(0, stack("world_disk", 1));
        loader.height(PAD);
        if (!loader.store(level, p.getUUID()) || !loader.send(p)) throw new IllegalStateException("the furnace world was refused: " + loader.said());
        furnaces();
        ((WorldLoader) level.getBlockEntity(MINE.offset(-1, 0, 1))).setItem(0, stack("ore_disk", 1));
    }

    // ------------------------------------------------------------------ two bases joined by radio
    private static final BlockPos NEAR = new BlockPos(54, Y, 0), AWAY = new BlockPos(54, Y, -52);
    private void relayEnd(BlockPos tower, String drive) {
        fuel(tower.west());
        machine("tower_case", tower);
        parts(tower, "motherboard_workstation", "cpu_octo", "cooler", "psu", "ram_16", drive);
        put(tower, Computer.PCIE, "radio_card_basic", 1);
        put(tower, Computer.PCIE + 1, "nic", 1);
        BlockPos dish = tower.east(3), screen = tower.east(6);
        use(stack("dish", 1), dish.below(), Direction.UP);
        machine("terminal", screen);
        data(CableType.CAT5E, -1, side(tower, Direction.EAST), side(dish, Direction.WEST));
        data(CableType.CAT5E, 4, side(tower, Direction.NORTH), side(screen, Direction.NORTH));
    }
    private void relay() {
        relayEnd(NEAR, "hdd");
        relayEnd(AWAY, "ssd");
        sign(54, "relay_computer", 4);
        sign(57, 3, "dish", 4);
        sign(60, "terminal_2", 3);
        book(51, "far_bases_book", 2);
    }

    // ------------------------------------------------------------------ what needs the networks to have settled
    private void fill() {
        Nas nas = ((NasEntity) level.getBlockEntity(at(B + 8))).nas();
        fine(nas.makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5));
        fine(nas.spare(6, true));
        nas.target(device(at(B + 10)).id());
        nas.schedule(Nas.Schedule.DAILY);
        fine(((Nas) ((RackEntity) level.getBlockEntity(at(28))).covering(3).device()).makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5, 6, 7));
        for (BlockPos room : List.of(CLEAN, LAB)) {
            Cryostat core = (Cryostat) level.getBlockEntity(core(room));
            for (int i = 0; i < 4; i++) core.pour(stack("minecraft:water_bucket", 1));
            ((CleanController) level.getBlockEntity(room.offset(3, 6, 3))).cleanliness(100);
            core.temperature(0.1);
        }
        fine(Dishes.pair(p, dish(NEAR.east(3)), dish(AWAY.east(3)).id()));
    }
    private DishEntity.Dish dish(BlockPos at) { return ((DishEntity) level.getBlockEntity(at)).dish(); }

    private void stock() {
        into(device(at(-22)).network(), "oak_log", 64, "cobblestone", 400, "iron_ingot", 80, "bread", 20, "torch", 32);
        into(device(at(B + 4)).network(), "oak_log", 900, "cobblestone", 6_000, "raw_iron", 700, "coal", 1_200, "wheat", 600, "sand", 500, "iron_ingot", 120, "gold_ingot", 90, "diamond", 40, "redstone", 800,
                "copper_ingot", 400, "quartz", 300, "torch", 200, "bread", 200, "glass", 200, "white_wool", 128, "ender_pearl", 32, "obsidian", 64, "leather", 100, "string", 200, "gunpowder", 60, "bone", 90);
        fine(((NasEntity) level.getBlockEntity(at(B + 8))).nas().snapshot());
        into(device(NEAR).network(), "oak_log", 100, "diamond", 12, "gold_ingot", 200, "netherrack", 1_500);
        into(((RackEntity) level.getBlockEntity(at(28))).covering(0).device().network(), "deepslate", 5_000, "lapis_lazuli", 600, "amethyst_shard", 300, "blaze_rod", 120, "slime_ball", 64);
        Network lab = device(new BlockPos(83, Y, -8)).network();
        into(lab, "raw_iron", 2_000, "coal", 600);
        lab.insert(null, 0, Keys.in(level.registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY), 16_000, true);
        into(device(new BlockPos(ROOM - 2, Y, -8)).network(), "netherite_ingot", 9, "stone", 20_000, "emerald", 300);
    }
    private void wall() {
        String[] parts = {"wifi_ap", "item_display", "item_display", "wall_terminal", "crafting_wall_terminal"};
        for (int i = 0; i < parts.length; i++) use(stack(parts[i], 1), WALL.east(i + 1), Direction.SOUTH);
    }
    private void show() {
        String[] items = {"siliconics:range_module", "minecraft:iron_ingot", "minecraft:diamond"};
        for (int i = 0; i < items.length; i++) {
            BlockPos at = WALL.east(i + 1);
            if (!(level.getBlockEntity(at) instanceof CableEntity c) || !(c.part(Direction.SOUTH) instanceof CablePart part)) throw new IllegalStateException("no part at " + at);
            part.use(p, stack(items[i], 1), new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
        }
    }
    private void into(Network n, Object... items) {
        for (int i = 0; i < items.length; i += 2) {
            long want = (int) items[i + 1], got = n.insert(null, 0, key((String) items[i]), want, true);
            if (got != want) throw new IllegalStateException("only " + got + " of " + want + " " + items[i] + " went in");
        }
    }

    /** Says how each device is doing, for the log. */
    private void check() {
        for (NetDevice d : networks.loaded()) System.out.printf("EXAMPLE %s at %s wants %.0f W, has %.0f%%%n", d.kind(), d.host.getBlockPos().toShortString(), d.wants(), d.power() * 100);
    }
}
