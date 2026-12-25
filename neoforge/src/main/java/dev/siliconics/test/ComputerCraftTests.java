package dev.siliconics.test;

import dan200.computercraft.api.filesystem.Mount;
import dan200.computercraft.api.filesystem.WritableMount;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import dan200.computercraft.api.peripheral.WorkMonitor;
import dan200.computercraft.api.peripheral.block.BlockPeripheral;
import dan200.computercraft.api.peripheral.block.BlockPeripheralTarget;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.core.security.Right;
import dev.siliconics.neoforge.compat.SiliconicsComputerCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class ComputerCraftTests {
    private static final BlockPos TOWER = new BlockPos(5, 1, 10), FABRICATOR = new BlockPos(5, 1, 17);
    private static final Optional<String> NO_FILTER = Optional.empty();
    private static final Optional<Integer> FIRST_PAGE = Optional.empty();

    private ComputerCraftTests() {}

    public static void register() {
        SharedGameTests.add("peripheralReadsNetwork", 40, ComputerCraftTests::peripheralReadsNetwork);
        SharedGameTests.add("ccStorageAndRateLimit", 40, ComputerCraftTests::storage);
        SharedGameTests.add("ccPlacerRights", 40, ComputerCraftTests::rights);
        SharedGameTests.add("ccCraftEvents", 200, ComputerCraftTests::craft);
        SharedGameTests.add("ccUnstartablePlan", 200, ComputerCraftTests::unstartable);
    }

    private static SiliconicsComputerCraft peripheral(GameTestHelper h, BlockPos pos) {
        var peripheral = h.getLevel().getCapability(PeripheralCapability.get(), h.absolutePos(pos), Direction.WEST);
        h.assertTrue(peripheral instanceof SiliconicsComputerCraft && peripheral.getType().equals("siliconics_network"), "no Siliconics peripheral capability");
        return (SiliconicsComputerCraft) peripheral;
    }

    private static void peripheralReadsNetwork(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        h.runAfterDelay(5, () -> checked(() -> {
            var cc = peripheral(h, TOWER);
            var c = new TestComputer(1004, Map.of());
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            b.same(access.insert(Resource.item("minecraft:stone"), 7, false), 7, "stone put in");
            b.same((long) cc.getNetwork(c).get("id"), access.networkId(), "network ID");
            b.same(cc.count(c, "minecraft:stone"), 7, "stone counted");
            b.same(cc.count(c, "fluid:minecraft:stone"), 0, "stone counted as a fluid");
            var entries = cc.list(c, NO_FILTER, FIRST_PAGE);
            b.check(entries.stream().anyMatch(e -> "minecraft:stone".equals(e.get("name"))
                    && Long.valueOf(7).equals(e.get("count"))), "the list lacks the stone");
            b.check(cc.jobs(c, FIRST_PAGE).isEmpty(), "jobs on an idle network");
            b.check(cc.list(c, NO_FILTER, Optional.of(2)).isEmpty(), "a page past the end has entries");
            h.succeed();
        }));
    }

    private static void storage(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        BlockPos chestPos = TOWER.west(2);
        h.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) h.getBlockEntity(chestPos);
        TestComputer c = new TestComputer(1000, Map.of("chest", peripheral(chest)));
        h.runAfterDelay(5, () -> checked(() -> {
            var cc = peripheral(h, TOWER);
            var second = peripheral(h, TOWER);
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            access.insert(Resource.item("minecraft:stone"), 10, false);
            b.same(cc.count(c, "minecraft:stone"), 10, "indexed count");
            b.same(cc.list(c, Optional.of("stone"), FIRST_PAGE).size(), 1, "filtered index");
            b.same(cc.list(c, NO_FILTER, Optional.of(2)).size(), 0, "second page");
            b.check((long) cc.getCapacity(c).get("capacityKb") > 0, "capacity of the drive");
            b.same(cc.pushTo(c, "chest", "minecraft:stone", 4), 4, "stone sent");
            b.same(chest.getItem(0).getCount(), 4, "stone in the chest");
            b.same(cc.pullFrom(c, "chest", "minecraft:stone", 2), 2, "stone pulled back");
            b.same(cc.count(c, "minecraft:stone"), 8, "stone in the index");
            b.same(cc.listDevices(c, FIRST_PAGE).size(), 1, "devices");
            refused(() -> second.getNetwork(c));
            h.runAfterDelay(1, () -> checked(() -> {
                b.same(second.count(c, "minecraft:stone"), 8, "call limit reset");
                h.succeed();
            }));
        }));
    }

    /** The chest as a computer sees it. Before CC: Tweaked 1.122.0 the target of such a peripheral was the block entity itself. */
    private static IPeripheral peripheral(ChestBlockEntity chest) {
        try {
            Class.forName("dan200.computercraft.api.peripheral.block.BlockPeripheral", false, ComputerCraftTests.class.getClassLoader());
            return Newer.peripheral(chest);
        } catch (ClassNotFoundException e) {
            return new IPeripheral() {
                @Override public Object getTarget() { return chest; }
                @Override public String getType() { return "inventory"; }
                @Override public boolean equals(IPeripheral other) { return this == other; }
            };
        }
    }
    /** Apart from the rest, so that an older CC: Tweaked is never asked for a class it lacks. */
    private static final class Newer {
        static IPeripheral peripheral(ChestBlockEntity chest) {
            return new BlockPeripheral() {
                @Override public BlockPeripheralTarget getTarget() { return BlockPeripheralTarget.of(chest, Direction.UP); }
                @Override public String getType() { return "inventory"; }
                @Override public boolean equals(IPeripheral other) { return this == other; }
            };
        }
    }

    private static void rights(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        var guest = SecurityTests.join(h);
        h.runAfterDelay(5, () -> checked(() -> {
            var cc = peripheral(h, TOWER);
            var c = new TestComputer(1001, Map.of());
            var rights = b.networks().access(tower.id());
            ((dev.siliconics.network.Owned) tower.host).owner(guest.getUUID());
            refused(() -> cc.getNetwork(c));
            b.networks().setAccess(tower.id(), rights.withPlayer(guest.getUUID(), Set.of(Right.VIEW)));
            b.same((long) cc.getNetwork(c).get("id"), tower.network().id, "view right takes effect");
            refused(() -> cc.craft(c, "minecraft:stone", 1));
            refused(() -> cc.pushTo(c, "chest", "minecraft:stone", 1));
            h.succeed();
        }));
    }

    private static void craft(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        b.machine("fabricator", FABRICATOR, Direction.NORTH);
        b.fine(b.cable(TOWER, Direction.SOUTH, FABRICATOR, Direction.NORTH));
        TestComputer c = new TestComputer(1002, Map.of());
        long[] request = new long[1];
        SiliconicsComputerCraft[] cc = new SiliconicsComputerCraft[1];
        h.runAfterDelay(5, () -> checked(() -> {
            b.check(RecipeFiles.install(tower.network(), h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:oak_planks", 4, true, "", List.of(), "minecraft:oak_log", 1)), "the recipe was not installed");
            cc[0] = peripheral(h, TOWER);
            cc[0].attach(c);
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            access.insert(Resource.item("minecraft:oak_log"), 1, false);
            b.same(cc[0].getLinkLoad(c, FIRST_PAGE).size(), 1, "data links");
            b.same(cc[0].craftable(c, Optional.of("oak_planks"), FIRST_PAGE).size(), 1, "craftable planks");
            request[0] = cc[0].craft(c, "minecraft:oak_planks", 4);
            h.succeedWhen(() -> {
                b.check(c.has("siliconics_plan_ready", request[0]), "waiting for plan event");
                b.check(c.events.stream().anyMatch(e -> e.name.equals("siliconics_job_done")), "waiting for completed job");
                b.same(access.count(Resource.item("minecraft:oak_planks")), 4, "planks made");
                cc[0].detach(c);
            });
        }));
    }

    private static void unstartable(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(TOWER, "ssd");
        TestComputer c = new TestComputer(1003, Map.of());
        h.runAfterDelay(5, () -> checked(() -> {
            SiliconicsComputerCraft cc = peripheral(h, TOWER);
            cc.attach(c);
            b.check(cc.help(c, Optional.of("plan")).startsWith("plan("), "method help is missing");
            b.check(cc.jobs(c, FIRST_PAGE).isEmpty(), "jobs started without a request");
            b.check(!cc.cancel(c, 0), "an invalid job was cancelled");
            long plan = cc.plan(c, "minecraft:bedrock", 1);
            long craft = cc.craft(c, "minecraft:bedrock", 1);
            h.succeedWhen(() -> {
                b.check(c.has("siliconics_plan_ready", plan), "waiting for the plan");
                b.check(c.has("siliconics_job_failed", craft), "waiting for the failure");
                b.check(c.events.stream().noneMatch(e -> e.name.equals("siliconics_job_done")), "an impossible job finished");
                cc.detach(c);
            });
        }));
    }

    @FunctionalInterface private interface LuaCall { void run() throws LuaException; }

    private static void checked(LuaCall call) {
        try {
            call.run();
        } catch (LuaException e) {
            throw new AssertionError(e.getMessage(), e);
        }
    }

    private static void refused(LuaCall call) {
        try {
            call.run();
            throw new AssertionError("the peripheral accepted a refused call");
        } catch (LuaException expected) {
            // Lua receives the error from the same call used by a computer.
        }
    }

    private record Queued(String name, Object[] args) {}

    private static final class TestComputer implements IComputerAccess {
        final int id;
        final Map<String, IPeripheral> peripherals;
        final List<Queued> events = new ArrayList<>();

        TestComputer(int id, Map<String, IPeripheral> peripherals) { this.id = id; this.peripherals = peripherals; }

        boolean has(String name, long id) {
            return events.stream().anyMatch(e -> e.name.equals(name) && e.args[0].equals("left") && e.args[1].equals(id));
        }

        @Override public int getID() { return id; }
        @Override public String getAttachmentName() { return "left"; }
        @Override public void queueEvent(String name, Object... arguments) { events.add(new Queued(name, arguments)); }
        @Override public Map<String, IPeripheral> getAvailablePeripherals() { return peripherals; }
        @Override public IPeripheral getAvailablePeripheral(String name) { return peripherals.get(name); }
        @Override public String mount(String path, Mount mount, String drive) { throw new UnsupportedOperationException(); }
        @Override public String mountWritable(String path, WritableMount mount, String drive) { throw new UnsupportedOperationException(); }
        @Override public void unmount(String path) { throw new UnsupportedOperationException(); }
        @Override public WorkMonitor getMainThreadMonitor() { throw new UnsupportedOperationException(); }
    }
}
