package dev.siliconics.test;

import dev.siliconics.Config;
import dev.siliconics.automation.Automation;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Crontab;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.JobBoard;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.storage.VaultSave;
import dev.siliconics.gear.Switch;
import dev.siliconics.gear.SwitchEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.network.Storage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.siliconics.platform.Platform;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Long random runs, a server that is killed, and a very large network. */
final class HardeningTests {
    private HardeningTests() {}

    static void register() {
        SharedGameTests.add("totalsNeverChange", 1_400, HardeningTests::totalsNeverChange);
        SharedGameTests.add("killedServerKeepsTotals", 600, HardeningTests::killedServerKeepsTotals);
        // This version of the game saves a chunk again only after ten real seconds, which are far more ticks than usual on a test server.
        SharedGameTests.add("killedAtAnyTickKeepsTotals", 12_000, HardeningTests::killedAtAnyTickKeepsTotals);
        // It has the writer of the game to itself, and waits for the same ten seconds with a server that has little else to do.
        SharedGameTests.alone("slowDiskKeepsTotals", 100_000, HardeningTests::slowDiskKeepsTotals);
        SharedGameTests.add("throwingDeviceIsFaultedNotFatal", 130, HardeningTests::throwingDeviceIsFaultedNotFatal);
        SharedGameTests.add("chestOnItsWayOutIsLeftAlone", 600, HardeningTests::chestOnItsWayOutIsLeftAlone);
        SharedGameTests.add("baseWithNobodyNearLetsGo", 900, HardeningTests::baseWithNobodyNearLetsGo);
        SharedGameTests.alone("wholeModBudgetHoldsAcrossNetworks", 140, HardeningTests::wholeModBudgetHoldsAcrossNetworks);
    }

    static void benchmark() {
        SharedGameTests.add("benchmark", 3_600, HardeningTests::benchmark);
        // In a batch of its own, so that the two do not count each other's time.
        SharedGameTests.alone("benchmarkPowerDips", 1_200, HardeningTests::benchmarkPowerDips);
    }

    private static ItemStack named(net.minecraft.world.item.Item item, String name, int count) {
        ItemStack out = new ItemStack(item, count);
        out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return out;
    }

    private static ItemStack card(CardSettings settings, int stackModules) {
        ItemStack out = Bench.stack("item_card", 1);
        CardItem.set(out, settings);
        List<ItemStack> modules = new ArrayList<>();
        for (int i = 0; i < stackModules; i++) modules.add(Bench.stack("stack_module", 1));
        if (!modules.isEmpty()) CardItem.setModules(out, modules);
        return out;
    }
    private static CardSettings only(Mode mode, ResKey... keys) { return CardSettings.DEFAULT.withMode(mode).withFilter(List.of(keys)); }

    // ------------------------------------------------------------------ totals
    private static final BlockPos HUB = new BlockPos(10, 1, 10);

    /** A block five away from the switch in the middle, and the cable between them. */
    private record Arm(BlockPos at, Direction side) {
        static Arm of(Direction d) { return new Arm(HUB.relative(d, 5), d); }
        void lay(Bench b) { b.cable(at, side.getOpposite(), HUB, side); }
    }

    /**
     * Ingots and nuggets go round between two barrels, two computers and a fabricator while cables are cut, machines are
     * unloaded and drives are pulled. One ingot always counts as nine nuggets.
     */
    private static void totalsNeverChange(GameTestHelper h) {
        Bench b = new Bench(h);
        Random random = new Random(1);
        // Names of their own keep these items apart from those of other tests in the same world.
        ItemStack ingot = named(Items.IRON_INGOT, "totals", 1), nugget = named(Items.IRON_NUGGET, "totals", 1);
        ResKey whole = b.key(ingot), part = b.key(nugget);

        Arm first = Arm.of(Direction.WEST), second = Arm.of(Direction.NORTH), near = Arm.of(Direction.EAST), far = Arm.of(Direction.UP), maker = Arm.of(Direction.SOUTH);
        Switch hub = ((SwitchEntity) b.machine("switch_8", HUB, Direction.NORTH)).unit();
        supply(b, HUB.offset(5, 0, 5), hub);
        Computer one = b.computer(first.at, "ssd"), two = b.computer(second.at, "ssd", "ssd");
        for (Arm a : List.of(near, far)) h.setBlock(a.at, Blocks.BARREL.defaultBlockState());
        Fabricator fab = (Fabricator) b.machine("fabricator", maker.at, Direction.NORTH);
        fab.oldStick(0, RecipeStick.write(new Recipe("split", new ResAmount(part, 9), List.of(new Ingredient(List.of(whole), 1)), List.of(), "", true)));
        fab.oldStick(1, RecipeStick.write(new Recipe("join", new ResAmount(whole, 1), List.of(new Ingredient(List.of(part), 9)), List.of(), "", true)));
        List<Arm> arms = List.of(first, second, near, far, maker);
        for (Arm a : arms) b.fine(b.cable(a.at, a.side.getOpposite(), HUB, a.side));

        Container left = barrel(h, near.at), right = barrel(h, far.at);
        left.setItem(0, named(Items.IRON_INGOT, "totals", 64));
        left.setItem(1, named(Items.IRON_INGOT, "totals", 64));
        right.setItem(0, named(Items.IRON_NUGGET, "totals", 64));
        plate(b, near).fit(card(only(Mode.IMPORT, whole), 1));
        plate(b, near).fit(card(only(Mode.STOCK, part).withAmount(100), 1));
        plate(b, far).fit(card(only(Mode.IMPORT, part), 1));
        plate(b, far).fit(card(only(Mode.STOCK, whole).withAmount(20), 0));
        long total = 128 * 9 + 64;

        List<NetDevice> devices = new ArrayList<>(List.of(one, two, hub, plate(b, near).device(), plate(b, far).device()));
        fab.devices(devices::add);
        Set<NetDevice> away = Collections.newSetFromMap(new IdentityHashMap<>());
        ItemStack[] pulled = {ItemStack.EMPTY};
        int[] done = new int[6];
        h.onEachTick(() -> {
            for (Arm a : List.of(first, second)) b.energy(a.at);
            b.energy(HUB.offset(5, 0, 5));
            b.energy(maker.at);
            if (h.getTick() < 10 || h.getTick() > 1_200) return;
            int what = random.nextInt(24);
            switch (what) {
                case 0 -> {
                    Arm a = arms.get(random.nextInt(arms.size()));
                    List<Run> runs = data(b, hub);
                    if (!runs.isEmpty()) { b.networks().cut(runs.get(random.nextInt(runs.size())).id(), null, null, false); done[0]++; }
                    else a.lay(b);
                }
                case 1, 2, 3 -> { if (data(b, hub).size() < arms.size()) arms.forEach(a -> { if (!joined(b, a, hub)) a.lay(b); }); }
                case 4 -> { NetDevice d = devices.get(random.nextInt(devices.size())); if (away.add(d)) { b.networks().detach(d); done[1]++; } }
                case 5, 6 -> { for (NetDevice d : List.copyOf(away)) { away.remove(d); b.networks().attach(d); } }
                case 7 -> {
                    if (pulled[0].isEmpty()) { pulled[0] = two.removeItem(Computer.SATA, 1); done[2]++; }
                    else { two.setItem(Computer.SATA, pulled[0]); pulled[0] = ItemStack.EMPTY; }
                }
                case 8, 9, 10 -> {
                    Network n = one.network();
                    if (n == null || n.jobs().jobs().size() > 2) return;
                    Plan plan = b.networks().craft().plan(n, random.nextBoolean() ? whole : part, 1 + random.nextInt(8)).join();
                    if (b.networks().craft().start(n, plan) != null) done[3]++;
                }
                case 11 -> {
                    Network n = one.network();
                    if (n == null) return;
                    // Small jobs are over within a tick, so this one is stopped before its first step.
                    Job job = b.networks().craft().start(n, b.networks().craft().plan(n, part, 1 + random.nextInt(30)).join());
                    if (job != null) { b.networks().craft().cancel(n, job); done[4]++; }
                }
                default -> {}
            }
            long now = worth(b, devices, whole, part, left, right);
            b.check(now == total, "after step " + what + " at tick " + h.getTick() + " there are " + now + " nuggets' worth and not " + total);
            done[5]++;
        });
        h.runAfterDelay(1_250, () -> {
            for (int i = 0; i < 5; i++) b.check(done[i] > 3, "step " + i + " ran only " + done[i] + " times");
            b.check(done[5] > 1_000, "only " + done[5] + " checks were made");
            h.succeed();
        });
    }

    private static Container barrel(GameTestHelper h, BlockPos at) { return (Container) h.getLevel().getBlockEntity(h.absolutePos(at)); }
    private static PortPlate plate(Bench b, Arm a) { return (PortPlate) b.bundle(a.at.relative(a.side.getOpposite())).part(a.side); }
    private static List<Run> data(Bench b, Switch hub) { return b.networks().graph().runsOf(hub.id()).stream().filter(r -> r.type().carriesData()).toList(); }
    private static boolean joined(Bench b, Arm a, Switch hub) {
        Side side = Side.ALL[a.side.getOpposite().ordinal()];
        var cell = RunInfo.cell(b.h.absolutePos(HUB.relative(a.side)));
        for (Run r : data(b, hub)) if (b.networks().run(r.id()).plugs().stream().anyMatch(p -> p.cell().equals(cell) && p.side() == side)) return true;
        return false;
    }

    /** Everything there is of these two items, in nuggets: in barrels, on drives in machines or pockets, and in craft jobs. */
    private static long worth(Bench b, List<NetDevice> devices, ResKey whole, ResKey part, Container... chests) {
        long[] n = {0};
        for (Container c : chests) for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty()) n[0] += b.key(s).equals(whole) ? 9L * s.getCount() : b.key(s).equals(part) ? s.getCount() : 0;
        }
        VaultSave save = b.networks().storage().vault().save(true);
        save.drives().forEach(d -> n[0] += 9 * d.contents().getOrDefault(whole, 0L) + d.contents().getOrDefault(part, 0L));
        Set<JobBoard> boards = Collections.newSetFromMap(new IdentityHashMap<>());
        for (NetDevice d : devices) boards.add(b.networks().jobs(d.id()));
        for (JobBoard board : boards) for (Job j : board.jobs()) {
            n[0] += 9 * j.held().getOrDefault(whole, 0L) + j.held().getOrDefault(part, 0L);
            // Either recipe takes nine nuggets' worth.
            for (Job.Batch batch : j.batches()) n[0] += 9 * batch.runs();
        }
        return n[0];
    }

    // ------------------------------------------------------------------ a killed server
    /** Nothing here asks for a save, and the files are read as a server would that starts again after being killed. */
    private static void killedServerKeepsTotals(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(5, 1, 10);
        Computer c = b.computer(at, "ssd");
        ItemStack stone = named(Items.COBBLESTONE, "killed", 1);
        ResKey key = b.key(stone);
        long[] moved = {0};
        h.onEachTick(() -> {
            b.energy(at);
            if (h.getTick() > 10 && h.getTick() <= 110) moved[0] += b.network(c).insert(null, 0, key, 3, true);
        });
        UUID id = DriveItem.id(c.getItem(Computer.SATA));
        h.runAfterDelay(111 + 20L * Storage.SAVE_SECONDS.get(), () -> h.succeedWhen(() -> {
            b.same(moved[0], 300, "items stored");
            var server = h.getLevel().getServer();
            // The files are written on another thread, which has those of all other tests to write too.
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(server.overworld().dimension(), server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
            var drive = Storage.of(new DimensionDataStorage(folder.toFile(), server.getFixerUpper(), h.getLevel().registryAccess())).vault().drive(id);
            b.check(drive != null, "the drive is not in the files");
            b.same(drive.count(key), 300, "items in the files");
        }));
    }

    /** The data folder of the world, where a server that starts again finds the drives. */
    private static java.nio.file.Path dataFolder(GameTestHelper h) { return dev.siliconics.Saves.folder(h.getLevel().getServer()); }

    /** How many of an item a barrel holds in the copy of its chunk that would be read after a kill, or -1 if the barrel is not in it. */
    private static long onDisk(GameTestHelper h, Bench b, BlockPos barrel, ResKey key) {
        BlockPos at = h.absolutePos(barrel);
        var chunk = h.getLevel().getChunkSource().chunkMap.read(new net.minecraft.world.level.ChunkPos(at)).join().orElse(null);
        if (chunk == null) return -1;
        for (var entry : chunk.getList("block_entities", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var block = (net.minecraft.nbt.CompoundTag) entry;
            if (block.getInt("x") != at.getX() || block.getInt("y") != at.getY() || block.getInt("z") != at.getZ()) continue;
            long n = 0;
            var ops = h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            for (var item : block.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                ItemStack stack = ItemStack.CODEC.parse(ops, item).getOrThrow();
                if (b.key(stack).equals(key)) n += stack.getCount();
            }
            return n;
        }
        return -1;
    }

    private static long held(Container c, Bench b, ResKey key) {
        long n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty() && b.key(c.getItem(i)).equals(key)) n += c.getItem(i).getCount();
        return n;
    }

    /**
     * A barrel empties into a drive and its chunk is saved, while the disk is minutes behind with the files of the drives.
     * Until those are written only the journal knows where the items went, so it must not be cleared.
     */
    private static void slowDiskKeepsTotals(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey key = b.key(named(Items.COBBLESTONE, "slow disk", 1));
        Arm from = Arm.of(Direction.EAST);
        Computer c = b.computer(HUB, "ssd");
        h.setBlock(from.at, Blocks.BARREL.defaultBlockState());
        from.lay(b);
        barrel(h, from.at).setItem(0, named(Items.COBBLESTONE, "slow disk", 64));
        UUID id = DriveItem.id(c.getItem(Computer.SATA));
        var server = h.getLevel().getServer();
        CountDownLatch slow = new CountDownLatch(1);
        long[] began = {0}, emptied = {0};
        h.onEachTick(() -> {
            b.energy(HUB);
            if (h.getTick() % 20 != 0) return;
            long inBarrel = onDisk(h, b, from.at, key);
            if (began[0] == 0) {
                if (inBarrel != 64) return;
                if (Storage.of(new DimensionDataStorage(dataFolder(h).toFile(), server.getFixerUpper(), h.getLevel().registryAccess())).vault().drive(id) == null) return;
                dev.siliconics.platform.Platform.GET.afterSaves(() -> {
                    try { slow.await(5, TimeUnit.MINUTES); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                });
                plate(b, from).fit(card(only(Mode.IMPORT, key), 0));
                began[0] = h.getTick();
                return;
            }
            if (emptied[0] == 0 && inBarrel == 0) emptied[0] = h.getTick();
            if (emptied[0] == 0 || slow.getCount() == 0) return;
            // No waiting for saves here: the thread that writes them is held up until this is done.
            var files = new DimensionDataStorage(dataFolder(h).toFile(), server.getFixerUpper(), h.getLevel().registryAccess());
            long inDrive = Storage.of(files, dataFolder(h), Storage.savedAt(server)).vault().drive(id).count(key);
            // The journal is looked through every 600 ticks, and clears what was written before the look before. Moves of other tests can hold it up for a few looks.
            if (inDrive != 64 || h.getTick() > emptied[0] + 4_000) slow.countDown();
            b.same(inDrive, 64, "items in the drive after a kill " + (h.getTick() - emptied[0]) + " ticks after the chunk was saved");
        });
        h.succeedWhen(() -> b.check(emptied[0] > 0 && slow.getCount() == 0, "still running"));
    }

    /**
     * Cobblestone goes from one barrel into a drive and from there into another barrel, a little in every second, and
     * nothing asks for a save. At ticks picked at random the drive, the journal and the chunks are read as a server would
     * find them that was killed in that tick: the chunks as they were last saved, each at a moment of its own, and the
     * drive some seconds old. Whatever the moment, every item must be there once.
     */
    private static void killedAtAnyTickKeepsTotals(GameTestHelper h) {
        Bench b = new Bench(h);
        Random random = new Random(9);
        ItemStack stone = named(Items.COBBLESTONE, "killed at any tick", 1);
        ResKey key = b.key(stone);
        Arm tower = Arm.of(Direction.WEST), from = Arm.of(Direction.EAST), to = Arm.of(Direction.UP);
        Switch hub = ((SwitchEntity) b.machine("switch_8", HUB, Direction.NORTH)).unit();
        supply(b, HUB.offset(5, 0, 5), hub);
        Computer c = b.computer(tower.at, "ssd");
        for (Arm a : List.of(from, to)) h.setBlock(a.at, Blocks.BARREL.defaultBlockState());
        for (Arm a : List.of(tower, from, to)) b.fine(b.cable(a.at, a.side.getOpposite(), HUB, a.side));
        Container left = barrel(h, from.at), right = barrel(h, to.at);
        for (int i = 0; i < 10; i++) left.setItem(i, named(Items.COBBLESTONE, "killed at any tick", 64));
        long total = 640;
        UUID id = DriveItem.id(c.getItem(Computer.SATA));
        var server = h.getLevel().getServer();

        // 0: the barrels and the drive are not on disk yet, so a kill would lose them with all they hold. Then the tick the cards went in.
        long[] began = {0};
        int[] checks = new int[1], behind = new int[1];
        h.onEachTick(() -> {
            b.energy(tower.at);
            b.energy(HUB.offset(5, 0, 5));
            if (began[0] == 0) {
                // A new drive is only written once something changes on a drive. In the whole suite another test sees to that.
                if (h.getTick() % 50 == 20) b.network(c).insert(null, 0, b.key(new ItemStack(Items.DIRT)), 1, true);
                if (onDisk(h, b, from.at, key) != total || onDisk(h, b, to.at, key) != 0) return;
                if (Storage.of(new DimensionDataStorage(dataFolder(h).toFile(), server.getFixerUpper(), h.getLevel().registryAccess())).vault().drive(id) == null) return;
                plate(b, from).fit(card(only(Mode.IMPORT, key), 0));
                plate(b, to).fit(card(only(Mode.STOCK, key).withAmount(400), 0));
                began[0] = h.getTick();
                return;
            }
            if (h.getTick() > began[0] + 600 || random.nextInt(12) != 0) return;
            long inDrive = b.networks().storage().vault().drive(id).count(key), inBarrels = held(left, b, key) + held(right, b, key);
            b.same(inDrive + inBarrels, total, "items in the running world at tick " + h.getTick());
            long barrels = onDisk(h, b, from.at, key) + onDisk(h, b, to.at, key);
            // The game writes its files on another thread, and one that appears between two looks at it would count as damaged.
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var files = new DimensionDataStorage(dataFolder(h).toFile(), server.getFixerUpper(), h.getLevel().registryAccess());
            var drive = Storage.of(files, dataFolder(h), Storage.savedAt(server)).vault().drive(id);
            b.check(drive != null, "the drive is not in the files");
            b.same(drive.count(key) + barrels, total, "items after a kill at tick " + h.getTick() + ", " + barrels + " of them in the barrels");
            checks[0]++;
            // Each barrel by itself, because the two together hold as much on disk as in the world while as much goes in as out.
            if (onDisk(h, b, from.at, key) != held(left, b, key) || onDisk(h, b, to.at, key) != held(right, b, key)) behind[0]++;
        });
        h.runAfterDelay(20, () -> h.succeedWhen(() -> {
            b.check(began[0] > 0 && h.getTick() > began[0] + 600, "still running");
            b.check(b.networks().storage().vault().drive(id).count(key) + held(right, b, key) > 30, "hardly anything moved");
            b.check(checks[0] > 20, "only " + checks[0] + " kills were tried");
            b.check(behind[0] > 5, "the chunks on disk were behind the world only " + behind[0] + " times");
        }));
    }

    // ------------------------------------------------------------------ faults and the tick limit
    /** A device that does what it is told in each call of its work, and can be made to throw or to use time. */
    private static final class Probe extends NetDevice {
        int worked, wakes;
        boolean throwing;
        long spinNanos;

        Probe(BlockEntity host) { super(host, 0); }
        @Override public String kind() { return "siliconics.device.terminal"; }
        @Override public void joined(Network network) { wake(1); }
        @Override public int work(Network network, long now) {
            worked++;
            if (throwing) throw new IllegalStateException("a device of another mod broke");
            for (long end = System.nanoTime() + spinNanos; System.nanoTime() < end;) Thread.onSpinWait();
            return 1;
        }

        static Probe at(GameTestHelper h, Bench b, BlockPos pos) {
            h.setBlock(pos, Blocks.CHEST);
            Probe p = new Probe(BlockEntity.class.cast(h.getBlockEntity(pos)));
            b.networks().attach(p);
            return p;
        }
    }

    /** A computer full of energy works as long as its chunk is loaded for another reason, and does not keep it loaded itself. */
    private static void baseWithNobodyNearLetsGo(GameTestHelper h) {
        Bench b = new Bench(h);
        ServerLevel level = h.getLevel();
        BlockPos far = new BlockPos(30_000, 1, 0), at = h.absolutePos(far);
        ChunkPos chunk = new ChunkPos(at);
        Computer[] c = new Computer[1];
        long[] left = new long[1];
        Platform.GET.loadChunk(level, at, chunk, true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(level.isPositionEntityTicking(at), "the chunk is not loaded"))
        .thenExecute(() -> c[0] = b.computer(far, "ssd")).thenExecuteFor(200, () -> {
            // Nobody is near in all this time.
            if (c[0].network() != null) left[0] = b.entity(far, dev.siliconics.computer.TowerCase.class).energyAt(null).stored();
        }).thenExecute(() -> {
            b.check(b.network(c[0]).count(b.key("minecraft:dirt")) == 0 && b.networks().loaded().contains(c[0]), "it stopped in a loaded chunk");
            b.check(left[0] > 0, "it has no energy left");
            Platform.GET.loadChunk(level, at, chunk, false);
        }).thenIdle(100).thenExecute(() -> {
            b.check(!level.isLoaded(at), "it still keeps its chunk loaded");
            b.check(!b.networks().loaded().contains(c[0]), "it still works");
            Platform.GET.loadChunk(level, at, chunk, true);
        }).thenWaitUntil(() -> h.assertTrue(level.isPositionEntityTicking(at), "the chunk is not loaded again")).thenIdle(40).thenExecute(() -> {
            Computer again = b.entity(far, dev.siliconics.computer.TowerCase.class).computer();
            b.check(b.network(again).hasComputer(), "it does not work again");
            Platform.GET.loadChunk(level, at, chunk, false);
        }).thenSucceed();
    }

    /** What is taken from a chest after its chunk was saved is there again when the chunk comes back. */
    private static void chestOnItsWayOutIsLeftAlone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos owner = h.absolutePos(BlockPos.ZERO), chest = owner.offset(20_000, 3, 0);
        ChunkPos chunk = new ChunkPos(chest);
        Platform.GET.loadChunk(level, owner, chunk, true);
        Platform.Neighbour[] next = new Platform.Neighbour[1];
        h.startSequence().thenWaitUntil(() -> h.assertTrue(level.isLoaded(chest), "the chunk is not loaded")).thenExecute(() -> {
            level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
            next[0] = Platform.GET.neighbour(level, chest, Direction.UP);
            h.assertTrue(next[0].items() != null, "the chest is not seen");
            Platform.GET.loadChunk(level, owner, chunk, false);
        }).thenWaitUntil(() -> h.assertTrue(!level.isLoaded(chest), "the chunk is still loaded")).thenExecuteFor(40, () ->
            h.assertTrue(level.isLoaded(chest) || next[0].items() == null, "a chest on its way out is still used")
        ).thenSucceed();
    }

    private static void throwingDeviceIsFaultedNotFatal(GameTestHelper h) {
        Bench b = new Bench(h);
        Probe[] p = new Probe[2];
        h.runAfterDelay(2, () -> {
            p[0] = Probe.at(h, b, new BlockPos(3, 1, 3));
            p[1] = Probe.at(h, b, new BlockPos(5, 1, 3));
            p[0].throwing = true;
            b.networks().bridge(b.networks().newRunId(), p[0], p[1], 1);
        });
        int[] seen = new int[1];
        h.runAfterDelay(40, () -> {
            seen[0] = p[0].worked;
            b.check(seen[0] >= 1, "the device never worked");
            b.check(p[0].crashed() != null && p[0].fault() != null, "the device is not faulted");
            b.check(p[1].crashed() == null, "its neighbour is faulted");
            // Not every tick, as all networks share a limit in milliseconds and a busy computer lets some wait.
            b.check(p[1].worked >= 10, "the rest of the network stopped: " + p[1].worked + " calls");
        });
        h.runAfterDelay(80, () -> {
            b.same(p[0].worked, seen[0], "calls of a device that threw, which waits before it is asked again");
            p[0].throwing = false;
            // A player who changes it gets it tried again at once.
            p[0].changed();
        });
        h.runAfterDelay(90, () -> {
            b.check(p[0].worked > seen[0], "the device was not tried again after a change");
            b.check(p[0].crashed() == null && p[0].fault() == null, "the device is still faulted after it worked");
            h.succeed();
        });
    }

    /** Several networks that each want more than their share, with all together held to a small limit. */
    private static void wholeModBudgetHoldsAcrossNetworks(GameTestHelper h) {
        Bench b = new Bench(h);
        Config.Option<?> each = option("network.tickBudgetMs"), total = option("network.totalBudgetMs");
        double eachBefore = (Double) each.get(), totalBefore = (Double) total.get();
        int networks = 6;
        Probe[] p = new Probe[networks];
        int[] calls = new int[1];
        h.runAfterDelay(2, () -> {
            limit(each, 50.0);
            limit(total, 4.0);
            for (int i = 0; i < networks; i++) {
                p[i] = Probe.at(h, b, new BlockPos(2 + 2 * i, 1, 3));
                p[i].spinNanos = 3_000_000;
            }
        });
        int from = 20, to = 120;
        int[] before = new int[networks];
        h.runAfterDelay(from, () -> { for (int i = 0; i < networks; i++) before[i] = p[i].worked; });
        h.runAfterDelay(to, () -> {
            try {
                int sum = 0;
                for (int i = 0; i < networks; i++) {
                    int done = p[i].worked - before[i];
                    sum += done;
                    b.check(done > 0, "network " + i + " never got its turn");
                }
                calls[0] = sum;
                // 4 ms is spent by the second call of 3 ms in a tick, and the third finds nothing left. Another test's networks may use some.
                b.check(sum <= 3 * (to - from), sum + " calls of 3 ms in " + (to - from) + " ticks went past the limit of 4 ms a tick");
                b.check(sum >= to - from, "only " + sum + " calls: the limit starved the networks");
                h.succeed();
            } finally {
                limit(each, eachBefore);
                limit(total, totalBefore);
            }
        });
    }

    private static Config.Option<?> option(String path) { return Config.all().stream().filter(o -> o.path.equals(path)).findFirst().orElseThrow(); }

    private static final int DIPPED = 200;

    /** A network whose supply gives power only every other tick. */
    private static void benchmarkPowerDips(GameTestHelper h) {
        Bench b = new Bench(h);
        Networks networks = b.networks();
        BlockPos at = new BlockPos(0, 4, 0);
        Computer supply = b.computer(at);
        for (int slot : new int[] {Computer.BOARD, Computer.CPU, Computer.OS}) supply.setItem(slot, ItemStack.EMPTY);
        List<Switch> switches = new ArrayList<>();
        for (int i = 0; i < DIPPED; i++) {
            Switch s = ((SwitchEntity) b.machine("switch_24", new BlockPos(i % 25, 1, i / 25 * 3), Direction.NORTH)).unit();
            wire(b, CableType.POWER, i == 0 ? supply : switches.get((i - 1) / 3), s);
            if (i > 0) wire(b, switches.get((i - 1) / 8), s);
            switches.add(s);
        }
        h.onEachTick(() -> {
            if (h.getLevel().getGameTime() % 2 == 0) b.energy(at);
            else b.drain(supply);
        });
        double[] sum = new double[1];
        int[] ticks = new int[1], rebuilt = new int[1];
        Network[] last = new Network[1];
        h.onEachTick(() -> {
            long t = h.getTick();
            if (t < WARM_UP || t >= WARM_UP + MEASURED) return;
            sum[0] += networks.cost();
            ticks[0]++;
            Network n = switches.getFirst().network();
            if (n != null && n != last[0]) {
                rebuilt[0]++;
                last[0] = n;
            }
        });
        h.runAfterDelay(WARM_UP + MEASURED, () -> {
            System.out.printf(java.util.Locale.UK, "BENCHMARK power dips: %.3f ms a tick for the networks, %d switches, %d networks built in %d ticks%n",
                    sum[0] / ticks[0] / 1e6, DIPPED, rebuilt[0], ticks[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ benchmark
    private static final int PLATES = 1_000, TYPES = 10_000, SWITCHES = 44, WARM_UP = 300, MEASURED = 600;

    /** 1,000 plates with four cards each on 1,000 barrels, 10,000 kinds of item, first mostly at rest and then all at work. */
    private static void benchmark(GameTestHelper h) {
        Bench b = new Bench(h);
        Networks networks = b.networks();
        List<BlockPos> powered = new ArrayList<>();
        List<Switch> cores = new ArrayList<>(), leaves = new ArrayList<>();
        for (int i = 0; i < SWITCHES + 2; i++) {
            BlockPos at = new BlockPos(i % 23, 10, i / 23 * 8);
            Switch s = ((SwitchEntity) b.machine("switch_24", at, Direction.NORTH)).unit();
            (i < 2 ? cores : leaves).add(s);
            powered.add(at.south(2));
            supply(b, powered.getLast(), s);
        }
        Switch core = cores.getFirst();
        List<Computer> computers = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            BlockPos at = new BlockPos(i * 2, 10, 5);
            computers.add(b.computer(at, "ssd", "ssd", "ssd"));
            for (int slot = 1; slot < 4; slot++) computers.get(i).setItem(Computer.RAM + slot, Bench.stack("ram_16", 1));
            powered.add(at);
        }
        wire(b, cores.get(0), cores.get(1));
        for (int i = 0; i < SWITCHES; i++) wire(b, leaves.get(i), cores.get(i % 2));
        for (int i = 0; i < 2; i++) wire(b, computers.get(i), cores.get(i));

        List<PortPlate> plates = new ArrayList<>();
        build:
        for (int y = 2; y <= 5; y += 3) for (int x = 1; x < 30; x += 3) for (int z = 1; z < 30; z += 3) {
            BlockPos middle = new BlockPos(x, y, z);
            for (Direction d : Direction.values()) {
                if (plates.size() == PLATES) break build;
                h.setBlock(middle.relative(d), Blocks.BARREL.defaultBlockState());
                b.fine(Laying.place(b.player, h.absolutePos(middle), d, Automation.PLATE, Bench.stack("port_plate", 1), 0));
                PortPlate p = (PortPlate) b.bundle(middle).part(d);
                wire(b, p.device(), leaves.get(plates.size() % SWITCHES));
                plates.add(p);
            }
        }
        b.same(plates.size(), PLATES, "plates");
        ResKey[] kinds = new ResKey[TYPES];
        for (int i = 0; i < TYPES; i++) kinds[i] = b.key(named(Items.STONE, "kind " + i, 1));
        for (int i = 0; i < PLATES; i++) {
            PortPlate p = plates.get(i);
            ResKey mine = kinds[i * 10];
            // At rest: nothing to import, the stock is full, and the sensor reads now and then.
            p.fit(card(only(Mode.STOCK, mine).withAmount(2), 0));
            p.fit(card(only(Mode.IMPORT, kinds[i * 10 + 1]), 0));
            p.fit(card(only(Mode.SENSE, mine), 0));
            p.fit(card(i % 20 == 0 ? CardSettings.DEFAULT.withMode(Mode.STORE) : only(Mode.IMPORT, kinds[i * 10 + 2]), 0));
        }
        Config.Option<?> budget = Config.all().stream().filter(o -> o.path.equals("network.tickBudgetMs")).findFirst().orElseThrow();
        h.onEachTick(() -> powered.forEach(b::energy));
        h.runAfterDelay(10, () -> {
            // Without the limit per tick, so that the figures show the whole cost.
            limit(budget, 50.0);
            limit(option("network.totalBudgetMs"), 50.0);
            Network n = b.network(core);
            for (int i = 0; i < TYPES; i++) b.same(n.insert(null, 0, kinds[i], 4, true), 4, "stored of kind " + i);
        });
        long[] from = new long[3];
        h.runAfterDelay(WARM_UP, () -> from[0] = b.network(core).runs());
        h.runAfterDelay(WARM_UP + MEASURED, () -> {
            report(b, core, "at rest", from[0]);
            for (int i = 0; i < PLATES; i++) {
                PortPlate p = plates.get(i);
                ResKey mine = kinds[i * 10];
                // At work: one card fills the barrel of the next plate's kind while another empties it again.
                p.cards().setItem(1, card(only(Mode.EXPORT, kinds[i * 10 + 3]), 0));
                p.cards().setItem(3, card(only(Mode.IMPORT, kinds[i * 10 + 3]), 0));
            }
        });
        h.runAfterDelay(2 * WARM_UP + MEASURED, () -> from[1] = b.network(core).runs());
        h.runAfterDelay(2 * (WARM_UP + MEASURED), () -> {
            report(b, core, "at work", from[1]);
            machines(b, core, computers.getFirst(), plates);
        });
        h.runAfterDelay(3 * WARM_UP + 2 * MEASURED, () -> from[2] = b.network(core).runs());
        h.runAfterDelay(3 * (WARM_UP + MEASURED), () -> {
            report(b, core, "with machines, jobs, full chests and tasks", from[2]);
            b.same(b.network(core).jobs().jobs().size(), JOBS, "jobs that wait");
            Crontab tasks = computers.getFirst().tasks();
            b.check(tasks.log().stream().anyMatch(e -> !e.bad()), "no script moved anything, log " + tasks.log());
            for (int i = 0; i < Crontab.JOBS; i++) {
                Crontab.State state = tasks.state(i);
                // The plates fill the links, so a run that finds no room on its cable and fails is part of this load.
                b.check(state == Crontab.State.DONE || state == Crontab.State.RUNNING || state == Crontab.State.FAILED, "script " + (i + 1) + " is " + state + ", log " + tasks.log());
            }
            limit(budget, (Double) budget.standard);
            h.succeed();
        });
    }
    private static final int MAKERS = 200, FULL = 100, JOBS = 40;

    /** Machine cards whose jobs wait for a machine that never finishes, export cards that take anything into full barrels, and ten jobs a second. */
    private static void machines(Bench b, NetDevice any, Computer computer, List<PortPlate> plates) {
        ResKey part = b.key(named(Items.CLAY_BALL, "part", 1));
        for (int i = 0; i < MAKERS; i++) {
            List<ItemStack> sticks = new ArrayList<>();
            for (int s = 0; s < 9; s++) sticks.add(RecipeStick.write(new Recipe("make " + i + " " + s, new ResAmount(b.key(named(Items.DIRT, "made " + i + " " + s, 1)), 1),
                    List.of(new Ingredient(List.of(part), 1)), List.of(), "Machine " + i, false)));
            ItemStack card = Bench.stack("machine_card", 1);
            CardItem.setSticks(card, sticks);
            plates.get(i).cards().setItem(1, card);
        }
        for (int i = MAKERS; i < MAKERS + FULL; i++) {
            PortPlate p = plates.get(i);
            Container barrel = (Container) b.h.getLevel().getBlockEntity(p.target());
            for (int s = 0; s < barrel.getContainerSize(); s++) barrel.setItem(s, new ItemStack(Items.GRAVEL, 64));
            p.cards().setItem(3, card(CardSettings.DEFAULT.withMode(Mode.EXPORT), 0));
            p.cards().setItem(0, ItemStack.EMPTY);
        }
        PortPlate bench = plates.get(MAKERS + FULL);
        bench.device().rename("bench");
        for (int i = 0; i < Crontab.JOBS; i++) computer.tasks().write(i, "every 16 ticks do\nmove 4 * from bench to store\nmove 4 cobblestone from store to bench\nend");
        b.h.runAfterDelay(20, () -> {
            Network n = b.network(any);
            b.same(n.insert(null, 0, part, JOBS, true), JOBS, "parts");
            ResKey stone = b.key(new ItemStack(Items.COBBLESTONE));
            b.same(n.insert(null, 0, stone, 640, true), 640, "stone for the jobs");
            for (int i = 0; i < JOBS; i++) {
                var plan = n.networks.craft().plan(n, b.key(named(Items.DIRT, "made " + i + " 0", 1)), 1).join();
                b.check(n.networks.craft().start(n, plan) != null, "job " + i + " did not start, missing " + plan.missing());
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void limit(Config.Option<?> option, double ms) { ((Config.Option<Double>) option).bind(() -> ms); }

    private static void report(Bench b, NetDevice any, String what, long from) {
        Network n = b.network(any);
        int cards = 0;
        for (NetDevice d : n.devices()) if (d.host instanceof CableEntity c && c.part(Side.ALL[d.slot]) instanceof PortPlate p) for (int i = 0; i < PortPlate.SLOTS; i++) if (!p.card(i).isEmpty()) cards++;
        System.out.printf(java.util.Locale.UK, "BENCHMARK %s: %.3f ms a tick for the network, %.3f ms for the mod, %d devices, %d cards, %d kinds, speed %.0f%%, %.1f device runs a tick%n",
                what, b.networks().cost(n) / 1e6, b.networks().cost() / 1e6, n.devices().size(), cards, n.index().types(), n.speed() * 100, (n.runs() - from) / (double) MEASURED);
        b.check(n.devices().size() > PLATES, "only " + n.devices().size() + " devices are joined");
    }

    /** An empty tower case that feeds a switch. Its buffer must be filled again now and then. */
    private static void supply(Bench b, BlockPos at, Switch to) {
        b.machine("tower_case", at, Direction.NORTH);
        b.energy(at);
        wire(b, CableType.POWER, ((dev.siliconics.computer.TowerCase) b.entity(at, net.minecraft.world.level.block.entity.BlockEntity.class)).computer(), to);
    }

    private static void wire(Bench b, NetDevice from, NetDevice to) { wire(b, CableType.CAT6A, from, to); }
    /** Joins two devices without blocks in between, which would not fit on the platform a thousand times. */
    private static void wire(Bench b, CableType type, NetDevice from, NetDevice to) {
        Networks n = b.networks();
        var cells = List.of(RunInfo.cell(from.pos()), RunInfo.cell(to.pos()));
        int a = n.freePort(from, type).orElseThrow(), z = n.freePort(to, type).orElseThrow();
        var plugs = List.of(new RunInfo.Plug(from.id(), cells.get(0), Side.ALL[0]), new RunInfo.Plug(to.id(), cells.get(1), Side.ALL[0]));
        b.check(n.addRun(new RunInfo(n.newRunId(), type, -1, b.h.getLevel().dimension(), cells, plugs, 0), new PortRef(from.id(), a), new PortRef(to.id(), z)), "the run was refused");
    }
}
