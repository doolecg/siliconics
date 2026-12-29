package dev.siliconics.test;

import dan200.computercraft.api.filesystem.IMount;
import dan200.computercraft.api.filesystem.IWritableMount;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.ILuaTask;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.Peripherals;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Levels;
import dev.siliconics.network.Owned;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** The network as a peripheral, called as a program on a computer of CC: Tweaked would call it. */
final class ComputerCraftTests {
    private static final BlockPos TOWER = new BlockPos(5, 1, 10), FABRICATOR = new BlockPos(5, 1, 17);

    private ComputerCraftTests() {}

    static void register() {
        SharedGameTests.add("peripheralReadsNetwork", 40, ComputerCraftTests::peripheralReadsNetwork);
        SharedGameTests.add("ccStorageAndRateLimit", 40, ComputerCraftTests::storage);
        SharedGameTests.add("ccPlacerRights", 40, ComputerCraftTests::rights);
        SharedGameTests.add("ccCraftEvents", 200, ComputerCraftTests::craft);
        SharedGameTests.add("ccUnstartablePlan", 200, ComputerCraftTests::unstartable);
    }

    /** What Lua sees of one block. Every number of Lua is a double, and a list is a table with numbers for keys. */
    private record Lua(IPeripheral peripheral, TestComputer computer) {
        Object call(String method, Object... args) throws LuaException {
            int at = List.of(peripheral.getMethodNames()).indexOf(method);
            if (at < 0) throw new Failure("there is no method " + method);
            try {
                return peripheral.callMethod(computer, computer, at, args)[0];
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }
        long number(String method, Object... args) throws LuaException { return ((Number) call(method, args)).longValue(); }
        Map<?, ?> table(String method, Object... args) throws LuaException { return (Map<?, ?>) call(method, args); }
    }
    private static Lua peripheral(GameTestHelper h, TestComputer computer) {
        IPeripheral peripheral = Peripherals.getPeripheral(h.getLevel(), h.absolutePos(TOWER), EnumFacing.WEST);
        h.assertTrue(peripheral != null && peripheral.getType().equals("siliconics_network"), "no Siliconics peripheral");
        return new Lua(peripheral, computer);
    }

    private static void peripheralReadsNetwork(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        h.runAfterDelay(5, () -> checked(() -> {
            Lua cc = peripheral(h, new TestComputer(1004, Map.of()));
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            b.same(access.insert(Resource.item("minecraft:stone"), 7, false), 7, "stone put in");
            b.same(((Number) cc.table("getNetwork").get("id")).longValue(), access.networkId(), "network ID");
            b.same(cc.number("count", "minecraft:stone"), 7, "stone counted");
            b.same(cc.number("count", "fluid:minecraft:stone"), 0, "stone counted as a fluid");
            b.check(cc.table("list").values().stream().map(e -> (Map<?, ?>) e).anyMatch(e -> "minecraft:stone".equals(e.get("name")) && Long.valueOf(7).equals(e.get("count"))), "the list lacks the stone");
            b.check(cc.table("jobs").isEmpty(), "jobs on an idle network");
            b.check(cc.table("list", null, 2.0).isEmpty(), "a page past the end has entries");
            h.succeed();
        }));
    }

    private static void storage(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        BlockPos chestPos = TOWER.west(2);
        h.setBlock(chestPos, Blocks.CHEST);
        TileEntityChest chest = (TileEntityChest) h.getBlockEntity(chestPos);
        TestComputer c = new TestComputer(1000, Map.of("chest", peripheral(chest)));
        h.runAfterDelay(5, () -> checked(() -> {
            Lua cc = peripheral(h, c), second = peripheral(h, c);
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            access.insert(Resource.item("minecraft:stone"), 10, false);
            b.same(cc.number("count", "minecraft:stone"), 10, "indexed count");
            b.same(cc.table("list", "stone").size(), 1, "filtered index");
            b.same(cc.table("list", null, 2.0).size(), 0, "second page");
            b.check(((Number) cc.table("getCapacity").get("capacityKb")).longValue() > 0, "capacity of the drive");
            b.same(cc.number("pushTo", "chest", "minecraft:stone", 4.0), 4, "stone sent");
            b.same(chest.getStackInSlot(0).getCount(), 4, "stone in the chest");
            b.same(cc.number("pullFrom", "chest", "minecraft:stone", 2.0), 2, "stone pulled back");
            b.same(cc.number("count", "minecraft:stone"), 8, "stone in the index");
            b.same(cc.table("listDevices").size(), 1, "devices");
            refused(() -> second.call("getNetwork"));
            h.runAfterDelay(1, () -> checked(() -> {
                b.same(second.number("count", "minecraft:stone"), 8, "call limit reset");
                h.succeed();
            }));
        }));
    }

    /** A chest is a peripheral only with an addon in this version, which makes one like this. */
    private static IPeripheral peripheral(TileEntityChest chest) {
        return new IPeripheral() {
            @Override public Object getTarget() { return chest; }
            @Override public String getType() { return "inventory"; }
            @Override public String[] getMethodNames() { return new String[0]; }
            @Override public Object[] callMethod(IComputerAccess computer, ILuaContext context, int method, Object[] args) { return new Object[0]; }
            @Override public boolean equals(IPeripheral other) { return this == other; }
        };
    }

    private static void rights(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        var guest = SecurityTests.join(h);
        h.runAfterDelay(5, () -> checked(() -> {
            Lua cc = peripheral(h, new TestComputer(1001, Map.of()));
            var rights = b.networks().access(tower.id());
            ((Owned) tower.host).owner(guest.getUniqueID());
            refused(() -> cc.call("getNetwork"));
            b.networks().setAccess(tower.id(), rights.withPlayer(guest.getUniqueID(), Set.of(Right.VIEW)));
            b.same(((Number) cc.table("getNetwork").get("id")).longValue(), tower.network().id, "view right takes effect");
            refused(() -> cc.call("craft", "minecraft:stone", 1.0));
            refused(() -> cc.call("pushTo", "chest", "minecraft:stone", 1.0));
            h.succeed();
        }));
    }

    private static void craft(GameTestHelper h) {
        Bench b = new Bench(h);
        var tower = b.computer(TOWER, "ssd");
        b.machine("fabricator", FABRICATOR, EnumFacing.NORTH);
        b.fine(b.cable(TOWER, EnumFacing.SOUTH, FABRICATOR, EnumFacing.NORTH));
        TestComputer c = new TestComputer(1002, Map.of());
        h.runAfterDelay(5, () -> checked(() -> {
            b.check(RecipeFiles.install(tower.network(), Levels.registryAccess(h.getLevel()), CardsTests.stick(b, "minecraft:oak_planks", 4, true, "", List.of(), "minecraft:oak_log", 1)), "the recipe was not installed");
            Lua cc = peripheral(h, c);
            cc.peripheral.attach(c);
            var access = SiliconicsApi.find(h.getLevel(), tower.pos(), b.player).orElseThrow();
            access.insert(Resource.item("minecraft:log"), 1, false);
            b.same(cc.table("getLinkLoad").size(), 1, "data links");
            b.same(cc.table("craftable", "planks").size(), 1, "craftable planks");
            long request = cc.number("craft", "minecraft:planks", 4.0);
            h.succeedWhen(() -> {
                b.check(c.has("siliconics_plan_ready", request), "waiting for plan event");
                b.check(c.events.stream().anyMatch(e -> e.name.equals("siliconics_job_done")), "waiting for completed job");
                b.same(access.count(Resource.item("minecraft:planks")), 4, "planks made");
                cc.peripheral.detach(c);
            });
        }));
    }

    private static void unstartable(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(TOWER, "ssd");
        TestComputer c = new TestComputer(1003, Map.of());
        h.runAfterDelay(5, () -> checked(() -> {
            Lua cc = peripheral(h, c);
            cc.peripheral.attach(c);
            b.check(((String) cc.call("help", "plan")).startsWith("plan("), "method help is missing");
            b.check(cc.table("jobs").isEmpty(), "jobs started without a request");
            b.check(!(Boolean) cc.call("cancel", 0.0), "an invalid job was cancelled");
            long plan = cc.number("plan", "minecraft:bedrock", 1.0), craft = cc.number("craft", "minecraft:bedrock", 1.0);
            h.succeedWhen(() -> {
                b.check(c.has("siliconics_plan_ready", plan), "waiting for the plan");
                b.check(c.has("siliconics_job_failed", craft), "waiting for the failure");
                b.check(c.events.stream().noneMatch(e -> e.name.equals("siliconics_job_done")), "an impossible job finished");
                cc.peripheral.detach(c);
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
        } catch (LuaException expected) {
            // Lua receives the error from the same call used by a computer.
            return;
        }
        throw new Failure("the peripheral accepted a refused call");
    }

    private record Queued(String name, Object[] args) {}

    /** A computer whose programs run on the thread of the server. */
    private static final class TestComputer implements IComputerAccess, ILuaContext {
        final int id;
        final Map<String, IPeripheral> peripherals;
        final List<Queued> events = new ArrayList<>();

        TestComputer(int id, Map<String, IPeripheral> peripherals) { this.id = id; this.peripherals = peripherals; }

        boolean has(String name, long id) { return events.stream().anyMatch(e -> e.name.equals(name) && e.args[0].equals("left") && e.args[1].equals(id)); }

        @Override public int getID() { return id; }
        @Override public String getAttachmentName() { return "left"; }
        @Override public void queueEvent(String name, Object[] arguments) { events.add(new Queued(name, arguments)); }
        @Override public Map<String, IPeripheral> getAvailablePeripherals() { return peripherals; }
        @Override public IPeripheral getAvailablePeripheral(String name) { return peripherals.get(name); }
        @Override public String mount(String path, IMount mount, String drive) { throw new UnsupportedOperationException(); }
        @Override public String mountWritable(String path, IWritableMount mount, String drive) { throw new UnsupportedOperationException(); }
        @Override public void unmount(String path) { throw new UnsupportedOperationException(); }
        @Override public Object[] yield(Object[] filter) { throw new UnsupportedOperationException(); }
        @Override public Object[] executeMainThreadTask(ILuaTask task) throws LuaException { return task.execute(); }
        @Override public long issueMainThreadTask(ILuaTask task) { throw new UnsupportedOperationException(); }
    }
}
