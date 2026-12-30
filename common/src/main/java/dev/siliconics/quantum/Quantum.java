package dev.siliconics.quantum;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.clean.CleanSettings;
import dev.siliconics.core.quantum.Cost;
import dev.siliconics.core.quantum.QuantumSettings;
import dev.siliconics.making.Lithography;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.DoorItem;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.SuitItem;
import dev.siliconics.mc.TagKey;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;

/** Clean rooms, the cryostat and its QPU, and the machines that turn items into matter and back. */
public final class Quantum {
    private Quantum() {}

    // ------------------------------------------------------------------ settings
    private static final CleanSettings ROOM = CleanSettings.DEFAULT;
    private static Config.Option<Double> room(String name, double standard, double max, String comment) { return Config.number("cleanroom." + name, standard, 0, max, comment); }

    public static final Config.Option<Double>
            REQUIRED = room("required", ROOM.required(), 100, "Cleanliness that quantum work needs, out of 100."),
            RISE = room("risePerSecond", ROOM.risePerSecond(), 100, "Cleanliness gained each second while the filters run and nothing is wrong."),
            OPEN_SEAL = room("openSealPerSecond", ROOM.openSealPerSecond(), 100, "Cleanliness lost each second while a wall is missing or a door is open."),
            NO_POWER = room("noPowerPerSecond", ROOM.noPowerPerSecond(), 100, "Cleanliness lost each second while the filters have too little power."),
            UNSUITED = room("unsuitedPerSecond", ROOM.unsuitedPerPlayerPerSecond(), 100, "Cleanliness lost each second for each player inside without a clean suit."),
            CONTROLLER_WATTS = room("controllerWatts", 10, 100_000, "Watts the clean room controller draws."),
            FILTER_WATTS = room("filterWatts", 20, 100_000, "Watts each filter block draws.");
    public static final Config.Option<Integer>
            CHECK_TICKS = Config.number("cleanroom.checkTicks", 100, 20, 12_000, "Ticks between two checks of a room that has not changed."),
            BLOCKS_PER_TICK = Config.number("cleanroom.blocksPerTick", 512, 16, 4_096, "Blocks a clean room controller reads each tick while it checks a room.");

    public static final Config.Option<Double>
            CRYOSTAT_WATTS = Config.number("cryostat.watts", 2_000.0, 0, 1_000_000, "Watts a cryostat draws while it holds a QPU or a quantum drive."),
            COOL_SECONDS = Config.number("cryostat.coolSeconds", 60.0, 1, 36_000, "Seconds a cryostat takes to cool from room temperature."),
            WARM_SECONDS = Config.number("cryostat.warmSeconds", 120.0, 1, 36_000, "Seconds a cryostat takes to warm up again."),
            COLD_KELVIN = Config.number("cryostat.coldKelvin", 1.0, 0.01, 200, "The cryostat works at this temperature in kelvin and below.");

    public static final Config.Option<Long> START_FE = Config.number("quantum.startFe", 2_000_000L, 0, 1_000_000_000_000L, "FE a quantum computer takes from its capacitor in one burst to start.");
    public static final Config.Option<Integer> FACTOR = Config.number("quantum.qubitFactor", 2, 1, 1_000, "How many times the qubits of its QPU a running quantum computer gives.");
    public static final Config.Option<Integer> COOLANT_TANK = Config.number("quantum.coolantTank", 8_000, 1_000, 1_000_000, "Water a quantum computer holds as its coolant, in thousandths of a bucket.");
    public static final Config.Option<Double>
            COOLANT_TO_COOL = Config.number("quantum.coolantToCool", 2_000.0, 0, 1_000_000, "Water a quantum computer uses to cool down from room temperature, in thousandths of a bucket."),
            COOLANT_PER_SECOND = Config.number("quantum.coolantPerSecond", 1.0, 0, 1_000_000, "Water a quantum computer uses each second to stay cold, in thousandths of a bucket.");

    public static final Config.Option<Integer>
            REPAIR_FE = Config.number("qpu.repairFe", 64_000, 0, 1_000_000_000, "FE the lithography machine uses to mend a damaged QPU."),
            REPAIR_TICKS = Config.number("qpu.repairTicks", 1_600, 1, 1_000_000, "Ticks a QPU repair takes with enough power.");

    private static final QuantumSettings M = QuantumSettings.DEFAULT;
    private static Config.Option<Long> matter(String name, long standard, long min, String comment) { return Config.number("matter." + name, standard, min, 1_000_000_000_000L, comment); }

    public static final Config.Option<Long>
            PER_PELLET = matter("itemsPerPellet", M.itemsPerPellet(), 2, "Items the matter condenser crushes into one pellet."),
            SCAN_ITEMS = matter("scanItems", M.scanItems(), 1, "Items a scanner uses up to write one scan chip."),
            COMMON_PELLETS = matter("commonPellets", M.common().pellets(), 1, "Pellets to make a common item."),
            COMMON_FE = matter("commonFe", M.common().fe(), 1_000_000, "FE to make a common item."),
            UNCOMMON_PELLETS = matter("uncommonPellets", M.uncommon().pellets(), 1, "Pellets to make an uncommon item."),
            UNCOMMON_FE = matter("uncommonFe", M.uncommon().fe(), 1_000_000, "FE to make an uncommon item."),
            RARE_PELLETS = matter("rarePellets", M.rare().pellets(), 1, "Pellets to make a rare item."),
            RARE_FE = matter("rareFe", M.rare().fe(), 1_000_000, "FE to make a rare item."),
            EPIC_PELLETS = matter("epicPellets", M.epic().pellets(), 1, "Pellets to make an epic item."),
            EPIC_FE = matter("epicFe", M.epic().fe(), 1_000_000, "FE to make an epic item."),
            CONDENSE_FE = matter("condenserFePerItem", 200, 0, "FE the matter condenser uses for each item."),
            SCAN_FE = matter("scannerFe", 500_000, 0, "FE a scanner uses to write one chip."),
            SCANNER_RATE = matter("scannerFePerTick", 20_000, 1, "FE a scanner can use each tick."),
            REPLICATOR_RATE = matter("replicatorFePerTick", 50_000, 1, "FE a replicator can use each tick.");

    static CleanSettings cleanSettings() {
        return new CleanSettings(REQUIRED.get(), RISE.get(), OPEN_SEAL.get(), NO_POWER.get(), UNSUITED.get(), ROOM.minSide(), ROOM.maxSide());
    }

    static QuantumSettings matterSettings() {
        return new QuantumSettings(PER_PELLET.get(), SCAN_ITEMS.get(), new Cost(COMMON_PELLETS.get(), COMMON_FE.get()), new Cost(UNCOMMON_PELLETS.get(), UNCOMMON_FE.get()),
                new Cost(RARE_PELLETS.get(), RARE_FE.get()), new Cost(EPIC_PELLETS.get(), EPIC_FE.get()), M.mbpsPerQubit());
    }

    // ------------------------------------------------------------------ tags
    public static final TagKey<Block> WALLS = TagKey.create(Registries.BLOCK, Siliconics.id("clean_wall"));
    public static final TagKey<Block> DIRTY = TagKey.create(Registries.BLOCK, Siliconics.id("dirty"));
    public static final TagKey<Item> NOT_MAKEABLE = TagKey.create(Registries.ITEM, Siliconics.id("not_makeable"));

    // ------------------------------------------------------------------ the clean room
    private static BlockProperties panel() { return MachineBlock.steel(); }

    public static final Reg.Entry<RoomBlocks.Wall> CLEAN_WALL = Reg.block("clean_wall", RoomBlocks.Wall::new, Quantum::panel);
    public static final Reg.Entry<RoomBlocks.Glass> CLEAN_GLASS = Reg.block("clean_glass", RoomBlocks.Glass::new,
            () -> BlockProperties.of().strength(1, 6).sound(SoundType.GLASS).noOcclusion().isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final Reg.Entry<RoomBlocks.Wall> CLEAN_FILTER = Reg.block("clean_filter", RoomBlocks.Wall::new, Quantum::panel);
    public static final Reg.Entry<RoomBlocks.Door> CLEAN_DOOR = Reg.bareBlock("clean_door", p -> new RoomBlocks.Door(), Quantum::panel);
    static { Reg.item("clean_door", p -> new DoorItem(CLEAN_DOOR.get())); }

    public static final MachineBlock.Machine<CleanController> CONTROLLER = MachineBlock.machine("clean_controller", CleanController::new, null);
    public static final Reg.Entry<MenuType<ControllerMenu>> CONTROLLER_MENU = Reg.menu("clean_controller", ControllerMenu::new);

    // ------------------------------------------------------------------ the clean suit
    private static final TagKey<Item> MENDS_SUIT = TagKey.create(Registries.ITEM, Siliconics.id("repairs_clean_suit"));
    private static Reg.Entry<Item> suit(String piece, EntityEquipmentSlot slot) { return Reg.item("clean_suit_" + piece, p -> new SuitItem(slot, MENDS_SUIT)); }

    public static final Reg.Entry<Item> SUIT_HELMET = suit("helmet", EntityEquipmentSlot.HEAD), SUIT_CHESTPLATE = suit("chestplate", EntityEquipmentSlot.CHEST),
            SUIT_LEGGINGS = suit("leggings", EntityEquipmentSlot.LEGS), SUIT_BOOTS = suit("boots", EntityEquipmentSlot.FEET);

    // ------------------------------------------------------------------ the cryostat
    public static final Reg.Entry<DataComponentType<Qpus.State>> QPU_STATE = Reg.component("qpu", Qpus.State.CODEC, Qpus.State.STREAM);
    public static final Reg.Entry<QpuItem> QPU = Reg.item("qpu", QpuItem::new);
    public static final Reg.Entry<Item> CRYOSTAT_CORE = Reg.item("cryostat_core");
    public static final Reg.Entry<CryostatBlock> CRYOSTAT_BLOCK = Reg.block("cryostat", p -> new CryostatBlock(p, Quantum::cryostatType), () -> panel().noOcclusion());
    public static final Reg.Entry<BlockEntityType<Cryostat>> CRYOSTAT = Reg.entity("cryostat", Cryostat::new, CRYOSTAT_BLOCK);
    public static final Reg.Entry<MenuType<CryostatMenu>> CRYOSTAT_MENU = Reg.menu("cryostat", CryostatMenu::new);

    // ------------------------------------------------------------------ the quantum computer
    // A piece of the model does not fill its block. To redstone and to what stands on it the casing is a full block all the same.
    public static final Reg.Entry<ShellBlocks.Casing> CASING = Reg.block("quantum_casing", ShellBlocks.Casing::new,
            () -> panel().noOcclusion().isRedstoneConductor((state, level, pos) -> true).isSuffocating((state, level, pos) -> true));
    public static final Reg.Entry<ShellBlocks.Glass> GLASS = Reg.block("quantum_glass", ShellBlocks.Glass::new,
            () -> BlockProperties.of().strength(1, 6).sound(SoundType.GLASS).noOcclusion().isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final Reg.Entry<ShellBlocks.Port> PORT = Reg.block("quantum_port", p -> new ShellBlocks.Port(p, Quantum::portType), Quantum::panel);
    public static final Reg.Entry<BlockEntityType<QuantumPort>> PORT_TYPE = Reg.entity("quantum_port", QuantumPort::new, PORT);
    public static final Reg.Entry<MenuType<QuantumMenu>> COMPUTER_MENU = Reg.menu("quantum_computer", QuantumMenu::new);

    private static BlockEntityType<QuantumPort> portType() { return PORT_TYPE.get(); }
    private static BlockEntityType<Cryostat> cryostatType() { return CRYOSTAT.get(); }

    // ------------------------------------------------------------------ matter
    public static final Reg.Entry<Item> PELLET = Reg.item("matter_pellet");
    /** The item a written scan chip holds. */
    public static final Reg.Entry<DataComponentType<ResourceLocation>> SCAN = Reg.component("scan", GameCodecs.ID, GameCodecs.ID_STREAM);
    public static final Reg.Entry<ScanChips.Chip> SCAN_CHIP = Reg.item("scan_chip", ScanChips.Chip::new);

    public static final MachineBlock.Machine<Condenser> CONDENSER = MachineBlock.machine("matter_condenser", Condenser::new, Shapes.block());
    public static final MachineBlock.Machine<Scanner> SCANNER = MachineBlock.machine("scanner", Scanner::new, Shapes.block());
    public static final MachineBlock.Machine<Replicator> REPLICATOR = MachineBlock.machine("replicator", Replicator::new, Shapes.block());
    public static final Reg.Entry<MenuType<MatterMenu>> CONDENSER_MENU = Reg.menu("matter_condenser", MatterMenu::condenser);
    public static final Reg.Entry<MenuType<MatterMenu>> SCANNER_MENU = Reg.menu("scanner", MatterMenu::scanner);
    public static final Reg.Entry<MenuType<MatterMenu>> REPLICATOR_MENU = Reg.menu("replicator", MatterMenu::replicator);

    public static void register() {
        Hooks.SERVER_STOPPING.add(server -> CleanRooms.clear());
        Lithography.CLEAN = CleanRooms::cleanAt;
        CableEntity.disguised = CleanRooms::changed;
        Lithography.JOBS.add(new QpuRepair());
    }
}
