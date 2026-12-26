package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.ResourcePort;
import dev.siliconics.test.SharedGameTests;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Other mods' blocks that answer one thing when asked and do another. Whatever they do, every item must end up in a block or
 * on the ground, never nowhere.
 */
final class LyingHandlerTests {
    private LyingHandlerTests() {}

    static void register() {
        SharedGameTests.add("lyingInsertKeepsItems", 5, LyingHandlerTests::lyingInsertKeepsItems);
        SharedGameTests.add("extractGivingMoreKeepsItems", 5, LyingHandlerTests::extractGivingMoreKeepsItems);
        SharedGameTests.add("extractGivingOtherKeepsItems", 5, LyingHandlerTests::extractGivingOtherKeepsItems);
        SharedGameTests.add("insertHandingBackOtherKeepsItems", 5, LyingHandlerTests::insertHandingBackOtherKeepsItems);
        SharedGameTests.add("refusedPutBackIsDropped", 5, LyingHandlerTests::refusedPutBackIsDropped);
        SharedGameTests.add("lyingTankKeepsFluid", 5, LyingHandlerTests::lyingTankKeepsFluid);
        SharedGameTests.add("fillAllUndoesShortMachine", 5, LyingHandlerTests::fillAllUndoesShortMachine);
    }

    /** A block that takes fewer than it said it would. */
    private static final class TakesLess extends ItemStackHandler {
        private final int most;
        TakesLess(int most) { super(1); this.most = most; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (simulate) return ItemStack.EMPTY;
            int room = Math.max(0, most - getStackInSlot(slot).getCount());
            if (room == 0) return stack;
            ItemStack rest = super.insertItem(slot, stack.copyWithCount(Math.min(room, stack.getCount())), false);
            return stack.copyWithCount(stack.getCount() - Math.min(room, stack.getCount()) + rest.getCount());
        }
    }

    private static final class World {
        final GameTestHelper h;
        final Keys keys;
        final List<ItemStack> dropped = new ArrayList<>();
        World(GameTestHelper h) { this.h = h; keys = Keys.in(h.getLevel().registryAccess()); }
        HandlerPort port(ItemStackHandler handler) { return HandlerPort.items(handler, h.getLevel().registryAccess(), dropped::add); }
        ResKey key(ItemStack stack) { return keys.of(stack); }
        int count(Item item, ItemStackHandler... handlers) {
            int n = 0;
            for (ItemStackHandler handler : handlers) for (int i = 0; i < handler.getSlots(); i++) if (handler.getStackInSlot(i).is(item)) n += handler.getStackInSlot(i).getCount();
            for (ItemStack s : dropped) if (s.is(item)) n += s.getCount();
            return n;
        }
        void same(long got, long want, String what) { h.assertTrue(got == want, what + ": " + got + ", not " + want); }
    }

    private static ItemStackHandler holding(ItemStack... stacks) {
        ItemStackHandler handler = new ItemStackHandler(stacks.length);
        for (int i = 0; i < stacks.length; i++) handler.setStackInSlot(i, stacks[i]);
        return handler;
    }

    /** Moving into a block that took fewer than it promised leaves the rest where it was. */
    private static void lyingInsertKeepsItems(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler from = holding(new ItemStack(Items.IRON_INGOT, 64));
        TakesLess to = new TakesLess(10);
        long moved = w.port(from).move(w.port(to), k -> true, 64);
        w.same(moved, 10, "counted as moved");
        w.same(to.getStackInSlot(0).getCount(), 10, "in the block that lied");
        w.same(w.count(Items.IRON_INGOT, from, to), 64, "iron in all");
        h.succeed();
    }

    /** A block that gives out more than was asked: only what was asked is kept, the rest goes back. */
    private static void extractGivingMoreKeepsItems(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler from = new ItemStackHandler(1) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return super.extractItem(slot, simulate ? amount : amount * 2, simulate); }
        };
        from.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        ItemStackHandler to = new ItemStackHandler(1);
        long moved = w.port(from).take(k -> true, 10, (key, amount, commit) -> {
            long n = Math.min(amount, 10 - to.getStackInSlot(0).getCount());
            if (commit) to.insertItem(0, w.keys.stack(key, (int) n), false);
            return n;
        });
        w.same(moved, 10, "counted as moved");
        w.same(to.getStackInSlot(0).getCount(), 10, "in the sink");
        w.same(w.count(Items.IRON_INGOT, from, to), 64, "iron in all");
        h.succeed();
    }

    /** A block that gives out something other than was asked for: that goes back, and nothing else is counted. */
    private static void extractGivingOtherKeepsItems(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler from = new ItemStackHandler(2) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return super.extractItem(slot == 0 && !simulate ? 1 : slot, amount, simulate); }
        };
        from.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 32));
        from.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 32));
        ItemStackHandler to = new ItemStackHandler(4);
        long moved = w.port(from).move(w.port(to), k -> k.equals(w.key(new ItemStack(Items.IRON_INGOT))), 16);
        w.same(moved, 0, "iron counted as moved");
        w.same(w.count(Items.IRON_INGOT, from, to), 32, "iron in all");
        w.same(w.count(Items.GOLD_INGOT, from, to), 32, "gold in all");
        h.succeed();
    }

    /** A block that hands back something other than it was given is not trusted with it: that is dropped, not lost. */
    private static void insertHandingBackOtherKeepsItems(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler to = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : new ItemStack(Items.DIRT, 3);
            }
        };
        long in = w.port(to).insert(w.key(new ItemStack(Items.IRON_INGOT)), 5, true);
        w.same(in, 5, "taken");
        w.same(w.count(Items.DIRT), 3, "dirt dropped");
        h.succeed();
    }

    /** What came out and could not go on is put back, and dropped when the block will not take it back either. */
    private static void refusedPutBackIsDropped(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler from = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return super.extractItem(slot, simulate ? amount : amount * 2, simulate); }
        };
        from.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        long got = w.port(from).extract(w.key(new ItemStack(Items.IRON_INGOT)), 8, true);
        w.same(got, 8, "taken out");
        w.same(w.count(Items.IRON_INGOT, from) + got, 64, "iron in all, counting what was taken");
        w.same(w.dropped.size(), 1, "stacks dropped");
        h.succeed();
    }

    /** A tank that takes less than it said: only what went in is drawn from the source. */
    private static void lyingTankKeepsFluid(GameTestHelper h) {
        World w = new World(h);
        FluidTank tank = new FluidTank(10_000) {
            @Override public int fill(FluidStack resource, FluidAction action) {
                return action.simulate() ? resource.getAmount() : super.fill(resource.copyWithAmount(Math.min(100, resource.getAmount())), action);
            }
        };
        HandlerPort port = HandlerPort.fluids(tank, h.getLevel().registryAccess());
        ResKey water = w.keys.of(Fluids.WATER, DataComponentPatch.EMPTY);
        long[] source = {1_000};
        long moved = port.fill(water, 1_000, (key, amount, commit) -> {
            long n = Math.min(amount, source[0]);
            if (commit) source[0] -= n;
            return n;
        });
        w.same(moved, 100, "counted as moved");
        w.same(tank.getFluidAmount(), 100, "in the tank");
        w.same(source[0], 900, "left in the source");
        h.succeed();
    }

    /** When one of several machines falls short after all, what went into the others is taken back out. */
    private static void fillAllUndoesShortMachine(GameTestHelper h) {
        World w = new World(h);
        ItemStackHandler fine = new ItemStackHandler(1);
        TakesLess short_ = new TakesLess(2);
        List<ResourcePort> machines = List.of(w.port(fine), w.port(short_));
        // Asked first, both say yes to everything; put in for real, the iron fills the first and the second takes only 2 gold.
        boolean all = machines.getFirst().fillAll(machines, List.of(),
                List.of(new ResAmount(w.key(new ItemStack(Items.IRON_INGOT)), 4), new ResAmount(w.key(new ItemStack(Items.GOLD_INGOT)), 4)));
        h.assertTrue(!all, "a machine that took 2 of 4 was counted as filled");
        w.same(w.count(Items.IRON_INGOT, fine), 0, "iron left in the first machine");
        w.same(w.count(Items.GOLD_INGOT, short_), 0, "gold left in the short machine");
        h.succeed();
    }
}
