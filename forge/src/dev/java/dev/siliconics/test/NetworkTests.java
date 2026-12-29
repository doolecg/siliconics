package dev.siliconics.test;

import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Hardware;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.LevelResource;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Network;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

final class NetworkTests {
    private NetworkTests() {}

    static void register() {
        SharedGameTests.add("fullShulkerReturnsUnchanged", 60, NetworkTests::fullShulkerReturnsUnchanged);
        SharedGameTests.add("itemsSurviveRestart", 60, NetworkTests::itemsSurviveRestart);
        SharedGameTests.add("unloadedHalfPausesSafely", 80, NetworkTests::unloadedHalfPausesSafely);
        SharedGameTests.add("idleNetworkDoesNoWork", 120, NetworkTests::idleNetworkDoesNoWork);
        SharedGameTests.add("wrongPartRefused", 40, NetworkTests::wrongPartRefused);
        SharedGameTests.add("removingDriveKeepsContents", 60, NetworkTests::removingDriveKeepsContents);
        SharedGameTests.add("swapWhileRunningIsSafe", 80, NetworkTests::swapWhileRunningIsSafe);
        SharedGameTests.add("pulledRamShutsDown", 60, NetworkTests::pulledRamShutsDown);
        SharedGameTests.add("shortPowerSlows", 80, NetworkTests::shortPowerSlows);
        SharedGameTests.add("noPowerStops", 80, NetworkTests::noPowerStops);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private static void fullShulkerReturnsUnchanged(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        ItemStack box = Stacks.of(Items.SHULKER_BOX);
        ItemStack sword = Stacks.of(Items.DIAMOND_SWORD);
        sword.setStackDisplayName("Nine \"lives\" {x:1}");
        List<ItemStack> inside = new java.util.ArrayList<>();
        for (int i = 0; i < 27; i++) inside.add(i % 2 == 0 ? sword.copy() : Stacks.of(Items.STONE, 1 + i));
        Stacks.set(box, DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            ResKey key = b.key(box);
            b.same(n.insert(null, 0, key, 1, true), 1, "boxes stored");
            b.same(n.extract(null, 0, key, 1, true), 1, "boxes returned");
            b.check(ItemStack.areItemStacksEqual(box, dev.siliconics.Keys.in(Levels.registryAccess(h.getLevel())).stack(key, 1)), "the box changed");
            h.succeed();
        });
    }

    private static void itemsSurviveRestart(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd"), other = b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(5, () -> {
            b.same(b.network(c).insert(other, 0, b.key("minecraft:cobblestone"), 1_000, true), 16, "what a Cat5e run carries in one tick");
            h.runAfterDelay(2, () -> {
                // What a restart does: write the saved data, read it back, and open a new vault from it.
                var server = h.getLevel().getMinecraftServer();
                var overworld = Servers.overworld(server);
                Levels.getDataStorage(overworld).save();
                dev.siliconics.platform.Platform.GET.waitForSaves();
                var folder = Servers.getWorldPath(server, LevelResource.ROOT).resolve("data");
                var files = Acts.files(folder);
                java.util.UUID id = DriveItem.id(c.getStackInSlot(Computer.SATA));
                var drive = dev.siliconics.network.Storage.of(files).vault().drive(id);
                b.check(drive != null, "the drive was not saved");
                b.same(drive.count(b.key("minecraft:cobblestone")), 16, "items after a restart");
                h.succeed();
            });
        });
    }

    private static void unloadedHalfPausesSafely(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer near = b.computer(A, "ssd"), far = b.computer(B, "ssd");
        ResKey stone = b.key("minecraft:stone");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(5, () -> {
            b.check(b.network(near) == b.network(far), "the two computers are not in one network");
            // What a computer sends goes to the drives of the other one, so each holds some.
            long stored = b.network(near).insert(far, 0, stone, 30, true) + b.network(near).insert(near, 0, stone, 20, true);
            b.same(stored, 50, "items stored");
            b.networks().detach(far);
            h.runAfterDelay(3, () -> {
                long left = b.network(near).count(stone);
                b.check(left > 0 && left < stored, "with half unloaded the network shows " + left + " of " + stored);
                b.check(b.network(near).extract(null, 0, stone, 1_000, false) <= left, "more offered than can be reached");
                b.networks().attach(far);
                h.runAfterDelay(3, () -> {
                    b.same(b.network(near).count(stone), stored, "items after the other half came back");
                    h.succeed();
                });
            });
        });
    }

    private static void idleNetworkDoesNoWork(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.runAfterDelay(10, () -> {
            long before = b.network(c).runs();
            h.runAfterDelay(100, () -> {
                long runs = b.network(c).runs() - before;
                b.check(runs <= 6, "an idle computer was woken " + runs + " times in 5 seconds");
                h.succeed();
            });
        });
    }

    private static void wrongPartRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.check(!c.isItemValidForSlot(Computer.CPU, Bench.stack("ram_4", 1)), "RAM went in the CPU socket");
        b.check(!c.isItemValidForSlot(Computer.SATA, Bench.stack("nvme", 1)), "an M.2 drive went in a SATA bay");
        b.check(!c.isItemValidForSlot(Computer.M2, Bench.stack("ssd", 1)), "a SATA drive went in an M.2 slot");
        b.check(!c.isItemValidForSlot(Computer.SATA, Bench.stack("quantum_drive", 1)), "a quantum drive went in a warm case");
        b.check(c.isItemValidForSlot(Computer.M2, Bench.stack("nvme", 1)), "an M.2 drive was refused in its own slot");
        c.setInventorySlotContents(Computer.BOARD, Bench.stack("motherboard", 1));
        b.check(!c.isItemValidForSlot(Computer.CPU, Bench.stack("cpu_server", 1)), "a server CPU went on a basic board");
        b.check(!c.isItemValidForSlot(Computer.M2, Bench.stack("nvme", 1)), "a board without M.2 took an M.2 drive");
        h.succeed();
    }

    private static void removingDriveKeepsContents(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer a = b.computer(A, "ssd"), other = b.computer(B);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(a).insert(null, 0, stone, 50, true);
            ItemStack drive = a.decrStackSize(Computer.SATA, 1);
            b.same(Stacks.get(drive, Hardware.DRIVE_LABEL.get()).usedKb(), 50_000, "KB on the label");
            h.runAfterDelay(2, () -> {
                b.same(b.network(a).count(stone), 0, "items left in the first computer");
                other.setInventorySlotContents(Computer.SATA, drive);
                h.runAfterDelay(2, () -> {
                    b.same(b.network(other).count(stone), 50, "items in the second computer");
                    h.succeed();
                });
            });
        });
    }

    private static void swapWhileRunningIsSafe(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(c).insert(null, 0, stone, 40, true);
            ItemStack cpu = c.decrStackSize(Computer.CPU, 1);
            h.runAfterDelay(2, () -> {
                b.check(!c.on(), "it runs without a CPU");
                b.check(c.pulled().equals("cpu"), "it says the part pulled was " + c.pulled());
                c.setInventorySlotContents(Computer.CPU, cpu);
                h.runAfterDelay(5, () -> {
                    b.check(!c.on(), "it started by itself");
                    c.switched(true);
                    h.runAfterDelay(5, () -> {
                        b.check(c.on() && c.pulled().isEmpty(), "it did not start when switched on");
                        b.same(b.network(c).count(stone), 40, "items");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void pulledRamShutsDown(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd", "hdd");
        h.runAfterDelay(5, () -> {
            c.decrStackSize(Computer.SATA + 1, 1);
            c.setInventorySlotContents(Computer.RAM + 1, Bench.stack("ram_16", 1));
            h.runAfterDelay(3, () -> {
                b.check(c.on(), "taking out a SATA drive or adding RAM shut it down");
                c.decrStackSize(Computer.RAM, 1);
                h.runAfterDelay(3, () -> {
                    b.check(!c.on(), "it runs on although RAM was pulled out");
                    b.check(c.pulled().equals("ram"), "it says the part pulled was " + c.pulled());
                    b.check(c.warnings().getFirst().bad(), "it does not report a fault");
                    h.succeed();
                });
            });
        });
    }

    private static void shortPowerSlows(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        long[] feed = {0};
        // Set up at the start, because adding this many steps from inside another step makes the game repeat that step.
        h.onEachTick(() -> { if (feed[0] > 0) b.energy(A, feed[0]); });
        h.runAfterDelay(5, () -> {
            double full = c.compute().operations();
            b.check(full > 0, "it does not run");
            b.drain(c);
            feed[0] = (long) (c.wants() / 10 / 2);
            h.runAfterDelay(20, () -> {
                double now = c.compute().operations();
                b.check(c.on() && now > 0, "half the power turned it off");
                b.check(now < full * 0.7, "half the power gives " + now + " of " + full);
                h.succeed();
            });
        });
    }

    private static void noPowerStops(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            b.check(c.on(), "it does not run");
            b.drain(c);
            h.runAfterDelay(20, () -> {
                b.check(!c.on(), "it runs without power");
                b.energy(A);
                h.runAfterDelay(20, () -> { b.check(c.on(), "it did not start when the power came back"); h.succeed(); });
            });
        });
    }
}
