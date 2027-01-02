package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Faces;
import dev.siliconics.pocket.LoaderMenu;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.practice.Builder;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.quantum.QuantumPort;
import dev.siliconics.quantum.ShellBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The quantum computer as a whole, and the worlds on its disks. */
final class PocketTests {
    private PocketTests() {}

    static void register() {
        SharedGameTests.add("quantumComputerForms", 400, PocketTests::quantumComputerForms);
        SharedGameTests.add("quantumComputerNeedsCoolant", 400, PocketTests::quantumComputerNeedsCoolant);
        SharedGameTests.add("networkBringsCoolant", 200, PocketTests::networkBringsCoolant);
        SharedGameTests.add("quantumPortRefusesThinPower", 100, PocketTests::quantumPortRefusesThinPower);
        SharedGameTests.add("worldKeepsEverything", 400, PocketTests::worldKeepsEverything);
        SharedGameTests.add("sleepingWorldKeepsCreatures", 1200, h -> worldKeepsCreatures(h, 260));
        SharedGameTests.add("freshWorldKeepsCreatures", 400, h -> worldKeepsCreatures(h, 0));
        SharedGameTests.add("refusedWorldMoveKeepsContents", 400, PocketTests::refusedWorldMoveKeepsContents);
        SharedGameTests.add("worldRunsInComputer", 600, PocketTests::worldRunsInComputer);
        SharedGameTests.add("stoppedWorldKills", 1000, PocketTests::stoppedWorldKills);
        SharedGameTests.add("loaderSaysWhatIsWrong", 300, PocketTests::loaderSaysWhatIsWrong);
        SharedGameTests.add("loaderNeedsComputer", 100, PocketTests::loaderNeedsComputer);
        SharedGameTests.add("worldSmelts", 1_200, PocketTests::worldSmelts);
        SharedGameTests.add("worldTakesOrders", 1_500, PocketTests::worldTakesOrders);
        SharedGameTests.add("urgentWorldComesFirst", 800, PocketTests::urgentWorldComesFirst);
        SharedGameTests.add("portWorksOnItsPad", 200, PocketTests::portWorksOnItsPad);
        SharedGameTests.add("portTakesALargeRecipe", 200, PocketTests::portTakesALargeRecipe);
        SharedGameTests.add("portGivesEnergy", 200, PocketTests::portGivesEnergy);
        SharedGameTests.add("worldGivesEnergy", 400, PocketTests::worldGivesEnergy);
        SharedGameTests.add("oreDiskFillsPad", 700, PocketTests::oreDiskFillsPad);
        SharedGameTests.add("oreDiskIsSetOnOre", 60, PocketTests::oreDiskIsSetOnOre);
        SharedGameTests.add("tunedPadHoldsQubits", 300, PocketTests::tunedPadHoldsQubits);
        SharedGameTests.add("tunedPadWaitsForQubits", 300, PocketTests::tunedPadWaitsForQubits);
        SharedGameTests.add("unknownChoiceIsPlain", 300, PocketTests::unknownChoiceIsPlain);
        SharedGameTests.add("strangerCannotTune", 200, PocketTests::strangerCannotTune);
        SharedGameTests.add("fluidDiskNeedsRim", 600, PocketTests::fluidDiskNeedsRim);
    }

    // ------------------------------------------------------------------ the quantum computer
    static final BlockPos CORE = new BlockPos(5, 3, 5), PORT = new BlockPos(4, 2, 5), HOST = new BlockPos(3, 2, 3), FAR = new BlockPos(6, 2, 4), WALL = new BlockPos(8, 2, 4);

    /** A whole quantum computer in a clean room, cold, with its capacitor full and four buckets of coolant. */
    static Cryostat computer(Bench b) { return computer(b, 4); }
    private static Cryostat computer(Bench b, int buckets) {
        for (int x = 0; x < 7; x++) for (int y = 0; y < 7; y++) for (int z = 0; z < 7; z++) {
            boolean shell = x == 0 || y == 0 || z == 0 || x == 6 || y == 6 || z == 6, ceiling = y == 6 && x > 0 && x < 6 && z > 0 && z < 6;
            if (shell) b.h.setBlock(new BlockPos(2 + x, 1 + y, 2 + z), ceiling ? Quantum.CLEAN_FILTER.get() : Quantum.CLEAN_WALL.get());
        }
        BlockPos top = new BlockPos(5, 7, 5);
        CleanController room = (CleanController) b.machine("clean_controller", top, Direction.NORTH);
        b.energy(top);
        room.cleanliness(100);
        for (int y = -1; y <= 3; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos at = CORE.offset(x, y, z);
            if (at.equals(PORT) || at.equals(FAR)) b.machine("quantum_port", at, Direction.NORTH);
            else if (x != 0 || z != 0 || y == -1 || y == 3) b.h.setBlock(at, y == 1 && x == 0 ? Quantum.GLASS.get() : Quantum.CASING.get());
        }
        Cryostat c = (Cryostat) b.machine("cryostat", CORE, Direction.NORTH);
        EnergyStore capacitor = (EnergyStore) b.machine("capacitor", CORE.above(2), Direction.NORTH);
        capacitor.energy().insert(Long.MAX_VALUE / 4, true);
        c.setItem(Cryostat.QPU, Bench.stack("qpu", 1));
        c.temperature(0.1);
        for (int i = 0; i < buckets; i++) c.pour(new ItemStack(Items.WATER_BUCKET));
        b.energy(CORE);
        return c;
    }
    static EnergyStore capacitor(Bench b) { return b.entity(CORE.above(2), EnergyStore.class); }

    private static void quantumComputerForms(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b);
        BlockPos casing = CORE.offset(1, 0, 1);
        long full = capacitor(b).energy().stored();
        h.runAfterDelay(60, () -> {
            b.check(c.formed(), "the shell is whole but did not form");
            // The south-east corner of the second layer: nine blocks lie under it and seven before it.
            b.same(h.getBlockState(casing).getValue(ShellBlocks.PART), 17, "the piece the casing shows");
            b.check(h.getBlockState(casing).getValue(dev.siliconics.block.MachineBlock.LIT), "the casing is dark while the computer runs");
            for (int y = 0; y < 3; y++) b.check(h.getBlockState(CORE.above(y)).getValue(ShellBlocks.FORMED), "what stands in the middle does not show its piece");
            b.check(c.started(), "it did not start");
            b.check(full - capacitor(b).energy().stored() >= Quantum.START_FE.get(), "the start took too little energy");
            b.same(c.qubits(), 128L * Quantum.FACTOR.get(), "qubits offered");
            h.setBlock(casing, Blocks.AIR);
            h.runAfterDelay(5, () -> {
                b.check(!c.formed() && !c.started(), "it runs with a hole in its shell");
                b.same(h.getBlockState(CORE.offset(-1, 0, 1)).getValue(ShellBlocks.PART), 0, "the piece the rest of the shell still shows");
                for (int y = 0; y < 3; y++) b.check(!h.getBlockState(CORE.above(y)).getValue(ShellBlocks.FORMED), "what stands in the middle still shows its piece");
                b.same(c.qubits(), 0, "qubits with a hole in its shell");
                h.setBlock(casing, Quantum.CASING.get());
                h.runAfterDelay(5, () -> {
                    b.check(c.formed(), "it did not form again");
                    h.succeed();
                });
            });
        });
    }

    private static ResKey water(GameTestHelper h) { return Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY); }

    private static void quantumComputerNeedsCoolant(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b, 0);
        h.runAfterDelay(60, () -> {
            b.check(c.formed() && !c.started(), "it started without coolant");
            b.check(!c.cold(), "it stays cold without coolant");
            Faces.Intake port = b.entity(PORT, QuantumPort.class).intakeAt(Direction.NORTH);
            ResKey lava = Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, DataComponentPatch.EMPTY);
            b.same(port.insert(lava, 1_000, false), 0, "lava taken");
            b.same(port.insert(water(h), 1_000_000, false), Quantum.COOLANT_TANK.get(), "room for coolant");
            b.same(port.insert(water(h), 500, true), 500, "coolant taken");
            h.runAfterDelay(80, () -> {
                b.check(c.started(), "it did not start with coolant");
                b.check(c.coolant() < 500, "it uses no coolant");
                // A bucket goes in by a click on the shell, and comes back empty.
                b.player.setGameMode(GameType.SURVIVAL);
                for (var item : List.of(Items.LAVA_BUCKET, Items.WATER_BUCKET)) {
                    long before = c.coolant();
                    b.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                    BlockPos at = h.absolutePos(CORE.offset(1, 0, 1));
                    h.getBlockState(CORE.offset(1, 0, 1)).useItemOn(b.player.getMainHandItem(), h.getLevel(), b.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
                    boolean right = item == Items.WATER_BUCKET;
                    b.same(c.coolant() - before, right ? 1_000 : 0, "coolant poured in");
                    b.check(b.player.getMainHandItem().is(right ? Items.BUCKET : item), "wrong bucket left in the hand");
                }
                h.succeed();
            });
        });
    }

    private static void networkBringsCoolant(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b, 1);
        Computer host = b.computer(HOST, "ssd");
        b.fine(b.cable(HOST, Direction.SOUTH, PORT, Direction.WEST));
        h.runAfterDelay(20, () -> {
            b.same(host.network().insert(null, 0, water(h), 3_000, true), 3_000, "coolant stored");
            h.runAfterDelay(100, () -> {
                b.same(host.network().count(water(h)), 0, "coolant left on the network");
                b.check(c.coolant() > 3_900, "the tank holds only " + c.coolant());
                h.succeed();
            });
        });
    }

    private static void quantumPortRefusesThinPower(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos port = new BlockPos(4, 2, 4), bank = new BlockPos(8, 2, 4);
        b.machine("quantum_port", port, Direction.NORTH);
        b.machine("battery_bank", bank, Direction.NORTH);
        b.check(b.cable(CableType.POWER, -1, bank, Direction.WEST, port, Direction.EAST) != null, "a thin power cable went in");
        b.fine(b.cable(CableType.HEAVY, -1, bank, Direction.WEST, port, Direction.EAST));
        h.succeed();
    }

    // ------------------------------------------------------------------ worlds
    /** The lowest corner over the pad of {@link #loader}. */
    static final BlockPos PAD = new BlockPos(18, 3, 4), LOADER = new BlockPos(17, 2, 4);
    static final int WIDE = 5, DEEP = 4;

    /** A running quantum computer with a computer beside it, and a loader on their network. */
    static Cryostat served(Bench b, String... drives) {
        Cryostat c = computer(b);
        b.computer(HOST, drives);
        b.fine(b.cable(HOST, Direction.SOUTH, PORT, Direction.WEST));
        b.machine("wall_socket", WALL, Direction.EAST);
        b.fine(b.cable(FAR, Direction.EAST, WALL, Direction.WEST));
        b.machine("world_loader", LOADER, Direction.WEST);
        b.fine(b.cable(WALL, Direction.EAST, LOADER, Direction.WEST));
        return c;
    }
    static final int START = 60;
    /** Keeps the computer beside the quantum computer in energy, for tests longer than its store lasts. */
    static void supplied(Bench b) { b.h.onEachTick(() -> { if (b.h.getTick() % 50 == 0) b.energy(HOST); }); }
    static Computer host(Bench b) { return b.entity(HOST, TowerCase.class).computer(); }
    /** Puts a port in a free space, on the block next to it on that side. */
    static WorldSocket port(Bench b, BlockPos at, Direction side) {
        b.fine(Laying.place(b.player, b.h.absolutePos(at), side, Pockets.SOCKET, Bench.stack("world_socket", 1), 0));
        return Builder.port(b.h.getLevel(), b.h.absolutePos(at));
    }
    private static WorldSocket port(Bench b, BlockPos at, Direction side, PortMode mode, String name, String... samples) {
        WorldSocket s = port(b, at, side);
        s.mode(mode);
        s.rename(name);
        s.samples(java.util.Arrays.stream(samples).map(b::key).toList());
        return s;
    }
    /** The end of a cable that plugs into a port. */
    private static LayState.Point on(Bench b, BlockPos at, Direction side) { return new LayState.Point(b.h.absolutePos(at), java.util.Optional.of(side), 0.5); }
    private static void lay(Bench b, CableType type, LayState.Point from, LayState.Point to) { b.fine(Laying.lay(b.player, type, -1, new LayState(b.h.getLevel().dimension(), List.of(from, to)))); }
    /** Clicks a port with what the player holds. */
    private static void click(Bench b, WorldSocket port) {
        b.check(port.use(b.player, b.player.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(port.target()), port.direction(), port.target(), false)), "the port took no notice of the click");
    }
    /** A furnace with coal between an input and an output, at a place on the pad. */
    private static void furnace(Bench b, BlockPos at, String in, String... samples) {
        BlockPos furnace = at.above();
        b.h.setBlock(furnace, Blocks.FURNACE);
        b.entity(furnace, FurnaceBlockEntity.class).setItem(1, new ItemStack(Items.COAL, 8));
        // On its sides, where a player can reach them, but working on its bottom and its top.
        port(b, furnace.east(), Direction.WEST, PortMode.OUTPUT, "out").face(Direction.DOWN);
        port(b, furnace.above(), Direction.DOWN, PortMode.INPUT, in, samples).face(Direction.UP);
    }

    /** Lays the pad, and takes the loader of {@link #served} if there is one. */
    static WorldLoader loader(Bench b, String disk) {
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) b.h.setBlock(PAD.offset(x, -1, z), Pockets.PLATE.get());
        WorldLoader l = b.h.getLevel().getBlockEntity(b.h.absolutePos(LOADER)) instanceof WorldLoader there ? there : (WorldLoader) b.machine("world_loader", LOADER, Direction.WEST);
        b.energy(LOADER);
        l.setItem(0, Bench.stack(disk, 1));
        return l;
    }
    static Pocket stored(Bench b, WorldLoader l) {
        b.check(l.store(b.h.getLevel(), b.player.getUUID()), "the loader refused to store: " + l.said());
        Pocket p = Pockets.on(b.h.getLevel().getServer(), l.getItem(0));
        b.check(p != null, "the disk holds nothing");
        return p;
    }

    private static void refusedWorldMoveKeepsContents(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos pos = h.absolutePos(PAD.offset(2, 0, 2));
        ArmorStand stand = new ArmorStand(h.getLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) {
            @Override public @org.jspecify.annotations.Nullable Entity teleport(TeleportTransition move) {
                return move.newLevel().dimension().equals(Pockets.LEVEL) ? null : super.teleport(move);
            }
        };
        stand.setNoGravity(true);
        h.getLevel().addFreshEntity(stand);
        h.setBlock(PAD, Blocks.CHEST);
        b.entity(PAD, ChestBlockEntity.class).setItem(3, new ItemStack(Items.DIAMOND, 7));
        port(b, PAD.offset(1, 1, 1), Direction.DOWN);
        h.runAfterDelay(START, () -> {
            long before = l.energy().stored();
            b.check(!l.store(h.getLevel(), b.player.getUUID()), "a refused transfer reported success");
            b.same(b.entity(PAD, ChestBlockEntity.class).getItem(3).getCount(), 7, "diamonds after the refusal");
            b.check(Builder.port(h.getLevel(), h.absolutePos(PAD.offset(1, 1, 1))) != null, "the port was lost");
            b.check(!l.getItem(0).has(Pockets.WORLD.get()), "the disk was written");
            b.same(l.energy().stored(), before, "FE after the refusal");
            h.succeed();
        });
    }

    private static void worldKeepsEverything(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        ServerLevel pockets = Pockets.level(h.getLevel().getServer());
        BlockPos chest = PAD.offset(0, 1, 0), one = PAD, two = PAD.offset(4, 0, 0), stone = PAD.offset(2, 3, 3);
        h.setBlock(chest, Blocks.CHEST);
        b.entity(chest, ChestBlockEntity.class).setItem(3, new ItemStack(Items.DIAMOND, 7));
        h.setBlock(stone, Blocks.STONE);
        port(b, PAD.offset(1, 2, 1), Direction.DOWN);
        long first = b.computer(one).id(), second = b.computer(two).id();
        b.fine(b.cable(one, Direction.EAST, two, Direction.WEST));
        h.spawn(EntityTypes.ARMOR_STAND, PAD.offset(2, 0, 2));
        h.runAfterDelay(START, () -> {
            Pocket p = stored(b, l);
            b.same(p.width(), WIDE, "width");
            b.same(p.depth(), DEEP, "depth");
            for (int x = 0; x < WIDE; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < DEEP; z++) b.check(h.getBlockState(PAD.offset(x, y, z)).isAir(), "something was left on the pad");
            b.check(pockets.getBlockState(p.low().offset(2, 3, 3)).is(Blocks.STONE), "the stone is not in the world");
            b.check(pockets.getBlockEntity(p.low().above()) instanceof ChestBlockEntity c && c.getItem(3).getCount() == 7, "the chest lost its diamonds");
            b.same(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, h.getBounds()).size(), 0, "items dropped");
            b.check(pockets.getBlockState(p.low().offset(-1, 0, 0)).is(Pockets.EDGE.get()), "the world has no edge");
            h.runAfterDelay(5, () -> {
                b.check(pockets.getBlockEntity(p.low()) instanceof TowerCase t && t.computer().id() == first, "the computer has another id");
                b.check(b.networks().graph().networkOf(first).contains(second), "the computers are no longer joined inside");
                b.check(l.load(h.getLevel(), b.player.getUUID()), "the loader refused to load");
            });
            h.startSequence().thenIdle(6).thenWaitUntil(() -> b.check(l.said().equals("loaded"), "the world does not come back: " + l.said())).thenExecute(() -> {
                b.check(Pockets.on(h.getLevel().getServer(), l.getItem(0)) == null && !l.getItem(0).has(Pockets.WORLD.get()), "the disk still holds the world");
                b.check(h.getBlockState(stone).is(Blocks.STONE), "the stone did not come back");
                b.same(b.entity(chest, ChestBlockEntity.class).getItem(3).getCount(), 7, "diamonds");
                b.same(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, h.getBounds()).size(), 1, "armour stands");
                b.check(pockets.getBlockState(p.low().offset(-1, 0, 0)).isAir(), "the edge of the empty world is still there");
                h.runAfterDelay(5, () -> {
                    b.same(b.entity(one, TowerCase.class).computer().id(), first, "id of the computer");
                    b.check(b.networks().graph().networkOf(first).contains(second), "the computers are no longer joined");
                    h.succeed();
                });
            });
        });
    }

    /** The game loads creatures some time after the blocks round them, so a world that was unloaded has to wait for them. */
    private static void worldKeepsCreatures(GameTestHelper h, int wait) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        ServerLevel pockets = Pockets.level(h.getLevel().getServer());
        port(b, PAD.offset(1, 0, 1), Direction.DOWN);
        h.spawn(EntityTypes.ARMOR_STAND, PAD.offset(2, 0, 2));
        h.runAfterDelay(START, () -> {
            Pocket p = stored(b, l);
            h.startSequence().thenIdle(wait).thenExecute(() -> b.check(!pockets.areEntitiesLoaded(ChunkPos.containing(p.low()).pack()), "the world is still loaded"))
                    .thenExecute(() -> b.check(l.load(h.getLevel(), b.player.getUUID()), "the loader refused to load: " + l.said()))
                    .thenWaitUntil(() -> b.check(l.said().equals("loaded"), "the world does not come back: " + l.said()))
                    .thenExecute(() -> b.same(h.getLevel().getEntitiesOfClass(ArmorStand.class, h.getBounds()).size(), 1, "armour stands"))
                    .thenSucceed();
        });
    }

    private static void worldRunsInComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        Computer host = host(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos socket = PAD, tower = PAD.offset(4, 0, 0);
        port(b, socket, Direction.WEST);
        Computer inner = b.computer(tower);
        b.drain(inner);
        long id = inner.id();
        lay(b, CableType.CAT5E, on(b, socket, Direction.WEST), b.point(tower, Direction.WEST));
        h.runAfterDelay(60, () -> {
            b.check(c.started(), "the computer did not start");
            Pocket p = stored(b, l);
            b.check(!Pockets.running(p.id()), "it runs without a computer");
            b.check(l.send(b.player), "the loader kept the disk: " + l.said());
            h.runAfterDelay(60, () -> {
                b.check(c.worlds().status(0) == WorldBay.Status.RUNNING, "the world does not run: " + c.worlds().status(0));
                b.check(Pockets.running(p.id()), "nothing knows that it runs");
                b.same(c.worlds().qubits(), p.qubits(), "qubits it takes");
                b.check(b.networks().graph().networkOf(host.id()).contains(id), "the machine inside is not on the network of the computer");
                // The two share one store of energy, so the last of it goes.
                b.entity(CORE.above(2), EnergyStore.class).energy().extract(Long.MAX_VALUE / 4, true);
                h.runAfterDelay(10, () -> {
                    b.check(c.worlds().status(0) != WorldBay.Status.RUNNING, "it runs without energy");
                    b.check(!Pockets.running(p.id()), "it still counts as running");
                    b.check(!b.networks().graph().networkOf(host.id()).contains(id), "a stopped world is still on the network");
                    capacitor(b).energy().insert(Long.MAX_VALUE / 4, true);
                    h.runAfterDelay(30, () -> {
                        b.check(c.worlds().status(0) == WorldBay.Status.RUNNING, "it did not start again: " + c.worlds().status(0));
                        c.worlds().toggle(0);
                        h.runAfterDelay(5, () -> {
                            b.check(c.worlds().status(0) == WorldBay.Status.OFF && !Pockets.running(p.id()), "the switch does nothing");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    private static void stoppedWorldKills(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        port(b, PAD, Direction.DOWN);
        h.runAfterDelay(START, () -> {
            b.player.setGameMode(GameType.SURVIVAL);
            b.player.setPos(Vec3.atBottomCenterOf(h.absolutePos(PAD.offset(2, 0, 2))));
            stored(b, l);
            b.check(b.player.level().dimension().equals(Pockets.LEVEL), "the player was left behind");
            // Nobody can be hurt before their game has loaded the other dimension, and this player has no game to say so.
            b.player.hasChangedDimension();
            for (int i = 0; i < 60; i++) b.player.connection.tickClientLoadTimeout();
            b.check(!Pockets.mayTravel(b.player, net.minecraft.world.level.Level.OVERWORLD), "the player may walk out of the world");
            h.runAfterDelay(Pockets.STOP_SECONDS.get() * 20 + 40, () -> {
                b.check(b.player.isAlive(), "the player died while the disk lay in the loader");
                l.setItem(0, ItemStack.EMPTY);
                h.runAfterDelay(Pockets.STOP_SECONDS.get() * 20 - 60, () -> {
                    b.check(b.player.isAlive(), "the player died too soon");
                    h.runAfterDelay(100, () -> {
                        b.check(!b.player.isAlive(), "the player lives in a world that does not run");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void loaderSaysWhatIsWrong(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        WorldLoader l = loader(b, "world_disk");
        h.setBlock(PAD, Blocks.STONE);
        h.runAfterDelay(2, () -> refused(b, l, "computer_off"));
        h.runAfterDelay(START, () -> {
            b.check(c.started(), "the computer did not start");
            refused(b, l, "no_port");
            faults(b, l);
        });
    }
    private static void refused(Bench b, WorldLoader l, String why) {
        b.check(!l.store(b.h.getLevel(), b.player.getUUID()), "it stored in spite of " + why);
        b.check(l.said().equals(why), "it says " + l.said() + " and not " + why);
    }
    private static void faults(Bench b, WorldLoader l) {
        GameTestHelper h = b.h;
        ServerLevel level = h.getLevel();
        var who = b.player.getUUID();
        h.setBlock(PAD, Blocks.AIR);
        b.check(!l.store(level, who), "it stored an empty pad");
        port(b, PAD.offset(2, 0, 2), Direction.DOWN);
        h.setBlock(PAD, Blocks.BEDROCK);
        b.check(!l.store(level, who), "it stored bedrock");
        h.setBlock(PAD, Blocks.STONE);
        h.setBlock(PAD.offset(1, -1, 1), Blocks.STONE);
        b.check(!l.store(level, who), "it took a pad with a hole");
        h.setBlock(PAD.offset(1, -1, 1), Pockets.PLATE.get());
        l.energy().extract(Long.MAX_VALUE / 4, true);
        b.check(!l.store(level, who), "it worked without energy");
        b.energy(LOADER);
        stored(b, l);
        h.setBlock(PAD.offset(3, 0, 3), Blocks.DIRT);
        b.check(!l.load(level, who), "it loaded a world into a block");
        h.setBlock(PAD.offset(3, 0, 3), Blocks.AIR);
        // A copy of the disk must not give a second copy of the world.
        ItemStack copy = l.getItem(0).copy();
        b.check(l.load(level, who), "it refused to load");
        h.startSequence().thenWaitUntil(() -> b.check(l.said().equals("loaded"), "the world does not come back: " + l.said())).thenExecute(() -> {
            h.setBlock(PAD, Blocks.AIR);
            h.setBlock(PAD.offset(2, 0, 2), Blocks.AIR);
            l.setItem(0, copy);
            b.check(!l.load(level, who), "it loaded one world twice");
        }).thenSucceed();
    }

    private static void loaderNeedsComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = loader(b, "world_disk");
        port(b, PAD, Direction.DOWN);
        h.runAfterDelay(5, () -> {
            refused(b, l, "no_computer");
            b.check(!l.send(b.player), "it sent a disk to nobody");
            l.setItem(0, Bench.stack("ore_disk", 1));
            h.runAfterDelay(40, () -> {
                b.same(count(h, PocketTests::ore), 0, "ores without a computer");
                h.succeed();
            });
        });
    }

    /** The furnace world, from the pad to the computer and back. */
    private static void worldSmelts(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b, "ssd");
        WorldLoader l = loader(b, "world_disk");
        furnace(b, PAD.offset(1, 0, 1), "ore", "minecraft:raw_iron");
        supplied(b);
        ResKey raw = b.key("minecraft:raw_iron"), ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(START, () -> {
            Network n = host(b).network();
            b.same(n.insert(null, 0, raw, 3, true), 3, "raw iron stored");
            Pocket p = stored(b, l);
            h.runAfterDelay(20, () -> {
                b.same(n(b).count(raw), 3, "raw iron while the world does not run");
                b.check(l.send(b.player), "the loader kept the disk: " + l.said());
                b.check(l.getItem(0).isEmpty(), "the disk is in two places");
                // Three smelts take 600 ticks.
                h.runAfterDelay(720, () -> {
                    b.same(n(b).count(raw), 0, "raw iron left in storage");
                    b.same(n(b).count(ingot), 3, "ingots");
                    b.same(Pockets.ports(p).size(), 2, "ports the world shows");
                    b.check(l.fetch(b.player, 0), "the loader did not get the disk back");
                    b.check(c.worlds().disk(0).isEmpty(), "the computer still has the disk");
                    b.check(l.load(h.getLevel(), b.player.getUUID()), "the loader refused to load: " + l.said());
                    WorldSocket back = Builder.port(h.getLevel(), h.absolutePos(PAD.offset(1, 2, 1)));
                    b.check(back != null && back.direction() == Direction.DOWN, "the port did not come back");
                    b.check(back.face() == Direction.UP, "the port forgot its side");
                    b.check(back.mode() == PortMode.INPUT && back.samples().contains(raw) && back.device().customName().equals("ore"), "the port forgot what it does");
                    h.succeed();
                });
            });
        });
    }
    private static Network n(Bench b) { return host(b).network(); }

    /** Ports without samples wait for their name to come up: as the machine of a recipe, and as a place in a job. */
    private static void worldTakesOrders(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b, "ssd");
        WorldLoader l = loader(b, "world_disk");
        furnace(b, PAD.offset(1, 0, 1), "smelter");
        supplied(b);
        ResKey raw = b.key("minecraft:raw_iron"), ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(START, () -> {
            n(b).insert(null, 0, raw, 8, true);
            b.check(RecipeFiles.save(n(b), h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:iron_ingot", 1, false, "smelter", List.of(), "minecraft:raw_iron", 1)), "the recipe was not saved");
            stored(b, l);
            b.check(l.send(b.player), "the loader kept the disk: " + l.said());
            h.runAfterDelay(40, () -> {
                b.same(n(b).count(raw), 8, "raw iron before anyone asked");
                CardsTests.start(b, n(b), ingot, 2);
                h.runAfterDelay(500, () -> {
                    b.same(n(b).count(ingot), 2, "ingots made to order");
                    b.same(n(b).count(raw), 6, "raw iron after the order");
                    b.check(host(b).tasks().hosts().contains("smelter"), "jobs do not know the port");
                    host(b).tasks().write(0, "when computer starts do\nmove 2 raw_iron from store to smelter");
                    host(b).tasks().run(0);
                    h.runAfterDelay(540, () -> {
                        b.same(n(b).count(raw), 4, "raw iron after the job");
                        b.same(n(b).count(ingot), 4, "ingots after the job");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void urgentWorldComesFirst(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b, "ssd");
        WorldLoader l = loader(b, "world_disk");
        ResKey stone = b.key("minecraft:cobblestone");
        BlockPos chest = PAD.offset(1, 0, 1);
        Pocket[] worlds = new Pocket[2];
        h.runAfterDelay(START, () -> {
            for (int i = 0; i < 2; i++) {
                h.setBlock(chest, Blocks.BARREL);
                port(b, chest.above(), Direction.DOWN, PortMode.INPUT, "in", "minecraft:cobblestone");
                worlds[i] = stored(b, l);
                b.check(l.send(b.player), "the loader kept disk " + i + ": " + l.said());
                l.setItem(0, Bench.stack("world_disk", 1));
            }
            c.worlds().priority(1, 5);
            b.same(c.worlds().priority(1), 5, "priority of the second world");
            h.runAfterDelay(40, () -> {
                b.same(n(b).insert(null, 0, stone, 200, true), 200, "cobblestone stored");
                h.runAfterDelay(200, () -> {
                    ServerLevel pockets = Pockets.level(h.getLevel().getServer());
                    int[] got = new int[2];
                    for (int i = 0; i < 2; i++) {
                        Container in = (Container) pockets.getBlockEntity(worlds[i].low().offset(1, 0, 1));
                        for (int s = 0; s < in.getContainerSize(); s++) got[i] += in.getItem(s).getCount();
                    }
                    b.check(got[1] > 2 * got[0], "the urgent world got " + got[1] + " and the other " + got[0]);
                    // A disk keeps its number when it moves.
                    b.check(l.getItem(0).getCount() == 1, "no blank disk");
                    l.setItem(0, ItemStack.EMPTY);
                    b.check(l.fetch(b.player, 1), "the loader did not get the disk");
                    b.same(l.getItem(0).getOrDefault(Pockets.PRIORITY.get(), 0), 5, "priority on the disk");
                    h.succeed();
                });
            });
        });
    }

    /** On the pad a port works through an ordinary cable. */
    private static void portWorksOnItsPad(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(6, 2, 4), chest = at.above(), out = at.east(3), barrel = out.above();
        Computer host = b.computer(HOST, "ssd");
        h.setBlock(chest, Blocks.CHEST);
        port(b, at, Direction.UP, PortMode.INPUT, "in", "minecraft:cobblestone");
        h.setBlock(barrel, Blocks.CHEST);
        b.entity(barrel, ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 5));
        b.entity(barrel, ChestBlockEntity.class).setItem(1, new ItemStack(Items.DIRT, 5));
        port(b, out, Direction.UP, PortMode.OUTPUT, "out", "minecraft:diamond");
        lay(b, CableType.CAT5E, b.point(HOST, Direction.EAST), on(b, at, Direction.UP));
        lay(b, CableType.CAT5E, on(b, at, Direction.UP), on(b, out, Direction.UP));
        h.runAfterDelay(20, () -> {
            host.network().insert(null, 0, b.key("minecraft:cobblestone"), 10, true);
            h.runAfterDelay(60, () -> {
                b.same(b.entity(chest, ChestBlockEntity.class).countItem(Items.COBBLESTONE), 10, "cobblestone in the chest");
                b.same(host.network().count(b.key("minecraft:diamond")), 5, "diamonds stored");
                b.same(b.entity(barrel, ChestBlockEntity.class).countItem(Items.DIRT), 5, "dirt left alone");
                h.succeed();
            });
        });
    }

    /** One run of a recipe may take more of a thing than a port holds at a time. */
    private static void portTakesALargeRecipe(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(6, 2, 4), chest = at.above();
        Computer host = b.computer(HOST, "ssd");
        h.setBlock(chest, Blocks.CHEST);
        port(b, at, Direction.UP, PortMode.INPUT, "press");
        lay(b, CableType.CAT5E, b.point(HOST, Direction.EAST), on(b, at, Direction.UP));
        h.runAfterDelay(20, () -> {
            Network n = b.network(host);
            n.insert(null, 0, b.key("minecraft:cobblestone"), 300, true);
            b.check(RecipeFiles.save(n, h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:diamond", 1, false, "press", List.of(), "minecraft:cobblestone", 100)), "the recipe was not saved");
            CardsTests.start(b, n, b.key("minecraft:diamond"), 2);
        });
        h.runAfterDelay(100, () -> {
            b.same(b.entity(chest, ChestBlockEntity.class).countItem(Items.COBBLESTONE), 200, "cobblestone in the chest");
            h.succeed();
        });
    }

    /** Only with a card, only to the block it lies on, and no more than there is. */
    private static void portGivesEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos bank = new BlockPos(4, 2, 4), at = new BlockPos(8, 2, 4);
        EnergyStore store = (EnergyStore) b.machine("battery_bank", bank, Direction.NORTH);
        store.energy().insert(100_000, true);
        WorldLoader one = (WorldLoader) b.machine("world_loader", at.east(), Direction.NORTH), two = (WorldLoader) b.machine("world_loader", at.above(), Direction.NORTH);
        WorldSocket port = port(b, at, Direction.EAST);
        lay(b, CableType.HEAVY, b.point(bank, Direction.EAST), on(b, at, Direction.EAST));
        h.runAfterDelay(30, () -> {
            b.same(store.energy().stored(), 100_000, "energy in the bank without a card");
            b.player.setGameMode(GameType.SURVIVAL);
            ItemStack cards = Bench.stack("power_card", 2);
            b.player.setItemInHand(InteractionHand.MAIN_HAND, cards);
            for (int i = 0; i < 2; i++) click(b, port);
            b.same(b.player.getMainHandItem().getCount(), 1, "cards left in the hand");
            h.runAfterDelay(120, () -> {
                long first = one.energy().stored(), second = two.energy().stored();
                b.check(first > 40_000, "the loader got " + first);
                b.same(second, 0, "energy in a block the port does not lie on");
                b.check(first <= 100_000, "energy out of nothing: " + first);
                b.check(store.energy().stored() + first > 70_000, "energy was lost");
                h.succeed();
            });
        });
    }

    /** The same inside a running world, from the energy of the computer. */
    private static void worldGivesEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos at = PAD.offset(1, 0, 1);
        b.machine("world_loader", at.above(), Direction.NORTH);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("power_card", 1));
        click(b, port(b, at, Direction.UP));
        h.runAfterDelay(START, () -> {
            // The capacitor is for the computer alone, so what the worlds use comes over its heavy cable.
            BlockPos bank = new BlockPos(5, 2, 3);
            ((EnergyStore) b.machine("battery_bank", bank, Direction.SOUTH)).energy().insert(1_000_000, true);
            b.fine(b.cable(CableType.HEAVY, -1, bank, Direction.EAST, FAR, Direction.NORTH));
            Pocket p = stored(b, l);
            b.check(l.send(b.player), "the loader kept the disk: " + l.said());
            h.runAfterDelay(100, () -> {
                WorldLoader inside = (WorldLoader) Pockets.level(h.getLevel().getServer()).getBlockEntity(p.low().offset(1, 1, 1));
                b.check(inside.energy().stored() > 20_000, "the machine in the world got " + inside.energy().stored());
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ pads
    static int count(GameTestHelper h, java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> is) {
        int n = 0;
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) if (is.test(h.getBlockState(PAD.offset(x, 0, z)))) n++;
        return n;
    }
    private static boolean ore(net.minecraft.world.level.block.state.BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("ore") || s.is(Blocks.ANCIENT_DEBRIS); }

    private static void oreDiskFillsPad(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "ore_disk");
        long before = l.energy().stored();
        h.runAfterDelay(START + 40, () -> {
            b.same(count(h, PocketTests::ore), WIDE * DEEP, "ores on the pad");
            b.same(before - l.energy().stored(), WIDE * DEEP * Pockets.ORE_FE.get(), "FE for them");
            h.setBlock(PAD, Blocks.AIR);
            h.runAfterDelay(60, () -> {
                b.check(h.getBlockState(PAD).isAir(), "it did not wait before the next filling");
                h.runAfterDelay(Pockets.PAD_SECONDS.get() * 20, () -> {
                    b.same(count(h, PocketTests::ore), WIDE * DEEP, "ores after the next filling");
                    h.succeed();
                });
            });
        });
    }

    /** Uses what the player holds on the top of a block, as a click does. */
    static void useOn(Bench b, BlockPos on) {
        BlockPos at = b.h.absolutePos(on);
        b.player.gameMode.useItemOn(b.player, b.h.getLevel(), b.player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(Direction.UP, .5), Direction.UP, at, false));
    }
    static Identifier vanilla(String path) { return Identifier.withDefaultNamespace(path); }

    private static void oreDiskIsSetOnOre(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack disk = Bench.stack("ore_disk", 1);
        disk.set(Pockets.PAD_QUBITS.get(), 64);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, disk);
        BlockPos at = new BlockPos(5, 2, 5);
        for (Block ore : List.of(Blocks.REDSTONE_ORE, Blocks.IRON_ORE)) {
            h.setBlock(at, ore);
            useOn(b, at);
            b.told("ore_disk.set");
            b.check(BuiltInRegistries.BLOCK.getKey(ore).equals(disk.get(Pockets.ORE.get())), "the disk is set to " + disk.get(Pockets.ORE.get()));
        }
        b.same(disk.get(Pockets.PAD_QUBITS.get()), 64, "qubits after the change of ore");
        h.setBlock(at, Blocks.STONE);
        useOn(b, at);
        b.told("ore_disk.refused");
        b.check(vanilla("iron_ore").equals(disk.get(Pockets.ORE.get())), "stone changed the disk");
        b.player.setXRot(-90);
        disk.getItem().use(h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.check(disk.has(Pockets.ORE.get()), "it was cleared without sneaking");
        b.player.setShiftKeyDown(true);
        disk.getItem().use(h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.told("ore_disk.cleared");
        b.check(!disk.has(Pockets.ORE.get()), "the disk is still set");
        h.succeed();
    }

    private static ItemStack tuned(Identifier ore, int qubits) {
        ItemStack disk = Bench.stack("ore_disk", 1);
        disk.set(Pockets.ORE.get(), ore);
        disk.set(Pockets.PAD_QUBITS.get(), qubits);
        return disk;
    }

    private static void tunedPadHoldsQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        WorldLoader l = loader(b, "ore_disk");
        l.setItem(0, tuned(vanilla("iron_ore"), 128));
        h.runAfterDelay(START + 60, () -> {
            b.same(c.qubits(), 128, "free qubits while the pad runs");
            b.same(count(h, PocketTests::ore), WIDE * DEEP, "ores on the pad");
            b.check(l.status().good, "the loader says " + l.status());
            l.toggle();
            h.runAfterDelay(65, () -> {
                b.same(c.qubits(), 256, "free qubits once it is switched off");
                h.succeed();
            });
        });
    }

    private static void tunedPadWaitsForQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        WorldLoader l = loader(b, "ore_disk");
        l.setItem(0, ItemStack.EMPTY);
        long before = l.energy().stored();
        h.onEachTick(() -> LendingTests.lend(c, "other", 200));
        h.runAfterDelay(START, () -> l.setItem(0, tuned(vanilla("iron_ore"), 128)));
        h.runAfterDelay(START + 60, () -> {
            b.check(l.status() == WorldLoader.Status.NO_QUBITS, "the loader says " + l.status());
            b.same(count(h, PocketTests::ore), 0, "ores on the pad");
            b.same(l.energy().stored(), before, "energy of the loader");
            h.succeed();
        });
    }

    private static void unknownChoiceIsPlain(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        WorldLoader l = loader(b, "ore_disk");
        l.setItem(0, tuned(Identifier.fromNamespaceAndPath("gone", "ore"), 128));
        h.runAfterDelay(START + 60, () -> {
            b.same(count(h, PocketTests::ore), WIDE * DEEP, "ores on the pad");
            b.same(c.qubits(), 256, "free qubits");
            h.succeed();
        });
    }

    private static void strangerCannotTune(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        WorldLoader l = loader(b, "ore_disk");
        l.setItem(0, tuned(vanilla("iron_ore"), 32));
        h.runAfterDelay(20, () -> {
            for (Bench who : List.of(stranger, b)) {
                who.player.setPos(Vec3.atCenterOf(h.absolutePos(LOADER.above())));
                who.player.containerMenu = l.createMenu(1, who.player.getInventory(), who.player);
                Bench.press(who.player, LoaderMenu.QUBITS, buf -> buf.writeVarInt(1_000));
                who.player.containerMenu = who.player.inventoryMenu;
                b.same(l.getItem(0).get(Pockets.PAD_QUBITS.get()), who == b ? 128 : 32, "qubits the disk is set to");
            }
            h.succeed();
        });
    }

    private static void fluidDiskNeedsRim(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "fluid_disk");
        ItemStack disk = Bench.stack("fluid_disk", 1);
        disk.set(Pockets.FLUID.get(), net.minecraft.resources.Identifier.withDefaultNamespace("water"));
        l.setItem(0, disk);
        h.runAfterDelay(START + 40, () -> {
            b.same(count(h, s -> !s.getFluidState().isEmpty()), 0, "water on a pad with no rim");
            for (int x = -1; x <= WIDE; x++) for (int z = -1; z <= DEEP; z++) if (x < 0 || z < 0 || x == WIDE || z == DEEP) h.setBlock(PAD.offset(x, 0, z), Blocks.GLASS);
            h.runAfterDelay(40, () -> {
                b.same(count(h, s -> s.getFluidState().isSource()), WIDE * DEEP, "springs on the pad");
                h.succeed();
            });
        });
    }
}
