package dev.siliconics.test;

import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Crontab;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Sides;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.gear.MapMenu;
import dev.siliconics.gear.Switch;
import dev.siliconics.making.Lithography;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.nas.Nas;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Course;
import dev.siliconics.practice.Room;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.QuantumMenu;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.sensor.QuantumSensor;
import dev.siliconics.wifi.AccessPoint;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Plays every chapter of the practice world, so that no step asks for something that cannot be done or that the game does not notice. */
final class PracticeTests {
    private PracticeTests() {}

    /** Ticks a step may take to be noticed. */
    private static final int PATIENCE = 400;

    static void register() {
        SharedGameTests.add("everyPracticeStepHasItsWords", 20, PracticeTests::everyStepHasItsWords);
        SharedGameTests.add("practiceFirst", 1_200, h -> play(h, "first", PracticeTests::first));
        SharedGameTests.add("practiceCards", 1_800, h -> play(h, "cards", PracticeTests::cards));
        SharedGameTests.add("practiceCrafting", 2_400, h -> play(h, "crafting", PracticeTests::crafting));
        SharedGameTests.add("practiceStorage", 1_200, h -> play(h, "storage", PracticeTests::storage));
        SharedGameTests.add("practiceNetwork", 1_200, h -> play(h, "network", PracticeTests::network));
        SharedGameTests.add("practiceRack", 1_200, h -> play(h, "rack", PracticeTests::rack));
        SharedGameTests.add("practiceTasks", 2_400, h -> play(h, "tasks", PracticeTests::tasks));
        SharedGameTests.add("practiceClean", 1_200, h -> play(h, "clean", PracticeTests::clean));
        SharedGameTests.add("practiceQuantum", 3_000, h -> play(h, "quantum", PracticeTests::quantum));
        SharedGameTests.add("practiceMachines", 1_800, h -> play(h, "machines", PracticeTests::machines));
        SharedGameTests.add("practiceQubits", 3_000, h -> play(h, "qubits", PracticeTests::qubits));
        SharedGameTests.add("everyChapterIsInTheList", 20, h -> {
            List<Integer> all = new ArrayList<>(Course.ORDER);
            all.add(Course.STREET);
            all.sort(null);
            h.assertValueEqual(all, java.util.stream.IntStream.range(0, Course.CHAPTERS.size()).boxed().toList(), "chapters in the list");
            h.succeed();
        });
    }

    private static void everyStepHasItsWords(GameTestHelper h) {
        List<String> bad = new ArrayList<>();
        for (Course.Chapter c : Course.CHAPTERS) {
            if (!Acts.hasWords("siliconics.practice." + c.id() + ".title")) bad.add(c.id());
            for (Course.Step s : c.steps()) {
                if (!Acts.hasWords("siliconics.practice." + c.id() + "." + s.id())) bad.add(c.id() + "." + s.id());
                for (String item : s.items()) {
                    String name = item.split(" ")[0];
                    if (dev.siliconics.mc.Flat.stack(name.contains(":") ? name : "siliconics:" + name, 1).isEmpty()) bad.add("no item " + name);
                }
            }
        }
        h.assertTrue(bad.isEmpty(), String.join("; ", bad));
        h.succeed();
    }

    /** Builds a chapter and does its steps one after another. Each has to be open before its action and done some time after. */
    private static void play(GameTestHelper h, String id, Consumer<Play> actions) {
        Course.Chapter chapter = Course.CHAPTERS.stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
        Play play = new Play(h);
        actions.accept(play);
        h.assertValueEqual(List.copyOf(play.actions.keySet()), chapter.steps().stream().map(Course.Step::id).toList(), "steps");
        play.room.clear();
        Acts.move(play.b.player, Acts.floor(play.at(10, 5)));
        chapter.build().accept(play.room);
        int[] at = {-1}, since = {0};
        boolean[] acted = {false};
        h.onEachTick(() -> {
            if (++since[0] % 5 != 0 || at[0] >= chapter.steps().size()) return;
            if (at[0] < 0) {
                if (since[0] < 40) return;
                if (chapter.ready().test(play.room)) {
                    at[0] = 0;
                    since[0] = 0;
                } else {
                    h.assertTrue(since[0] < PATIENCE, "the chapter never got ready");
                }
                return;
            }
            Course.Step step = chapter.steps().get(at[0]);
            boolean done = step.done().test(play.room);
            if (!acted[0]) {
                h.assertTrue(!done, step.id() + " is done before it began");
                step.marks().apply(play.room);
                play.actions.get(step.id()).run();
                acted[0] = true;
            } else if (done) {
                at[0]++;
                since[0] = 0;
                acted[0] = false;
                if (at[0] == chapter.steps().size()) h.succeed();
            } else {
                h.assertTrue(since[0] < PATIENCE, step.id() + " was done but not noticed");
            }
        });
    }

    private static final class Play {
        final GameTestHelper h;
        final Bench b;
        final Room room;
        final Map<String, Runnable> actions = new LinkedHashMap<>();

        Play(GameTestHelper h) {
            this.h = h;
            b = new Bench(h);
            room = new Room(b.player, h.absolutePos(new BlockPos(7, 2, 9)));
        }
        Play step(String id, Runnable action) { actions.put(id, action); return this; }
        BlockPos at(int x, int z) { return room.spot(x, z); }
        Computer computer() { return room.device(Computer.class).orElseThrow(); }
        void insert(String item, int count) { b.same(room.computerNetwork().insert(null, 0, room.key(item), count, true), count, item + " taken"); }
        void cable(CableType type, int colour, dev.siliconics.cable.LayState.Point... points) { room.data(type, colour, points); }
        void opens(MachineEntity host) { b.check(host.open(b.player), "it did not open"); }
        void learn(String makes, int count, Object... from) {
            b.check(RecipeFiles.save(room.computerNetwork(), Levels.registryAccess(h.getLevel()), room.stick(makes, count, "", from)), "the recipe was not saved");
        }
    }

    private static void first(Play p) {
        BlockPos gen = p.at(5, 4), tower = p.at(8, 4), screen = p.at(11, 4);
        p.step("generator", () -> p.room.machine("generator", gen)).step("fuel", () -> p.room.put(gen, 0, "minecraft:coal", 32))
                .step("case", () -> p.room.machine("tower_case", tower)).step("board", () -> p.room.put(tower, Computer.BOARD, "motherboard", 1))
                .step("parts", () -> p.room.parts(tower, "motherboard", "cpu_dual", "cooler", "psu", "ram_4", "hdd"))
                .step("power", () -> p.room.power(Builder.side(gen, EnumFacing.EAST), Builder.side(tower, EnumFacing.WEST)))
                .step("terminal", () -> p.room.machine("terminal", screen))
                .step("cable", () -> p.cable(CableType.CAT5E, 11, Builder.side(tower, EnumFacing.EAST), Builder.side(screen, EnumFacing.NORTH)))
                .step("store", () -> p.insert("cobblestone", 64)).step("take", () -> p.room.computerNetwork().extract(null, 0, p.room.key("cobblestone"), 1, true))
                .step("pull", () -> p.computer().setInventorySlotContents(Computer.RAM, ItemStack.EMPTY))
                .step("restart", () -> { p.computer().setInventorySlotContents(Computer.RAM, Builder.stack("ram_4", 1)); p.computer().switched(true); })
                .step("os", () -> {
                    p.computer().setInventorySlotContents(Computer.OS, Builder.stack("hdd", 1));
                    p.computer().turn(p.b.player, true);
                });
    }

    private static void cards(Play p) {
        BlockPos chest = p.at(12, 5), sw = p.at(7, 3);
        Runnable lay = () -> p.cable(CableType.CAT5E, 1, Builder.side(sw, EnumFacing.SOUTH), Builder.side(chest, EnumFacing.WEST));
        p.step("plate", lay).step("fit", () -> p.b.check(plate(p).fit(Builder.stack("item_card", 1)), "the card did not fit"))
                .step("import", () -> p.room.put(chest, 0, "minecraft:cobblestone", 64))
                .step("stock", () -> plate(p).cards().setInventorySlotContents(0, Builder.card("item_card", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(p.room.key("torch"))).withAmount(16))))
                .step("second", lay).step("tab", () -> plate(p).cards().setInventorySlotContents(PortPlate.CARDS, Builder.stack("item_card", 1)))
                .step("store", () -> plate(p).cards().setInventorySlotContents(PortPlate.CARDS, Builder.card("item_card", CardSettings.DEFAULT.withMode(Mode.STORE))));
    }
    private static PortPlate plate(Play p) { return p.room.plateAt(p.at(12, 5)); }

    private static void crafting(Play p) {
        BlockPos maker = p.at(7, 6), reader = p.at(10, 6);
        p.step("write", () -> p.learn("stick", 4, "oak_planks", 2))
                .step("fabricator", () -> {
                    p.room.machine("fabricator", maker);
                    p.cable(CableType.CAT5E, 1, Builder.side(maker, EnumFacing.NORTH), Builder.side(p.at(7, 3), EnumFacing.SOUTH));
                })
                .step("order", () -> CardsTests.start(p.b, p.room.computerNetwork(), p.room.key("stick"), 4))
                .step("chain", () -> p.learn("oak_planks", 4, "oak_log", 1))
                .step("many", () -> CardsTests.start(p.b, p.room.computerNetwork(), p.room.key("stick"), 64))
                .step("stick", () -> p.b.player.inventory.setInventorySlotContents(3, p.room.stick("chest", 1, "", "oak_planks", 8)))
                .step("quick", () -> {
                    Fabricator f = (Fabricator) p.h.getLevel().getTileEntity(maker);
                    f.stick().setInventorySlotContents(0, p.b.player.inventory.decrStackSize(3, 1));
                    p.opens(f);
                    Bench.press(p.b.player, FabricatorMenu.START, buf -> {});
                })
                .step("reader", () -> {
                    p.room.machine("memory_reader", reader);
                    p.cable(CableType.CAT5E, 1, Builder.side(reader, EnumFacing.NORTH), Builder.side(p.at(7, 3), EnumFacing.EAST));
                })
                .step("install", () -> {
                    MemoryReader r = (MemoryReader) p.h.getLevel().getTileEntity(reader);
                    r.sticks().setInventorySlotContents(0, p.room.stick("chest", 1, "", "oak_planks", 8));
                    p.b.same(r.install(), 1, "recipes installed");
                });
    }

    private static void machines(Play p) {
        Supplier<Lithography> machine = () -> (Lithography) p.h.getLevel().getTileEntity(p.at(8, 4));
        p.step("print", () -> {
                    machine.get().setInventorySlotContents(Lithography.WAFER, Builder.stack("wafer", 16));
                    machine.get().setInventorySlotContents(Lithography.EXTRA, Builder.stack("minecraft:redstone", 16));
                    machine.get().setInventorySlotContents(Lithography.MASK, Builder.stack("mask_basic", 1));
                })
                .step("sides", () -> machine.get().sides().set(Sides.Face.RIGHT, Sides.Mode.OUT))
                .step("speed", () -> machine.get().upgrades().setInventorySlotContents(0, Builder.stack("speed_module", 1)))
                .step("saving", () -> machine.get().upgrades().setInventorySlotContents(1, Builder.stack("efficiency_module", 1)));
    }

    private static void qubits(Play p) {
        BlockPos field = p.at(4, 6), near = p.at(4, 10), far = p.at(5, 10), sensor = p.at(5, 8);
        ItemStack jump = Builder.stack("jump_disk", 1);
        p.step("grow", () -> ((WorldLoader) p.h.getLevel().getTileEntity(field)).setInventorySlotContents(0, Builder.stack("growth_disk", 1)))
                .step("tune", () -> Stacks.set(((WorldLoader) p.h.getLevel().getTileEntity(field)).getStackInSlot(0), Pockets.PAD_QUBITS.get(), 64))
                .step("lead", () -> {
                    p.room.use(jump, far, EnumFacing.UP);
                    p.b.player.inventory.setInventorySlotContents(3, jump);
                })
                .step("jump", () -> {
                    ((WorldLoader) p.h.getLevel().getTileEntity(near)).setInventorySlotContents(0, jump);
                    Acts.move(p.b.player, Acts.floor(p.at(2, 10)));
                })
                .step("scan", () -> p.b.check(((QuantumSensor) p.h.getLevel().getTileEntity(sensor)).scan(), "it did not start to scan"))
                .step("dig", () -> {
                    BlockPos ore = p.room.spot(15, -2, 12);
                    p.b.check(((QuantumSensor) p.h.getLevel().getTileEntity(sensor)).survey().kinds().contains("c:ores/diamond"), "the map shows no diamond");
                    p.b.check(States.is(p.h.getLevel().getBlockState(ore), Blocks.DEEPSLATE_DIAMOND_ORE), "the ore is not where it was put");
                    p.b.player.inventory.addItemStackToInventory(Builder.stack("minecraft:diamond", 1));
                })
                .step("remote", () -> {
                    p.opens((Cryostat) p.h.getLevel().getTileEntity(p.room.spot(12, 1, 7)));
                    Bench.press(p.b.player, QuantumMenu.REMOTE, buf -> {});
                });
    }

    private static void storage(Play p) {
        p.step("drives", () -> { for (int i = 0; i < 4; i++) nas(p).setInventorySlotContents(i, Builder.stack("hdd", 1)); })
                .step("array", () -> p.b.fine(nas(p).makeArray(RaidLevel.RAID5, 0, 1, 2, 3)))
                .step("store", () -> p.insert("cobblestone", 64)).step("pull", () -> nas(p).decrStackSize(2, 1))
                .step("look", () -> p.opens((MachineEntity) p.room.host("warning_monitor").orElseThrow().host))
                .step("replace", () -> nas(p).setInventorySlotContents(2, Builder.stack("hdd", 1)));
    }
    private static Nas nas(Play p) { return p.room.device(Nas.class).orElseThrow(); }

    private static void network(Play p) {
        BlockPos tower = p.at(4, 3), sw = p.at(7, 3);
        p.step("nic", () -> p.computer().setInventorySlotContents(Computer.PCIE, Builder.stack("nic", 1)))
                .step("twin", () -> p.cable(CableType.CAT5E, 1, Builder.side(tower, EnumFacing.EAST), Builder.side(sw, EnumFacing.WEST)))
                .step("map", () -> MapMenu.open(p.b.player, p.room.device(Switch.class).orElseThrow()))
                // On top of the cable that runs along the floor from the switch to the terminal.
                .step("point", () -> p.room.use(Builder.stack("wifi_ap", 1), p.at(8, 2), EnumFacing.UP))
                .step("portable", () -> {
                    p.b.player.closeScreen();
                    ItemStack portable = Builder.stack("portable_terminal", 1);
                    PortableTerminalItem.setEnergy(portable, Wifi.capacity());
                    BlockPos point = p.room.device(AccessPoint.Radio.class).orElseThrow().pos();
                    // What is clicked on a cable depends on where the player looks.
                    Acts.move(p.b.player, Acts.floor(point.up()));
                    Acts.look(p.b.player, Positions.atCenterOf(point).add(0, 0.47, 0));
                    p.room.use(portable, point, EnumFacing.UP);
                    p.b.player.setHeldItem(EnumHand.MAIN_HAND, portable);
                    p.b.player.interactionManager.processRightClick(p.b.player, p.b.player.world, portable, EnumHand.MAIN_HAND);
                });
    }

    private static void rack(Play p) {
        BlockPos at = p.at(8, 4);
        p.step("rack", () -> p.room.machine("server_rack", at)).step("strip", () -> fit(p, "power_strip", 11))
                .step("units", () -> { fit(p, "rack_server", 0); fit(p, "switch_24", 4); fit(p, "nas_4", 6); })
                .step("parts", () -> {
                    String[] parts = {"motherboard_server", "cpu_server", "cooler_liquid", "psu_server", "ram_16"};
                    for (int i = 0; i < parts.length; i++) p.computer().setInventorySlotContents(i, Builder.stack(parts[i], 1));
                    p.computer().setInventorySlotContents(Computer.SATA, Builder.stack("ssd", 1));
                })
                .step("power", () -> p.room.power(Builder.side(p.at(2, 4), EnumFacing.NORTH), Builder.side(p.at(3, 4), EnumFacing.NORTH), Builder.side(p.at(4, 4), EnumFacing.NORTH), Builder.entry(at, EnumFacing.WEST, CableType.POWER)))
                .step("join_server", () -> p.room.lead(at, 0, 4))
                .step("join_nas", () -> p.room.lead(at, 6, 4)).step("join_socket", () -> p.room.lead(at, 4, RackEntity.SOCKET))
                .step("join", () -> p.cable(CableType.CAT6A, 4, Builder.side(p.at(12, 4), EnumFacing.NORTH), Builder.entry(at, EnumFacing.EAST, CableType.CAT6A)));
    }
    private static void tasks(Play p) {
        var tasks = (Supplier<Crontab>) () -> p.computer().tasks();
        p.step("os", () -> p.computer().setInventorySlotContents(Computer.OS, Builder.stack("hdd", 1)))
                .step("name", () -> p.room.plateAt(p.at(12, 5)).device().rename("chest1"))
                .step("every", () -> tasks.get().write(0, "every 5 seconds do\nmove 8 cobblestone from store to chest1"))
                .step("cron", () -> {
                    tasks.get().write(1, "every hour do\nmove 1 bread from store to chest1");
                    tasks.get().run(1);
                })
                .step("keep", () -> tasks.get().write(2, "every 5 seconds do\nkeep 32 torch in chest1"))
                .step("warn", () -> {
                    tasks.get().write(3, "every 5 seconds do\nif iron_ingot < 64 then\nwarn Low on iron\nend");
                    p.opens((MachineEntity) p.room.host("warning_monitor").orElseThrow().host);
                });
    }
    private static void fit(Play p, String unit, int place) {
        p.b.fine(((RackEntity) p.h.getLevel().getTileEntity(p.at(8, 4))).fit(p.b.player, Builder.stack(unit, 1), place));
    }

    private static void dress(Play p) {
        String[] suit = {"helmet", "chestplate", "leggings", "boots"};
        EntityEquipmentSlot[] slots = {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
        for (int i = 0; i < suit.length; i++) p.b.player.setItemStackToSlot(slots[i], Builder.stack("clean_suit_" + suit[i], 1));
    }

    private static void quantum(Play p) {
        BlockPos bank = p.at(7, 6), wall = p.at(9, 6), port = p.at(11, 6);
        Supplier<Cryostat> core = () -> (Cryostat) p.h.getLevel().getTileEntity(p.room.spot(12, 1, 7));
        Supplier<WorldLoader> loader = () -> (WorldLoader) p.h.getLevel().getTileEntity(p.at(5, 9));
        p.step("suit", () -> dress(p))
                .step("shell", () -> {
                    p.room.machine("capacitor", p.room.spot(12, 3, 7));
                    p.room.machine("quantum_casing", p.room.spot(12, 3, 8));
                })
                .step("coolant", () -> { for (int i = 0; i < 3; i++) core.get().pour(Builder.stack("minecraft:water_bucket", 1)); })
                .step("power", () -> {
                    p.cable(CableType.HEAVY, -1, Builder.side(bank, EnumFacing.EAST), Builder.side(wall, EnumFacing.WEST));
                    p.cable(CableType.HEAVY, -1, Builder.side(wall, EnumFacing.EAST), Builder.side(port, EnumFacing.WEST));
                })
                .step("start", () -> core.get().temperature(0.1))
                .step("wire", () -> p.cable(CableType.CAT5E, 11, Builder.side(p.at(7, 3), EnumFacing.WEST), Builder.side(p.at(5, 9), EnumFacing.NORTH)))
                .step("input", () -> {
                    WorldSocket in = Builder.port(p.h.getLevel(), p.room.spot(3, 1, 9));
                    in.rename("ore");
                    in.mode(PortMode.INPUT);
                    in.samples(List.of(p.room.key("raw_iron")));
                })
                .step("output", () -> {
                    WorldSocket out = Builder.port(p.h.getLevel(), p.room.spot(2, 0, 9));
                    out.mode(PortMode.OUTPUT);
                    out.face(EnumFacing.DOWN);
                })
                .step("store", () -> {
                    loader.get().setInventorySlotContents(0, Builder.stack("world_disk", 1));
                    p.b.check(loader.get().store(p.h.getLevel(), p.b.player.getUniqueID()), "the loader refused to store: " + loader.get().said());
                })
                .step("run", () -> p.b.check(loader.get().send(p.b.player), "the loader kept the disk: " + loader.get().said()))
                .step("work", () -> p.insert("raw_iron", 16))
                .step("priority", () -> core.get().worlds().priority(0, 5))
                .step("load", () -> {
                    p.b.check(loader.get().fetch(p.b.player, 0), "the loader did not get the disk");
                    p.b.check(loader.get().load(p.h.getLevel(), p.b.player.getUniqueID()), "the loader refused to load: " + loader.get().said());
                });
    }

    private static void clean(Play p) {
        BlockPos ceiling = p.room.spot(8, 5, 5), middle = p.room.spot(10, 1, 3);
        p.step("controller", () -> p.room.machine("clean_controller", ceiling))
                .step("power", () -> p.room.power(Builder.side(p.room.spot(6, 6, 5), EnumFacing.EAST), Builder.side(ceiling, EnumFacing.UP)))
                .step("door", () -> p.room.use(Builder.stack("clean_door", 1), p.room.spot(8, -1, 9), EnumFacing.UP))
                .step("suit", () -> dress(p))
                .step("wait", () -> {
                    CleanController c = (CleanController) p.h.getLevel().getTileEntity(ceiling);
                    p.b.check(c.powered(), "the cable from the battery does not run the room");
                    c.cleanliness(95);
                })
                .step("cryostat", () -> p.room.machine("cryostat", middle))
                .step("shell", () -> {
                    p.room.machine("capacitor", middle.up(2));
                    for (int y = 0; y < 3; y++) p.room.machine("quantum_casing", middle.south().up(y));
                })
                .step("qpu", () -> ((Cryostat) p.h.getLevel().getTileEntity(middle)).setInventorySlotContents(Cryostat.QPU, Builder.stack("qpu", 1)));
    }
}
