package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.forge.FluidStacks;
import dev.siliconics.forge.ForgePlatform;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import dev.siliconics.tank.TankEntity;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import java.util.List;
import java.util.Locale;
import mekanism.api.energy.IStrictEnergyStorage;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasItem;
import mekanism.api.transmitters.TransmissionType;
import mekanism.common.MekanismBlocks;
import mekanism.common.block.states.BlockStateMachine.MachineType;
import mekanism.common.block.states.BlockStateTransmitter.TransmitterType;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.tile.TileEntityChemicalOxidizer;
import mekanism.common.tile.TileEntityGasTank;
import mekanism.common.tile.TileEntityPurificationChamber;
import mekanism.common.tile.prefab.TileEntityBasicBlock;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import mekanism.common.tile.transmitter.TileEntitySidedPipe;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

/** Gases of Mekanism in tanks, on cards, in recipes and in the terminal. Registered only with Mekanism present. */
final class MekanismTests {
    private static final BlockPos PC = new BlockPos(5, 1, 4), A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), T = new BlockPos(12, 1, 10), T2 = new BlockPos(12, 1, 17);
    private static final ResKey OXYGEN = ResKey.gas("mekanism:oxygen"), HYDROGEN = ResKey.gas("mekanism:hydrogen"), DIOXIDE = ResKey.gas("mekanism:sulfurdioxide");

    private MekanismTests() {}

    static void register() {
        SharedGameTests.add("chemicalTanksJoinAndSave", 60, MekanismTests::chemicalTanksJoinAndSave);
        SharedGameTests.add("chemicalTubeFillsTank", 200, MekanismTests::tubeFillsTank);
        SharedGameTests.add("chemicalTubeEmptiesTank", 200, MekanismTests::tubeEmptiesTank);
        SharedGameTests.add("chemicalFluidCardMovesChemicals", 300, MekanismTests::fluidCardMovesChemicals);
        SharedGameTests.add("chemicalFluidCardStoresChemicals", 200, MekanismTests::fluidCardStoresChemicals);
        SharedGameTests.add("chemicalFluidCardKeepsChemicalLevel", 200, MekanismTests::fluidCardKeepsChemicalLevel);
        SharedGameTests.add("chemicalAccessCardServesTubes", 200, MekanismTests::accessCardServesTubes);
        SharedGameTests.add("chemicalWithoutTankStays", 200, MekanismTests::chemicalWithoutTankStays);
        SharedGameTests.add("chemicalTankRingLosesNothing", 200, MekanismTests::tankRingLosesNothing);
        SharedGameTests.add("chemicalTankStoredTwice", 200, MekanismTests::tankStoredTwiceIsLikeAFluid);
        SharedGameTests.add("chemicalChamberMakesOrderedClumps", 1_500, MekanismTests::chamberMakesOrderedClumps);
        SharedGameTests.add("chemicalMachineTakesAllOrNothing", 200, MekanismTests::machineTakesAllOrNothing);
        SharedGameTests.add("chemicalOrderedChemicalWaitsForTank", 900, MekanismTests::orderedChemicalWaitsForTank);
        SharedGameTests.add("chemicalPatternTerminalWritesChemicals", 80, MekanismTests::patternTerminalWritesChemicals);
        SharedGameTests.add("chemicalFiltersNameChemicals", 20, MekanismTests::filtersNameChemicals);
    }

    // ------------------------------------------------------------------ building
    private static Gas gas(ResKey key) { return GasRegistry.getRegisteredGasses().stream().filter(g -> key.id().equals("mekanism:" + g.getName().toLowerCase(Locale.ROOT))).findFirst().orElseThrow(); }
    private static GasStack stack(ResKey key, int amount) { return new GasStack(gas(key), amount); }
    private static TileEntity put(GameTestHelper h, IBlockState block, BlockPos at) {
        h.setBlock(at, block);
        if (h.getBlockEntity(at) instanceof TileEntityBasicBlock tile) tile.setFacing(EnumFacing.NORTH);
        return h.getBlockEntity(at);
    }
    private static TileEntity put(GameTestHelper h, MachineType kind, BlockPos at) { return put(h, kind.typeBlock.getBlock().getStateFromMeta(kind.meta), at); }
    private static TileEntityPressurizedTube tube(GameTestHelper h, BlockPos at) { return (TileEntityPressurizedTube) put(h, MekanismBlocks.Transmitter.getStateFromMeta(TransmitterType.PRESSURIZED_TUBE.ordinal()), at); }

    /** How all sides of a tank work. */
    private enum Use { IN, OUT }
    private static void sides(TileEntityGasTank tank, Use use) {
        byte way = (byte) (use == Use.IN ? 1 : 2);
        tank.configComponent.setConfig(TransmissionType.GAS, way, way, way, way, way, way);
    }
    /** A tank of Mekanism with this in it. */
    private static TileEntityGasTank theirs(GameTestHelper h, BlockPos at, Use use, boolean eject, ResKey key, int amount) {
        TileEntityGasTank tank = (TileEntityGasTank) put(h, MekanismBlocks.GasTank.getDefaultState(), at);
        sides(tank, use);
        tank.configComponent.setEjecting(TransmissionType.GAS, eject);
        if (amount > 0) tank.gasTank.setGas(stack(key, amount));
        return tank;
    }
    private static TankEntity ours(Bench b, BlockPos at) { return (TankEntity) b.machine("fluid_tank", at, EnumFacing.NORTH); }
    private static ItemStack drop(Bench b, BlockPos at, TankEntity tank) { return States.getDrops(b.h.getBlockState(at), b.h.getLevel(), b.h.absolutePos(at), tank, b.player, ItemStack.EMPTY).getFirst(); }
    /** A computer with a drive, and a switch at A that leads to it and to a tank of ours. */
    private record Net(Bench b, Computer pc, TankEntity tank) {
        Network network() { return b.network(pc); }
        long count(ResKey key) { return network().count(key); }
        PortPlate plate(BlockPos block) {
            b.fine(b.cable(A, EnumFacing.SOUTH, block, EnumFacing.NORTH));
            return CardsTests.plate(b, block, EnumFacing.NORTH);
        }
        /** A plate put by hand on a block that would otherwise take the cable itself. */
        PortPlate byHand(BlockPos block) {
            BlockPos at = block.north();
            b.fine(Laying.place(b.player, b.h.absolutePos(at), EnumFacing.SOUTH, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
            return plate(block);
        }
    }
    private static Net net(Bench b) {
        Computer pc = b.computer(PC, "ssd");
        b.machine("switch_8", A, EnumFacing.NORTH);
        TankEntity tank = ours(b, T);
        b.fine(b.cable(PC, EnumFacing.SOUTH, A, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, T, EnumFacing.WEST));
        BlockPos supply = A.west(3);
        b.machine("tower_case", supply, EnumFacing.NORTH);
        b.fine(b.cable(CableType.POWER, -1, supply, EnumFacing.UP, A, EnumFacing.UP));
        b.h.onEachTick(() -> { b.energy(PC); b.energy(supply); });
        return new Net(b, pc, tank);
    }
    private static ItemStack card(CardSettings settings) { return CardsTests.card("fluid_card", settings, "stack_module", "stack_module"); }

    // ------------------------------------------------------------------ tanks
    private static void chemicalTanksJoinAndSave(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity one = ours(b, A), two = ours(b, A.up()), other = ours(b, A.east(2));
        b.same(one.insert(OXYGEN, 100_000, true), 100_000, "oxygen taken");
        b.same(two.joined(), 2, "tanks joined");
        b.same(one.insert(HYDROGEN, 1, true), 0, "hydrogen that went in with it");
        ResKey liquid = FluidStacks.key(Keys.in(Levels.registryAccess(h.getLevel())), new FluidStack(FluidRegistry.getFluid("liquidoxygen"), 1));
        b.check(liquid != null, "Mekanism has no fluid oxygen");
        b.same(one.insert(liquid, 1, true), 0, "liquid oxygen that went in with the gas");
        other.insert(liquid, 5_000, true);
        ours(b, A.east());
        b.check(OXYGEN.equals(one.fluid()) && liquid.equals(other.fluid()), "gas and liquid mixed");
        b.same(one.stored() + other.stored(), 105_000, "what both hold");
        b.same(States.getAnalogOutputSignal(h.getBlockState(A), h.getLevel(), h.absolutePos(A)), 1 + 14 * one.stored() / one.capacity(), "signal");

        TankEntity loaded = ours(b, A.south(5));
        NBTTagCompound saved = Tiles.saveWithFullMetadata(one, Levels.registryAccess(h.getLevel()));
        Tiles.loadWithComponents(loaded, saved, Levels.registryAccess(h.getLevel()));
        b.check(OXYGEN.equals(loaded.fluid()), "loaded " + loaded.fluid());
        long had = loaded.stored();
        b.check(had > 0, "nothing was loaded");
        ItemStack item = drop(b, A.south(5), loaded);
        TankEntity placed = ours(b, A.south(8));
        placed.applyComponentsFromItemStack(item);
        b.same(placed.stored(), had, "oxygen once placed again");
        // A pipe for fluids sees none of it, and takes none away.
        var pipe = placed.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.UP);
        b.check(pipe.getTankProperties()[0].getContents() == null && pipe.drain(1_000, true) == null, "a pipe took a gas for a fluid");
        b.same(placed.stored(), had, "oxygen after that");
        h.succeed();
    }

    private static void tubeFillsTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TileEntityGasTank from = theirs(h, A, Use.OUT, true, OXYGEN, 10_000);
        tube(h, A.east());
        TankEntity to = ours(b, A.east(2));
        h.succeedWhen(() -> {
            b.same(to.stored(), 10_000, "oxygen that came through the tube");
            b.check(OXYGEN.equals(to.fluid()), "the tank holds " + to.fluid());
            b.check(from.gasTank.getStored() == 0, "their tank still holds some");
        });
    }

    private static void tubeEmptiesTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity from = ours(b, A);
        from.insert(OXYGEN, 10_000, true);
        tube(h, A.east()).connectionTypes[EnumFacing.WEST.ordinal()] = TileEntitySidedPipe.ConnectionType.PULL;
        TileEntityGasTank to = theirs(h, A.east(2), Use.IN, false, OXYGEN, 0);
        h.succeedWhen(() -> {
            b.same(to.gasTank.getStored(), 10_000, "oxygen that came through the tube");
            b.same(from.stored(), 0, "oxygen left");
        });
    }

    // ------------------------------------------------------------------ cards
    private static void fluidCardMovesChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        TileEntityGasTank from = theirs(h, B, Use.OUT, false, OXYGEN, 20_000), to = theirs(h, T2, Use.IN, false, OXYGEN, 0);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.IMPORT)));
        PortPlate out = n.plate(T2);
        h.runAfterDelay(100, () -> {
            b.check(from.gasTank.getStored() == 0, "their tank still holds " + from.gasTank.getStored());
            b.same(n.count(OXYGEN), 20_000, "oxygen the network counts");
            b.same(n.tank.stored(), 20_000, "oxygen in our tank");
            CardsTests.fit(b, out, card(CardsTests.mode(Mode.EXPORT).withFilter(List.of(OXYGEN))));
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 100, "too soon");
            b.same(to.gasTank.getStored(), 20_000, "oxygen given out");
            b.same(n.tank.stored(), 0, "oxygen left");
        });
    }

    private static void fluidCardStoresChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        TileEntityGasTank theirs = theirs(h, B, Use.IN, false, OXYGEN, 8_000);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.STORE).withPriority(5)));
        h.runAfterDelay(60, () -> {
            b.same(n.count(OXYGEN), 8_000, "oxygen of their tank in storage");
            b.same(n.network().insert(null, 0, OXYGEN, 1_000, true), 1_000, "oxygen stored");
            b.same(theirs.gasTank.getStored(), 9_000, "oxygen in their tank");
            // A side of their tank either takes or gives.
            sides(theirs, Use.OUT);
            b.same(n.network().extract(null, 0, OXYGEN, 9_000, true), 9_000, "oxygen taken out");
            b.check(theirs.gasTank.getStored() == 0, "their tank is not empty");
            h.succeed();
        });
    }

    private static void fluidCardKeepsChemicalLevel(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        n.tank.insert(OXYGEN, 30_000, true);
        TileEntityGasTank theirs = theirs(h, B, Use.IN, false, OXYGEN, 0);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.STOCK).withAmount(6_000).withFilter(List.of(OXYGEN))));
        h.runAfterDelay(80, () -> {
            b.same(theirs.gasTank.getStored(), 6_000, "oxygen kept there");
            sides(theirs, Use.OUT);
            theirs.gasTank.setGas(stack(OXYGEN, 9_000));
        });
        h.runAfterDelay(160, () -> {
            b.same(theirs.gasTank.getStored(), 6_000, "oxygen after there was too much");
            b.same(n.tank.stored(), 27_000, "oxygen left in our tank");
            h.succeed();
        });
    }

    private static void accessCardServesTubes(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        n.tank.insert(OXYGEN, 10_000, true);
        PortPlate plate = n.plate(B);
        CardsTests.fit(b, plate, card(CardsTests.mode(Mode.ACCESS)));
        h.runAfterDelay(20, () -> {
            var fluids = Keys.in(Levels.registryAccess(h.getLevel()));
            ResKey water = fluids.of(Fluids.WATER, DataComponentPatch.EMPTY);
            b.same(n.network().insert(null, 0, water, 3_000, true), 3_000, "water stored");
            var tube = plate.cable.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, plate.direction());
            b.check(tube != null, "the plate offers nothing to tubes");
            b.same(tube.getTankInfo().length, 2, "one tank with oxygen and an empty one");
            b.same(tube.getTankInfo()[0].getStored(), 10_000, "oxygen on offer");
            b.same(tube.drawGas(plate.direction(), 500, false).amount, 500, "oxygen that could be taken");
            b.same(n.count(OXYGEN), 10_000, "oxygen after only asking");
            b.same(tube.drawGas(plate.direction(), 500, true).amount, 500, "oxygen taken");
            b.same(n.count(OXYGEN), 9_500, "oxygen left");
            b.same(tube.receiveGas(plate.direction(), stack(OXYGEN, 200), true), 200, "oxygen put back");
            b.same(n.count(OXYGEN), 9_700, "oxygen at the end");
            // A pipe of fluids at the same plate finds the water and nothing else.
            var pipe = plate.cable.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, plate.direction());
            b.same(pipe.drain(100, true).amount, 100, "water a pipe took");
            b.same(n.count(OXYGEN), 9_700, "oxygen after a pipe drew");
            h.succeed();
        });
    }

    /** With only drives on the network the chemical stays where it is. */
    private static void chemicalWithoutTankStays(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer pc = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        TileEntityGasTank from = theirs(h, B, Use.OUT, false, OXYGEN, 5_000);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        CardsTests.fit(b, CardsTests.plate(b, B, EnumFacing.NORTH), card(CardsTests.mode(Mode.IMPORT)));
        h.runAfterDelay(80, () -> {
            b.same(from.gasTank.getStored(), 5_000, "oxygen that stayed");
            b.same(b.network(pc).count(OXYGEN), 0, "oxygen on the drive");
            h.succeed();
        });
    }

    /** Our own tank is network storage and has cards on it that take from it and give to it. */
    private static void tankRingLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        TankEntity other = ours(b, B), third = ours(b, T2);
        n.tank.insert(OXYGEN, 10_000, true);
        other.insert(OXYGEN, 7_000, true);
        CardsTests.fit(b, n.byHand(B), card(CardsTests.mode(Mode.IMPORT)));
        CardsTests.fit(b, n.byHand(T2), card(CardsTests.mode(Mode.EXPORT).withFilter(List.of(OXYGEN))));
        // The tank that is storage already, emptied into storage by a card.
        CardsTests.fit(b, n.byHand(T), card(CardsTests.mode(Mode.IMPORT)));
        h.onEachTick(() -> b.same(n.tank.stored() + other.stored() + third.stored(), 17_000, "oxygen in all tanks"));
        h.runAfterDelay(180, () -> {
            b.same(third.stored(), 17_000, "oxygen that went round");
            h.succeed();
        });
    }

    /** A tank that is storage by its cable and once more by a card. A chemical does there what a fluid does. */
    private static void tankStoredTwiceIsLikeAFluid(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        CardsTests.fit(b, n.byHand(T), card(CardsTests.mode(Mode.STORE)));
        ResKey water = ResKey.fluid("minecraft:water");
        long[] seen = new long[2];
        n.tank.insert(water, 10_000, true);
        h.runAfterDelay(60, () -> {
            seen[0] = n.count(water);
            n.tank.extract(water, 10_000, true);
            n.tank.insert(OXYGEN, 10_000, true);
        });
        h.runAfterDelay(160, () -> {
            seen[1] = n.count(OXYGEN);
            b.same(seen[1], seen[0], "oxygen counted, against water");
            long got = n.network().extract(null, 0, OXYGEN, 40_000, true);
            b.same(got, 10_000, "oxygen that came out");
            b.same(n.tank.stored(), 0, "oxygen left");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ recipes
    private static ItemStack stick(Recipe recipe) { return RecipeStick.write(recipe); }
    private static Recipe clumps(Bench b) {
        return new Recipe("clumps", new ResAmount(b.key("mekanism:clump:0"), 3), List.of(new Ingredient(List.of(b.key("minecraft:iron_ore")), 1), new Ingredient(List.of(OXYGEN), 100)), List.of(), "Chamber", false);
    }
    private static PortPlate machine(Net n, Recipe recipe) {
        PortPlate plate = n.plate(B);
        ItemStack card = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT));
        CardItem.setSticks(card, List.of(stick(recipe)));
        CardsTests.fit(n.b, plate, card);
        return plate;
    }
    private static void full(IStrictEnergyStorage machine) { machine.setEnergy(machine.getMaxEnergy()); }
    /** In at the top and out at the bottom, as a card expects. */
    private static TileEntityPurificationChamber chamber(GameTestHelper h) {
        var chamber = (TileEntityPurificationChamber) put(h, MachineType.PURIFICATION_CHAMBER, B);
        chamber.configComponent.setConfig(TransmissionType.ITEM, (byte) 2, (byte) 1, (byte) 0, (byte) 0, (byte) 0, (byte) 0);
        return chamber;
    }

    /** It uses about 200 oxygen for each ore and not always the same, so the test keeps half of that in it. */
    private static void chamberMakesOrderedClumps(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        var chamber = chamber(h);
        h.onEachTick(() -> {
            full(chamber);
            if (chamber.gasTank.getStored() < 100) chamber.gasTank.setGas(stack(OXYGEN, 100));
        });
        n.tank.insert(OXYGEN, 1_000, true);
        machine(n, clumps(b));
        h.runAfterDelay(10, () -> {
            n.network().insert(null, 0, b.key("minecraft:iron_ore"), 3, true);
            CardsTests.start(b, n.network(), b.key("mekanism:clump:0"), 9);
        });
        h.succeedWhen(() -> {
            b.same(n.count(b.key("mekanism:clump:0")), 9, "clumps made");
            b.check(n.network().jobs().jobs().isEmpty(), "the job is still running");
            b.same(n.count(b.key("minecraft:iron_ore")), 0, "ore left");
            b.same(n.tank.stored(), 700, "oxygen left");
        });
    }

    /** The chamber is nearly full of oxygen, so it has room for the ore and none for more oxygen. */
    private static void machineTakesAllOrNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        var chamber = chamber(h);
        chamber.gasTank.setGas(stack(OXYGEN, 200));
        n.tank.insert(OXYGEN, 1_000, true);
        machine(n, clumps(b));
        h.runAfterDelay(10, () -> {
            n.network().insert(null, 0, b.key("minecraft:iron_ore"), 1, true);
            CardsTests.start(b, n.network(), b.key("mekanism:clump:0"), 3);
        });
        h.runAfterDelay(80, () -> {
            b.check(((IInventory) h.getBlockEntity(B)).getStackInSlot(0).isEmpty(), "ore went in alone");
            b.same(chamber.gasTank.getStored(), 200, "oxygen in the machine");
            chamber.gasTank.setGas(null);
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 80, "too soon");
            b.same(chamber.gasTank.getStored(), 100, "oxygen that came with the ore");
            b.same(((IInventory) h.getBlockEntity(B)).getStackInSlot(0).getCount(), 1, "ore in the machine");
        });
    }

    /** Sulphur becomes a gas. With no tank that takes it the job says that storage is full, and ends once there is one. */
    private static void orderedChemicalWaitsForTank(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        n.tank.insert(HYDROGEN, 10, true);
        var oxidizer = (TileEntityChemicalOxidizer) put(h, MachineType.CHEMICAL_OXIDIZER, B);
        h.onEachTick(() -> full(oxidizer));
        ResKey sulfur = b.key("mekanism:otherdust:3");
        PortPlate plate = machine(n, new Recipe("dioxide", new ResAmount(DIOXIDE, 100), List.of(new Ingredient(List.of(sulfur), 1)), List.of(), "Oxidizer", false));
        // It takes on its left and gives on its right, and a player cannot change that.
        ItemStack card = plate.card(0).copy();
        plate.takeLast();
        CardItem.set(card, CardItem.settings(card).withMachine(new MachineSetup(List.of(MachineSetup.Use.OFF, MachineSetup.Use.OFF, MachineSetup.Use.OFF, MachineSetup.Use.OFF, MachineSetup.Use.BOTH, MachineSetup.Use.BOTH),
                MachineSetup.DEFAULT.push(), MachineSetup.DEFAULT.pull(), MachineSetup.DEFAULT.blocking())));
        CardsTests.fit(b, plate, card);
        h.runAfterDelay(10, () -> {
            n.network().insert(null, 0, sulfur, 2, true);
            CardsTests.start(b, n.network(), DIOXIDE, 200);
        });
        h.runAfterDelay(600, () -> {
            var jobs = n.network().jobs().jobs();
            b.same(jobs.size(), 1, "jobs that wait");
            b.check(jobs.iterator().next().status(Job.Shortage.NONE).reason() == Job.Reason.STORAGE_FULL, "the job says " + jobs.iterator().next().status(Job.Shortage.NONE).reason());
            b.same(n.count(DIOXIDE), 0, "gas stored without a tank for it");
            n.tank.extract(HYDROGEN, 10, true);
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 600, "too soon");
            b.same(n.tank.stored(), 200, "gas in the tank");
            b.check(DIOXIDE.equals(n.tank.fluid()), "the tank holds " + n.tank.fluid());
            b.check(n.network().jobs().jobs().isEmpty(), "the job is still there");
        });
    }

    // ------------------------------------------------------------------ terminal and filters
    /** What a recipe viewer hands over ends on the stick. */
    private static void patternTerminalWritesChemicals(GameTestHelper h) {
        TerminalTests.Desk d = new TerminalTests.Desk(h, "pattern_terminal");
        d.ready(() -> {
            ResAmount shown = ForgePlatform.chemicalMod().shown(stack(OXYGEN, 10));
            d.b.check(shown != null && shown.key().equals(OXYGEN) && shown.amount() == 10, "a recipe viewer shows " + shown);
            TerminalTests.Open o = d.open(d.b);
            o.menu.getSlot(TerminalMenu.STICK).putStack(Stacks.of(RecipeStick.ITEM.get(), 1));
            o.send(TerminalMenu.FILL_PROCESSING, buf -> {
                for (int i = 0; i < 12; i++) {
                    ResKey key = i == 0 ? d.b.key("minecraft:copper_ingot") : i == 1 ? shown.key() : i == 9 ? d.b.key("mekanism:clump:0") : null;
                    buf.writeBoolean(key != null);
                    if (key == null) continue;
                    TerminalWire.writeKey(buf, key);
                    buf.writeVarLong(i == 1 ? shown.amount() : 1);
                    buf.writeVarInt(0);
                }
            });
            ItemStack sample = o.menu.getSlot(TerminalMenu.GHOST_INPUT + 1).getStack();
            d.b.check(sample.getDisplayName().equals(Platform.GET.chemicals().name(OXYGEN).getString()), "the sample is called " + sample.getDisplayName());
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("infuser"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe r = RecipeStick.read(o.menu.getSlot(TerminalMenu.WRITTEN).getStack());
            d.b.check(r != null, "the stick is blank: " + o.menu.note());
            d.b.check(r.inputs().stream().anyMatch(i -> i.options().equals(List.of(OXYGEN)) && i.count() == 10), "the recipe takes " + r.inputs());
            h.succeed();
        });
    }

    private static void filtersNameChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        b.check(FilterMenu.read("mekanism:oxygen").keys().equals(List.of(OXYGEN)), "oxygen is " + FilterMenu.read("mekanism:oxygen"));
        b.check(FilterMenu.read("@mekanism") != null, "the mod has no name");
        b.check(FilterMenu.read("mekanism:nothing_like_it") == null, "there is such a thing");
        ItemStack item = new ItemStack(MekanismBlocks.GasTank);
        ((IGasItem) item.getItem()).setGas(item, stack(OXYGEN, 1_000));
        b.check(OXYGEN.equals(Platform.GET.fluidIn(Levels.registryAccess(h.getLevel()), item)), "a chemical tank in the hand stands for " + Platform.GET.fluidIn(Levels.registryAccess(h.getLevel()), item));
        h.succeed();
    }
}
