package dev.siliconics.test;

import com.mojang.serialization.JsonOps;
import dev.siliconics.automation.Mode;
import dev.siliconics.Siliconics;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.energy.BankEntity;
import dev.siliconics.energy.BankMenu;
import dev.siliconics.energy.CapacitorEntity;
import dev.siliconics.energy.Energy;
import dev.siliconics.guide.GuideRecipes;
import dev.siliconics.making.Generator;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

/** Battery banks that join up into one power bank. */
final class BankTests {
    private BankTests() {}

    static void register() {
        add("bankJoinsAnyShape", 60, BankTests::bankJoinsAnyShape);
        add("bankFromOldSaveKeepsCharge", 60, BankTests::bankFromOldSaveKeepsCharge);
        add("bankOldBlockStateLoads", 20, BankTests::bankOldBlockStateLoads);
        add("bankLosesNothing", 60, BankTests::bankLosesNothing);
        add("bankMovedByAnotherModKeepsCharge", 60, BankTests::bankMovedByAnotherModKeepsCharge);
        add("bankPlacedFromItemAddsCharge", 60, BankTests::bankPlacedFromItemAddsCharge);
        add("bankSavedInUseKeepsAll", 60, BankTests::bankSavedInUseKeepsAll);
        add("bankLimitIsForAllSides", 60, BankTests::bankLimitIsForAllSides);
        add("bankPromisesEnergyOnce", 40, BankTests::bankPromisesEnergyOnce);
        add("bankCountsOnceOnTheGrid", 100, BankTests::bankCountsOnceOnTheGrid);
        add("bankTakesAllOfADelivery", 100, BankTests::bankTakesAllOfADelivery);
        add("bankFeedsBestCard", 100, BankTests::bankFeedsBestCard);
        add("bankTiersStayApart", 60, BankTests::bankTiersStayApart);
        add("bankOfMostBlocks", 100, BankTests::bankOfMostBlocks);
        add("bankObeysRedstone", 60, BankTests::bankObeysRedstone);
        add("bankComparatorReadsLevel", 60, BankTests::bankComparatorReadsLevel);
        add("bankKeepsLimitsOfLarger", 60, BankTests::bankKeepsLimitsOfLarger);
        add("bankLimitsSetOnScreen", 60, BankTests::bankLimitsSetOnScreen);
        add("bankUpgradeKeepsCharge", 20, BankTests::bankUpgradeKeepsCharge);
        add("bankPushesInEqualShares", 60, BankTests::bankPushesInEqualShares);
        add("bankPushesWithinItsLimit", 60, BankTests::bankPushesWithinItsLimit);
        add("bankPushesIntoNoStore", 60, BankTests::bankPushesIntoNoStore);
        add("bankDoesNotPushBack", 120, BankTests::bankDoesNotPushBack);
        add("bankShowsOneLevel", 100, BankTests::bankShowsOneLevel);
        add("bankWindowMovesWithTheWall", 60, BankTests::bankWindowMovesWithTheWall);
    }
    private static void add(String name, int ticks, Consumer<GameTestHelper> test) { SharedGameTests.add(name, ticks, test); }

    private static final BlockPos A = new BlockPos(8, 2, 8);
    private static final long ONE = 20_000_000;
    /** Read anew each time, because the settings file of an older world still holds the rate of its day. */
    private static long rate() { return Energy.BANK_RATE.get(); }

    private static BankEntity bank(Bench b, BlockPos at) { return (BankEntity) b.machine("battery_bank", at, Direction.NORTH); }
    private static List<BankEntity> box(Bench b, BlockPos low, int wide, int high, int deep) {
        List<BankEntity> out = new ArrayList<>();
        for (int y = 0; y < high; y++) for (int z = 0; z < deep; z++) for (int x = 0; x < wide; x++) out.add(bank(b, low.offset(x, y, z)));
        return out;
    }
    private static long take(BankEntity bank, Direction side, long fe) { return bank.energyAt(side).extract(fe, true); }
    private static long give(BankEntity bank, Direction side, long fe) { return bank.energyAt(side).insert(fe, true); }
    private static ItemStack drop(Bench b, BlockState state, BankEntity bank) {
        return Block.getDrops(state, b.h.getLevel(), bank.getBlockPos(), bank, b.player, ItemStack.EMPTY).getFirst();
    }
    private static long charge(ItemStack stack) { return stack.getOrDefault(Energy.CHARGE.get(), 0L); }
    private static BlockEntityData load(Bench b, CompoundTag tag) { return new BlockEntityData(b, tag); }
    /** Saved data on its way into a block. */
    private record BlockEntityData(Bench b, CompoundTag tag) {
        void into(BankEntity bank) { bank.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, b.h.getLevel().registryAccess(), tag)); }
    }

    // ------------------------------------------------------------------ joining and what it holds
    private static void bankJoinsAnyShape(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity low = bank(b, A), side = bank(b, A.east()), high = bank(b, A.east().above()), far = bank(b, A.offset(3, 0, 0));
        b.same(low.joined(), 3, "blocks in an L");
        b.same(high.energyAt(null).capacity(), 3 * ONE, "room in it");
        side.energy().insert(50_000_001, true);
        b.same(low.energyAt(Direction.WEST).stored(), 50_000_001, "energy seen from another block");
        b.same(far.joined(), 1, "blocks in the one that stands apart");
        // One block in the gap makes all of them one.
        far.energy().insert(7, true);
        BankEntity link = bank(b, A.east(2));
        b.same(link.joined(), 5, "blocks once the gap is closed");
        b.same(link.energy().stored(), 50_000_008, "energy of both");
        h.succeed();
    }

    private static void bankFromOldSaveKeepsCharge(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.east());
        CompoundTag old = new CompoundTag();
        old.putLong("energy", 12_345_678);
        load(b, old).into(one);
        CompoundTag full = new CompoundTag();
        full.putLong("energy", ONE);
        load(b, full).into(two);
        b.same(one.energy().stored(), 12_345_678 + ONE, "energy of two banks from before they joined up");
        b.same(two.joined(), 2, "blocks");
        h.succeed();
    }

    private static void bankOldBlockStateLoads(GameTestHelper h) {
        Bench b = new Bench(h);
        var saved = com.google.gson.JsonParser.parseString("{\"Name\":\"siliconics:battery_bank\",\"Properties\":{\"charge\":\"3\",\"facing\":\"east\",\"lit\":\"false\"}}");
        BlockState state = BlockState.CODEC.parse(JsonOps.INSTANCE, saved).resultOrPartial().orElse(Blocks.AIR.defaultBlockState());
        b.check(state.is(Energy.BANK.get()), "a bank with lit bars loads as " + state);
        h.succeed();
    }

    private static void bankLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        List<BankEntity> row = box(b, A, 5, 1, 1);
        long all = 33_333_337;
        row.getFirst().energy().insert(all, true);
        BankEntity middle = row.get(2);
        BlockState state = middle.getBlockState();
        h.getLevel().removeBlock(middle.getBlockPos(), false);
        long carried = charge(drop(b, state, middle));
        b.check(carried >= all / 5 && carried <= all / 5 + 1, "the item carries " + carried);
        b.same(row.get(0).joined(), 2, "blocks left of the gap");
        b.same(row.get(4).joined(), 2, "blocks right of it");
        b.same(row.get(0).energy().stored() + row.get(4).energy().stored() + carried, all, "energy in all the pieces");
        // Taken out of the world and put back from its saved data, as when its chunk is unloaded and loaded.
        BankEntity gone = row.get(1);
        BlockPos at = gone.getBlockPos();
        BlockState there = gone.getBlockState();
        CompoundTag saved = gone.saveWithFullMetadata(h.getLevel().registryAccess());
        h.getLevel().removeBlockEntity(at);
        BankEntity back = (BankEntity) BlockEntity.loadStatic(at, there, saved, h.getLevel().registryAccess());
        h.getLevel().setBlockEntity(back);
        b.networks().attach(back);
        b.same(row.get(0).joined(), 2, "blocks once it was loaded");
        b.same(row.get(0).energy().stored() + row.get(4).energy().stored() + carried, all, "energy once it was loaded");
        h.succeed();
    }

    private static void bankMovedByAnotherModKeepsCharge(GameTestHelper h) {
        Bench b = new Bench(h);
        List<BankEntity> row = box(b, A, 3, 1, 1);
        row.getFirst().energy().insert(10_000_001, true);
        BankEntity end = row.get(2);
        CompoundTag data = end.saveWithFullMetadata(h.getLevel().registryAccess());
        h.getLevel().removeBlockEntity(end.getBlockPos());
        h.setBlock(A.east(2), Blocks.AIR);
        BankEntity there = bank(b, A.offset(0, 0, 6));
        load(b, data).into(there);
        b.same(row.getFirst().energy().stored() + there.energy().stored(), 10_000_001, "energy here and there");
        b.check(there.energy().stored() > 3_000_000, "the moved block took " + there.energy().stored());
        h.succeed();
    }

    private static void bankPlacedFromItemAddsCharge(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        one.energy().insert(8_000_000, true);
        ItemStack item = Bench.stack("battery_bank", 1);
        item.set(Energy.CHARGE.get(), 3_000_001L);
        BankEntity two = bank(b, A.east());
        // Something beside it asked for its energy before the item was read.
        b.same(two.energy().stored(), 8_000_000, "energy before");
        two.applyComponentsFromItemStack(item);
        b.same(one.energy().stored(), 11_000_001, "energy of both");
        two.applyComponentsFromItemStack(item);
        b.same(one.energy().stored(), 11_000_001, "energy once the same item was read twice");
        h.succeed();
    }

    private static void bankSavedInUseKeepsAll(GameTestHelper h) {
        Bench b = new Bench(h);
        List<BankEntity> cube = box(b, A, 2, 2, 2);
        cube.getFirst().energy().insert(100_000_003, true);
        take(cube.get(3), Direction.UP, 12_345);
        long sum = 0;
        for (BankEntity e : cube) sum += e.saveWithoutMetadata(h.getLevel().registryAccess()).getLongOr("energy", 0);
        b.same(sum, 100_000_003 - 12_345, "energy in what was saved");
        // Moving on after one block was saved must not change what the rest adds up to.
        give(cube.get(5), Direction.UP, 777);
        sum = 0;
        for (BankEntity e : cube) sum += e.saveWithoutMetadata(h.getLevel().registryAccess()).getLongOr("energy", 0);
        b.same(sum, 100_000_003 - 12_345 + 777, "energy in what was saved next");
        h.succeed();
    }

    // ------------------------------------------------------------------ limits
    private static void bankLimitIsForAllSides(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.east());
        one.energy().insert(ONE, true);
        b.same(take(one, Direction.WEST, rate() * 3 / 2), rate() * 3 / 2, "FE through one side");
        b.same(take(two, Direction.EAST, 2 * rate()), rate() / 2, "FE through another in the same tick");
        b.same(take(two, Direction.UP, 30_000), 0, "FE through a third");
        b.same(give(one, Direction.UP, 1_000_000), 2 * rate(), "FE it takes in a tick");
        b.same(give(two, Direction.UP, 1_000_000), 0, "FE more in the same tick");
        h.runAfterDelay(1, () -> {
            b.same(take(two, Direction.UP, 1_000_000), 2 * rate(), "FE in the next tick");
            h.succeed();
        });
    }

    /** A pipe that serves two sides in one transaction must not be promised the same energy twice. */
    private static void bankPromisesEnergyOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.east());
        b.check(one.energyAt(Direction.UP).held() != null && one.energyAt(Direction.UP).held() == two.energyAt(Direction.WEST).held(), "two sides of one bank keep their promises apart");
        one.energy().insert(1_000, true);
        EnergyPort left = Platform.GET.neighbour(h.getLevel(), one.getBlockPos(), Direction.WEST).energy(), right = Platform.GET.neighbour(h.getLevel(), two.getBlockPos(), Direction.EAST).energy();
        b.check(left != null && right != null, "the bank offers nothing to pipes");
        b.same(left.extract(700, true) + right.extract(700, true), 1_000, "FE given through two sides");
        b.same(one.energy().stored(), 0, "FE left");
        h.succeed();
    }

    private static void bankCountsOnceOnTheGrid(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.east()), three = bank(b, A.east(2));
        BlockPos pc = A.offset(1, 0, 8);
        var computer = b.computer(pc);
        b.fine(b.cable(CableType.POWER, -1, A, Direction.SOUTH, pc, Direction.WEST));
        b.fine(b.cable(CableType.POWER, -1, A.east(2), Direction.SOUTH, pc, Direction.EAST));
        one.energy().insert(1_000_000, true);
        b.drain(computer);
        h.runAfterDelay(40, () -> {
            b.check(computer.power() > 0.99, "the computer is short of power: " + computer.power());
            int sources = 0;
            for (BankEntity e : List.of(one, two, three)) if (e.cell().source() != null) sources++;
            b.same(sources, 1, "sources in one bank");
            long before = one.energy().stored();
            h.runAfterDelay(20, () -> {
                long used = before - one.energy().stored(), wanted = Math.round(computer.wants() * 20 / 10);
                b.check(used > 0 && used <= wanted + 20, "it gave " + used + " FE where " + wanted + " were asked for");
                h.succeed();
            });
        });
    }

    private static void bankTakesAllOfADelivery(GameTestHelper h) {
        Bench b = new Bench(h);
        Generator source = (Generator) b.machine("generator", A.south(6), Direction.NORTH);
        BankEntity bank = bank(b, A);
        // Nearly full, so that the last of it has no room by the time it arrives.
        bank.energy().insert(ONE - 2_000, true);
        b.fine(b.cable(CableType.POWER, -1, A.south(6), Direction.NORTH, A, Direction.SOUTH));
        // It only takes fuel, so its charge comes the way it does from a saved world.
        CompoundTag charged = new CompoundTag();
        charged.putLong("energy", 10_000);
        source.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), charged));
        long[] held = {-1};
        h.onEachTick(() -> {
            long now = bank.energy().stored() + source.energyAt(null).stored();
            if (held[0] < 0) held[0] = now;
            // The grid keeps part of an FE between two ticks.
            b.check(Math.abs(now - held[0]) <= 1, "energy went from " + held[0] + " to " + now);
        });
        h.runAfterDelay(60, () -> {
            b.check(bank.energy().stored() > ONE - 2_000, "nothing arrived");
            h.succeed();
        });
    }

    /** Thirteen advanced blocks are what the fastest power card needs. */
    private static void bankFeedsBestCard(GameTestHelper h) {
        Bench b = new Bench(h);
        for (int x = 2; x < 15; x++) b.machine("advanced_battery_bank", new BlockPos(x, 2, 8), Direction.NORTH);
        BankEntity bank = b.entity(A, BankEntity.class);
        b.same(bank.joined(), 13, "blocks in the row");
        BlockPos to = A.south(6);
        CapacitorEntity target = (CapacitorEntity) b.machine("capacitor", to, Direction.NORTH);
        bank.energy().insert(4_000_000, true);
        b.fine(Laying.place(b.player, h.absolutePos(A.south()), Direction.NORTH, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        b.fine(Laying.place(b.player, h.absolutePos(to.north()), Direction.SOUTH, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        b.fine(b.cable(CableType.CAT6A, -1, A, Direction.SOUTH, to, Direction.NORTH));
        // Without a computer all cards work at a tenth of their speed.
        BlockPos pc = A.offset(4, 0, 4);
        b.computer(pc);
        b.fine(b.cable(pc, Direction.SOUTH, A, Direction.SOUTH));
        String[] four = {"stack_module", "stack_module", "stack_module", "stack_module"};
        CardsTests.fit(b, CardsTests.plate(b, A, Direction.SOUTH), CardsTests.card("advanced_power_card", CardsTests.mode(Mode.IMPORT), four));
        CardsTests.fit(b, CardsTests.plate(b, to, Direction.NORTH), CardsTests.card("advanced_power_card", CardsTests.mode(Mode.EXPORT), four));
        long[] last = {0, 0};
        h.onEachTick(() -> {
            long now = target.energy().stored();
            last[1] = Math.max(last[1], now - last[0]);
            last[0] = now;
        });
        h.runAfterDelay(20, () -> {
            b.same(last[1], 2_000_000, "FE moved in the best tick");
            b.same(target.energy().stored(), 4_000_000, "FE that arrived");
            b.same(bank.energy().stored(), 0, "FE left in the bank");
            h.succeed();
        });
    }

    private static void bankTiersStayApart(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity plain = bank(b, A), better = (BankEntity) b.machine("advanced_battery_bank", A.east(), Direction.NORTH);
        b.same(plain.joined(), 1, "blocks in the plain bank");
        b.same(better.energyAt(null).capacity(), 160_000_000, "FE an advanced one holds");
        better.energy().insert(1_000_000, true);
        b.same(take(better, Direction.UP, 1_000_000), 160_000, "FE it gives in a tick");
        // They still share a cable.
        BlockPos pc = A.offset(0, 0, 6);
        var computer = b.computer(pc);
        b.fine(b.cable(CableType.POWER, -1, A, Direction.SOUTH, pc, Direction.NORTH));
        b.drain(computer);
        h.runAfterDelay(40, () -> {
            b.check(computer.power() > 0.99, "the advanced bank does not reach the cable on the plain one: " + computer.power());
            b.same(plain.energy().stored(), 0, "energy that went over to the plain one");
            h.succeed();
        });
    }

    private static void bankOfMostBlocks(GameTestHelper h) {
        Bench b = new Bench(h);
        List<BankEntity> cube = box(b, new BlockPos(4, 2, 4), 8, 8, 8);
        b.same(cube.getFirst().joined(), 512, "blocks in the largest bank");
        b.same(cube.getLast().energyAt(null).capacity(), 512 * ONE, "FE it holds");
        cube.getFirst().energy().insert(1_000_000_000, true);
        BankEntity more = bank(b, new BlockPos(12, 2, 4));
        long rest = cube.stream().filter(e -> e.joined() == 512).findFirst().orElseThrow().energy().stored();
        BankEntity apart = more.joined() == 1 ? more : cube.stream().filter(e -> e.joined() == 1).findFirst().orElseThrow();
        b.same(rest + apart.energy().stored(), 1_000_000_000, "FE with one block too many");
        h.succeed();
    }

    // ------------------------------------------------------------------ redstone and settings
    private static void press(Bench b, BankEntity bank, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        b.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(bank.getBlockPos().above(2)));
        bank.open(b.player);
        b.check(b.player.containerMenu instanceof BankMenu, "the window did not open");
        Bench.press(b.player, action, extra);
        b.player.closeContainer();
    }

    private static void bankObeysRedstone(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.east());
        one.energy().insert(ONE, true);
        press(b, one, BankMenu.WHEN_OUT, buf -> {});
        b.same(take(two, Direction.UP, 100), 0, "FE without the signal it waits for");
        b.same(give(two, Direction.UP, 100), 100, "FE taken in, which needs no signal");
        h.setBlock(A.east(2), Blocks.REDSTONE_BLOCK);
        b.same(take(one, Direction.UP, 100), 100, "FE with a signal at the other block");
        press(b, two, BankMenu.WHEN_OUT, buf -> {});
        b.same(take(one, Direction.UP, 100), 0, "FE while a signal holds it off");
        h.setBlock(A.east(2), Blocks.AIR);
        b.same(take(one, Direction.UP, 100), 100, "FE once the signal is gone");
        press(b, two, BankMenu.WHEN_OUT, buf -> {});
        b.same(take(one, Direction.UP, 100), 0, "FE from a bank that never gives");
        h.succeed();
    }

    private static void bankComparatorReadsLevel(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A), two = bank(b, A.above());
        BlockPos reads = A.east();
        h.setBlock(reads.below(), Blocks.STONE);
        h.setBlock(reads, Blocks.COMPARATOR.defaultBlockState().setValue(net.minecraft.world.level.block.ComparatorBlock.FACING, Direction.WEST));
        h.startSequence()
                .thenExecuteAfter(15, () -> { b.check(!h.getBlockState(reads).getValue(net.minecraft.world.level.block.ComparatorBlock.POWERED), "a signal from an empty bank"); two.energy().insert(1, true); })
                .thenExecuteAfter(15, () -> {
                    b.check(h.getBlockState(reads).getValue(net.minecraft.world.level.block.ComparatorBlock.POWERED), "the comparator was not told");
                    b.same(signal(b, A), 1, "signal of one FE");
                    two.energy().insert(ONE - 1, true);
                    b.same(signal(b, A), 8, "signal of half a bank");
                    two.energy().insert(ONE - 1, true);
                    b.same(signal(b, A), 14, "signal with one FE missing");
                    one.energy().insert(1, true);
                    b.same(signal(b, A.above()), 15, "signal of a full bank");
                })
                .thenSucceed();
    }
    private static int signal(Bench b, BlockPos at) { return b.h.getBlockState(at).getAnalogOutputSignal(b.h.getLevel(), b.h.absolutePos(at), Direction.EAST); }

    private static void bankKeepsLimitsOfLarger(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity small = bank(b, A), large = box(b, A.east(2), 3, 1, 1).getFirst();
        small.energy().insert(ONE, true);
        large.energy().insert(ONE, true);
        press(b, small, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(11));
        press(b, large, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(2_222));
        BankEntity link = bank(b, A.east());
        b.same(link.joined(), 5, "blocks");
        b.same(take(small, Direction.UP, 1_000_000), 2_222, "FE under the limit of the larger bank");
        // A block that was never in a bank brings no settings, however small the bank is that it joins.
        BankEntity alone = bank(b, A.offset(0, 0, 5));
        alone.energy().insert(ONE, true);
        press(b, alone, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(5));
        BankEntity fresh = bank(b, A.offset(0, 0, 6));
        b.same(take(fresh, Direction.UP, 1_000), 5, "FE under a limit set before");
        h.succeed();
    }

    private static void bankLimitsSetOnScreen(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        one.energy().insert(ONE / 2, true);
        press(b, one, BankMenu.LIMIT_IN, buf -> buf.writeVarLong(300));
        b.same(give(one, Direction.UP, 1_000), 300, "FE in");
        // All of it now means all of it later too.
        press(b, one, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(rate()));
        BankEntity two = bank(b, A.east());
        b.same(take(two, Direction.UP, 1_000_000), 2 * rate(), "FE out after the bank grew");
        CompoundTag saved = one.saveWithoutMetadata(h.getLevel().registryAccess());
        BankEntity copy = bank(b, A.offset(0, 0, 5));
        load(b, saved).into(copy);
        b.same(give(copy, Direction.UP, 1_000), 300, "FE in after loading");
        h.succeed();
    }

    private static void bankUpgradeKeepsCharge(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack old = Bench.stack("battery_bank", 1);
        old.set(Energy.CHARGE.get(), 7_654_321L);
        ItemStack chip = Bench.stack("chip_elite", 1);
        CraftingInput grid = CraftingInput.of(3, 3, List.of(chip, ItemStack.EMPTY, chip, ItemStack.EMPTY, old, ItemStack.EMPTY, chip, ItemStack.EMPTY, chip));
        var recipe = h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel());
        b.check(recipe.isPresent(), "nothing is made of a bank and four elite chips");
        ItemStack made = recipe.get().value().assemble(grid);
        b.check(made.is(Energy.ADVANCED_BANK.get().asItem()), "it made " + made);
        b.same(charge(made), 7_654_321, "charge handed on");
        var cards = GuideRecipes.cards(h.getLevel().getServer(), false, Siliconics.id("advanced_battery_bank"));
        b.same(cards.size(), 1, "recipes in the guide");
        b.same(cards.getFirst().inputs().size(), 5, "things that the guide shows for it");
        h.succeed();
    }

    // ------------------------------------------------------------------ pushing
    private static long held(BlockEntity at) { return ((dev.siliconics.platform.Faces.Energy) at).energyAt(null).stored(); }

    private static void bankPushesInEqualShares(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        NasEntity left = (NasEntity) b.machine("nas_4", A.west(), Direction.NORTH), right = (NasEntity) b.machine("nas_4", A.east(), Direction.NORTH);
        press(b, one, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(100));
        one.energy().insert(1_000_000, true);
        h.runAfterDelay(10, () -> {
            b.check(held(left) > 0, "the machine beside the bank got nothing");
            b.check(Math.abs(held(left) - held(right)) <= 100, "one got " + held(left) + " and the other " + held(right));
            h.succeed();
        });
    }

    private static void bankPushesWithinItsLimit(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        NasEntity nas = (NasEntity) b.machine("nas_4", A.west(), Direction.NORTH);
        press(b, one, BankMenu.LIMIT_OUT, buf -> buf.writeVarLong(100));
        one.energy().insert(1_000_000, true);
        long[] last = {one.energy().stored(), 0};
        h.onEachTick(() -> {
            last[1] += take(one, Direction.UP, 60);
            long now = one.energy().stored();
            b.check(last[0] - now <= 200, "it gave " + (last[0] - now) + " FE between two looks");
            last[0] = now;
        });
        h.runAfterDelay(20, () -> {
            // The pipe gets what it asks for, and the machine what is left of the limit.
            b.check(last[1] >= 60 * 18, "the pipe got only " + last[1]);
            b.check(1_000_000 - one.energy().stored() <= 100 * 21, "more than the limit went out: " + (1_000_000 - one.energy().stored()));
            b.check(held(nas) > 0, "the machine got nothing");
            press(b, one, BankMenu.WHEN_OUT, buf -> {});
            long stopped = one.energy().stored();
            h.runAfterDelay(5, () -> { b.same(one.energy().stored(), stopped, "energy while redstone holds it back"); h.succeed(); });
        });
    }

    private static void bankPushesIntoNoStore(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        BankEntity other = (BankEntity) b.machine("advanced_battery_bank", A.above(), Direction.NORTH);
        CapacitorEntity capacitor = (CapacitorEntity) b.machine("capacitor", A.west(), Direction.NORTH);
        Generator generator = (Generator) b.machine("generator", A.east(), Direction.NORTH);
        b.machine("entangled_link", A.north(), Direction.NORTH);
        one.energy().insert(5_000_000, true);
        h.runAfterDelay(30, () -> {
            b.same(other.energy().stored(), 0, "energy in the other bank");
            b.same(capacitor.energy().stored(), 0, "energy in the capacitor");
            b.same(held(generator), 0, "energy in the generator");
            b.same(one.energy().stored(), 5_000_000, "energy left");
            h.succeed();
        });
    }

    private static void bankDoesNotPushBack(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        TowerCase tower = (TowerCase) b.machine("tower_case", A.west(), Direction.NORTH);
        one.energy().insert(1_000_000, true);
        // As if a battery of another mod stood there, which also gives.
        b.same(give(one, Direction.WEST, 10), 10, "FE that came in from the west");
        h.runAfterDelay(20, () -> {
            b.same(held(tower), 0, "energy that went back");
            h.runAfterDelay(40, () -> {
                b.check(held(tower) > 0, "the side stayed closed after it stopped giving");
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ the look
    private static void bankShowsOneLevel(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity low = bank(b, A), foot = bank(b, A.east()), top = bank(b, A.east().above());
        BlockState before = top.getBlockState();
        h.startSequence()
                .thenExecuteAfter(12, () -> {
                    b.same(low.panes().size(), 3, "windows of the low block, whose east side is covered");
                    b.same(low.lit() + top.lit(), 0, "rows of an empty bank");
                    top.energy().insert(3 * ONE / 2, true);
                })
                .thenExecuteAfter(12, () -> {
                    // 24 rows from the lowest pane to the highest, of which twelve over the four of the edge.
                    b.same(low.lit(), 16, "rows of the low block at half");
                    b.same(foot.lit(), 16, "rows of the foot at half");
                    b.same(top.lit(), 0, "rows of the top at half");
                    top.energy().insert(ONE * 3, true);
                })
                .thenExecuteAfter(12, () -> {
                    b.same(low.lit(), Windows.UNDER, "rows of the low block when full");
                    b.same(top.lit(), 12, "rows of the top when full");
                    b.check(top.getBlockState() == before && h.getBlockState(A.east().above()) == before, "the block state changed, which rebuilds the chunk");
                })
                .thenSucceed();
    }

    private static void bankWindowMovesWithTheWall(GameTestHelper h) {
        Bench b = new Bench(h);
        BankEntity one = bank(b, A);
        h.startSequence()
                .thenExecuteAfter(5, () -> { b.check(Windows.pane(1, 1).equals(one.panes().get(Side.SOUTH)), "a lone block shows " + one.panes()); bank(b, A.east()); })
                .thenExecuteAfter(5, () -> { b.check(Windows.pane(2, 1).equals(one.panes().get(Side.SOUTH)), "the left of two shows " + one.panes()); h.setBlock(A.east(), Blocks.AIR); })
                .thenExecuteAfter(5, () -> b.check(Windows.pane(1, 1).equals(one.panes().get(Side.SOUTH)), "after the other was broken it shows " + one.panes()))
                .thenSucceed();
    }
}
