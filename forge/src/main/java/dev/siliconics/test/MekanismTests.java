package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.FilterMenu;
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
import dev.siliconics.forge.ForgePlatform;
import dev.siliconics.forge.compat.SiliconicsMekanism;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import dev.siliconics.tank.TankEntity;
import dev.siliconics.terminal.Draft;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.infuse.InfusionStack;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.machine.TileEntityChemicalOxidizer;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.prefab.TileEntityConfigurableMachine;
import mekanism.common.tile.transmitter.TileEntityTransmitter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

/** Chemicals of Mekanism in tanks, on cards, in recipes and in the terminal. Registered only with Mekanism present. */
public final class MekanismTests {
    private static final BlockPos PC = new BlockPos(5, 1, 4), A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), T = new BlockPos(12, 1, 10), T2 = new BlockPos(12, 1, 17);
    private static final ResKey OXYGEN = ResKey.gas("mekanism:oxygen"), HYDROGEN = ResKey.gas("mekanism:hydrogen"), REDSTONE = ResKey.gas("mekanism:redstone"),
            DIOXIDE = ResKey.gas("mekanism:sulfur_dioxide"), WASTE = ResKey.gas("mekanism:nuclear_waste");

    private MekanismTests() {}

    public static void register() {
        SharedGameTests.add("chemicalTanksJoinAndSave", 60, MekanismTests::chemicalTanksJoinAndSave);
        SharedGameTests.add("chemicalRadioactiveChemicalsAreRefused", 60, MekanismTests::radioactiveChemicalsAreRefused);
        SharedGameTests.add("chemicalTubeFillsTank", 200, MekanismTests::tubeFillsTank);
        SharedGameTests.add("chemicalTubeEmptiesTank", 200, MekanismTests::tubeEmptiesTank);
        SharedGameTests.add("chemicalFluidCardMovesChemicals", 300, MekanismTests::fluidCardMovesChemicals);
        SharedGameTests.add("chemicalFluidCardStoresChemicals", 200, MekanismTests::fluidCardStoresChemicals);
        SharedGameTests.add("chemicalFluidCardKeepsChemicalLevel", 200, MekanismTests::fluidCardKeepsChemicalLevel);
        SharedGameTests.add("chemicalAccessCardServesTubes", 200, MekanismTests::accessCardServesTubes);
        SharedGameTests.add("chemicalWithoutTankStays", 200, MekanismTests::chemicalWithoutTankStays);
        SharedGameTests.add("chemicalTankRingLosesNothing", 200, MekanismTests::tankRingLosesNothing);
        SharedGameTests.add("chemicalTankStoredTwice", 200, MekanismTests::tankStoredTwiceIsLikeAFluid);
        SharedGameTests.add("chemicalInfuserMakesOrderedAlloy", 900, MekanismTests::infuserMakesOrderedAlloy);
        SharedGameTests.add("chemicalMachineTakesAllOrNothing", 200, MekanismTests::machineTakesAllOrNothing);
        SharedGameTests.add("chemicalOrderedChemicalWaitsForTank", 900, MekanismTests::orderedChemicalWaitsForTank);
        SharedGameTests.add("chemicalPatternTerminalWritesChemicals", 80, MekanismTests::patternTerminalWritesChemicals);
        SharedGameTests.add("chemicalFiltersNameChemicals", 20, MekanismTests::filtersNameChemicals);
    }

    // ------------------------------------------------------------------ building
    private static GasStack gas(ResKey key, long amount) { return new GasStack(MekanismAPI.gasRegistry().getValue(new ResourceLocation(key.id())), amount); }
    private static InfusionStack infusion(ResKey key, long amount) { return new InfusionStack(MekanismAPI.infuseTypeRegistry().getValue(new ResourceLocation(key.id())), amount); }
    private static <T> @Nullable T face(GameTestHelper h, BlockPos at, Capability<T> what, Direction side) { return h.getLevel().getBlockEntity(at).getCapability(what, side).resolve().orElse(null); }
    private static BlockEntity put(GameTestHelper h, String block, BlockPos at) {
        h.setBlock(at, BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("mekanism:" + block)).orElseThrow().defaultBlockState());
        return h.getBlockEntity(at);
    }
    private static void sides(TileEntityConfigurableMachine machine, TransmissionType what, DataType use, boolean eject, RelativeSide... sides) {
        var config = machine.getConfig().getConfig(what);
        for (RelativeSide side : sides) {
            config.setDataType(use, side);
            machine.getConfig().sideChanged(what, side);
        }
        config.setEjecting(eject);
    }
    /** A tank of Mekanism with this in it, whose sides all work one way. */
    private static TileEntityChemicalTank theirs(GameTestHelper h, BlockPos at, DataType use, boolean eject, ResKey key, long amount) {
        TileEntityChemicalTank tank = (TileEntityChemicalTank) put(h, "basic_chemical_tank", at);
        sides(tank, TransmissionType.GAS, use, eject, RelativeSide.values());
        if (amount > 0) tank.getGasTank().setStackUnchecked(gas(key, amount));
        return tank;
    }
    private static TankEntity ours(Bench b, BlockPos at) { return (TankEntity) b.machine("fluid_tank", at, Direction.NORTH); }
    private static ItemStack drop(Bench b, BlockPos at, TankEntity tank) {
        return Block.getDrops(b.h.getBlockState(at), b.h.getLevel(), b.h.absolutePos(at), tank, b.player, ItemStack.EMPTY).get(0);
    }
    /** A computer with a drive, and a switch at A that leads to it and to a tank of ours. */
    private record Net(Bench b, Computer pc, TankEntity tank) {
        Network network() { return b.network(pc); }
        long count(ResKey key) { return network().count(key); }
        PortPlate plate(BlockPos block) {
            b.fine(b.cable(A, Direction.SOUTH, block, Direction.NORTH));
            return CardsTests.plate(b, block, Direction.NORTH);
        }
        /** A plate put by hand on a block that would otherwise take the cable itself. */
        PortPlate byHand(BlockPos block) {
            BlockPos at = block.north();
            b.fine(Laying.place(b.player, b.h.absolutePos(at), Direction.SOUTH, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
            return plate(block);
        }
    }
    private static Net net(Bench b) {
        Computer pc = b.computer(PC, "ssd");
        b.machine("switch_8", A, Direction.NORTH);
        TankEntity tank = ours(b, T);
        b.fine(b.cable(PC, Direction.SOUTH, A, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, T, Direction.WEST));
        BlockPos supply = A.west(3);
        b.machine("tower_case", supply, Direction.NORTH);
        b.fine(b.cable(CableType.POWER, -1, supply, Direction.UP, A, Direction.UP));
        b.h.onEachTick(() -> { b.energy(PC); b.energy(supply); });
        return new Net(b, pc, tank);
    }
    private static ItemStack card(CardSettings settings) { return CardsTests.card("fluid_card", settings, "stack_module", "stack_module"); }

    // ------------------------------------------------------------------ tanks
    private static void chemicalTanksJoinAndSave(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity one = ours(b, A), two = ours(b, A.above()), other = ours(b, A.east(2));
        b.same(one.insert(OXYGEN, 100_000, true), 100_000, "oxygen taken");
        b.same(two.joined(), 2, "tanks joined");
        b.same(one.insert(HYDROGEN, 1, true), 0, "hydrogen that went in with it");
        ResKey liquid = ResKey.fluid("mekanism:oxygen");
        b.check(Keys.fluid(liquid) != null, "Mekanism has no fluid oxygen");
        b.same(one.insert(liquid, 1, true), 0, "liquid oxygen that went in with the gas");
        other.insert(liquid, 5_000, true);
        ours(b, A.east());
        b.check(OXYGEN.equals(one.fluid()) && liquid.equals(other.fluid()), "gas and liquid mixed");
        b.same(one.stored() + other.stored(), 105_000, "what both hold");
        b.same(h.getBlockState(A).getAnalogOutputSignal(h.getLevel(), h.absolutePos(A)), 1 + 14 * one.stored() / one.capacity(), "signal");

        TankEntity loaded = ours(b, A.south(5));
        loaded.load(one.saveWithFullMetadata());
        b.check(OXYGEN.equals(loaded.fluid()), "loaded " + loaded.fluid());
        long had = loaded.stored();
        b.check(had > 0, "nothing was loaded");
        ItemStack item = drop(b, A.south(5), loaded);
        TankEntity placed = ours(b, A.south(8));
        placed.applyComponentsFromItemStack(item);
        b.same(placed.stored(), had, "oxygen once placed again");
        // A pipe for fluids sees none of it, and takes none away.
        var pipe = face(h, h.absolutePos(A.south(8)), ForgeCapabilities.FLUID_HANDLER, Direction.UP);
        b.check(pipe.getFluidInTank(0).isEmpty() && pipe.drain(1_000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "a pipe took a gas for a fluid");
        b.same(placed.stored(), had, "oxygen after that");
        h.succeed();
    }

    private static void radioactiveChemicalsAreRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = ours(b, A);
        b.same(tank.insert(WASTE, 1_000, true), 0, "waste taken");
        var handler = face(h, h.absolutePos(A), SiliconicsMekanism.GAS.handler, Direction.UP);
        b.check(handler != null, "the tank offers nothing to tubes");
        b.same(handler.insertChemical(gas(WASTE, 1_000), Action.EXECUTE).getAmount(), 1_000, "waste handed back");
        b.check(tank.fluid() == null, "the tank holds " + tank.fluid());
        theirs(h, A.east(3), DataType.INPUT_OUTPUT, false, WASTE, 1_000);
        var port = Platform.GET.neighbour(h.getLevel(), h.absolutePos(A.east(3)), Direction.UP).fluids();
        boolean[] seen = {false};
        port.each((key, n) -> seen[0] = true);
        b.check(!seen[0], "a card sees waste");
        h.succeed();
    }

    private static void tubeFillsTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TileEntityChemicalTank from = theirs(h, A, DataType.OUTPUT, true, OXYGEN, 10_000);
        put(h, "basic_pressurized_tube", A.east());
        TankEntity to = ours(b, A.east(2));
        h.succeedWhen(() -> {
            b.same(to.stored(), 10_000, "oxygen that came through the tube");
            b.check(OXYGEN.equals(to.fluid()), "the tank holds " + to.fluid());
            b.check(from.getGasTank().isEmpty(), "their tank still holds some");
        });
    }

    private static void tubeEmptiesTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity from = ours(b, A);
        from.insert(OXYGEN, 10_000, true);
        var tube = (TileEntityTransmitter) put(h, "basic_pressurized_tube", A.east());
        tube.getTransmitter().setConnectionTypeRaw(Direction.WEST, ConnectionType.PULL);
        TileEntityChemicalTank to = theirs(h, A.east(2), DataType.INPUT, false, OXYGEN, 0);
        h.succeedWhen(() -> {
            b.same(to.getGasTank().getStored(), 10_000, "oxygen that came through the tube");
            b.same(from.stored(), 0, "oxygen left");
        });
    }

    // ------------------------------------------------------------------ cards
    private static void fluidCardMovesChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        TileEntityChemicalTank from = theirs(h, B, DataType.OUTPUT, false, OXYGEN, 20_000), to = theirs(h, T2, DataType.INPUT, false, OXYGEN, 0);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.IMPORT)));
        PortPlate out = n.plate(T2);
        h.runAfterDelay(100, () -> {
            b.check(from.getGasTank().isEmpty(), "their tank still holds " + from.getGasTank().getStored());
            b.same(n.count(OXYGEN), 20_000, "oxygen the network counts");
            b.same(n.tank.stored(), 20_000, "oxygen in our tank");
            CardsTests.fit(b, out, card(CardsTests.mode(Mode.EXPORT).withFilter(List.of(OXYGEN))));
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 100, "too soon");
            b.same(to.getGasTank().getStored(), 20_000, "oxygen given out");
            b.same(n.tank.stored(), 0, "oxygen left");
        });
    }

    private static void fluidCardStoresChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        TileEntityChemicalTank theirs = theirs(h, B, DataType.INPUT_OUTPUT, false, OXYGEN, 8_000);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.STORE).withPriority(5)));
        h.runAfterDelay(60, () -> {
            b.same(n.count(OXYGEN), 8_000, "oxygen of their tank in storage");
            b.same(n.network().insert(null, 0, OXYGEN, 1_000, true), 1_000, "oxygen stored");
            b.same(theirs.getGasTank().getStored(), 9_000, "oxygen in their tank");
            b.same(n.network().extract(null, 0, OXYGEN, 9_000, true), 9_000, "oxygen taken out");
            b.check(theirs.getGasTank().isEmpty(), "their tank is not empty");
            h.succeed();
        });
    }

    private static void fluidCardKeepsChemicalLevel(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        n.tank.insert(OXYGEN, 30_000, true);
        TileEntityChemicalTank theirs = theirs(h, B, DataType.INPUT_OUTPUT, false, OXYGEN, 0);
        CardsTests.fit(b, n.plate(B), card(CardsTests.mode(Mode.STOCK).withAmount(6_000).withFilter(List.of(OXYGEN))));
        h.runAfterDelay(80, () -> {
            b.same(theirs.getGasTank().getStored(), 6_000, "oxygen kept there");
            theirs.getGasTank().setStack(gas(OXYGEN, 9_000));
        });
        h.runAfterDelay(160, () -> {
            b.same(theirs.getGasTank().getStored(), 6_000, "oxygen after there was too much");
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
            var fluids = Keys.in(h.getLevel().registryAccess());
            ResKey water = fluids.of(net.minecraft.world.level.material.Fluids.WATER, dev.siliconics.mc.DataComponentPatch.EMPTY);
            b.same(n.network().insert(null, 0, water, 3_000, true), 3_000, "water stored");
            var tube = face(h, plate.cable.getBlockPos(), SiliconicsMekanism.GAS.handler, plate.direction());
            b.check(tube != null, "the plate offers nothing to tubes");
            b.same(tube.getTanks(), 2, "one tank with oxygen and an empty one");
            b.same(tube.getChemicalInTank(0).getAmount(), 10_000, "oxygen on offer");
            b.same(tube.extractChemical(0, 500, Action.SIMULATE).getAmount(), 500, "oxygen that could be taken");
            b.same(n.count(OXYGEN), 10_000, "oxygen after only asking");
            b.same(tube.extractChemical(0, 500, Action.EXECUTE).getAmount(), 500, "oxygen taken");
            b.same(n.count(OXYGEN), 9_500, "oxygen left");
            b.same(tube.insertChemical(gas(OXYGEN, 200), Action.EXECUTE).getAmount(), 0, "oxygen handed back");
            b.same(n.count(OXYGEN), 9_700, "oxygen at the end");
            // A pipe of fluids at the same plate finds the water and nothing else.
            var pipe = face(h, plate.cable.getBlockPos(), ForgeCapabilities.FLUID_HANDLER, plate.direction());
            b.same(pipe.drain(100, IFluidHandler.FluidAction.EXECUTE).getAmount(), 100, "water a pipe took");
            b.same(n.count(OXYGEN), 9_700, "oxygen after a pipe drew");
            h.succeed();
        });
    }

    /** With only drives on the network the chemical stays where it is. */
    private static void chemicalWithoutTankStays(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer pc = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        TileEntityChemicalTank from = theirs(h, B, DataType.OUTPUT, false, OXYGEN, 5_000);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        CardsTests.fit(b, CardsTests.plate(b, B, Direction.NORTH), card(CardsTests.mode(Mode.IMPORT)));
        h.runAfterDelay(80, () -> {
            b.same(from.getGasTank().getStored(), 5_000, "oxygen that stayed");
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
    private static Recipe alloy(Bench b) {
        return new Recipe("alloy", new ResAmount(b.key("mekanism:alloy_infused"), 1), List.of(new Ingredient(List.of(b.key("minecraft:iron_ingot")), 1), new Ingredient(List.of(REDSTONE), 10)), List.of(), "Infuser", false);
    }
    private static PortPlate machine(Net n, Recipe recipe) {
        PortPlate plate = n.plate(B);
        ItemStack card = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT));
        CardItem.setSticks(card, List.of(stick(recipe)));
        CardsTests.fit(n.b, plate, card);
        return plate;
    }
    private static TileEntityMetallurgicInfuser infuser(GameTestHelper h) {
        var infuser = (TileEntityMetallurgicInfuser) put(h, "metallurgic_infuser", B);
        sides(infuser, TransmissionType.ITEM, DataType.INPUT, false, RelativeSide.TOP);
        sides(infuser, TransmissionType.ITEM, DataType.OUTPUT, false, RelativeSide.BOTTOM);
        sides(infuser, TransmissionType.INFUSION, DataType.INPUT, false, RelativeSide.TOP);
        return infuser;
    }

    private static void infuserMakesOrderedAlloy(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        var infuser = infuser(h);
        h.onEachTick(() -> infuser.getEnergyContainer().setEnergy(infuser.getEnergyContainer().getMaxEnergy()));
        n.tank.insert(REDSTONE, 1_000, true);
        machine(n, alloy(b));
        h.runAfterDelay(10, () -> {
            n.network().insert(null, 0, b.key("minecraft:iron_ingot"), 3, true);
            CardsTests.start(b, n.network(), b.key("mekanism:alloy_infused"), 3);
        });
        h.succeedWhen(() -> {
            b.same(n.count(b.key("mekanism:alloy_infused")), 3, "alloy made");
            b.check(n.network().jobs().jobs().isEmpty(), "the job is still running");
            b.same(n.count(b.key("minecraft:iron_ingot")), 0, "iron left");
            b.same(n.tank.stored(), 970, "redstone left");
        });
    }

    /** The infuser holds carbon, so it has room for the iron and none for the redstone. */
    private static void machineTakesAllOrNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        var infuser = infuser(h);
        infuser.infusionTank.setStack(infusion(ResKey.gas("mekanism:carbon"), 5));
        n.tank.insert(REDSTONE, 1_000, true);
        machine(n, alloy(b));
        h.runAfterDelay(10, () -> {
            n.network().insert(null, 0, b.key("minecraft:iron_ingot"), 1, true);
            CardsTests.start(b, n.network(), b.key("mekanism:alloy_infused"), 1);
        });
        h.runAfterDelay(80, () -> {
            var items = Platform.GET.neighbour(h.getLevel(), h.absolutePos(B), Direction.UP).items();
            b.same(items.count(b.key("minecraft:iron_ingot")), 0, "iron that went in alone");
            b.same(infuser.infusionTank.getStored(), 5, "carbon in the machine");
            infuser.infusionTank.setEmpty();
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 80, "too soon");
            b.same(infuser.infusionTank.getStored(), 10, "redstone in the machine");
        });
    }

    /** Sulphur becomes a gas. With no tank that takes it the job says that storage is full, and ends once there is one. */
    private static void orderedChemicalWaitsForTank(GameTestHelper h) {
        Bench b = new Bench(h);
        Net n = net(b);
        n.tank.insert(HYDROGEN, 10, true);
        var oxidizer = (TileEntityChemicalOxidizer) put(h, "chemical_oxidizer", B);
        sides(oxidizer, TransmissionType.ITEM, DataType.INPUT, false, RelativeSide.TOP);
        sides(oxidizer, TransmissionType.GAS, DataType.OUTPUT, false, RelativeSide.BOTTOM);
        h.onEachTick(() -> oxidizer.getEnergyContainer().setEnergy(oxidizer.getEnergyContainer().getMaxEnergy()));
        ResKey sulfur = b.key("mekanism:dust_sulfur");
        machine(n, new Recipe("dioxide", new ResAmount(DIOXIDE, 100), List.of(new Ingredient(List.of(sulfur), 1)), List.of(), "Oxidizer", false));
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
            ResAmount shown = ForgePlatform.chemicalMod().shown(infusion(REDSTONE, 10));
            d.b.check(shown != null && shown.key().equals(REDSTONE) && shown.amount() == 10, "a recipe viewer shows " + shown);
            d.b.check(ForgePlatform.chemicalMod().shown(gas(WASTE, 10)) == null, "waste in a recipe");
            TerminalTests.Open o = d.open(d.b);
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get(), 1));
            o.send(TerminalMenu.FILL_PROCESSING, buf -> {
                for (int i = 0; i < Draft.PLACES; i++) {
                    ResKey key = i == 0 ? d.b.key("minecraft:iron_ingot") : i == 1 ? shown.key() : i == Draft.INPUTS ? d.b.key("mekanism:alloy_infused") : null;
                    buf.writeBoolean(key != null);
                    if (key == null) continue;
                    TerminalWire.writeKey(buf, key);
                    buf.writeVarLong(i == 1 ? shown.amount() : 1);
                    buf.writeVarInt(0);
                }
            });
            ItemStack sample = o.menu.getSlot(TerminalMenu.GHOST_INPUT + 1).getItem();
            d.b.check(sample.getHoverName().getString().equals(Platform.GET.chemicals().name(REDSTONE).getString()), "the sample is called " + sample.getHoverName().getString());
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("infuser"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe r = RecipeStick.read(o.menu.getSlot(TerminalMenu.WRITTEN).getItem());
            d.b.check(r != null, "the stick is blank: " + o.menu.note());
            d.b.check(r.inputs().stream().anyMatch(i -> i.options().equals(List.of(REDSTONE)) && i.count() == 10), "the recipe takes " + r.inputs());
            h.succeed();
        });
    }

    private static void filtersNameChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        b.check(FilterMenu.read("mekanism:redstone").keys().equals(List.of(REDSTONE)), "redstone is no chemical");
        // One id for a fluid and a gas stands for both.
        b.check(FilterMenu.read("mekanism:oxygen").keys().equals(List.of(ResKey.fluid("mekanism:oxygen"), OXYGEN)), "oxygen is " + FilterMenu.read("mekanism:oxygen"));
        b.check(FilterMenu.read("@mekanism") != null, "the mod has no name");
        b.check(FilterMenu.read("mekanism:nothing_like_it") == null, "there is such a thing");
        TileEntityChemicalTank full = theirs(h, A, DataType.INPUT_OUTPUT, false, OXYGEN, 1_000);
        ItemStack item = Block.getDrops(h.getBlockState(A), h.getLevel(), h.absolutePos(A), full, b.player, ItemStack.EMPTY).get(0);
        b.check(OXYGEN.equals(Platform.GET.fluidIn(h.getLevel().registryAccess(), item)), "a chemical tank in the hand stands for " + Platform.GET.fluidIn(h.getLevel().registryAccess(), item));
        h.succeed();
    }
}
