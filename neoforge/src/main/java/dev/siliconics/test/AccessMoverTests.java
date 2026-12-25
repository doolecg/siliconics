package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import dev.siliconics.Keys;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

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
        SharedGameTests.add("accessMoverItems", 200, h -> items(h, false));
        SharedGameTests.add("accessMoverFluids", 200, h -> fluids(h, false));
        SharedGameTests.add("accessTakeAndPutBack", 100, AccessMoverTests::putBack);
        SharedGameTests.add("accessMoverKeepsToSpeed", 300, h -> speed(h, false));
        SharedGameTests.add("accessMoverKeepsToSpeedOnOnePlate", 300, h -> speed(h, true));
        SharedGameTests.add("accessMoverAsksEverySlotFirst", 200, h -> everySlot(h, false));
        SharedGameTests.add("accessMoverAsksEveryTankFirst", 200, h -> everySlot(h, true));
        if (ModList.get().isLoaded("nodeworks")) {
            SharedGameTests.add("nodeworksItems", 200, h -> items(h, true));
            SharedGameTests.add("nodeworksFluids", 200, h -> fluids(h, true));
        }
    }

    private record Rig(Bench b, Computer computer, PortPlate from, PortPlate into) {
        ServerLevel level() { return b.h.getLevel(); }
        long count(ResKey key) { return b.network(computer).count(key); }
        ResourceHandler<ItemResource> items(PortPlate p) { return level().getCapability(Capabilities.Item.BLOCK, p.cable.getBlockPos(), p.direction()); }
        ResourceHandler<FluidResource> fluids(PortPlate p) { return level().getCapability(Capabilities.Fluid.BLOCK, p.cable.getBlockPos(), p.direction()); }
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

    private static void items(GameTestHelper h, boolean real) {
        Rig r = rig(h, "item_card");
        ResKey stone = r.b.key("minecraft:stone");
        long[] moved = {0}, most = {STORED};
        Nodeworks mover = real ? new Nodeworks("getItemStorage", "moveItems") : null;
        h.runAfterDelay(5, () -> store(r, stone, STORED));
        for (int t = 20; t < 120; t++) h.runAfterDelay(t, () -> {
            moved[0] += mover != null ? mover.move(r) : moveFromSlot(r.items(r.from), r.items(r.into));
            most[0] = Math.max(most[0], r.count(stone));
        });
        h.runAfterDelay(125, () -> {
            LogUtils.getLogger().info("Access items{}: moved {}, stored {} before and {} after, {} at most", real ? " (Nodeworks)" : "", moved[0], STORED, r.count(stone), most[0]);
            r.b.check(moved[0] > 0, "nothing moved");
            r.b.same(r.count(stone), STORED, "stone after moving it from one plate to another");
            h.succeed();
        });
    }

    /** One call of a pipe in a transaction of its own, which is undone when the pipe only asks. */
    private static int one(boolean commit, ToIntFunction<Transaction> call) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = call.applyAsInt(tx);
            if (commit) tx.commit();
            return n;
        }
    }

    /** The calls of Nodeworks' item mover, in its order: ask the source, put into the target, take from the source. */
    private static long moveFromSlot(ResourceHandler<ItemResource> src, ResourceHandler<ItemResource> dst) {
        long moved = 0;
        for (int i = 0; i < src.size(); i++) {
            int slot = i;
            ItemResource what = src.getResource(slot);
            if (what.isEmpty()) continue;
            while (true) {
                int most = what.getMaxStackSize(), offered = one(false, tx -> src.extract(slot, what, most, tx));
                int inserted = offered <= 0 ? 0 : one(true, tx -> dst.insert(what, offered, tx));
                if (inserted <= 0) break;
                int taken = one(true, tx -> src.extract(slot, what, inserted, tx));
                moved += inserted;
                if (taken < inserted || inserted < offered || offered < most) break;
            }
        }
        return moved;
    }

    private static void fluids(GameTestHelper h, boolean real) {
        Rig r = rig(h, "fluid_card");
        ResKey water = water(h);
        long stored = 1_000_000;
        long[] moved = {0}, most = {stored}, least = {stored};
        Nodeworks mover = real ? new Nodeworks("getFluidStorage", "moveFluid") : null;
        h.runAfterDelay(5, () -> store(r, water, stored));
        for (int t = 20; t < 120; t++) h.runAfterDelay(t, () -> {
            moved[0] += mover != null ? mover.move(r) : moveFluid(r.fluids(r.from), r.fluids(r.into));
            most[0] = Math.max(most[0], r.count(water));
            least[0] = Math.min(least[0], r.count(water));
        });
        h.runAfterDelay(125, () -> {
            LogUtils.getLogger().info("Access fluids{}: moved {}, stored {} before and {} after, between {} and {}", real ? " (Nodeworks)" : "", moved[0], stored, r.count(water), least[0], most[0]);
            r.b.check(moved[0] > 0, "nothing moved");
            r.b.same(r.count(water), stored, "water after moving it from one plate to another");
            h.succeed();
        });
    }

    /** Nodeworks' fluid mover: ask the target, drain the source, fill the target, put the rest back. */
    private static long moveFluid(ResourceHandler<FluidResource> src, ResourceHandler<FluidResource> dst) {
        long moved = 0;
        for (int tank = 0; tank < src.size(); tank++) {
            FluidResource what = src.getResource(tank);
            if (what.isEmpty()) continue;
            int have = src.getAmountAsInt(tank), fits = one(false, tx -> dst.insert(what, have, tx));
            int drained = fits <= 0 ? 0 : one(true, tx -> src.extract(what, fits, tx));
            if (drained <= 0) continue;
            int filled = one(true, tx -> dst.insert(what, drained, tx));
            if (filled < drained) one(true, tx -> src.insert(what, drained - filled, tx));
            moved += filled;
        }
        return moved;
    }

    /**
     * A mover that asks about every slot before it moves any, with several kinds on offer. In even ticks it then puts into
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
                moved[0] += fluid ? everySlot(r.fluids(r.from), r.fluids(r.into), putFirst) : everySlot(r.items(r.from), r.items(r.into), putFirst);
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

    private record Offer<T>(int slot, T what, int amount) {}

    private static <T extends Resource> long everySlot(ResourceHandler<T> src, ResourceHandler<T> dst, boolean putFirst) {
        List<Offer<T>> offers = new ArrayList<>();
        for (int i = 0; i < src.size(); i++) {
            int slot = i;
            T what = src.getResource(slot);
            if (what.isEmpty()) continue;
            int out = one(false, tx -> src.extract(slot, what, Integer.MAX_VALUE, tx));
            // The target is asked too, before anything moves.
            int fits = out <= 0 ? 0 : one(false, tx -> dst.insert(what, out, tx));
            if (fits > 0) offers.add(new Offer<>(slot, what, fits));
        }
        long moved = 0;
        if (putFirst) {
            for (Offer<T> o : offers) {
                int inserted = one(true, tx -> dst.insert(o.what, o.amount, tx));
                if (inserted > 0) one(true, tx -> src.extract(o.slot, o.what, inserted, tx));
                moved += inserted;
            }
            return moved;
        }
        List<Offer<T>> taken = new ArrayList<>();
        for (Offer<T> o : offers) taken.add(new Offer<>(o.slot, o.what, one(true, tx -> src.extract(o.slot, o.what, o.amount, tx))));
        for (Offer<T> o : taken) {
            if (o.amount <= 0) continue;
            int inserted = one(true, tx -> dst.insert(o.what, o.amount, tx));
            moved += inserted;
            // What neither side takes is lost, and the counts show it.
            if (inserted < o.amount) one(true, tx -> src.insert(o.what, o.amount - inserted, tx));
        }
        return moved;
    }

    /** A mover that takes first and cannot place what it took puts it back in the same tick. */
    private static void putBack(GameTestHelper h) {
        Rig r = rig(h, "item_card");
        ResKey stone = r.b.key("minecraft:stone");
        h.runAfterDelay(5, () -> store(r, stone, STORED));
        h.runAfterDelay(20, () -> {
            ResourceHandler<ItemResource> src = r.items(r.from);
            ItemResource what = src.getResource(0);
            int taken = one(true, tx -> src.extract(0, what, 64, tx));
            r.b.check(taken > 0, "nothing could be taken");
            r.b.same(one(true, tx -> src.insert(what, taken, tx)), taken, "stone the plate took back");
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

    /** Nodeworks' own mover, by name, so that this class loads without the mod. */
    private static final class Nodeworks {
        private final Object service;
        private final Method storage, move;

        Nodeworks(String storageName, String moveName) {
            try {
                Class<?> type = Class.forName("damien.nodeworks.platform.NeoForgeStorageService");
                service = type.getConstructor().newInstance();
                storage = type.getMethod(storageName, ServerLevel.class, BlockPos.class, Direction.class);
                move = Arrays.stream(type.getMethods()).filter(m -> m.getName().equals(moveName)).findFirst().orElseThrow();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** One call for everything the source has. The filter is its first function and lets all through. */
        long move(Rig r) {
            try {
                Object[] args = new Object[move.getParameterCount()];
                args[0] = storage.invoke(service, r.level(), r.from.cable.getBlockPos(), r.from.direction());
                args[1] = storage.invoke(service, r.level(), r.into.cable.getBlockPos(), r.into.direction());
                Class<?> filter = move.getParameterTypes()[2];
                args[2] = Proxy.newProxyInstance(filter.getClassLoader(), new Class<?>[] {filter}, (self, called, in) -> switch (called.getName()) {
                    case "invoke" -> true;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == in[0];
                    default -> "all";
                });
                args[3] = Long.MAX_VALUE;
                return (long) move.invoke(service, args);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
