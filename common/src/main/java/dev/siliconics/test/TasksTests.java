package dev.siliconics.test;

import dev.siliconics.automation.Crontab;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.Side;
import dev.siliconics.core.cron.Clock;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Network;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The jobs of a computer. */
final class TasksTests {
    private static final BlockPos A = new BlockPos(4, 2, 4), B = new BlockPos(4, 2, 9), C = new BlockPos(9, 2, 4);

    private TasksTests() {}

    static void register() {
        SharedGameTests.add("taskNeedsRightsOfItsOwner", 160, TasksTests::taskNeedsRightsOfItsOwner);
        SharedGameTests.add("taskMovesBothWays", 120, TasksTests::taskMovesBothWays);
        SharedGameTests.add("taskStaysOnItsNetwork", 120, TasksTests::taskStaysOnItsNetwork);
        SharedGameTests.add("taskFollowsTheClock", 160, TasksTests::taskFollowsTheClock);
        SharedGameTests.add("taskChainsAndConditions", 100, TasksTests::taskChainsAndConditions);
        SharedGameTests.add("taskAnswersSignals", 120, TasksTests::taskAnswersSignals);
        SharedGameTests.add("taskKeepsStock", 160, TasksTests::taskKeepsStock);
        SharedGameTests.add("tasksAreKept", 60, TasksTests::tasksAreKept);
        SharedGameTests.add("idleTasksCostNothing", 140, TasksTests::idleTasksCostNothing);
    }

    private static void put(GameTestHelper h, BlockPos at, Block block) { h.setBlock(at, block); }
    private static Container chest(GameTestHelper h, BlockPos at) { return (Container) h.getBlockEntity(at, BlockEntity.class); }
    private static PortPlate plate(Bench b, BlockPos block, Direction side) {
        CableEntity c = b.bundle(block.relative(side));
        for (Side s : Side.ALL) if (c != null && c.part(s) instanceof PortPlate p && p.target().equals(b.h.absolutePos(block))) return p;
        throw new IllegalStateException("no plate at " + block);
    }
    /** A computer with a chest south of it, whose plate is called {@code chest}. */
    private static Computer setUp(Bench b) {
        Computer c = b.computer(A, "ssd");
        put(b.h, B, Blocks.CHEST);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        plate(b, B, Direction.NORTH).device().rename("Chest");
        b.h.onEachTick(() -> b.energy(A));
        return c;
    }
    private static void store(Bench b, Computer c, String item, int n) {
        Network net = b.network(c);
        b.same(net.insert(null, 0, b.key(item), n, true), n, "stored " + item);
    }
    private static void run(Computer c, int line, String text) {
        c.tasks().write(line, text);
        c.tasks().run(line);
    }
    private static void state(Bench b, Computer c, int line, Crontab.State wanted) {
        b.check(c.tasks().state(line) == wanted, "job " + (line + 1) + " is " + c.tasks().state(line) + ", log " + c.tasks().log());
    }

    private static void taskMovesBothWays(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:iron_ingot", 40);
            run(c, 0, "every 72000 ticks do\nmove 24 iron_ingot from store to chest");
        });
        h.runAfterDelay(40, () -> {
            b.same(chest(h, B).countItem(Items.IRON_INGOT), 24, "iron in the chest");
            b.same(b.network(c).count(b.key("minecraft:iron_ingot")), 16, "iron stored");
            state(b, c, 0, Crontab.State.DONE);
            run(c, 1, "every 72000 ticks do\nmove all #ingots from chest to store");
            run(c, 2, "every 72000 ticks do\nmove gold_ingot from chest to store");
        });
        h.runAfterDelay(100, () -> {
            b.same(b.network(c).count(b.key("minecraft:iron_ingot")), 40, "iron stored again");
            state(b, c, 1, Crontab.State.DONE);
            state(b, c, 2, Crontab.State.FAILED);
            h.succeed();
        });
    }

    private static void taskNeedsRightsOfItsOwner(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        CardsTests.join(new Bench(h), plate(b, B, Direction.NORTH).device(), A.east(8));
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:iron_ingot", 40);
            CardsTests.lock(b, c, Right.VIEW, Right.REWIRE);
            run(c, 0, "every 72000 ticks do\nmove 24 iron_ingot from store to chest");
            run(c, 1, "every 72000 ticks do\ncraft 4 stick");
        });
        h.runAfterDelay(50, () -> {
            state(b, c, 0, Crontab.State.FAILED);
            state(b, c, 1, Crontab.State.FAILED);
            b.same(b.network(c).count(b.key("minecraft:iron_ingot")), 40, "iron stored");
            CardsTests.lock(b, c, Right.REWIRE, Right.TAKE);
            run(c, 2, "every 72000 ticks do\nmove 24 iron_ingot from store to chest");
        });
        h.runAfterDelay(110, () -> {
            b.same(chest(h, B).countItem(Items.IRON_INGOT), 24, "iron in the chest");
            h.succeed();
        });
    }

    private static void taskStaysOnItsNetwork(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        put(h, B.east(2), Blocks.CHEST);
        Computer other = b.computer(C, "ssd");
        b.fine(b.cable(C, Direction.SOUTH, B.east(2), Direction.NORTH));
        h.onEachTick(() -> b.energy(C));
        h.runAfterDelay(5, () -> {
            plate(b, B.east(2), Direction.NORTH).device().rename("far");
            run(c, 0, "every 72000 ticks do\nmove 8 iron_ingot from store to far");
        });
        h.runAfterDelay(30, () -> {
            // The far chest is on another network, so this one has no such host.
            state(b, c, 0, Crontab.State.FAILED);
            b.check(other.tasks().hosts().contains("far") && !c.tasks().hosts().contains("far"), "hosts leak between networks");
            h.succeed();
        });
    }

    private static void taskFollowsTheClock(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:iron_ingot", 64);
            c.tasks().write(0, "every 10 ticks do\nmove 1 iron_ingot from store to chest");
            c.tasks().write(1, "every 2 seconds do\nmove 1 iron_ingot from store to chest\nend");
            c.tasks().write(2, "every hour do\necho tick");
            c.tasks().write(3, "every week on day 3 at 18:30 do\necho tock");
        });
        h.runAfterDelay(106, () -> {
            // Ten lots of ten ticks, and two of two seconds.
            int n = chest(h, B).countItem(Items.IRON_INGOT);
            b.check(n >= 11 && n <= 13, n + " runs in 100 ticks");
            // Every hour means on the hour of the world's clock, whenever the job was written. The clock may stand on the
            // hour itself, when the job is due in this tick and has not yet moved on to the next one.
            long next = c.tasks().next(2);
            b.check(next >= c.tasks().clock() && next - c.tasks().clock() <= Clock.HOUR && next % Clock.HOUR == 0, "the next hour is " + next);
            Clock.Moment day = Clock.at(c.tasks().next(3));
            b.check(day.hour() == 18 && day.minute() == 30 && day.dayOfWeek() == 3, "the next week is " + day);
            h.succeed();
        });
    }

    private static void taskChainsAndConditions(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:iron_ingot", 8);
            run(c, 0, "every 72000 ticks do\nif iron_ingot >= 8 then\nmove 8 iron_ingot from store to chest\nif worked then\nwarn Out of iron\nend\nend\nend");
            run(c, 1, "every 72000 ticks do\nmove gold_ingot from store to chest\nif worked then\nwarn never\nelse\nkeep 1 gold_ingot in chest\nend\nend");
            run(c, 2, "every 72000 ticks do\nif gold_ingot > 0 then\nwarn never\nelse\necho no gold\nend");
            run(c, 3, "every 72000 ticks do\nmove gold_ingot from store to chest\necho still here");
        });
        h.runAfterDelay(60, () -> {
            b.same(chest(h, B).countItem(Items.IRON_INGOT), 8, "iron in the chest");
            b.same(c.tasks().warnings().size(), 1, "warnings");
            b.check(c.tasks().warnings().getFirst().getString().equals("Out of iron"), "wrong warning");
            b.check(c.warnings().stream().anyMatch(w -> w.text().getString().equals("Out of iron")), "the warning monitor does not hear of it");
            b.check(c.tasks().log().stream().anyMatch(e -> e.job() == 4 && e.text().getString().equals("still here")), "a job must go on after a failure");
            state(b, c, 1, Crontab.State.FAILED);
            state(b, c, 2, Crontab.State.DONE);
            h.succeed();
        });
    }

    private static void taskAnswersSignals(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        BlockPos lamp = B.east();
        put(h, lamp, Blocks.REDSTONE_LAMP);
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:iron_ingot", 8);
            c.tasks().write(0, "when signal chest do\nmove 1 iron_ingot from store to chest");
        });
        h.runAfterDelay(20, () -> {
            b.same(chest(h, B).countItem(Items.IRON_INGOT), 0, "iron before a signal");
            put(h, B.south(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(50, () -> {
            b.same(chest(h, B).countItem(Items.IRON_INGOT), 1, "iron after one signal");
            put(h, B.south(), Blocks.AIR);
            run(c, 1, "every 72000 ticks do\nsignal chest on");
        });
        h.runAfterDelay(65, () -> {
            b.same(plate(b, B, Direction.NORTH).signal(), 15, "signal of the plate");
            run(c, 2, "every 72000 ticks do\nsignal chest off");
        });
        h.runAfterDelay(80, () -> {
            b.same(plate(b, B, Direction.NORTH).signal(), 0, "signal switched off");
            h.succeed();
        });
    }

    private static void taskKeepsStock(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        h.runAfterDelay(5, () -> {
            store(b, c, "minecraft:torch", 64);
            chest(h, B).setItem(0, new ItemStack(Items.TORCH, 4));
            c.tasks().write(0, "every 1 second do\nkeep 16 torch in chest");
            run(c, 1, "every 72000 ticks do\ncraft 4 stick");
        });
        h.runAfterDelay(50, () -> {
            b.same(chest(h, B).countItem(Items.TORCH), 16, "torches");
            // Without a recipe it says so and does not hang.
            state(b, c, 1, Crontab.State.FAILED);
            chest(h, B).clearContent();
        });
        h.runAfterDelay(100, () -> {
            b.same(chest(h, B).countItem(Items.TORCH), 16, "torches topped up");
            h.succeed();
        });
    }

    private static void tasksAreKept(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        h.runAfterDelay(5, () -> {
            c.tasks().write(0, "when computer starts do\necho hello");
            c.tasks().write(7, "# a note");
            c.tasks().write(4, "every day do\nmvoe 1 stick from store to chest");
            state(b, c, 4, Crontab.State.BROKEN);
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, h.getLevel().registryAccess());
            c.save(out);
            Crontab copy = new Crontab(c);
            copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, h.getLevel().registryAccess(), out.buildResult()));
            copy.insert(c.os(), false);
            for (int i = 0; i < Crontab.JOBS; i++) b.check(copy.text(i).equals(c.tasks().text(i)), "job " + (i + 1) + " came back as " + copy.text(i));
            b.check(copy.state(4) == Crontab.State.BROKEN, "a broken line must stay broken");
            c.restart();
        });
        h.runAfterDelay(40, () -> {
            b.check(c.tasks().log().stream().anyMatch(e -> e.text().getString().equals("hello")), "the job did not run after a reset");
            h.succeed();
        });
    }

    private static void idleTasksCostNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = setUp(b);
        long[] before = {0};
        h.runAfterDelay(20, () -> {
            for (int i = 0; i < Crontab.JOBS; i++) c.tasks().write(i, "every 100 weeks do\nmove all * from chest to store");
        });
        h.runAfterDelay(30, () -> before[0] = b.network(c).runs());
        h.runAfterDelay(130, () -> {
            // Once a second for the computer, and now and then for the plate.
            long runs = b.network(c).runs() - before[0];
            b.check(runs <= 20, runs + " runs in 100 ticks with nothing due");
            h.succeed();
        });
    }
}
