package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.Sight;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.tank.TankEntity;
import dev.siliconics.tank.Tanks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/** Joined fluid tanks, and the world card that breaks, places, uses and watches what is in front of it. */
final class TankTests {
    private TankTests() {}

    static void register() {
        SharedGameTests.add("touchingTanksAreOne", 60, TankTests::touchingTanksAreOne);
        SharedGameTests.add("tanksOfTwoFluidsStayApart", 60, TankTests::tanksOfTwoFluidsStayApart);
        SharedGameTests.add("tankKeepsFluidAsItem", 60, TankTests::tankKeepsFluidAsItem);
        SharedGameTests.add("brokenTankLosesNothing", 60, TankTests::brokenTankLosesNothing);
        SharedGameTests.add("openWindowOnBrokenTankMakesNothing", 60, TankTests::openWindowOnBrokenTankMakesNothing);
        SharedGameTests.add("tankIsNetworkStorage", 100, TankTests::tankIsNetworkStorage);
        SharedGameTests.add("twoCablesCountTankOnce", 100, TankTests::twoCablesCountTankOnce);
        SharedGameTests.add("pipesReachTank", 60, TankTests::pipesReachTank);
        SharedGameTests.add("bucketFillsTank", 40, TankTests::bucketFillsTank);
        SharedGameTests.add("endlessWaterFillsTank", 200, TankTests::endlessWaterFillsTank);
        SharedGameTests.add("loneWaterIsTaken", 200, TankTests::loneWaterIsTaken);
        SharedGameTests.add("breakDropsNothing", 200, TankTests::breakDropsNothing);
        SharedGameTests.add("filterKeepsBlocks", 120, TankTests::filterKeepsBlocks);
        SharedGameTests.add("worldCardPoursWater", 200, TankTests::worldCardPoursWater);
        SharedGameTests.add("worldCardUsesBlocks", 200, TankTests::worldCardUsesBlocks);
        SharedGameTests.add("worldCardUsesItems", 200, TankTests::worldCardUsesItems);
        SharedGameTests.add("chemicalOfMissingModStays", 100, TankTests::tankKeepsChemicalOfMissingMod);
        SharedGameTests.add("chemicalsStayOffDrives", 60, TankTests::drivesRefuseChemicals);
        SharedGameTests.add("chemicalTankComparator", 40, TankTests::comparatorReadsTank);
        SharedGameTests.add("worldCardSees", 300, TankTests::worldCardSees);
    }

    private static final BlockPos A = new BlockPos(4, 2, 4), PC = new BlockPos(4, 2, 10), FRONT = new BlockPos(9, 2, 10);

    private static TankEntity tank(Bench b, BlockPos at) { return (TankEntity) b.machine("fluid_tank", at, Direction.NORTH); }
    /** A switch at {@link #PC} with a full tower case that feeds it. */
    private static void powered(Bench b) {
        BlockPos supply = PC.west(3);
        b.machine("switch_8", PC, Direction.NORTH);
        b.machine("tower_case", supply, Direction.NORTH);
        b.energy(supply);
        b.fine(b.cable(CableType.POWER, -1, supply, Direction.UP, PC, Direction.UP));
    }
    private static ResKey key(GameTestHelper h, Fluid fluid) { return Keys.in(h.getLevel().registryAccess()).of(fluid, DataComponentPatch.EMPTY); }
    private static ResKey water(GameTestHelper h) { return key(h, Fluids.WATER); }
    private static long one() { return Tanks.CAPACITY.get(); }

    // ------------------------------------------------------------------ tanks
    private static void touchingTanksAreOne(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity low = tank(b, A), side = tank(b, A.east()), high = tank(b, A.above());
        b.same(high.joined(), 3, "tanks joined");
        b.same(high.capacity(), 3 * one(), "room");
        b.same(high.insert(water(h), 10 * one(), true), 3 * one(), "water taken by full tanks");
        low.extract(water(h), one(), true);
        h.runAfterDelay(20, () -> {
            // The lowest layer stays full and the top one is empty.
            b.same(low.shown(), TankEntity.STEPS, "level of the first tank below");
            b.same(side.shown(), TankEntity.STEPS, "level of the second tank below");
            b.same(high.shown(), 0, "level of the tank above");
            h.succeed();
        });
    }

    private static void tanksOfTwoFluidsStayApart(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity one = tank(b, A), two = tank(b, A.east(2));
        one.insert(water(h), 5_000, true);
        two.insert(key(h, Fluids.LAVA), 7_000, true);
        TankEntity middle = tank(b, A.east());
        b.same(one.stored() + two.stored(), 12_000, "fluid in both");
        b.check(water(h).equals(one.fluid()) && key(h, Fluids.LAVA).equals(two.fluid()), "the fluids mixed");
        b.same(two.insert(water(h), 1_000, true), 0, "water that lava took in");
        // With the lava gone there is nothing left to keep them apart.
        two.extract(key(h, Fluids.LAVA), 7_000, true);
        b.same(two.joined(), 3, "tanks joined once one was emptied");
        b.same(middle.stored(), 5_000, "water in all three");
        h.succeed();
    }

    private static ItemStack drop(Bench b, BlockPos at, TankEntity tank) {
        return Block.getDrops(b.h.getBlockState(at), b.h.getLevel(), b.h.absolutePos(at), tank, b.player, ItemStack.EMPTY).getFirst();
    }
    private static void tankKeepsFluidAsItem(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = tank(b, A);
        tank.insert(water(h), 12_345, true);
        ItemStack drop = drop(b, A, tank);
        TankEntity next = tank(b, A.east(4));
        next.applyComponentsFromItemStack(drop);
        b.same(next.stored(), 12_345, "water once placed again");
        b.check(!drop(b, A.east(8), tank(b, A.east(8))).has(Tanks.HELD.get()), "an empty tank does not stack");
        h.succeed();
    }

    private static void brokenTankLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity one = tank(b, A), two = tank(b, A.east()), three = tank(b, A.east(2));
        two.insert(water(h), 90_001, true);
        BlockPos at = h.absolutePos(A.east());
        var state = h.getLevel().getBlockState(at);
        h.getLevel().removeBlock(at, false);
        ItemStack drop = Block.getDrops(state, h.getLevel(), at, two, b.player, ItemStack.EMPTY).getFirst();
        Tanks.Held held = drop.get(Tanks.HELD.get());
        b.check(held != null, "the broken tank came out empty");
        b.same(one.joined(), 1, "tanks left together");
        b.same(one.stored() + three.stored() + held.amount(), 90_001, "water in the pieces");
        // New data for a tank in use replaces what it held.
        long had = one.stored();
        var saved = one.saveWithoutMetadata(h.getLevel().registryAccess());
        one.extract(water(h), had, true);
        one.loadWithComponents(saved, h.getLevel().registryAccess());
        b.same(one.stored(), had, "water after loading it again");
        h.succeed();
    }

    /** A world with a chemical in a tank is opened without the mod it came from. */
    private static void tankKeepsChemicalOfMissingMod(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey vapour = ResKey.gas("removedmod:vapour");
        ItemStack stack = Bench.stack("fluid_tank", 1);
        stack.set(Tanks.HELD.get(), new Tanks.Held(vapour, 12_345));
        TankEntity first = tank(b, A), tank = tank(b, A.east(4));
        first.applyComponentsFromItemStack(stack);
        tank.loadWithComponents(first.saveWithFullMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        b.check(vapour.equals(tank.fluid()), "the tank holds " + tank.fluid());
        b.same(tank.stored(), 12_345, "chemical after loading");
        b.same(tank.insert(water(h), 1_000, true), 0, "water that went in with it");
        b.same(tank.insert(vapour, 1_000, true), 0, "more of it from nowhere");
        var pipe = Platform.GET.neighbour(h.getLevel(), h.absolutePos(A.east(4)), Direction.UP).fluids();
        b.same(pipe.extract(vapour, 1_000, true), 0, "chemical a pipe took");
        Computer pc = b.computer(PC, "ssd");
        b.fine(b.cable(A.east(4), Direction.SOUTH, PC, Direction.NORTH));
        h.runAfterDelay(30, () -> {
            b.same(b.network(pc).count(vapour), 12_345, "chemical the network lists");
            b.same(tank.stored(), 12_345, "chemical at the end");
            ItemStack drop = drop(b, A.east(4), tank);
            Tanks.Held held = drop.get(Tanks.HELD.get());
            b.check(held != null && held.fluid().equals(vapour) && held.amount() == 12_345, "the item holds " + held);
            h.succeed();
        });
    }

    private static void drivesRefuseChemicals(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer pc = b.computer(PC, "ssd");
        h.runAfterDelay(10, () -> {
            b.same(b.network(pc).insert(null, 0, ResKey.gas("mekanism:oxygen"), 1_000, true), 0, "chemical on a drive");
            b.same(b.network(pc).insert(null, 0, water(h), 1_000, true), 1_000, "water on a drive");
            h.succeed();
        });
    }

    private static void comparatorReadsTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = tank(b, A);
        tank(b, A.east());
        b.same(read(h), 0, "signal of an empty tank");
        tank.insert(water(h), 1, true);
        b.same(read(h), 1, "signal of a drop");
        tank.insert(water(h), one(), true);
        b.same(read(h), 8, "signal of a tank half full");
        tank.insert(water(h), one(), true);
        b.same(read(h), 15, "signal of a full tank");
        h.succeed();
    }
    private static int read(GameTestHelper h) { return h.getBlockState(A).getAnalogOutputSignal(h.getLevel(), h.absolutePos(A)); }

    /** One player has the window of a tank open while another breaks it. The window asks the tank once more before it closes. */
    private static void openWindowOnBrokenTankMakesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity one = tank(b, A), two = tank(b, A.east()), three = tank(b, A.east(2));
        two.insert(water(h), 90_001, true);
        b.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(A.east())));
        b.check(two.cell().open(b.player) && b.player.containerMenu != b.player.inventoryMenu, "the window of the tank did not open");
        var window = b.player.containerMenu;
        BlockPos at = h.absolutePos(A.east());
        var state = h.getLevel().getBlockState(at);
        h.getLevel().removeBlock(at, false);
        Tanks.Held held = Block.getDrops(state, h.getLevel(), at, two, b.player, ItemStack.EMPTY).getFirst().get(Tanks.HELD.get());
        b.check(held != null, "the broken tank came out empty");
        // Before anything else looks at the tanks that are left, as the game does in the tick of the break.
        for (int i = 0; i < 4; i++) window.broadcastChanges();
        b.same(one.joined(), 1, "tanks left together");
        b.same(one.stored() + three.stored() + held.amount(), 90_001, "water in the pieces");
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    private static void tankIsNetworkStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        tank(b, A);
        TankEntity far = tank(b, A.east());
        Computer pc = b.computer(PC);
        b.fine(b.cable(A, Direction.SOUTH, PC, Direction.NORTH));
        far.insert(water(h), 3_000, true);
        h.runAfterDelay(20, () -> {
            b.same(b.network(pc).count(water(h)), 3_000, "water the network sees");
            b.same(b.network(pc).insert(null, 0, water(h), 1_000, true), 1_000, "water stored");
            b.same(far.stored(), 4_000, "water in the tank");
            // Moves that do not go through the network show up there too.
            far.insert(water(h), 500, true);
            b.same(b.network(pc).count(water(h)), 4_500, "water after a pipe brought some");
            b.same(b.network(pc).extract(null, 0, water(h), 9_000, true), 4_500, "water taken out");
            b.same(far.stored(), 0, "water left");
            h.succeed();
        });
    }

    private static void twoCablesCountTankOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = tank(b, A);
        tank(b, A.east());
        powered(b);
        b.fine(b.cable(A, Direction.SOUTH, PC, Direction.NORTH));
        b.fine(b.cable(A.east(), Direction.SOUTH, PC, Direction.EAST));
        tank.insert(water(h), 2_000, true);
        h.runAfterDelay(30, () -> {
            b.same(tank.joined(), 2, "tanks joined");
            b.check(tank.cell().network() != null, "the tank is in no network");
            b.same(tank.cell().network().count(water(h)), 2_000, "water seen through two cables");
            tank.insert(water(h), 1_000, true);
            b.same(tank.cell().network().count(water(h)), 3_000, "water after more came in");
            h.succeed();
        });
    }

    private static void pipesReachTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = tank(b, A);
        var port = Platform.GET.neighbour(h.getLevel(), h.absolutePos(A), Direction.UP).fluids();
        b.check(port != null, "the tank offers nothing to pipes");
        b.same(port.insert(water(h), 5_000, false), 5_000, "water it would take");
        b.same(tank.stored(), 0, "water after a trial");
        b.same(port.insert(water(h), 5_000, true), 5_000, "water taken");
        b.same(port.insert(key(h, Fluids.LAVA), 1_000, true), 0, "lava taken");
        b.same(port.count(water(h)), 5_000, "water a pipe sees");
        b.same(port.extract(water(h), 8_000, true), 5_000, "water given back");
        b.same(tank.stored(), 0, "water left");
        h.succeed();
    }

    private static void bucketFillsTank(GameTestHelper h) {
        Bench b = new Bench(h);
        TankEntity tank = tank(b, A);
        ItemStack left = tank.use(new ItemStack(Items.WATER_BUCKET));
        b.check(left != null && left.is(Items.BUCKET), "the bucket did not come back empty");
        b.check(tank.use(new ItemStack(Items.LAVA_BUCKET)) == null, "lava went in with the water");
        left = tank.use(new ItemStack(Items.BUCKET));
        b.check(left != null && left.is(Items.WATER_BUCKET), "the bucket was not filled");
        b.same(tank.stored(), 0, "water left");
        h.succeed();
    }

    // ------------------------------------------------------------------ the world card
    private record Site(Bench b, Computer pc, PortPlate plate) {
        long stored(String item) { return b.network(pc).count(b.key(item)); }
        void store(String item, int n) { b.same(b.network(pc).insert(null, 0, b.key(item), n, true), n, item + " stored"); }
    }
    /** A computer, and a plate that was put by hand on the free side of a cable, so that it looks at {@link #FRONT}. */
    private static Site site(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer pc = b.computer(PC, "ssd");
        return site(b, pc);
    }
    private static Site site(Bench b, Computer pc) {
        GameTestHelper h = b.h;
        BlockPos at = FRONT.west();
        b.fine(Laying.place(b.player, h.absolutePos(at), Direction.EAST, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        b.fine(b.cable(PC, Direction.EAST, FRONT, Direction.WEST));
        PortPlate plate = (PortPlate) b.bundle(at).part(Direction.EAST);
        return new Site(b, pc, plate);
    }
    private static void fit(Site s, CardSettings settings) {
        ItemStack card = Bench.stack("world_card", 1);
        CardItem.set(card, settings);
        s.b.check(s.plate.fit(card), "the card did not go in");
    }
    private static CardSettings mode(Mode mode, ResKey... samples) { return CardSettings.DEFAULT.withMode(mode).withFilter(List.of(samples)); }
    private static void nothingDropped(Bench b) {
        b.same(b.h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(b.h.absolutePos(FRONT)).inflate(4)).size(), 0, "items on the floor");
    }

    private static void basin(GameTestHelper h, int sources) {
        for (int x = -1; x <= 1; x++) for (int z = -2; z <= 2; z++) if (x >= 0) h.setBlock(FRONT.offset(x, -1, z), Blocks.STONE);
        for (int z : new int[] {-2, 2}) h.setBlock(FRONT.offset(0, 0, z), Blocks.STONE);
        for (int z = -1; z <= 1; z++) h.setBlock(FRONT.offset(1, 0, z), Blocks.STONE);
        for (int z = -1; z <= 1; z++) h.setBlock(FRONT.offset(0, 0, z), z == 0 || sources == 3 ? Blocks.WATER : Blocks.STONE);
        for (int z : new int[] {-1, 1}) h.setBlock(FRONT.offset(-1, 0, z), Blocks.STONE);
    }

    private static void endlessWaterFillsTank(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = PC.north(3), host = PC.south(3);
        Computer pc = b.computer(host, "ssd");
        powered(b);
        TankEntity tank = tank(b, at);
        // Storage puts things where the same kind already is, so this keeps the water out of the drive.
        tank.insert(water(h), 1_000, true);
        Site s = site(b, pc);
        b.fine(b.cable(PC, Direction.NORTH, at, Direction.SOUTH));
        b.fine(b.cable(PC, Direction.SOUTH, host, Direction.NORTH));
        basin(h, 3);
        fit(s, mode(Mode.IMPORT, water(h)));
        h.succeedWhen(() -> {
            s.b.check(tank.stored() >= 4_000, "only " + tank.stored() + " mB came in");
            for (int z = -1; z <= 1; z++) s.b.check(h.getLevel().getFluidState(h.absolutePos(FRONT.offset(0, 0, z))).isSource(), "a source was used up");
        });
    }

    private static void loneWaterIsTaken(GameTestHelper h) {
        Site s = site(h);
        basin(h, 1);
        fit(s, mode(Mode.IMPORT));
        h.runAfterDelay(120, () -> {
            s.b.same(s.b.network(s.pc).count(water(h)), 1_000, "water from one source");
            h.assertBlockPresent(Blocks.AIR, FRONT);
            h.succeed();
        });
    }

    private static void breakDropsNothing(GameTestHelper h) {
        Site s = site(h);
        h.setBlock(FRONT, Blocks.CHEST);
        ((Container) h.getLevel().getBlockEntity(h.absolutePos(FRONT))).setItem(3, new ItemStack(Items.DIAMOND, 7));
        fit(s, mode(Mode.IMPORT));
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.AIR, FRONT);
            s.b.same(s.stored("minecraft:chest"), 1, "chests stored");
            s.b.same(s.stored("minecraft:diamond"), 7, "diamonds from inside it stored");
            nothingDropped(s.b);
        });
    }

    private static void filterKeepsBlocks(GameTestHelper h) {
        Site s = site(h);
        h.setBlock(FRONT, Blocks.DIRT);
        fit(s, mode(Mode.IMPORT, s.b.key("minecraft:cobblestone")));
        h.runAfterDelay(60, () -> {
            h.assertBlockPresent(Blocks.DIRT, FRONT);
            h.setBlock(FRONT, Blocks.STONE);
        });
        h.runAfterDelay(110, () -> {
            s.b.same(s.stored("minecraft:cobblestone"), 1, "cobblestone stored");
            h.succeed();
        });
    }

    private static void worldCardPoursWater(GameTestHelper h) {
        Site s = site(h);
        h.setBlock(FRONT.below(), Blocks.STONE);
        h.runAfterDelay(5, () -> {
            s.b.same(s.b.network(s.pc).insert(null, 0, water(h), 2_500, true), 2_500, "water stored");
            fit(s, mode(Mode.EXPORT, water(h)));
        });
        h.runAfterDelay(120, () -> {
            h.assertBlockPresent(Blocks.WATER, FRONT);
            s.b.same(s.b.network(s.pc).count(water(h)), 1_500, "water left");
            h.succeed();
        });
    }

    private static void worldCardUsesBlocks(GameTestHelper h) {
        Site s = site(h);
        h.setBlock(FRONT.below(), Blocks.STONE);
        h.setBlock(FRONT, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        fit(s, mode(Mode.USE));
        h.succeedWhen(() -> s.b.check(h.getBlockState(FRONT).getValue(LeverBlock.POWERED), "the lever was not pulled"));
    }

    private static void worldCardUsesItems(GameTestHelper h) {
        Site s = site(h);
        h.setBlock(FRONT, Blocks.OAK_LOG);
        h.runAfterDelay(5, () -> {
            s.store("minecraft:iron_axe", 1);
            fit(s, mode(Mode.USE, s.b.key("minecraft:iron_axe")));
        });
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, FRONT);
            // The axe came back with one use less, which makes it another item to the network.
            s.b.same(s.b.network(s.pc).index().types(), 1, "kinds of item stored");
            nothingDropped(s.b);
        });
    }

    private static int signal(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        return level.getBestNeighborSignal(h.absolutePos(FRONT));
    }
    private static CardSettings see(Sight sight, ResKey... samples) { return mode(Mode.SENSE, samples).withAmount(sight.ordinal() + 1); }
    private static void refit(Site s, CardSettings settings) { s.plate.cards().setItem(0, ItemStack.EMPTY); fit(s, settings); }

    private static void worldCardSees(GameTestHelper h) {
        Site s = site(h);
        fit(s, see(Sight.BLOCK, s.b.key("minecraft:stone")));
        h.setBlock(FRONT, Blocks.DIRT);
        h.startSequence()
                .thenExecuteAfter(30, () -> { s.b.same(signal(h), 0, "signal for dirt"); h.setBlock(FRONT, Blocks.STONE); })
                .thenExecuteAfter(30, () -> {
                    s.b.same(signal(h), 15, "signal for stone");
                    h.setBlock(FRONT, Blocks.CHEST);
                    ((Container) h.getLevel().getBlockEntity(h.absolutePos(FRONT))).setItem(0, new ItemStack(Items.DIRT, 64));
                    refit(s, see(Sight.LEVEL));
                })
                .thenExecuteAfter(30, () -> {
                    s.b.same(signal(h), h.getBlockState(FRONT).getAnalogOutputSignal(h.getLevel(), h.absolutePos(FRONT)), "comparator level");
                    s.b.check(signal(h) > 0, "no level for a chest with dirt");
                    h.setBlock(FRONT.below(), Blocks.FARMLAND);
                    h.setBlock(FRONT, ((CropBlock) Blocks.WHEAT).getStateForAge(3));
                    refit(s, see(Sight.GROWN));
                })
                .thenExecuteAfter(30, () -> { s.b.same(signal(h), 0, "signal for a young crop"); h.setBlock(FRONT, ((CropBlock) Blocks.WHEAT).getStateForAge(7)); })
                .thenExecuteAfter(30, () -> s.b.same(signal(h), 15, "signal for a ripe crop"))
                .thenSucceed();
    }
}
