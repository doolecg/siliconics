package dev.siliconics.practice;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.core.CableType;
import dev.siliconics.core.clean.RoomCheck;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.gear.MapMenu;
import dev.siliconics.gear.Switch;
import dev.siliconics.making.Lithography;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.Tiles;
import dev.siliconics.nas.Nas;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.pocket.Disks;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.UnitType;
import dev.siliconics.sensor.QuantumSensor;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.WarningsMenu;
import dev.siliconics.wifi.AccessPoint;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** The chapters of the practice world and what each step asks for. The words are in the language file, by the names used here. */
public final class Course {
    /**
     * @param items what the player is given when the step begins, such as {@code "cat5e_cable 16"}
     * @param done  whether the player has done it
     * @param marks the blocks to outline
     */
    public record Step(String id, List<String> items, Predicate<Room> done, Function<Room, List<BlockPos>> marks) {}
    /**
     * @param build puts up what the player starts with
     * @param ready runs once the machines have had a moment, and again until it returns true
     */
    public record Chapter(String id, Consumer<Room> build, Predicate<Room> ready, List<Step> steps) {}

    /** This one asks for nothing. It is a walk along the example stations. */
    public static final String TOUR = "tour";
    private static final int CHEST_X = 12, CHEST_Z = 5;
    private static final String SUIT = "clean_suit_helmet 1, clean_suit_chestplate 1, clean_suit_leggings 1, clean_suit_boots 1";

    public static final List<Chapter> CHAPTERS = List.of(first(), cards(), crafting(), storage(), network(), rack(), clean(), tasks(), quantum(),
            new Chapter(TOUR, r -> {}, r -> true, List.of(step("look", "cable_tester 1, cat6a_cable 64, power_cable 64, recipe_stick 16", r -> false, r -> List.of()))), machines(), qubits());
    public static final int STREET = number(TOUR);
    /** The chapters in the order they are best played. A world keeps them by their place in the list above, so new ones go to its end. */
    public static final List<Integer> ORDER = Stream.of("first", "cards", "crafting", "machines", "storage", "network", "rack", "clean", "tasks", "quantum", "qubits").map(Course::number).toList();

    private Course() {}

    private static int number(String id) {
        for (int i = 0; i < CHAPTERS.size(); i++) if (CHAPTERS.get(i).id.equals(id)) return i;
        throw new IllegalArgumentException(id);
    }
    /** The chapter to play after this one, or -1 after the last. */
    public static int after(int chapter) {
        int at = ORDER.indexOf(chapter);
        return at < 0 || at + 1 >= ORDER.size() ? -1 : ORDER.get(at + 1);
    }

    private static Step step(String id, String items, Predicate<Room> done, Function<Room, List<BlockPos>> marks) {
        return new Step(id, items.isEmpty() ? List.of() : List.of(items.split(", ")), done, marks);
    }
    private static Function<Room, List<BlockPos>> at(String... blocks) { return r -> r.places(blocks); }
    private static Function<Room, List<BlockPos>> spot(int x, int y, int z) { return r -> List.of(r.spot(x, y, z)); }

    // ------------------------------------------------------------------ chapters
    private static Chapter first() {
        return new Chapter("first", r -> {}, r -> true, List.of(
                step("generator", "generator 1", r -> r.host("generator").isPresent(), spot(5, 0, 4)),
                step("fuel", "minecraft:coal 32", r -> r.host("generator").filter(d -> Tiles.getBlockState(d.host).getValue(MachineBlock.LIT)).isPresent(), at("generator")),
                step("case", "tower_case 1", r -> r.host("tower_case").isPresent(), spot(8, 0, 4)),
                step("board", "motherboard 1", r -> r.computer(c -> !c.getStackInSlot(Computer.BOARD).isEmpty()), at("tower_case")),
                step("parts", "cpu_dual 1, cooler 1, psu 1, ram_4 1, hdd 1", r -> r.computer(Course::complete), at("tower_case")),
                step("power", "power_cable 16", r -> r.computer(Computer::on), at("generator", "tower_case")),
                step("terminal", "terminal 1", r -> r.host("terminal").isPresent(), spot(11, 0, 4)),
                step("cable", "cat5e_cable 16", r -> r.network("terminal") != null, at("tower_case", "terminal")),
                step("store", "minecraft:cobblestone 64, minecraft:iron_ingot 32", r -> r.stored("cobblestone") > 0, at("terminal")),
                step("take", "", Course::tookOut, at("terminal")),
                step("pull", "", r -> r.computer(c -> !c.pulled().isEmpty()), at("tower_case")),
                step("restart", "", r -> r.computer(Computer::on), at("tower_case")),
                step("os", "hdd 1", r -> r.computer(c -> c.os() != null) && r.p.openContainer instanceof DesktopMenu, at("tower_case"))));
    }

    private static Chapter cards() {
        return new Chapter("cards", r -> {
            r.base("motherboard", "cpu_dual", "ram_4", "hdd", "switch_8");
            r.screen("terminal", 9);
            r.chest(chestAt(r));
        }, r -> r.stock("torch", 128, "bread", 32), List.of(
                step("plate", "cat5e_cable 32", r -> plate(r) != null, Course::switchAndChest),
                step("fit", "item_card 1", r -> plate(r) instanceof PortPlate p && !p.cards().isEmpty(), Course::plateSpot),
                step("import", "minecraft:cobblestone 64", r -> r.stored("cobblestone") > 0, r -> List.of(chestAt(r))),
                step("stock", "minecraft:torch 1", r -> has(r, Mode.STOCK) && Containers.countItem(r.container(chestAt(r)), Flat.stack("torch", 1).getItem()) >= 16, Course::plateSpot),
                step("second", "cat5e_cable 32", r -> plate(r) instanceof PortPlate p && r.cables(p.device(), r.host("switch_8").orElseThrow()) >= 2, Course::switchAndChest),
                step("tab", "item_card 1", r -> plate(r) instanceof PortPlate p && onTab(p), Course::plateSpot),
                step("store", "", r -> has(r, Mode.STORE), Course::plateSpot)));
    }

    private static Chapter crafting() {
        return new Chapter("crafting", r -> {
            r.base("motherboard_server", "cpu_octo", "ram_16", "ssd", "switch_8");
            r.screen("pattern_terminal", 9);
            r.screen("crafting_terminal", 11);
        }, r -> r.stock("oak_planks", 8, "oak_log", 32), List.of(
                step("write", "minecraft:oak_planks 2", r -> knows(r, "stick"), at("pattern_terminal")),
                step("fabricator", "fabricator 1, cat5e_cable 16", r -> r.joined("fabricator", "switch_8"), r -> r.host("fabricator").isPresent() ? r.places("fabricator", "switch_8") : List.of(r.spot(7, 6))),
                step("order", "", r -> r.stored("stick") > 0, at("crafting_terminal")),
                step("chain", "minecraft:oak_log 1", r -> knows(r, "oak_planks"), at("pattern_terminal")),
                step("many", "", r -> r.stored("stick") >= 64, at("crafting_terminal")),
                step("stick", "recipe_stick 1, minecraft:oak_planks 1", r -> Players.contains(r.p.inventory, s -> makesChest(r, s)), at("pattern_terminal")),
                step("quick", "", r -> r.stored("chest") > 0, at("fabricator")),
                step("reader", "memory_reader 1, cat5e_cable 16", r -> r.joined("memory_reader", "switch_8"), r -> r.host("memory_reader").isPresent() ? r.places("memory_reader", "switch_8") : List.of(r.spot(10, 6))),
                step("install", "", r -> knows(r, "chest"), at("memory_reader"))));
    }
    private static boolean makesChest(Room r, ItemStack stack) { return RecipeStick.read(stack) instanceof Recipe made && made.result().key().equals(r.key("chest")); }

    private static Chapter machines() {
        return new Chapter("machines", r -> {
            r.machine("lithography", PRINTER.apply(r));
            r.fuel(PRINTER.apply(r).west());
            r.chest(PRINTER.apply(r).east());
        }, r -> true, List.of(
                step("print", "wafer 16, minecraft:redstone 16, mask_basic 1", r -> !printer(r).getStackInSlot(Lithography.OUTPUT).isEmpty(), r -> List.of(PRINTER.apply(r))),
                step("sides", "", r -> Containers.countItem(r.container(PRINTER.apply(r).east()), Builder.stack("chip_basic", 1).getItem()) > 0, r -> List.of(PRINTER.apply(r), PRINTER.apply(r).east())),
                step("speed", "speed_module 2", r -> holds(printer(r), Automation.SPEED_MODULE.get()), r -> List.of(PRINTER.apply(r))),
                step("saving", "efficiency_module 2", r -> holds(printer(r), Automation.EFFICIENCY_MODULE.get()), r -> List.of(PRINTER.apply(r)))));
    }
    private static final Function<Room, BlockPos> PRINTER = r -> r.spot(8, 4);
    private static Lithography printer(Room r) { return (Lithography) r.level.getTileEntity(PRINTER.apply(r)); }
    private static boolean holds(Lithography machine, Item module) { return machine.upgrades().getItems().stream().anyMatch(s -> Stacks.is(s, module)); }

    private static Chapter storage() {
        return new Chapter("storage", r -> {
            r.base("motherboard", "cpu_dual", "ram_4", null, "switch_8");
            r.screen("terminal", 9);
            r.screen("warning_monitor", 11);
            r.machine("nas_4", r.spot(7, 7));
            r.wire(5, Builder.side(r.spot(7, 7), EnumFacing.NORTH), Builder.side(r.spot(7, 3), EnumFacing.SOUTH));
            r.fuel(r.spot(6, 7));
        }, r -> r.computer(Computer::on), List.of(
                step("drives", "hdd 4", r -> r.device(Nas.class).filter(n -> n.contents().stream().noneMatch(ItemStack::isEmpty)).isPresent(), at("nas_4")),
                step("array", "", r -> array(r) != null, at("nas_4")),
                step("store", "minecraft:cobblestone 64, minecraft:iron_ingot 32", r -> r.stored("cobblestone") > 0, at("terminal")),
                step("pull", "", r -> array(r) == RaidArray.State.DEGRADED, at("nas_4")),
                step("look", "", r -> r.p.openContainer instanceof WarningsMenu, at("warning_monitor")),
                step("replace", "hdd 1", r -> array(r) == RaidArray.State.REBUILDING || array(r) == RaidArray.State.HEALTHY, at("nas_4"))));
    }

    private static Chapter network() {
        return new Chapter("network", r -> {
            r.base("motherboard_server", "cpu_octo", "ram_16", "ssd", "switch_24");
            r.screen("crafting_terminal", 9);
        }, r -> r.stock("oak_log", 64, "torch", 64), List.of(
                step("nic", "nic 1", r -> r.computer(c -> !c.parts(PartType.NIC).isEmpty()), at("tower_case")),
                step("twin", "cat5e_cable 16", r -> r.computer(c -> r.device(Switch.class).filter(s -> r.cables(c, s) >= 2).isPresent()), at("tower_case", "switch_24")),
                step("map", "cable_tester 1", r -> r.p.openContainer instanceof MapMenu, at("switch_24")),
                step("point", "wifi_ap 1", r -> r.device(AccessPoint.Radio.class).filter(AccessPoint.Radio::on).isPresent(), spot(8, 0, 2)),
                step("portable", "portable_terminal 1", r -> r.p.openContainer instanceof TerminalMenu && Stacks.is(r.p.getHeldItemMainhand(), Wifi.PORTABLE.get()),
                        r -> r.device(AccessPoint.Radio.class).map(d -> List.of(d.pos())).orElse(List.of()))));
    }

    private static Chapter rack() {
        return new Chapter("rack", r -> {
            for (int x = 2; x <= 4; x++) r.fuel(r.spot(x, 4));
            r.machine("crafting_terminal", r.spot(12, 4));
        }, r -> true, List.of(
                step("rack", "server_rack 1", r -> rackIn(r) != null, spot(8, 0, 4)),
                step("strip", "power_strip 1", r -> fitted(r, UnitType.POWER_STRIP), r -> rackAnd(r)),
                step("units", "rack_server 1, switch_24 1, nas_4 1", r -> fitted(r, UnitType.SERVER) && fitted(r, UnitType.SWITCH_24) && fitted(r, UnitType.NAS_4), r -> rackAnd(r)),
                step("parts", "motherboard_server 1, cpu_server 1, cooler_liquid 1, psu_server 1, ram_16 1, ssd 1", r -> r.computer(Course::complete), r -> rackAnd(r)),
                step("power", "power_cable 32", r -> r.computer(Computer::on), r -> rackAnd(r, r.spot(2, 4), r.spot(3, 4), r.spot(4, 4))),
                step("join_server", "rack_lead 4", r -> onSwitch(r, Computer.class), r -> rackAnd(r)),
                step("join_nas", "", r -> onSwitch(r, Nas.class), r -> rackAnd(r)),
                step("join_socket", "", r -> rackIn(r) instanceof RackEntity rack && rack.uplinked(), r -> rackAnd(r)),
                step("join", "cat6a_cable 32", r -> r.network("crafting_terminal") instanceof Network n && r.device(Nas.class).filter(nas -> nas.network() == n).isPresent(), r -> rackAnd(r, r.spot(12, 4)))));
    }

    private static Chapter clean() {
        return new Chapter("clean", r -> {
            IBlockState wall = Room.block("clean_wall"), casing = Room.block("quantum_casing"), air = Flat.state("air");
            r.fill(wall, 4, -1, 1, 12, 5, 9);
            r.fill(air, 5, 0, 2, 11, 4, 8);
            r.fill(Room.block("clean_filter"), 5, 5, 2, 11, 5, 8);
            for (int x = 5; x <= 9; x += 4) r.fill(Room.block("clean_glass"), x, 0, 9, x + 2, 3, 9);
            r.fill(air, 8, 0, 9, 8, 1, 9);
            r.fill(air, 8, 5, 5, 8, 5, 5);
            // On the roof, where a cable to the controller needs no hole in the wall.
            r.machine("battery_bank", r.spot(6, 6, 5));
            r.charge(r.spot(6, 6, 5));
            r.fill(Flat.state("ladder").withProperty(BlockLadder.FACING, EnumFacing.SOUTH), 12, 0, 10, 12, 5, 10);
            // A quantum computer still open in front. It stands in a corner, so that the gap in the ceiling can be reached.
            r.fill(casing, 9, 0, 2, 11, 4, 4);
            r.fill(air, 10, 1, 3, 10, 3, 4);
            r.machine("quantum_port", r.spot(9, 0, 4));
        }, r -> true, List.of(
                step("controller", "clean_controller 1", r -> controller(r) != null, spot(8, 5, 5)),
                step("power", "power_cable 16", r -> controller(r) instanceof CleanController c && c.powered(), r -> List.of(r.spot(12, 5, 10), r.spot(6, 6, 5), r.spot(8, 5, 5))),
                step("door", "clean_door 1", r -> controller(r) instanceof CleanController c && c.check() instanceof RoomCheck.Formed, spot(8, 0, 9)),
                step("suit", SUIT, Course::suited, r -> List.of()),
                step("wait", "", r -> controller(r) instanceof CleanController c && c.cleanliness() >= 90, spot(8, 5, 5)),
                step("cryostat", "cryostat 1", r -> cryostat(r) != null, spot(10, 1, 3)),
                step("shell", "capacitor 1, quantum_casing 3", r -> cryostat(r) instanceof Cryostat c && c.formed(), r -> List.of(r.spot(10, 3, 3), r.spot(10, 1, 4), r.spot(10, 2, 4), r.spot(10, 3, 4))),
                step("qpu", "qpu 1", r -> cryostat(r) instanceof Cryostat c && !c.getStackInSlot(Cryostat.QPU).isEmpty(), spot(9, 0, 4))));
    }

    private static Chapter tasks() {
        return new Chapter("tasks", r -> {
            r.base("motherboard", "cpu_dual", "ram_4", "hdd", "switch_8");
            r.screen("warning_monitor", 9);
            r.chest(chestAt(r));
            r.wire(4, Builder.side(r.spot(7, 3), EnumFacing.NORTH), Builder.side(chestAt(r), EnumFacing.NORTH));
        }, r -> r.stock("cobblestone", 256, "bread", 64, "torch", 64, "iron_ingot", 16), List.of(
                step("os", "hdd 1", r -> r.computer(c -> c.os() != null), at("tower_case")),
                step("name", "", r -> plate(r) instanceof PortPlate p && Task.host(p.device().customName()).equals("chest1"), Course::plateSpot),
                step("every", "", r -> Containers.countItem(r.container(chestAt(r)), Flat.stack("cobblestone", 1).getItem()) > 0, at("tower_case")),
                step("cron", "", r -> Containers.countItem(r.container(chestAt(r)), Flat.stack("bread", 1).getItem()) > 0, at("tower_case")),
                step("keep", "", r -> Containers.countItem(r.container(chestAt(r)), Flat.stack("torch", 1).getItem()) >= 32, at("tower_case")),
                step("warn", "", r -> r.computer(c -> !c.tasks().warnings().isEmpty()) && r.p.openContainer instanceof WarningsMenu, at("tower_case", "warning_monitor"))));
    }

    private static Chapter quantum() {
        return new Chapter("quantum", r -> {
            r.base("motherboard_server", "cpu_octo", "ram_16", "ssd", "switch_8");
            r.screen("terminal", 9);
            BlockPos low = LAB.apply(r), roof = low.add(3, 6, 3);
            r.quantumRoom(low, false);
            BlockPos supply = roof.up().west(2);
            r.machine("battery_bank", supply);
            r.charge(supply);
            r.power(Builder.side(supply, EnumFacing.EAST), Builder.side(roof, EnumFacing.UP));
            BlockPos data = r.spot(9, 5);
            r.wire(11, Builder.side(r.spot(7, 3), EnumFacing.SOUTH), Builder.side(data, EnumFacing.WEST));
            r.wire(11, Builder.side(data, EnumFacing.EAST), Builder.side(PORT.apply(r), EnumFacing.NORTH));
            r.machine("battery_bank", r.spot(7, 6));
            r.charge(r.spot(7, 6));
            // The pad, with a furnace between two ports that the player sets up.
            r.fill(Room.block("quantum_plate"), 1, -1, 8, 4, -1, 11);
            r.machine("world_loader", LOADER.apply(r));
            r.charge(LOADER.apply(r));
            r.fill(Flat.state("furnace").withProperty(BlockFurnace.FACING, EnumFacing.SOUTH), 3, 0, 9, 3, 0, 9);
            r.put(FURNACE.apply(r), 1, "minecraft:coal", 16);
            r.port(BESIDE.apply(r), EnumFacing.EAST).face(EnumFacing.DOWN);
            r.port(ABOVE.apply(r), EnumFacing.DOWN);
        }, r -> {
            if (!(r.level.getTileEntity(r.spot(12, 5, 7)) instanceof CleanController c) || !(c.check() instanceof RoomCheck.Formed)) return false;
            c.cleanliness(100);
            return true;
        }, List.of(
                step("suit", SUIT, Course::suited, r -> List.of()),
                step("shell", "capacitor 1, quantum_casing 1", r -> quantumCore(r) instanceof Cryostat c && c.formed(), r -> List.of(r.spot(12, 3, 7), r.spot(12, 3, 8))),
                // Cooling starts with the first bucket, so the tank never holds quite all three.
                step("coolant", "minecraft:water_bucket 1, minecraft:water_bucket 1, minecraft:water_bucket 1", r -> quantumCore(r) instanceof Cryostat c && (c.coolant() >= 2_500 || c.cold()), r -> List.of(PORT.apply(r))),
                step("power", "heavy_cable 16", r -> quantumCore(r) instanceof Cryostat c && c.powered(), r -> List.of(r.spot(7, 6), r.spot(9, 6), PORT.apply(r))),
                step("start", "", r -> quantumCore(r) instanceof Cryostat c && c.started(), r -> List.of(PORT.apply(r))),
                step("wire", "cat5e_cable 32", r -> loader(r) instanceof WorldLoader l && l.computer() != null, r -> List.of(r.spot(7, 3), LOADER.apply(r))),
                step("input", "minecraft:raw_iron 1", r -> port(r, ABOVE) instanceof WorldSocket s && s.mode() == PortMode.INPUT && !s.device().customName().isEmpty() && s.samples().contains(r.key("raw_iron")), r -> List.of(ABOVE.apply(r))),
                step("output", "", r -> port(r, BESIDE) instanceof WorldSocket s && s.mode() == PortMode.OUTPUT && s.face() == EnumFacing.DOWN, r -> List.of(BESIDE.apply(r))),
                step("store", "world_disk 1", r -> loader(r) instanceof WorldLoader l && Stacks.has(l.getStackInSlot(0), Pockets.WORLD.get()), r -> List.of(LOADER.apply(r))),
                step("run", "", r -> quantumCore(r) instanceof Cryostat c && c.worlds().busy(), r -> List.of(LOADER.apply(r))),
                step("work", "minecraft:raw_iron 16", r -> r.stored("iron_ingot") > 0, at("terminal")),
                step("priority", "", r -> quantumCore(r) instanceof Cryostat c && c.worlds().priority(0) != 0, r -> List.of(PORT.apply(r))),
                step("load", "", r -> !r.level.isAirBlock(FURNACE.apply(r)), r -> List.of(LOADER.apply(r)))));
    }

    private static Chapter qubits() {
        return new Chapter("qubits", r -> {
            r.base("motherboard_server", "cpu_octo", "ram_16", "ssd", "switch_8");
            r.screen("terminal", 9);
            BlockPos low = LAB.apply(r), roof = low.add(3, 6, 3), supply = roof.up().west(2), bank = r.spot(7, 6), wall = r.spot(9, 6), data = r.spot(9, 5), sw = r.spot(7, 3);
            r.quantumRoom(low, true);
            for (BlockPos at : List.of(supply, bank)) {
                r.machine("battery_bank", at);
                r.charge(at);
            }
            r.power(Builder.side(supply, EnumFacing.EAST), Builder.side(roof, EnumFacing.UP));
            r.wire(11, Builder.side(sw, EnumFacing.SOUTH), Builder.side(data, EnumFacing.WEST));
            r.wire(11, Builder.side(data, EnumFacing.EAST), Builder.side(PORT.apply(r), EnumFacing.NORTH));
            r.data(CableType.HEAVY, -1, Builder.side(bank, EnumFacing.EAST), Builder.side(wall, EnumFacing.WEST));
            r.data(CableType.HEAVY, -1, Builder.side(wall, EnumFacing.EAST), Builder.side(PORT.apply(r), EnumFacing.WEST));
            r.charge(low.add(3, 4, 3));
            for (int i = 0; i < 4; i++) quantumCore(r).pour(Builder.stack("minecraft:water_bucket", 1));
            // A field on one pad, and two more pads to jump between.
            IBlockState plate = Room.block("quantum_plate");
            r.fill(plate, 1, -1, 5, 3, -1, 7);
            // Only the pad one leaves from needs glass, and the clean room stands close to the other.
            r.fill(Room.block("jump_glass"), 0, -1, 8, 4, -1, 12);
            r.fill(plate, 1, -1, 9, 3, -1, 11);
            r.fill(plate, 6, -1, 9, 8, -1, 11);
            r.fill(Flat.state("farmland").withProperty(BlockStateProperties.MOISTURE, 7), 1, 0, 5, 3, 0, 7);
            r.fill(Flat.state("water"), 2, 0, 6, 2, 0, 6);
            for (int x = 1; x <= 3; x++) for (int z = 5; z <= 7; z++) if (x != 2 || z != 6) r.fill(Flat.state("wheat"), x, 1, z, x, 1, z);
            for (Function<Room, BlockPos> loader : List.of(FIELD, NEAR, FAR)) {
                r.machine("world_loader", loader.apply(r));
                r.charge(loader.apply(r));
            }
            r.machine("quantum_sensor", SENSOR.apply(r));
            r.charge(SENSOR.apply(r));
            r.wire(13, Builder.side(sw, EnumFacing.SOUTH), Builder.past(r.spot(4, 4)), Builder.side(FIELD.apply(r), EnumFacing.NORTH));
            r.wire(2, Builder.side(sw, EnumFacing.SOUTH), Builder.past(r.spot(5, 4)), Builder.past(r.spot(5, 7)), Builder.past(r.spot(4, 7)), Builder.side(NEAR.apply(r), EnumFacing.NORTH));
            r.wire(9, Builder.side(sw, EnumFacing.SOUTH), Builder.past(r.spot(6, 4)), Builder.side(SENSOR.apply(r), EnumFacing.EAST));
            r.fill(Flat.state("dirt"), 0, -2, 0, Room.WIDE - 1, -2, Room.DEEP - 1);
            r.fill(Flat.state("deepslate_diamond_ore"), 15, -2, 12, 15, -2, 12);
        }, r -> {
            if (!(r.level.getTileEntity(r.spot(12, 5, 7)) instanceof CleanController c) || !(c.check() instanceof RoomCheck.Formed) || !(quantumCore(r) instanceof Cryostat core)) return false;
            c.cleanliness(100);
            core.temperature(0.1);
            return core.started();
        }, List.of(
                step("grow", "growth_disk 1", r -> pad(r, FIELD).status() == WorldLoader.Status.GROWING || pad(r, FIELD).status() == WorldLoader.Status.RIPE, r -> List.of(FIELD.apply(r))),
                step("tune", "", r -> Disks.qubits(pad(r, FIELD).getStackInSlot(0)) >= 64, r -> List.of(FIELD.apply(r))),
                step("lead", "jump_disk 1", r -> Players.contains(r.p.inventory, s -> Stacks.has(s, Pockets.JUMP.get())), r -> List.of(FAR.apply(r))),
                step("jump", "", Course::jumped, r -> List.of(NEAR.apply(r))),
                step("scan", "", r -> r.level.getTileEntity(SENSOR.apply(r)) instanceof QuantumSensor s && s.status() == QuantumSensor.Status.DONE, r -> List.of(SENSOR.apply(r))),
                step("dig", "", r -> Players.contains(r.p.inventory, s -> Flat.is(s, "diamond") || Flat.is(s, "deepslate_diamond_ore")), r -> List.of(SENSOR.apply(r))),
                step("remote", SUIT, r -> quantumCore(r) instanceof Cryostat c && c.remote(), r -> List.of(PORT.apply(r)))));
    }
    private static final Function<Room, BlockPos> FIELD = r -> r.spot(4, 6), NEAR = r -> r.spot(4, 10), FAR = r -> r.spot(5, 10), SENSOR = r -> r.spot(5, 8);
    private static WorldLoader pad(Room r, Function<Room, BlockPos> at) { return (WorldLoader) r.level.getTileEntity(at.apply(r)); }
    /** Whether the player stood on the near pad while it was ready, and stands on the far one now. */
    private static boolean jumped(Room r) {
        BlockPos in = Entities.blockPosition(r.p).subtract(r.spot(0, 9));
        boolean on = in.getY() >= 0 && in.getZ() >= 0 && in.getZ() <= 2;
        if (on && in.getX() >= 1 && in.getX() <= 3 && pad(r, NEAR).status() == WorldLoader.Status.READY) r.note = 1;
        return r.note == 1 && on && in.getX() >= 6 && in.getX() <= 8;
    }

    private static final Function<Room, BlockPos> LAB = r -> r.spot(9, -1, 4), PORT = r -> r.spot(11, 6), LOADER = r -> r.spot(5, 9),
            BESIDE = r -> r.spot(2, 0, 9), FURNACE = r -> r.spot(3, 0, 9), ABOVE = r -> r.spot(3, 1, 9);

    private static @Nullable WorldLoader loader(Room r) { return r.level.getTileEntity(LOADER.apply(r)) instanceof WorldLoader l ? l : null; }
    private static @Nullable WorldSocket port(Room r, Function<Room, BlockPos> at) { return Builder.port(r.level, at.apply(r)); }
    private static @Nullable Cryostat quantumCore(Room r) { return r.level.getTileEntity(r.spot(12, 1, 7)) instanceof Cryostat c ? c : null; }

    // ------------------------------------------------------------------ questions the steps ask
    private static boolean suited(Room r) {
        return Stacks.is(r.p.getItemStackFromSlot(EntityEquipmentSlot.HEAD), Quantum.SUIT_HELMET.get()) && Stacks.is(r.p.getItemStackFromSlot(EntityEquipmentSlot.CHEST), Quantum.SUIT_CHESTPLATE.get())
                && Stacks.is(r.p.getItemStackFromSlot(EntityEquipmentSlot.LEGS), Quantum.SUIT_LEGGINGS.get()) && Stacks.is(r.p.getItemStackFromSlot(EntityEquipmentSlot.FEET), Quantum.SUIT_BOOTS.get());
    }
    private static boolean complete(Computer c) { return c.stats().on() && c.stats().driveGb() > 0; }
    private static boolean tookOut(Room r) {
        long now = r.stored("cobblestone") + r.stored("iron_ingot"), most = r.note;
        r.note = Math.max(most, now);
        return now < most && r.computer(Computer::on);
    }

    private static BlockPos chestAt(Room r) { return r.spot(CHEST_X, CHEST_Z); }
    private static @Nullable PortPlate plate(Room r) { return r.plateAt(chestAt(r)); }
    private static List<BlockPos> plateSpot(Room r) { return List.of(plate(r) instanceof PortPlate p ? p.device().pos() : chestAt(r)); }
    private static List<BlockPos> switchAndChest(Room r) { return List.of(r.spot(7, 3), chestAt(r)); }
    private static boolean has(Room r, Mode mode) {
        return plate(r) instanceof PortPlate p && p.cards().getItems().stream().anyMatch(s -> s.getItem() instanceof CardItem && CardItem.settings(s).mode() == mode);
    }
    private static boolean onTab(PortPlate p) {
        for (int i = PortPlate.CARDS; i < PortPlate.SLOTS; i++) if (!p.card(i).isEmpty()) return true;
        return false;
    }

    private static boolean knows(Room r, String makes) {
        Network n = r.computerNetwork();
        return n != null && RecipeFiles.of(n).stream().anyMatch(f -> f.recipe().result().key().equals(r.key(makes)));
    }
    private static RaidArray.@Nullable State array(Room r) { return r.device(Nas.class).flatMap(n -> n.arrays().stream().findFirst()).map(RaidArray::state).orElse(null); }

    private static @Nullable RackEntity rackIn(Room r) {
        for (BlockPos at : BlockPos.getAllInBox(r.spot(0, 0), r.spot(Room.WIDE - 1, 1, Room.DEEP - 1))) if (r.level.getTileEntity(at) instanceof RackEntity rack) return rack;
        return null;
    }
    private static List<BlockPos> rackAnd(Room r, BlockPos... more) {
        List<BlockPos> out = new ArrayList<>(List.of(more));
        if (rackIn(r) instanceof RackEntity rack) {
            out.add(rack.getPos());
            out.add(rack.getPos().up());
        }
        return out;
    }
    /** Whether a machine has come on to the network of the switch, however the cables run. */
    private static boolean onSwitch(Room r, Class<? extends NetDevice> type) {
        Network n = r.device(Switch.class).map(NetDevice::network).orElse(null);
        return n != null && r.device(type).filter(d -> d.network() == n).isPresent();
    }
    private static boolean fitted(Room r, UnitType type) { return rackIn(r) instanceof RackEntity rack && rack.fitted().stream().anyMatch(f -> f.type() == type); }

    private static @Nullable CleanController controller(Room r) { return r.level.getTileEntity(r.spot(8, 5, 5)) instanceof CleanController c ? c : null; }
    private static @Nullable Cryostat cryostat(Room r) { return r.level.getTileEntity(r.spot(10, 1, 3)) instanceof Cryostat c ? c : null; }
}
