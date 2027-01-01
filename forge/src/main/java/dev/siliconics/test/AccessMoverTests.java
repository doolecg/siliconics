package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import dev.siliconics.Keys;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Pipes that trust what they were offered: one puts into the target first and takes from the source after, another takes
 * first and puts back what did not go. Both ends are Access plates of one network, where the two share its speed.
 */
public final class AccessMoverTests {
    private static final BlockPos COMPUTER = new BlockPos(5, 1, 10), SWITCH = new BlockPos(5, 1, 13), INJECTOR = new BlockPos(1, 1, 13),
            FROM = new BlockPos(5, 1, 17), INTO = new BlockPos(12, 1, 13);
    private static final int STORED = 2_000;

    private AccessMoverTests() {}

    public static void register() {
        SharedGameTests.add("accessMoverItems", 200, h -> items(h));
        SharedGameTests.add("accessMoverFluids", 200, h -> fluids(h));
        SharedGameTests.add("accessTakeAndPutBack", 100, AccessMoverTests::putBack);
        SharedGameTests.add("accessMoverKeepsToSpeed", 300, h -> speed(h, false));
        SharedGameTests.add("accessMoverKeepsToSpeedOnOnePlate", 300, h -> speed(h, true));
        SharedGameTests.add("accessMoverAsksEverySlotFirst", 200, h -> everySlot(h, false));
        SharedGameTests.add("accessMoverAsksEveryTankFirst", 200, h -> everySlot(h, true));
    }

    private record Rig(Bench b, Computer computer, PortPlate from, PortPlate into) {
        ServerLevel level() { return b.h.getLevel(); }
        long count(ResKey key) { return b.network(computer).count(key); }
        IItemHandler items(PortPlate p) {
            return level().getBlockEntity(p.cable.getBlockPos()).getCapability(ForgeCapabilities.ITEM_HANDLER, p.direction()).orElse(null);
        }
        IFluidHandler fluids(PortPlate p) {
            return level().getBlockEntity(p.cable.getBlockPos()).getCapability(ForgeCapabilities.FLUID_HANDLER, p.direction()).orElse(null);
        }
    }

    /** A computer with a slow drive, a switch that an injector feeds, and a slow cable from it to each of two plates. */
    private static Rig rig(GameTestHelper h, String card) { return rig(h, card, 4); }
    private static Rig rig(GameTestHelper h, String card, int modules) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "hdd");
        h.setBlock(FROM, Blocks.CHEST);
        h.setBlock(INTO, Blocks.CHEST);
        b.machine("switch_8", SWITCH, Direction.NORTH);
        b.machine("power_injector", INJECTOR, Direction.NORTH);
        b.fine(b.cable(INJECTOR, Direction.EAST, SWITCH, Direction.WEST));
        b.fine(b.cable(COMPUTER, Direction.SOUTH, SWITCH, Direction.NORTH));
        b.fine(b.cable(SWITCH, Direction.SOUTH, FROM, Direction.NORTH));
        b.fine(b.cable(SWITCH, Direction.EAST, INTO, Direction.WEST));
        PortPlate from = CardsTests.plate(b, FROM, Direction.NORTH), into = CardsTests.plate(b, INTO, Direction.WEST);
        for (PortPlate p : List.of(from, into)) CardsTests.fit(b, p, CardsTests.card(card, CardsTests.mode(Mode.ACCESS), Collections.nCopies(modules, "stack_module").toArray(String[]::new)));
        h.onEachTick(() -> {
            b.energy(COMPUTER);
            b.energy(INJECTOR);
        });
        return new Rig(b, c, from, into);
    }

    private static ResKey water(GameTestHelper h) { return Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY); }

    private static void store(Rig r, ResKey key, long amount) {
        r.b.same(r.b.network(r.computer).insert(null, 0, key, amount, true), amount, "stored at the start");
    }

    private static void items(GameTestHelper h) {
        Rig r = rig(h, "item_card");
        ResKey stone = r.b.key("minecraft:stone");
        long[] moved = {0}, most = {STORED};
        h.runAfterDelay(5, () -> store(r, stone, STORED));
        for (int t = 20; t < 120; t++) h.runAfterDelay(t, () -> {
            moved[0] += moveFromSlot(r.items(r.from), r.items(r.into));
            most[0] = Math.max(most[0], r.count(stone));
        });
        h.runAfterDelay(125, () -> {
            LogUtils.getLogger().info("Access items: moved {}, stored {} before and {} after, {} at most", moved[0], STORED, r.count(stone), most[0]);
            r.b.check(moved[0] > 0, "nothing moved");
            r.b.same(r.count(stone), STORED, "stone after moving it from one plate to another");
            h.succeed();
        });
    }

    /** The calls of Nodeworks' item mover, in its order: ask the source, put into the target, take from the source. */
    private static long moveFromSlot(IItemHandler src, IItemHandler dst) {
        long moved = 0;
        for (int slot = 0; slot < src.getSlots(); slot++) {
            if (src.getStackInSlot(slot).isEmpty()) continue;
            while (true) {
                var offered = src.extractItem(slot, Integer.MAX_VALUE, true);
                if (offered.isEmpty()) break;
                int inserted = offered.getCount() - ItemHandlerHelper.insertItemStacked(dst, offered.copy(), false).getCount();
                if (inserted <= 0) break;
                int taken = src.extractItem(slot, inserted, false).getCount();
                moved += inserted;
                if (taken < inserted || inserted < offered.getCount() || offered.getCount() < offered.getMaxStackSize()) break;
            }
        }
        return moved;
    }

    private static void fluids(GameTestHelper h) {
        Rig r = rig(h, "fluid_card");
        ResKey water = water(h);
        long stored = 1_000_000;
        long[] moved = {0}, most = {stored}, least = {stored};
        h.runAfterDelay(5, () -> store(r, water, stored));
        for (int t = 20; t < 120; t++) h.runAfterDelay(t, () -> {
            moved[0] += moveFluid(r.fluids(r.from), r.fluids(r.into));
            most[0] = Math.max(most[0], r.count(water));
            least[0] = Math.min(least[0], r.count(water));
        });
        h.runAfterDelay(125, () -> {
            LogUtils.getLogger().info("Access fluids: moved {}, stored {} before and {} after, between {} and {}", moved[0], stored, r.count(water), least[0], most[0]);
            r.b.check(moved[0] > 0, "nothing moved");
            r.b.same(r.count(water), stored, "water after moving it from one plate to another");
            h.succeed();
        });
    }

    /** Nodeworks' fluid mover: ask the target, drain the source, fill the target, put the rest back. */
    private static long moveFluid(IFluidHandler src, IFluidHandler dst) {
        long moved = 0;
        for (int tank = 0; tank < src.getTanks(); tank++) {
            FluidStack s = src.getFluidInTank(tank);
            if (s.isEmpty()) continue;
            int fits = dst.fill(s.copy(), IFluidHandler.FluidAction.SIMULATE);
            if (fits <= 0) continue;
            FluidStack drained = src.drain(withAmount(s, fits), IFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty()) continue;
            int filled = dst.fill(drained.copy(), IFluidHandler.FluidAction.EXECUTE);
            if (filled < drained.getAmount()) src.fill(withAmount(drained, drained.getAmount() - filled), IFluidHandler.FluidAction.EXECUTE);
            moved += filled;
        }
        return moved;
    }

    /**
     * A mover that simulates on every slot before it moves any, with several kinds on offer. In even ticks it then puts into
     * the target before it takes from the source, slot by slot; in odd ticks it takes all first and puts back what did not go.
     */
    private static void everySlot(GameTestHelper h, boolean fluid) {
        Rig r = rig(h, fluid ? "fluid_card" : "item_card");
        List<ResKey> keys = fluid ? List.of(water(h), Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, DataComponentPatch.EMPTY))
                : List.of(r.b.key("minecraft:stone"), r.b.key("minecraft:dirt"), r.b.key("minecraft:sand"));
        // Three kinds of items have to fit the small drive together.
        long stored = fluid ? 1_000_000 : STORED / 4;
        long[] moved = {0}, wrong = {0};
        h.runAfterDelay(5, () -> keys.forEach(key -> store(r, key, stored)));
        for (int t = 20; t < 120; t++) {
            boolean putFirst = t % 2 == 0;
            h.runAfterDelay(t, () -> {
                moved[0] += fluid ? everyTank(r.fluids(r.from), r.fluids(r.into), putFirst) : everySlot(r.items(r.from), r.items(r.into), putFirst);
                for (ResKey key : keys) wrong[0] = Math.max(wrong[0], Math.abs(r.count(key) - stored));
            });
        }
        h.runAfterDelay(125, () -> {
            LogUtils.getLogger().info("Access every {} first: moved {}, off by {} at most", fluid ? "tank" : "slot", moved[0], wrong[0]);
            r.b.check(moved[0] > 0, "nothing moved");
            r.b.same(wrong[0], 0, "gained or lost by moving from one plate to another");
            h.succeed();
        });
    }

    private static long everySlot(IItemHandler src, IItemHandler dst, boolean putFirst) {
        List<ItemStack> offers = new ArrayList<>();
        for (int slot = 0; slot < src.getSlots(); slot++) {
            ItemStack offer = src.extractItem(slot, Integer.MAX_VALUE, true);
            // The target is asked too, before anything moves.
            if (!offer.isEmpty()) offer = offer.copyWithCount(offer.getCount() - ItemHandlerHelper.insertItemStacked(dst, offer.copy(), true).getCount());
            offers.add(offer);
        }
        long moved = 0;
        if (putFirst) {
            for (int slot = 0; slot < offers.size(); slot++) {
                ItemStack offer = offers.get(slot);
                if (offer.isEmpty()) continue;
                int inserted = offer.getCount() - ItemHandlerHelper.insertItemStacked(dst, offer.copy(), false).getCount();
                if (inserted > 0) src.extractItem(slot, inserted, false);
                moved += inserted;
            }
            return moved;
        }
        List<ItemStack> taken = new ArrayList<>();
        for (int slot = 0; slot < offers.size(); slot++) {
            if (!offers.get(slot).isEmpty()) taken.add(src.extractItem(slot, offers.get(slot).getCount(), false));
        }
        for (ItemStack stack : taken) {
            ItemStack left = ItemHandlerHelper.insertItemStacked(dst, stack.copy(), false);
            moved += stack.getCount() - left.getCount();
            // What neither side takes is lost, and the counts show it.
            if (!left.isEmpty()) ItemHandlerHelper.insertItemStacked(src, left, false);
        }
        return moved;
    }

    private static long everyTank(IFluidHandler src, IFluidHandler dst, boolean putFirst) {
        List<FluidStack> offers = new ArrayList<>();
        for (int tank = 0; tank < src.getTanks(); tank++) {
            FluidStack held = src.getFluidInTank(tank);
            FluidStack offer = held.isEmpty() ? held : src.drain(held.copy(), IFluidHandler.FluidAction.SIMULATE);
            if (!offer.isEmpty()) offer = withAmount(offer, dst.fill(offer.copy(), IFluidHandler.FluidAction.SIMULATE));
            if (!offer.isEmpty()) offers.add(offer);
        }
        long moved = 0;
        if (putFirst) {
            for (FluidStack offer : offers) {
                int filled = dst.fill(offer.copy(), IFluidHandler.FluidAction.EXECUTE);
                if (filled > 0) src.drain(withAmount(offer, filled), IFluidHandler.FluidAction.EXECUTE);
                moved += filled;
            }
            return moved;
        }
        List<FluidStack> drained = new ArrayList<>();
        for (FluidStack offer : offers) drained.add(src.drain(offer.copy(), IFluidHandler.FluidAction.EXECUTE));
        for (FluidStack stack : drained) {
            if (stack.isEmpty()) continue;
            int filled = dst.fill(stack.copy(), IFluidHandler.FluidAction.EXECUTE);
            moved += filled;
            if (filled < stack.getAmount()) src.fill(withAmount(stack, stack.getAmount() - filled), IFluidHandler.FluidAction.EXECUTE);
        }
        return moved;
    }

    /** A mover that takes first and cannot place what it took puts it back in the same tick. */
    private static void putBack(GameTestHelper h) {
        Rig r = rig(h, "item_card");
        ResKey stone = r.b.key("minecraft:stone");
        h.runAfterDelay(5, () -> store(r, stone, STORED));
        h.runAfterDelay(20, () -> {
            IItemHandler src = r.items(r.from);
            var taken = src.extractItem(0, 64, false);
            r.b.check(!taken.isEmpty(), "nothing could be taken");
            var left = ItemHandlerHelper.insertItemStacked(src, taken.copy(), false);
            r.b.same(left.getCount(), 0, "stone the plate would not take back, of " + taken.getCount());
            r.b.same(r.count(stone), STORED, "stone after taking and putting back");
            h.succeed();
        });
    }

    /**
     * Over 200 ticks a mover gets no more through a plate than its card's speed allows. The card is the slowest there is, so
     * that it and not the drive sets the pace. On one plate the same card both puts and takes.
     */
    private static void speed(GameTestHelper h, boolean onePlate) {
        Rig r = rig(h, "item_card", 0);
        ResKey stone = r.b.key("minecraft:stone");
        long[] moved = {0};
        h.runAfterDelay(5, () -> store(r, stone, STORED));
        for (int t = 20; t < 220; t++) h.runAfterDelay(t, () -> moved[0] += moveFromSlot(r.items(r.from), r.items(onePlate ? r.from : r.into)));
        h.runAfterDelay(225, () -> {
            // Putting and taking both count, so on one plate only half as much gets through. One run may be taken early.
            long rate = dev.siliconics.automation.CardItem.perRun(r.from.card(0)), most = rate * 200 / (onePlate ? 2 : 1) + rate;
            LogUtils.getLogger().info("Access speed{}: moved {} in 200 ticks, the card allows {}", onePlate ? " on one plate" : "", moved[0], most);
            r.b.check(moved[0] >= most * 9 / 10 && moved[0] <= most, "moved " + moved[0] + " and the card allows " + most);
            r.b.same(r.count(stone), STORED, "stone after 200 ticks");
            h.succeed();
        });
    }

    private static FluidStack withAmount(FluidStack fluid, int amount) { return new FluidStack(fluid, amount); }
}
