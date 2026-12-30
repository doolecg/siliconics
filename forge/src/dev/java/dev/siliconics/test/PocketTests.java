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
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.DimensionTransition;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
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
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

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
        // Two ticks, because on 1.12.2 the world a creature has left forgets it only in its next tick. Until then the loader refuses.
        SharedGameTests.add("freshWorldKeepsCreatures", 400, h -> worldKeepsCreatures(h, 2));
        SharedGameTests.add("refusedWorldMoveKeepsContents", 400, PocketTests::refusedWorldMoveKeepsContents);
        SharedGameTests.add("worldRunsInComputer", 600, PocketTests::worldRunsInComputer);
        SharedGameTests.add("stoppedWorldKills", 1000, PocketTests::stoppedWorldKills);
        SharedGameTests.add("loaderSaysWhatIsWrong", 300, PocketTests::loaderSaysWhatIsWrong);
        SharedGameTests.add("loaderNeedsComputer", 100, PocketTests::loaderNeedsComputer);
        SharedGameTests.add("worldSmelts", 1_200, PocketTests::worldSmelts);
        SharedGameTests.add("worldTakesOrders", 1_500, PocketTests::worldTakesOrders);
        SharedGameTests.add("urgentWorldComesFirst", 800, PocketTests::urgentWorldComesFirst);
        SharedGameTests.add("portWorksOnItsPad", 200, PocketTests::portWorksOnItsPad);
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
        CleanController room = (CleanController) b.machine("clean_controller", top, EnumFacing.NORTH);
        b.energy(top);
        room.cleanliness(100);
        for (int y = -1; y <= 3; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos at = CORE.add(x, y, z);
            if (at.equals(PORT) || at.equals(FAR)) b.machine("quantum_port", at, EnumFacing.NORTH);
            else if (x != 0 || z != 0 || y == -1 || y == 3) b.h.setBlock(at, y == 1 && x == 0 ? Quantum.GLASS.get() : Quantum.CASING.get());
        }
        Cryostat c = (Cryostat) b.machine("cryostat", CORE, EnumFacing.NORTH);
        EnergyStore capacitor = (EnergyStore) b.machine("capacitor", CORE.up(2), EnumFacing.NORTH);
        capacitor.energy().insert(Long.MAX_VALUE / 4, true);
        c.setInventorySlotContents(Cryostat.QPU, Bench.stack("qpu", 1));
        c.temperature(0.1);
        for (int i = 0; i < buckets; i++) c.pour(Stacks.of(Items.WATER_BUCKET));
        b.energy(CORE);
        return c;
    }
    static EnergyStore capacitor(Bench b) { return b.entity(CORE.up(2), EnergyStore.class); }

    private static void quantumComputerForms(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b);
        BlockPos casing = CORE.add(1, 0, 1);
        long full = capacitor(b).energy().stored();
        h.runAfterDelay(60, () -> {
            b.check(c.formed(), "the shell is whole but did not form");
            // The south-east corner of the second layer: nine blocks lie under it and seven before it.
            b.same(h.getBlockState(casing).getValue(ShellBlocks.PART), 17, "the piece the casing shows");
            b.check(h.getBlockState(casing).getValue(dev.siliconics.block.MachineBlock.LIT), "the casing is dark while the computer runs");
            for (int y = 0; y < 3; y++) b.check(h.getBlockState(CORE.up(y)).getValue(ShellBlocks.FORMED), "what stands in the middle does not show its piece");
            b.check(c.started(), "it did not start");
            b.check(full - capacitor(b).energy().stored() >= Quantum.START_FE.get(), "the start took too little energy");
            b.same(c.qubits(), 128L * Quantum.FACTOR.get(), "qubits offered");
            h.setBlock(casing, Blocks.AIR);
            h.runAfterDelay(5, () -> {
                b.check(!c.formed() && !c.started(), "it runs with a hole in its shell");
                b.same(h.getBlockState(CORE.add(-1, 0, 1)).getValue(ShellBlocks.PART), 0, "the piece the rest of the shell still shows");
                for (int y = 0; y < 3; y++) b.check(!h.getBlockState(CORE.up(y)).getValue(ShellBlocks.FORMED), "what stands in the middle still shows its piece");
                b.same(c.qubits(), 0, "qubits with a hole in its shell");
                h.setBlock(casing, Quantum.CASING.get());
                h.runAfterDelay(5, () -> {
                    b.check(c.formed(), "it did not form again");
                    h.succeed();
                });
            });
        });
    }

    private static ResKey water(GameTestHelper h) { return Keys.in(Levels.registryAccess(h.getLevel())).of(Fluids.WATER, DataComponentPatch.EMPTY); }

    private static void quantumComputerNeedsCoolant(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b, 0);
        h.runAfterDelay(60, () -> {
            b.check(c.formed() && !c.started(), "it started without coolant");
            b.check(!c.cold(), "it stays cold without coolant");
            Faces.Intake port = b.entity(PORT, QuantumPort.class).intakeAt(EnumFacing.NORTH);
            ResKey lava = Keys.in(Levels.registryAccess(h.getLevel())).of(Fluids.LAVA, DataComponentPatch.EMPTY);
            b.same(port.insert(lava, 1_000, false), 0, "lava taken");
            b.same(port.insert(water(h), 1_000_000, false), Quantum.COOLANT_TANK.get(), "room for coolant");
            b.same(port.insert(water(h), 500, true), 500, "coolant taken");
            h.runAfterDelay(80, () -> {
                b.check(c.started(), "it did not start with coolant");
                b.check(c.coolant() < 500, "it uses no coolant");
                // A bucket goes in by a click on the shell, and comes back empty.
                b.player.setGameType(GameType.SURVIVAL);
                for (var item : List.of(Items.LAVA_BUCKET, Items.WATER_BUCKET)) {
                    long before = c.coolant();
                    b.player.setHeldItem(EnumHand.MAIN_HAND, Stacks.of(item));
                    BlockPos at = h.absolutePos(CORE.add(1, 0, 1));
                    Players.useItemOn(b.player.interactionManager, b.player, h.getLevel(), b.player.getHeldItemMainhand(), EnumHand.MAIN_HAND, new BlockHitResult(Positions.atCenterOf(at), EnumFacing.SOUTH, at, false));
                    boolean right = item == Items.WATER_BUCKET;
                    b.same(c.coolant() - before, right ? 1_000 : 0, "coolant poured in");
                    b.check(Stacks.is(b.player.getHeldItemMainhand(), right ? Items.BUCKET : item), "wrong bucket left in the hand");
                }
                h.succeed();
            });
        });
    }

    private static void networkBringsCoolant(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b, 1);
        Computer host = b.computer(HOST, "ssd");
        b.fine(b.cable(HOST, EnumFacing.SOUTH, PORT, EnumFacing.WEST));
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
        b.machine("quantum_port", port, EnumFacing.NORTH);
        b.machine("battery_bank", bank, EnumFacing.NORTH);
        b.check(b.cable(CableType.POWER, -1, bank, EnumFacing.WEST, port, EnumFacing.EAST) != null, "a thin power cable went in");
        b.fine(b.cable(CableType.HEAVY, -1, bank, EnumFacing.WEST, port, EnumFacing.EAST));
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
        b.fine(b.cable(HOST, EnumFacing.SOUTH, PORT, EnumFacing.WEST));
        b.machine("wall_socket", WALL, EnumFacing.EAST);
        b.fine(b.cable(FAR, EnumFacing.EAST, WALL, EnumFacing.WEST));
        b.machine("world_loader", LOADER, EnumFacing.WEST);
        b.fine(b.cable(WALL, EnumFacing.EAST, LOADER, EnumFacing.WEST));
        return c;
    }
    static final int START = 60;
    /** Keeps the computer beside the quantum computer in energy, for tests longer than its store lasts. */
    static void supplied(Bench b) { b.h.onEachTick(() -> { if (b.h.getTick() % 50 == 0) b.energy(HOST); }); }
    static Computer host(Bench b) { return b.entity(HOST, TowerCase.class).computer(); }
    /** Puts a port in a free space, on the block next to it on that side. */
    static WorldSocket port(Bench b, BlockPos at, EnumFacing side) {
        b.fine(Laying.place(b.player, b.h.absolutePos(at), side, Pockets.SOCKET, Bench.stack("world_socket", 1), 0));
        return Builder.port(b.h.getLevel(), b.h.absolutePos(at));
    }
    private static WorldSocket port(Bench b, BlockPos at, EnumFacing side, PortMode mode, String name, String... samples) {
        WorldSocket s = port(b, at, side);
        s.mode(mode);
        s.rename(name);
        s.samples(java.util.Arrays.stream(samples).map(b::key).toList());
        return s;
    }
    /** The end of a cable that plugs into a port. */
    private static LayState.Point on(Bench b, BlockPos at, EnumFacing side) { return new LayState.Point(b.h.absolutePos(at), java.util.Optional.of(side), 0.5); }
    private static void lay(Bench b, CableType type, LayState.Point from, LayState.Point to) { b.fine(Laying.lay(b.player, type, -1, new LayState(Levels.dimension(b.h.getLevel()), List.of(from, to)))); }
    /** Clicks a port with what the player holds. */
    private static void click(Bench b, WorldSocket port) {
        b.check(port.use(b.player, b.player.getHeldItemMainhand(), new BlockHitResult(Positions.atCenterOf(port.target()), port.direction(), port.target(), false)), "the port took no notice of the click");
    }
    /** A furnace with coal between an input and an output, at a place on the pad. */
    private static void furnace(Bench b, BlockPos at, String in, String... samples) {
        BlockPos furnace = at.up();
        b.h.setBlock(furnace, Blocks.FURNACE);
        b.entity(furnace, TileEntityFurnace.class).setInventorySlotContents(1, Stacks.of(Items.COAL, 8));
        // On its sides, where a player can reach them, but working on its bottom and its top.
        port(b, furnace.east(), EnumFacing.WEST, PortMode.OUTPUT, "out").face(EnumFacing.DOWN);
        port(b, furnace.up(), EnumFacing.DOWN, PortMode.INPUT, in, samples).face(EnumFacing.UP);
    }

    /** Lays the pad, and takes the loader of {@link #served} if there is one. */
    static WorldLoader loader(Bench b, String disk) {
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) b.h.setBlock(PAD.add(x, -1, z), Pockets.PLATE.get());
        WorldLoader l = b.h.getLevel().getTileEntity(b.h.absolutePos(LOADER)) instanceof WorldLoader there ? there : (WorldLoader) b.machine("world_loader", LOADER, EnumFacing.WEST);
        b.energy(LOADER);
        l.setInventorySlotContents(0, Bench.stack(disk, 1));
        return l;
    }
    static Pocket stored(Bench b, WorldLoader l) {
        b.check(l.store(b.h.getLevel(), b.player.getUniqueID()), "the loader refused to store: " + l.said());
        Pocket p = Pockets.on(b.h.getLevel().getMinecraftServer(), l.getStackInSlot(0));
        b.check(p != null, "the disk holds nothing");
        return p;
    }

    /** A world is put back after a while in which nobody came near it, or at once: whoever stood in it comes back with it. */
    private static void worldKeepsCreatures(GameTestHelper h, int wait) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        port(b, PAD.add(1, 0, 1), EnumFacing.DOWN);
        h.spawn(Acts.ARMOR_STAND, PAD.add(2, 0, 2));
        h.runAfterDelay(START, () -> {
            stored(b, l);
            h.startSequence().thenIdle(wait)
                    .thenExecute(() -> b.check(l.load(h.getLevel(), b.player.getUniqueID()), "the loader refused to load: " + l.said()))
                    .thenWaitUntil(() -> b.check(l.said().equals("loaded"), "the world does not come back: " + l.said()))
                    .thenExecute(() -> b.same(Levels.getEntitiesOfClass(h.getLevel(), EntityArmorStand.class, h.getBounds()).size(), 1, "armour stands"))
                    .thenSucceed();
        });
    }

    private static void refusedWorldMoveKeepsContents(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos pos = h.absolutePos(PAD.add(2, 0, 2));
        EntityArmorStand stand = new EntityArmorStand(h.getLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) {
            @Override public @org.jspecify.annotations.Nullable Entity changeDimension(int to, ITeleporter by) {
                return Levels.dimension(to).equals(Pockets.LEVEL) ? null : super.changeDimension(to, by);
            }
        };
        stand.setNoGravity(true);
        h.getLevel().spawnEntity(stand);
        h.setBlock(PAD, Blocks.CHEST);
        b.entity(PAD, TileEntityChest.class).setInventorySlotContents(3, Stacks.of(Items.DIAMOND, 7));
        port(b, PAD.add(1, 1, 1), EnumFacing.DOWN);
        h.runAfterDelay(START, () -> {
            long before = l.energy().stored();
            b.check(!l.store(h.getLevel(), b.player.getUniqueID()), "a refused transfer reported success");
            b.same(b.entity(PAD, TileEntityChest.class).getStackInSlot(3).getCount(), 7, "diamonds after the refusal");
            b.check(Builder.port(h.getLevel(), h.absolutePos(PAD.add(1, 1, 1))) != null, "the port was lost");
            b.check(!Stacks.has(l.getStackInSlot(0), Pockets.WORLD.get()), "the disk was written");
            b.same(l.energy().stored(), before, "FE after the refusal");
            h.succeed();
        });
    }

    private static void worldKeepsEverything(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos chest = PAD.add(0, 1, 0), one = PAD, two = PAD.add(4, 0, 0), stone = PAD.add(2, 3, 3);
        h.setBlock(chest, Blocks.CHEST);
        b.entity(chest, TileEntityChest.class).setInventorySlotContents(3, Stacks.of(Items.DIAMOND, 7));
        h.setBlock(stone, Blocks.STONE);
        port(b, PAD.add(1, 2, 1), EnumFacing.DOWN);
        long first = b.computer(one).id(), second = b.computer(two).id();
        b.fine(b.cable(one, EnumFacing.EAST, two, EnumFacing.WEST));
        h.spawn(Acts.ARMOR_STAND, PAD.add(2, 0, 2));
        h.runAfterDelay(START, () -> {
            Pocket p = stored(b, l);
            // Asked for only now: the game unloads an empty dimension and makes another when it is wanted again.
            WorldServer pockets = Pockets.level(h.getLevel().getMinecraftServer());
            b.same(p.width(), WIDE, "width");
            b.same(p.depth(), DEEP, "depth");
            for (int x = 0; x < WIDE; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < DEEP; z++) b.check(States.isAir(h.getBlockState(PAD.add(x, y, z))), "something was left on the pad");
            b.check(States.is(pockets.getBlockState(p.low().add(2, 3, 3)), Blocks.STONE), "the stone is not in the world");
            b.check(pockets.getTileEntity(p.low().up()) instanceof TileEntityChest c && c.getStackInSlot(3).getCount() == 7, "the chest lost its diamonds");
            b.same(Levels.getEntitiesOfClass(h.getLevel(), EntityItem.class, h.getBounds()).size(), 0, "items dropped");
            b.check(States.is(pockets.getBlockState(p.low().add(-1, 0, 0)), Pockets.EDGE.get()), "the world has no edge");
            h.runAfterDelay(5, () -> {
                b.check(pockets.getTileEntity(p.low()) instanceof TowerCase t && t.computer().id() == first, "the computer has another id");
                b.check(b.networks().graph().networkOf(first).contains(second), "the computers are no longer joined inside");
                b.check(l.load(h.getLevel(), b.player.getUniqueID()), "the loader refused to load");
                b.check(Pockets.on(h.getLevel().getMinecraftServer(), l.getStackInSlot(0)) == null && !Stacks.has(l.getStackInSlot(0), Pockets.WORLD.get()), "the disk still holds the world");
                b.check(States.is(h.getBlockState(stone), Blocks.STONE), "the stone did not come back");
                b.same(b.entity(chest, TileEntityChest.class).getStackInSlot(3).getCount(), 7, "diamonds");
                b.same(Levels.getEntitiesOfClass(h.getLevel(), EntityArmorStand.class, h.getBounds()).size(), 1, "armour stands");
                b.check(States.isAir(pockets.getBlockState(p.low().add(-1, 0, 0))), "the edge of the empty world is still there");
                h.runAfterDelay(5, () -> {
                    b.same(b.entity(one, TowerCase.class).computer().id(), first, "id of the computer");
                    b.check(b.networks().graph().networkOf(first).contains(second), "the computers are no longer joined");
                    h.succeed();
                });
            });
        });
    }

    private static void worldRunsInComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        Computer host = host(b);
        WorldLoader l = loader(b, "world_disk");
        BlockPos socket = PAD, tower = PAD.add(4, 0, 0);
        port(b, socket, EnumFacing.WEST);
        Computer inner = b.computer(tower);
        b.drain(inner);
        long id = inner.id();
        lay(b, CableType.CAT5E, on(b, socket, EnumFacing.WEST), b.point(tower, EnumFacing.WEST));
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
                b.entity(CORE.up(2), EnergyStore.class).energy().extract(Long.MAX_VALUE / 4, true);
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
        port(b, PAD, EnumFacing.DOWN);
        h.runAfterDelay(START, () -> {
            b.player.setGameType(GameType.SURVIVAL);
            Acts.move(b.player, Acts.floor(h.absolutePos(PAD.add(2, 0, 2))));
            stored(b, l);
            b.check(Levels.dimension(b.player.world).equals(Pockets.LEVEL), "the player was left behind");
            // Nobody can be hurt while they change dimension, and this player has no game to say that it has finished.
            b.player.clearInvulnerableDimensionChange();
            b.check(!Pockets.mayTravel(b.player, Levels.OVERWORLD), "the player may walk out of the world");
            h.runAfterDelay(Pockets.STOP_SECONDS.get() * 20 + 40, () -> {
                b.check(b.player.isEntityAlive(), "the player died while the disk lay in the loader");
                l.setInventorySlotContents(0, ItemStack.EMPTY);
                h.runAfterDelay(Pockets.STOP_SECONDS.get() * 20 - 60, () -> {
                    b.check(b.player.isEntityAlive(), "the player died too soon");
                    h.runAfterDelay(100, () -> {
                        b.check(!b.player.isEntityAlive(), "the player lives in a world that does not run");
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
        b.check(!l.store(b.h.getLevel(), b.player.getUniqueID()), "it stored in spite of " + why);
        b.check(l.said().equals(why), "it says " + l.said() + " and not " + why);
    }
    private static void faults(Bench b, WorldLoader l) {
        GameTestHelper h = b.h;
        WorldServer level = h.getLevel();
        var who = b.player.getUniqueID();
        h.setBlock(PAD, Blocks.AIR);
        b.check(!l.store(level, who), "it stored an empty pad");
        port(b, PAD.add(2, 0, 2), EnumFacing.DOWN);
        h.setBlock(PAD, Blocks.BEDROCK);
        b.check(!l.store(level, who), "it stored bedrock");
        h.setBlock(PAD, Blocks.STONE);
        h.setBlock(PAD.add(1, -1, 1), Blocks.STONE);
        b.check(!l.store(level, who), "it took a pad with a hole");
        h.setBlock(PAD.add(1, -1, 1), Pockets.PLATE.get());
        l.energy().extract(Long.MAX_VALUE / 4, true);
        b.check(!l.store(level, who), "it worked without energy");
        b.energy(LOADER);
        stored(b, l);
        h.setBlock(PAD.add(3, 0, 3), Blocks.DIRT);
        b.check(!l.load(level, who), "it loaded a world into a block");
        h.setBlock(PAD.add(3, 0, 3), Blocks.AIR);
        // A copy of the disk must not give a second copy of the world.
        ItemStack copy = l.getStackInSlot(0).copy();
        b.check(l.load(level, who), "it refused to load");
        h.setBlock(PAD, Blocks.AIR);
        h.setBlock(PAD.add(2, 0, 2), Blocks.AIR);
        l.setInventorySlotContents(0, copy);
        b.check(!l.load(level, who), "it loaded one world twice");
        h.succeed();
    }

    private static void loaderNeedsComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = loader(b, "world_disk");
        port(b, PAD, EnumFacing.DOWN);
        h.runAfterDelay(5, () -> {
            refused(b, l, "no_computer");
            b.check(!l.send(b.player), "it sent a disk to nobody");
            l.setInventorySlotContents(0, Bench.stack("ore_disk", 1));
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
        furnace(b, PAD.add(1, 0, 1), "ore", "minecraft:raw_iron");
        supplied(b);
        ResKey raw = b.key("minecraft:raw_iron"), ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(START, () -> {
            Network n = host(b).network();
            b.same(n.insert(null, 0, raw, 3, true), 3, "raw iron stored");
            Pocket p = stored(b, l);
            h.runAfterDelay(20, () -> {
                b.same(n(b).count(raw), 3, "raw iron while the world does not run");
                b.check(l.send(b.player), "the loader kept the disk: " + l.said());
                b.check(l.getStackInSlot(0).isEmpty(), "the disk is in two places");
                // Three smelts take 600 ticks.
                h.runAfterDelay(720, () -> {
                    b.same(n(b).count(raw), 0, "raw iron left in storage");
                    b.same(n(b).count(ingot), 3, "ingots");
                    b.same(Pockets.ports(p).size(), 2, "ports the world shows");
                    b.check(l.fetch(b.player, 0), "the loader did not get the disk back");
                    b.check(c.worlds().disk(0).isEmpty(), "the computer still has the disk");
                    b.check(l.load(h.getLevel(), b.player.getUniqueID()), "the loader refused to load: " + l.said());
                    WorldSocket back = Builder.port(h.getLevel(), h.absolutePos(PAD.add(1, 2, 1)));
                    b.check(back != null && back.direction() == EnumFacing.DOWN, "the port did not come back");
                    b.check(back.face() == EnumFacing.UP, "the port forgot its side");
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
        furnace(b, PAD.add(1, 0, 1), "smelter");
        supplied(b);
        ResKey raw = b.key("minecraft:raw_iron"), ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(START, () -> {
            n(b).insert(null, 0, raw, 8, true);
            b.check(RecipeFiles.save(n(b), Levels.registryAccess(h.getLevel()), CardsTests.stick(b, "minecraft:iron_ingot", 1, false, "smelter", List.of(), "minecraft:raw_iron", 1)), "the recipe was not saved");
            stored(b, l);
            b.check(l.send(b.player), "the loader kept the disk: " + l.said());
            h.runAfterDelay(40, () -> {
                b.same(n(b).count(raw), 8, "raw iron before anyone asked");
                CardsTests.start(b, n(b), ingot, 2);
                h.runAfterDelay(500, () -> {
                    b.same(n(b).count(ingot), 2, "ingots made to order");
                    b.same(n(b).count(raw), 6, "raw iron after the order");
                    b.check(host(b).tasks().hosts().contains("smelter"), "jobs do not know the port");
                    host(b).tasks().write(0, "when computer starts do\nmove 2 iron_ore from store to smelter");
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
        BlockPos chest = PAD.add(1, 0, 1);
        Pocket[] worlds = new Pocket[2];
        h.runAfterDelay(START, () -> {
            for (int i = 0; i < 2; i++) {
                h.setBlock(chest, Blocks.BARREL);
                port(b, chest.up(), EnumFacing.DOWN, PortMode.INPUT, "in", "minecraft:cobblestone");
                worlds[i] = stored(b, l);
                b.check(l.send(b.player), "the loader kept disk " + i + ": " + l.said());
                l.setInventorySlotContents(0, Bench.stack("world_disk", 1));
            }
            c.worlds().priority(1, 5);
            b.same(c.worlds().priority(1), 5, "priority of the second world");
            h.runAfterDelay(40, () -> {
                b.same(n(b).insert(null, 0, stone, 200, true), 200, "cobblestone stored");
                h.runAfterDelay(200, () -> {
                    WorldServer pockets = Pockets.level(h.getLevel().getMinecraftServer());
                    int[] got = new int[2];
                    for (int i = 0; i < 2; i++) {
                        IInventory in = (IInventory) pockets.getTileEntity(worlds[i].low().add(1, 0, 1));
                        for (int s = 0; s < in.getSizeInventory(); s++) got[i] += in.getStackInSlot(s).getCount();
                    }
                    b.check(got[1] > 2 * got[0], "the urgent world got " + got[1] + " and the other " + got[0]);
                    // A disk keeps its number when it moves.
                    b.check(l.getStackInSlot(0).getCount() == 1, "no blank disk");
                    l.setInventorySlotContents(0, ItemStack.EMPTY);
                    b.check(l.fetch(b.player, 1), "the loader did not get the disk");
                    b.same(Stacks.getOrDefault(l.getStackInSlot(0), Pockets.PRIORITY.get(), 0), 5, "priority on the disk");
                    h.succeed();
                });
            });
        });
    }

    /** On the pad a port works through an ordinary cable. */
    private static void portWorksOnItsPad(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(6, 2, 4), chest = at.up(), out = at.east(3), barrel = out.up();
        Computer host = b.computer(HOST, "ssd");
        h.setBlock(chest, Blocks.CHEST);
        port(b, at, EnumFacing.UP, PortMode.INPUT, "in", "minecraft:cobblestone");
        h.setBlock(barrel, Blocks.CHEST);
        b.entity(barrel, TileEntityChest.class).setInventorySlotContents(0, Stacks.of(Items.DIAMOND, 5));
        b.entity(barrel, TileEntityChest.class).setInventorySlotContents(1, Stacks.of(Items.DIRT, 5));
        port(b, out, EnumFacing.UP, PortMode.OUTPUT, "out", "minecraft:diamond");
        lay(b, CableType.CAT5E, b.point(HOST, EnumFacing.EAST), on(b, at, EnumFacing.UP));
        lay(b, CableType.CAT5E, on(b, at, EnumFacing.UP), on(b, out, EnumFacing.UP));
        h.runAfterDelay(20, () -> {
            host.network().insert(null, 0, b.key("minecraft:cobblestone"), 10, true);
            h.runAfterDelay(60, () -> {
                b.same(Containers.countItem(b.entity(chest, TileEntityChest.class), Items.COBBLESTONE), 10, "cobblestone in the chest");
                b.same(host.network().count(b.key("minecraft:diamond")), 5, "diamonds stored");
                b.same(Containers.countItem(b.entity(barrel, TileEntityChest.class), Items.DIRT), 5, "dirt left alone");
                h.succeed();
            });
        });
    }

    /** Only with a card, only to the block it lies on, and no more than there is. */
    private static void portGivesEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos bank = new BlockPos(4, 2, 4), at = new BlockPos(8, 2, 4);
        EnergyStore store = (EnergyStore) b.machine("battery_bank", bank, EnumFacing.NORTH);
        store.energy().insert(100_000, true);
        WorldLoader one = (WorldLoader) b.machine("world_loader", at.east(), EnumFacing.NORTH), two = (WorldLoader) b.machine("world_loader", at.up(), EnumFacing.NORTH);
        WorldSocket port = port(b, at, EnumFacing.EAST);
        lay(b, CableType.HEAVY, b.point(bank, EnumFacing.EAST), on(b, at, EnumFacing.EAST));
        h.runAfterDelay(30, () -> {
            b.same(store.energy().stored(), 100_000, "energy in the bank without a card");
            b.player.setGameType(GameType.SURVIVAL);
            ItemStack cards = Bench.stack("power_card", 2);
            b.player.setHeldItem(EnumHand.MAIN_HAND, cards);
            for (int i = 0; i < 2; i++) click(b, port);
            b.same(b.player.getHeldItemMainhand().getCount(), 1, "cards left in the hand");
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
        BlockPos at = PAD.add(1, 0, 1);
        b.machine("world_loader", at.up(), EnumFacing.NORTH);
        b.player.setHeldItem(EnumHand.MAIN_HAND, Bench.stack("power_card", 1));
        click(b, port(b, at, EnumFacing.UP));
        h.runAfterDelay(START, () -> {
            // The capacitor is for the computer alone, so what the worlds use comes over its heavy cable.
            BlockPos bank = new BlockPos(5, 2, 3);
            ((EnergyStore) b.machine("battery_bank", bank, EnumFacing.SOUTH)).energy().insert(1_000_000, true);
            b.fine(b.cable(CableType.HEAVY, -1, bank, EnumFacing.EAST, FAR, EnumFacing.NORTH));
            Pocket p = stored(b, l);
            b.check(l.send(b.player), "the loader kept the disk: " + l.said());
            h.runAfterDelay(100, () -> {
                WorldLoader inside = (WorldLoader) Pockets.level(h.getLevel().getMinecraftServer()).getTileEntity(p.low().add(1, 1, 1));
                b.check(inside.energy().stored() > 20_000, "the machine in the world got " + inside.energy().stored());
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ pads
    static int count(GameTestHelper h, java.util.function.Predicate<IBlockState> is) {
        int n = 0;
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) if (is.test(h.getBlockState(PAD.add(x, 0, z)))) n++;
        return n;
    }
    private static boolean ore(IBlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("ore"); }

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
                b.check(States.isAir(h.getBlockState(PAD)), "it did not wait before the next filling");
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
        Players.useItemOn(b.player.interactionManager, b.player, b.h.getLevel(), b.player.getHeldItemMainhand(), EnumHand.MAIN_HAND, new BlockHitResult(Positions.relative(Positions.atCenterOf(at), EnumFacing.UP, .5), EnumFacing.UP, at, false));
    }
    static ResourceLocation vanilla(String path) { return Ids.vanilla(path); }

    private static void oreDiskIsSetOnOre(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack disk = Bench.stack("ore_disk", 1);
        Stacks.set(disk, Pockets.PAD_QUBITS.get(), 64);
        b.player.setHeldItem(EnumHand.MAIN_HAND, disk);
        BlockPos at = new BlockPos(5, 2, 5);
        for (Block ore : List.of(Blocks.REDSTONE_ORE, Blocks.IRON_ORE)) {
            h.setBlock(at, ore);
            useOn(b, at);
            b.told("ore_disk.set");
            b.check(BuiltInRegistries.BLOCK.getKey(ore).equals(Stacks.get(disk, Pockets.ORE.get())), "the disk is set to " + Stacks.get(disk, Pockets.ORE.get()));
        }
        b.same(Stacks.get(disk, Pockets.PAD_QUBITS.get()), 64, "qubits after the change of ore");
        h.setBlock(at, Blocks.STONE);
        useOn(b, at);
        b.told("ore_disk.refused");
        b.check(vanilla("iron_ore").equals(Stacks.get(disk, Pockets.ORE.get())), "stone changed the disk");
        b.player.rotationPitch = (-90);
        Acts.use(disk, h.getLevel(), b.player, EnumHand.MAIN_HAND);
        b.check(Stacks.has(disk, Pockets.ORE.get()), "it was cleared without sneaking");
        b.player.setSneaking(true);
        Acts.use(disk, h.getLevel(), b.player, EnumHand.MAIN_HAND);
        b.told("ore_disk.cleared");
        b.check(!Stacks.has(disk, Pockets.ORE.get()), "the disk is still set");
        h.succeed();
    }

    private static ItemStack tuned(ResourceLocation ore, int qubits) {
        ItemStack disk = Bench.stack("ore_disk", 1);
        Stacks.set(disk, Pockets.ORE.get(), ore);
        Stacks.set(disk, Pockets.PAD_QUBITS.get(), qubits);
        return disk;
    }

    private static void tunedPadHoldsQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        WorldLoader l = loader(b, "ore_disk");
        l.setInventorySlotContents(0, tuned(vanilla("iron_ore"), 128));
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
        l.setInventorySlotContents(0, ItemStack.EMPTY);
        long before = l.energy().stored();
        h.onEachTick(() -> LendingTests.lend(c, "other", 200));
        h.runAfterDelay(START, () -> l.setInventorySlotContents(0, tuned(vanilla("iron_ore"), 128)));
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
        l.setInventorySlotContents(0, tuned(Ids.of("gone", "ore"), 128));
        h.runAfterDelay(START + 60, () -> {
            b.same(count(h, PocketTests::ore), WIDE * DEEP, "ores on the pad");
            b.same(c.qubits(), 256, "free qubits");
            h.succeed();
        });
    }

    private static void strangerCannotTune(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        WorldLoader l = loader(b, "ore_disk");
        l.setInventorySlotContents(0, tuned(vanilla("iron_ore"), 32));
        h.runAfterDelay(20, () -> {
            for (Bench who : List.of(stranger, b)) {
                Acts.move(who.player, Positions.atCenterOf(h.absolutePos(LOADER.up())));
                who.player.openContainer = l.createMenu(1, who.player.inventory, who.player);
                Bench.press(who.player, LoaderMenu.QUBITS, buf -> buf.writeVarInt(1_000));
                who.player.openContainer = who.player.inventoryContainer;
                b.same(Stacks.get(l.getStackInSlot(0), Pockets.PAD_QUBITS.get()), who == b ? 128 : 32, "qubits the disk is set to");
            }
            h.succeed();
        });
    }

    private static void fluidDiskNeedsRim(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        WorldLoader l = loader(b, "fluid_disk");
        ItemStack disk = Bench.stack("fluid_disk", 1);
        Stacks.set(disk, Pockets.FLUID.get(), Ids.vanilla("water"));
        l.setInventorySlotContents(0, disk);
        h.runAfterDelay(START + 40, () -> {
            b.same(count(h, s -> !States.getFluidState(s).isEmpty()), 0, "water on a pad with no rim");
            for (int x = -1; x <= WIDE; x++) for (int z = -1; z <= DEEP; z++) if (x < 0 || z < 0 || x == WIDE || z == DEEP) h.setBlock(PAD.add(x, 0, z), Blocks.GLASS);
            h.runAfterDelay(40, () -> {
                b.same(count(h, s -> States.getFluidState(s).isSource()), WIDE * DEEP, "springs on the pad");
                h.succeed();
            });
        });
    }
}
