package dev.siliconics.test;

import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Saves;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.StorageInterface;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Faces;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Stations;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.Vec3;

/**
 * Measures the whole mod in one big world and writes down what each part of it costs: the street of examples with its quantum
 * computer and stored worlds, several bases at work, and one network with hundreds of devices, long cables and thousands of kinds.
 * It fails only when the world does not work. The figures are lines that begin with SPEED.
 */
final class SpeedTest {
    private static final int SWITCHES = 200, ROW = 20, GAP = 7, BARRELS = 60, KINDS = 5_000, SUBNETS = 6;
    /** A recording takes a sample every few milliseconds, so it needs longer to say anything. */
    private static final int LONGER = Boolean.getBoolean("siliconicsSpeedJfr") ? 8 : 1, SAMPLE = 1_200 * LONGER, TRIES = 12 * LONGER;
    private static final int TOWER = -10, NAS = -6, SCREEN = 0, READER = 10, IMPORT = 14, STOCK = 18;
    private static final String[] ORDERS = {"stick", "chest", "torch", "bread", "iron_pickaxe", "hopper"};
    /** Where the network with many devices begins, far from the street and the bases. */
    private static final BlockPos BIG = new BlockPos(0, -60, -400);
    /** More to put into the world, from tests that know another mod: called with a player and a place beside the big network. */
    static final List<BiConsumer<Bench, List<BlockPos>>> MORE = new ArrayList<>();

    static void register(String bases) {
        SharedGameTests.alone("speed", 400_000, h -> new SpeedTest(h, Integer.parseInt(bases)).start());
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final MinecraftServer server;
    private final Bench b;
    /** One builds the street, which moves the place it counts from, and the other counts from the world itself. */
    private final Stations tour, build;
    private final int count;
    private final boolean street = !Boolean.getBoolean("siliconicsSpeedSmall");
    private final boolean record = Boolean.getBoolean("siliconicsSpeedJfr");
    private Bench.Clock clock;
    private final List<Stations> bases = new ArrayList<>();
    private final List<BlockPos> supplies = new ArrayList<>();
    private boolean orders;

    private SpeedTest(GameTestHelper h, int count) {
        this.h = h;
        this.count = count;
        level = h.getLevel();
        server = level.getServer();
        b = new Bench(h);
        tour = new Stations(b.player);
        build = new Stations(b.player);
    }

    private static void say(String line, Object... of) { System.out.println("SPEED " + String.format(Locale.UK, line, of)); }
    private void after(int ticks, Runnable step) { clock.after(ticks, step); }

    // ------------------------------------------------------------------ what each part of the mod takes
    /** One part of the mod that runs in every tick, with its time in each tick of the sample. */
    private static final class Part implements Consumer<MinecraftServer> {
        final String name;
        final Consumer<MinecraftServer> of;
        final List<Long> took = new ArrayList<>();
        long last;
        Part(Consumer<MinecraftServer> of) {
            this.of = of;
            String path = of.getClass().getName().replaceAll("[$/].*", "");
            name = path.substring(path.lastIndexOf('.') + 1);
        }
        @Override public void accept(MinecraftServer s) {
            long began = since = System.nanoTime();
            try { of.accept(s); } finally {
                since = 0;
                last = System.nanoTime() - began;
                took.add(last);
                if (last > SLOW) slow.add(String.format(Locale.UK, "%s took %.1f ms: %s", name, last / 1e6, seen()));
                stacks.clear();
            }
        }
    }
    /** From this many nanoseconds on a part of the mod is asked what it is doing, so that the worst tick has a cause. */
    private static final long SLOW = 3_000_000;
    private static volatile long since;
    private static final List<String> stacks = java.util.Collections.synchronizedList(new ArrayList<>()), slow = new ArrayList<>();
    private static String seen() {
        Map<String, Integer> n = new HashMap<>();
        for (String s : List.copyOf(stacks)) n.merge(s, 1, Integer::sum);
        return n.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(3).map(e -> e.getValue() + " x " + e.getKey()).toList().toString();
    }
    private static void look(Thread at) {
        Thread t = new Thread(() -> {
            while (at.isAlive()) {
                java.util.concurrent.locks.LockSupport.parkNanos(400_000);
                long began = since;
                if (began == 0 || System.nanoTime() - began < 1_000_000) continue;
                StringBuilder out = new StringBuilder();
                int n = 0;
                for (StackTraceElement e : at.getStackTrace()) if (e.getClassName().startsWith("dev.siliconics") && !e.getClassName().contains(".test.") && !e.getMethodName().startsWith("lambda") && n++ < 6) out.append(e.getClassName().replaceAll(".*[.]", "")).append('.').append(e.getMethodName()).append(':').append(e.getLineNumber()).append(" < ");
                if (since == began) stacks.add(out.toString());
            }
        }, "speed watch");
        t.setDaemon(true);
        t.start();
    }
    private final List<Part> parts = new ArrayList<>();
    private final List<Long> ticks = new ArrayList<>();
    private Part networks;
    private void wrap() {
        for (int i = 0; i < Hooks.SERVER_TICK.size(); i++) {
            Part p = new Part(Hooks.SERVER_TICK.get(i));
            Hooks.SERVER_TICK.set(i, p);
            parts.add(p);
            if (p.name.equals("Networks")) networks = p;
        }
    }
    private void unwrap() { Hooks.SERVER_TICK.replaceAll(c -> c instanceof Part p ? p.of : c); }

    private static String figures(List<Long> nanos) {
        long[] all = nanos.stream().mapToLong(Long::longValue).sorted().toArray();
        if (all.length == 0) return "nothing";
        return String.format(Locale.UK, "mean %.4f, middle %.4f, 99%% %.3f, worst %.3f ms", Arrays.stream(all).average().orElse(0) / 1e6, all[all.length / 2] / 1e6, all[all.length * 99 / 100] / 1e6, all[all.length - 1] / 1e6);
    }

    /** Runs for a while and says what it cost, with a recording of it if asked for. */
    private void sample(String name, int length, Runnable next) {
        parts.forEach(p -> p.took.clear());
        ticks.clear();
        slow.clear();
        wires.values().forEach(Wire::clear);
        Map<Long, Long> runs = new HashMap<>();
        for (Network n : b.networks().running()) runs.put(n.id, n.runs());
        var seen = java.util.Collections.newSetFromMap(new IdentityHashMap<Network, Boolean>());
        seen.addAll(b.networks().running());
        int[] built = {0};
        rebuilt = n -> { if (seen.add(n)) built[0]++; };
        Recording jfr = record ? recording() : null;
        after(length, () -> {
            rebuilt = n -> {};
            if (jfr != null) dump(jfr, name);
            say("%s: server tick %s", name, figures(ticks));
            for (Part p : parts) say("%s:   %-14s %s", name, p.name, figures(p.took));
            say("%s:   ticks in which a part took over %d ms: %d", name, SLOW / 1_000_000, slow.size());
            slow.stream().sorted(Comparator.comparingDouble((String t) -> -Double.parseDouble(t.split(" ")[2]))).limit(5).forEach(t -> say("%s:     %s", name, t));
            say("%s:   networks built anew %d in %d ticks, %d networks, %d devices", name, built[0], length, b.networks().running().size(), b.networks().loaded().size());
            b.networks().running().stream().sorted(Comparator.comparingLong((Network n) -> -b.networks().cost(n))).limit(4).forEach(n ->
                    say("%s:   network at %s: %.4f ms, %d devices, %d kinds, %.2f runs a tick", name, n.devices().getFirst().pos().toShortString(), b.networks().cost(n) / 1e6, n.devices().size(), n.index().types(), (n.runs() - runs.getOrDefault(n.id, 0L)) / (double) length));
            wires.forEach((who, w) -> w.say(name + ":   sent to " + who, length));
            next.run();
        });
    }
    private Consumer<Network> rebuilt = n -> {};

    private static Recording recording() {
        try {
            Recording r = new Recording(Configuration.getConfiguration("profile"));
            r.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(5));
            r.start();
            return r;
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static void dump(Recording r, String name) {
        try {
            r.stop();
            r.dump(Files.createDirectories(Path.of("speed")).resolve(name.replaceAll("[^a-z0-9]+", "_") + ".jfr"));
            r.close();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    // ------------------------------------------------------------------ what is sent
    /** Counts what the game sends to one player, as large as it is on the wire before it is packed, and answers as their game would. */
    private final class Wire extends ChannelOutboundHandlerAdapter {
        final ServerPlayer player;
        final Map<String, long[]> sent = new TreeMap<>();
        private final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, Packet<? super ClientGamePacketListener>> codec;

        Wire(ServerPlayer player) {
            this.player = player;
            codec = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(level.registryAccess())).codec();
            for (Field f : Connection.class.getDeclaredFields()) if (f.getType() == Channel.class) try {
                f.setAccessible(true);
                // Another mod may have added one of its own, which is empty here.
                if (f.get(connection(player)) instanceof Channel c) c.pipeline().addLast("speed", this);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }
        @Override public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            count(message);
            promise.setSuccess();
        }
        private void count(Object message) {
            if (message instanceof ClientboundBundlePacket all) { all.subPackets().forEach(this::count); return; }
            String name = message.getClass().getSimpleName().replace("Clientbound", "").replace("Packet", "");
            if (message instanceof ClientboundCustomPayloadPacket p) name = p.payload() instanceof Packets.ToClient to ? "ours " + to.channel() : "payload " + p.payload().type().id();
            if (message instanceof ClientboundBlockEntityDataPacket p) name = "block " + BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(p.getType()).getPath();
            long size = message instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof Packets.ToClient to ? to.data().length : size(message);
            long[] n = sent.computeIfAbsent(name, k -> new long[2]);
            n[0]++;
            n[1] += size;
            if (message instanceof ClientboundChunkBatchFinishedPacket) server.execute(() -> player.connection.handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(64)));
        }
        @SuppressWarnings("unchecked")
        private long size(Object message) {
            var buf = Unpooled.buffer();
            try {
                codec.encode(buf, (Packet<ClientGamePacketListener>) message);
                return buf.readableBytes();
            } catch (RuntimeException e) {
                return 0;
            } finally { buf.release(); }
        }
        void clear() { sent.clear(); }
        long bytes() { return sent.values().stream().mapToLong(n -> n[1]).sum(); }
        long packets() { return sent.values().stream().mapToLong(n -> n[0]).sum(); }
        void say(String title, int length) {
            long mine = sent.entrySet().stream().filter(e -> e.getKey().startsWith("ours") || e.getKey().startsWith("block ")).mapToLong(e -> e.getValue()[1]).sum();
            SpeedTest.say("%s: %d packets, %d bytes, of these %d bytes ours, %.0f bytes a second", title, packets(), bytes(), mine, mine * 20.0 / length);
            sent.entrySet().stream().sorted(Comparator.comparingLong(e -> -e.getValue()[1])).limit(6).forEach(e -> SpeedTest.say("%s:     %-34s %6d packets %9d bytes", title, e.getKey(), e.getValue()[0], e.getValue()[1]));
        }
    }
    private final Map<String, Wire> wires = new TreeMap<>();
    private static Connection connection(ServerPlayer p) {
        try {
            for (Class<?> c = p.connection.getClass(); c != null; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) if (f.getType() == Connection.class) {
                f.setAccessible(true);
                return (Connection) f.get(p.connection);
            }
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        throw new IllegalStateException("no connection");
    }
    /** A player who stands at a place and sees what is round it. */
    private Bench watcher(String name, BlockPos at) {
        Bench who = new Bench(h);
        wires.put(name, new Wire(who.player));
        stand(who, at);
        return who;
    }
    private void stand(Bench who, BlockPos at) {
        who.player.setPos(Vec3.atBottomCenterOf(at));
        level.getChunkSource().move(who.player);
    }

    // ------------------------------------------------------------------ the world
    private void start() {
        clock = new Bench.Clock(h, this::tick);
        long began = System.nanoTime();
        b.player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        List<String> early = Stations.STAGES.subList(0, Stations.STAGES.indexOf("fill"));
        int at = 1;
        if (street) {
            after(at, () -> {
                tour.stage("ground");
                for (long chunk : level.getForcedChunks()) level.getChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
            });
            for (String stage : early.subList(1, early.size())) after(at += 2, () -> tour.stage(stage));
            after(at += 120, () -> tour.stage("fill"));
            for (String stage : List.of("stock", "wall", "show")) after(at += 40, () -> tour.stage(stage));
        }
        for (int i = 0; i < count; i++) {
            int base = i;
            after(at += 2, () -> base(base));
        }
        after(at += 2, this::big);
        after(at += 240, () -> {
            bases.forEach(this::stock);
            bigDrives();
        });
        after(at += 20, () -> {
            bases.forEach(this::seed);
            bigStock();
        });
        after(at + 600, () -> {
            say("the world of %d bases was built in %.1f s: %d devices, %d networks", count, (System.nanoTime() - began) / 1e9, b.networks().loaded().size(), b.networks().running().size());
            wrap();
            look(Thread.currentThread());
            measure();
        });
    }

    private void clear(BlockPos low, BlockPos high) { build.run("fill %d %d %d %d %d %d air".formatted(low.getX(), low.getY(), low.getZ(), high.getX(), high.getY(), high.getZ())); }
    private void load(int x0, int z0, int x1, int z1) {
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) { level.setChunkForced(x, z, true); level.getChunk(x, z); }
    }
    private BlockPos origin(int base) { return new BlockPos(0, 0, 200 + base * 64); }
    private void base(int i) {
        Stations s = new Stations(b.player);
        int z = origin(i).getZ();
        load(-32, z - 16, 31, z + 15);
        s.run("fill -17 -60 %d 21 -52 %d air".formatted(z - 4, z + 8));
        s.run("fill -17 -60 %d 21 -57 %d gray_concrete".formatted(z - 3, z - 3));
        s.baseAt(origin(i));
        bases.add(s);
    }
    private BlockEntity at(Stations s, int x) { return level.getBlockEntity(s.on(Builder.at(x))); }
    private void stock(Stations s) { b.fine(((NasEntity) at(s, NAS)).nas().makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5)); }
    private void seed(Stations s) {
        b.check(((MemoryReader) at(s, READER)).install() > 0, "the reader put no recipe on the drives");
        refill(s);
    }
    private void refill(Stations s) {
        BasesTest.SEEDS.forEach((name, n) -> {
            ResKey key = b.key("minecraft:" + name);
            net(s).insert(null, 0, key, Math.max(0, n - net(s).count(key)), true);
        });
    }
    private Network net(Stations s) { return b.network(s.device(Builder.at(TOWER))); }

    // ------------------------------------------------------------------ one large network
    private final List<BlockPos> switches = new ArrayList<>();
    private BlockPos bigTower, bigNas;
    private static LayState.Point past(BlockPos at) { return new LayState.Point(at, Optional.empty(), 0.5); }
    private void big() {
        int rows = SWITCHES / ROW;
        load(BIG.getX() - 32, BIG.getZ() - 32, BIG.getX() + ROW * GAP + 32, BIG.getZ() + rows * GAP + 48);
        // Villages and plants stand in the way of cables.
        for (int z = -8; z < rows * GAP + 48; z += 8) clear(BIG.offset(-30, 0, z), BIG.offset(ROW * GAP + 30, 12, z + 7));
        for (int i = 0; i < SWITCHES; i++) {
            int row = i / ROW, col = row % 2 == 0 ? i % ROW : ROW - 1 - i % ROW;
            BlockPos at = BIG.offset(col * GAP, 0, row * GAP);
            build.machine("switch_8", at);
            switches.add(at);
            BlockPos tower = at.north(3);
            build.machine("tower_case", tower);
            supplies.add(tower);
            fill(tower);
            build.power(Builder.side(tower, Direction.SOUTH), Builder.side(at, Direction.NORTH));
        }
        for (int i = 1; i < SWITCHES; i++) {
            BlockPos from = switches.get(i - 1), to = switches.get(i);
            // Up, along and down again in steps, so that each cable turns many times.
            List<LayState.Point> way = new ArrayList<>(List.of(Builder.side(from, Direction.UP)));
            BlockPos half = new BlockPos((from.getX() + to.getX()) / 2, from.getY(), (from.getZ() + to.getZ()) / 2);
            way.add(past(from.above(3)));
            if (from.getZ() == to.getZ()) {
                way.add(past(half.above(5)));
                way.add(past(half.above(5).south(2)));
                way.add(past(half.above(3).south(2)));
            }
            way.add(past(to.above(3)));
            way.add(past(to.above(2)));
            way.add(Builder.side(to, Direction.UP));
            build.data(CableType.CAT6A, i % 16, way.toArray(LayState.Point[]::new));
        }
        for (int i = 0; i < BARRELS; i++) {
            BlockPos sw = switches.get(i * 3), barrel = sw.offset(2, 0, 0);
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            build.data(CableType.CAT6A, 2, Builder.side(sw, Direction.EAST), Builder.side(barrel, Direction.SOUTH));
        }
        bigTower = BIG.offset(-6, 0, 0);
        bigNas = BIG.offset(-10, 0, 0);
        build.machine("tower_case", bigTower);
        build.parts(bigTower, "motherboard_server", "cpu_octo", "cooler_liquid", "psu_gold", "ram_64", null);
        build.put(bigTower, Computer.OS, "hdd", 1);
        fill(bigTower);
        supplies.add(bigTower);
        build.machine("nas_8", bigNas);
        for (int i = 0; i < 7; i++) build.put(bigNas, i, "hdd_archive", 1);
        build.data(CableType.CAT6A, 4, Builder.side(bigTower, Direction.EAST), Builder.side(switches.getFirst(), Direction.WEST));
        build.data(CableType.CAT6A, 4, Builder.side(bigNas, Direction.EAST), Builder.side(switches.getFirst(), Direction.SOUTH));
        build.power(Builder.side(bigTower, Direction.NORTH), Builder.side(bigNas, Direction.NORTH));
        BlockPos screen = BIG.offset(-6, 0, 4);
        build.machine("crafting_terminal", screen);
        build.data(CableType.CAT6A, 4, Builder.side(screen, Direction.NORTH), Builder.side(switches.getFirst(), Direction.SOUTH));
        for (int i = 0; i < SUBNETS; i++) {
            BlockPos sw = switches.get(1 + i * 3), block = sw.offset(0, 0, 3);
            var state = dev.siliconics.automation.Automation.STORAGE_INTERFACE.get().defaultBlockState().setValue(StorageInterface.InterfaceBlock.CABLE, Direction.EAST);
            level.setBlockAndUpdate(block, state);
            state.getBlock().setPlacedBy(level, block, state, b.player, ItemStack.EMPTY);
            b.networks().attach(level.getBlockEntity(block));
            BlockPos small = block.east(3);
            build.machine("tower_case", small);
            build.parts(small, "motherboard", "cpu_dual", "cooler", "psu", "ram_4", "ssd");
            build.put(small, Computer.OS, "hdd", 1);
            fill(small);
            supplies.add(small);
            build.data(CableType.CAT5E, 7, Builder.side(block, Direction.EAST), Builder.side(small, Direction.WEST));
            build.data(CableType.CAT5E, 7, Builder.side(sw, Direction.SOUTH), Builder.side(block, Direction.NORTH));
        }
        List<BlockPos> free = new ArrayList<>();
        for (int i = 2; i < switches.size(); i += 3) free.add(switches.get(i));
        for (var more : MORE) more.accept(b, free);
    }
    private void fill(BlockPos at) { if (level.getBlockEntity(at) instanceof Faces.Energy e) e.energyAt(null).insert(Long.MAX_VALUE / 4, true); }
    private Network bigNet() { return b.network(build.device(bigTower)); }
    private void bigDrives() { b.fine(((NasEntity) level.getBlockEntity(bigNas)).nas().makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5)); }
    private ResKey kind(int i) {
        // Half of them plain or with little data, and half with a name of their own, as tools, books and machines of a pack are.
        ItemStack s = new ItemStack(i % 2 == 0 ? Items.PAPER : Items.IRON_PICKAXE);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("kind " + i));
        return b.key(s);
    }
    private void bigStock() {
        Network n = bigNet();
        for (int i = 0; i < KINDS; i++) b.same(n.insert(null, 0, kind(i), 64, true), 64, "stored of kind " + i);
        b.same(n.insert(null, 0, b.key("minecraft:cobblestone"), 100_000, true), 100_000, "stored stone");
        for (int i = 0; i < BARRELS; i++) {
            var plate = (dev.siliconics.automation.PortPlate) ((CableEntity) level.getBlockEntity(switches.get(i * 3).offset(2, 0, 1))).part(Direction.NORTH);
            plate.fit(Builder.card("item_card", CardSettings.DEFAULT.withMode(i % 2 == 0 ? Mode.STOCK : Mode.STORE).withFilter(List.of(b.key("minecraft:cobblestone"))).withAmount(64)));
        }
    }

    // ------------------------------------------------------------------ every tick
    private int turn;
    private void tick() {
        turn++;
        ticks.add(server.getTickTimesNanos()[(server.getTickCount() + 99) % 100]);
        b.networks().running().forEach(rebuilt);
        if (turn % 100 == 0) supplies.forEach(this::fill);
        if (!orders) return;
        for (int i = 0; i < bases.size(); i++) {
            int t = turn + 7 * i;
            Stations s = bases.get(i);
            if (t % 100 == 0) CardsTests.start(b, net(s), b.key("minecraft:" + ORDERS[(t / 100 + i) % ORDERS.length]), 1 + t / 100 % 8);
            if (t % 40 == 0) circulate(s);
            if (t % 1_000 == 0) refill(s);
        }
    }
    private void circulate(Stations s) {
        var from = (net.minecraft.world.Container) at(s, STOCK);
        var to = (net.minecraft.world.Container) at(s, IMPORT);
        for (int i = 0; i < from.getContainerSize(); i++) for (int j = 0; !from.getItem(i).isEmpty() && j < to.getContainerSize(); j++) if (to.getItem(j).isEmpty()) { to.setItem(j, from.removeItem(i, 8)); return; }
    }

    // ------------------------------------------------------------------ the course of it
    private void measure() {
        Bench small = watcher("player in a base", bases.getFirst().on(Builder.at(0).south(3))), large = watcher("player at the big network", BIG.offset(10, 1, 4));
        if (street) watcher("player in the street", new BlockPos(45, -60, 0));
        sample("arriving", 200, () -> sample("idle", SAMPLE, () -> {
            orders = true;
            sample("at work", 2 * SAMPLE, () -> {
                orders = false;
                after(400, () -> windows(small, large, () -> wiring(() -> saving(() -> joining(() -> {
                    sizes();
                    unwrap();
                    h.succeed();
                })))));
            });
        }));
    }

    /** What each window sends while it is open and nothing is clicked. */
    private void windows(Bench small, Bench large, Runnable next) {
        allow(small, bases.getFirst().device(Builder.at(SCREEN)));
        allow(large, build.device(switches.getFirst()));
        List<Runnable> steps = new ArrayList<>();
        Stations s = bases.getFirst();
        Map<String, Integer> places = new java.util.LinkedHashMap<>();
        places.put("terminal", SCREEN);
        places.put("computer", TOWER);
        places.put("switch", -8);
        places.put("nas", NAS);
        places.put("job monitor", 2);
        places.put("warning monitor", 3);
        places.put("fabricator", 11);
        places.forEach((name, x) -> steps.add(() -> open(name, small, () -> ((MachineEntity) at(s, x)).open(small.player), () -> wires.get("player in a base"), steps)));
        steps.add(() -> open("map of a base", small, () -> dev.siliconics.gear.MapMenu.open(small.player, s.device(Builder.at(-8))), () -> wires.get("player in a base"), steps));
        steps.add(() -> open("big terminal", large, () -> build.device(BIG.offset(-6, 0, 4)).open(large.player), () -> wires.get("player at the big network"), steps));
        steps.add(() -> open("big map", large, () -> dev.siliconics.gear.MapMenu.open(large.player, build.device(switches.getFirst())), () -> wires.get("player at the big network"), steps));
        steps.add(next);
        orders = true;
        steps.removeFirst().run();
    }
    private void open(String name, Bench who, Runnable open, java.util.function.Supplier<Wire> wire, List<Runnable> steps) {
        Wire w = wire.get();
        BlockPos was = who.player.blockPosition();
        if (name.equals("big terminal") || name.equals("big map")) stand(who, BIG.offset(-5, 0, 4));
        w.clear();
        networks.took.clear();
        long began = System.nanoTime();
        open.run();
        double opening = (System.nanoTime() - began) / 1e6;
        boolean there = who.player.containerMenu != who.player.inventoryMenu;
        after(4, () -> {
            long first = ours(w);
            w.clear();
            ticks.clear();
            long[] menu = {0};
            int length = 200;
            for (int i = 1; i <= length; i++) after(i, () -> {
                // The tick of the player does this in the game. Its time is taken here.
                long from = System.nanoTime();
                who.player.containerMenu.broadcastChanges();
                menu[0] += System.nanoTime() - from;
            });
            after(length + 1, () -> {
                say("window %-16s open %s, %.2f ms to open, %6d bytes at first, then %7.0f bytes and %5.1f packets a second, %.4f ms a tick on the server", name, there, opening, first, ours(w) * 20.0 / length,
                        w.sent.entrySet().stream().filter(e -> e.getKey().startsWith("ours")).mapToLong(e -> e.getValue()[0]).sum() * 20.0 / length, menu[0] / 1e6 / length);
                who.player.closeContainer();
                stand(who, was);
                after(5, () -> steps.removeFirst().run());
            });
        });
    }
    private void allow(Bench who, NetDevice d) { b.networks().setAccess(d.id(), b.networks().access(d.id()).withPlayer(who.player.getUUID(), java.util.Set.of(dev.siliconics.core.security.Right.values()))); }
    private static long ours(Wire w) { return w.sent.entrySet().stream().filter(e -> e.getKey().startsWith("ours")).mapToLong(e -> e.getValue()[1]).sum(); }

    // ------------------------------------------------------------------ cables
    private final Map<String, List<Long>> times = new java.util.LinkedHashMap<>();
    private void time(String what, long nanos) { times.computeIfAbsent(what, k -> new ArrayList<>()).add(nanos); }
    private <T> T timed(String what, java.util.function.Supplier<T> run) {
        long began = System.nanoTime();
        T out = run.get();
        time(what, System.nanoTime() - began);
        return out;
    }
    private LayState way(LayState.Point... points) { return new LayState(level.dimension(), List.of(points)); }

    private void wiring(Runnable next) {
        orders = false;
        // The ends of the cable: two machines each in an empty field beside the base and beside the big network.
        BlockPos field = bases.getFirst().on(new BlockPos(-14, -60, 12)), plain = BIG.offset(-20, 0, 16);
        load(plain.getX() - 16, plain.getZ() - 16, plain.getX() + 48, plain.getZ() + 48);
        load(field.getX() - 32, field.getZ() - 16, field.getX() + 64, field.getZ() + 48);
        for (BlockPos at : List.of(field, plain)) for (int z = -5; z < 27; z += 8) clear(at.offset(-4, 0, z), at.offset(40, 30, z + 7));
        cable("small network", field, bases.getFirst().on(Builder.at(-2)), () -> cable("big network", plain, switches.get(ROW), () -> {
            times.forEach((what, all) -> say("cable, %-44s %s", what, figures(all)));
            next.run();
        }));
    }
    /** Lays, joins, splits and cuts cables between two switches, the first of which is part of a network. */
    private void cable(String where, BlockPos field, BlockPos member, Runnable next) {
        BlockPos near = field, far = field.offset(24, 0, 8);
        build.machine("switch_24", near);
        build.machine("switch_24", far);
        for (BlockPos at : List.of(near, far)) {
            build.machine("tower_case", at.north(3));
            supplies.add(at.north(3));
            fill(at.north(3));
            build.power(Builder.side(at.north(3), Direction.SOUTH), Builder.side(at, Direction.NORTH));
        }
        // Joined without blocks in between, so that only the cable that is measured lies in the field.
        join(build.device(near), firstDevice(member));
        after(20, () -> {
            Recording jfr = record ? recording() : null;
            round(where, near, far, 0, () -> {
                if (jfr != null) dump(jfr, "cable " + where);
                next.run();
            });
        });
    }
    private NetDevice firstDevice(BlockPos at) {
        NetDevice[] out = {null};
        ((DeviceHost) level.getBlockEntity(at)).devices(d -> { if (out[0] == null) out[0] = d; });
        return out[0];
    }
    private void join(NetDevice from, NetDevice to) {
        Networks n = b.networks();
        n.bridge(n.newRunId(), from, to, 10);
    }
    private void round(String where, BlockPos near, BlockPos far, int number, Runnable next) {
        if (number == TRIES) { next.run(); return; }
        LayState plain = way(Builder.side(near, Direction.UP), Builder.side(far, Direction.UP));
        timed(where + ": finding the way, 33 blocks", () -> Laying.route(level, CableType.CAT6A, plain, true));
        LayState high = way(Builder.side(near, Direction.UP), past(near.offset(0, 24, 0)), past(far.offset(0, 20, 0)));
        timed(where + ": finding the way in the air, 80 blocks", () -> Laying.route(level, CableType.CAT6A, high, false));
        // As while a player with a cable in hand walks down the street of examples, with the cables of the base at one end.
        if (street && number < 4) for (int blocks : new int[]{35, 70}) for (int turn = 0; turn < 3; turn++) {
            LayState walk = way(Builder.side(new BlockPos(-29, -60, -9), Direction.SOUTH), past(new BlockPos(-29 + blocks + turn, -60, turn - 1)));
            timed(where + ": finding the way down the street, " + blocks + " blocks", () -> Laying.route(level, CableType.CAT6A, walk, false));
        }
        LayState none = way(Builder.side(near, Direction.UP), past(far.offset(40, 30, 30)));
        timed(where + ": finding no way, too far", () -> Laying.route(level, CableType.CAT6A, none, false));
        wires.values().forEach(Wire::clear);
        b.fine(timed(where + ": laying it", () -> Laying.lay(b.player, CableType.CAT6A, 3, plain)));
        int run = b.networks().runs().stream().mapToInt(r -> r.id()).max().orElseThrow();
        var cells = b.networks().run(run).cells();
        after(1, () -> {
            time(where + ": the networks in the tick after laying", networks.last);
            after(4, () -> {
                Wire w = wires.values().stream().max(Comparator.comparingLong(Wire::bytes)).orElseThrow();
                if (number == 0) w.say("cable, " + where + ", sent after laying " + cells.size() + " blocks", 20);
                // A second cable that starts in the middle of the first one.
                var middle = cells.get(cells.size() / 2);
                BlockPos third = far.offset(0, 0, 6);
                if (number == 0) build.machine("switch_8", third);
                LayState branch = way(new LayState.Point(new BlockPos(middle.x(), middle.y(), middle.z()), Optional.empty(), 0.5, Optional.of(run)), Builder.side(third, Direction.UP));
                String problem = timed(where + ": joining a cable in its middle", () -> Laying.lay(b.player, CableType.CAT6A, 3, branch));
                b.fine(problem);
                after(1, () -> {
                    time(where + ": the networks in the tick after joining", networks.last);
                    after(4, () -> {
                        var c = cells.get(2);
                        BlockPos at = new BlockPos(c.x(), c.y(), c.z());
                        timed(where + ": breaking one block of it", () -> level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()));
                        after(1, () -> {
                            time(where + ": the networks in the tick after breaking", networks.last);
                            after(4, () -> {
                                // What is left of the branch.
                                for (var info : List.copyOf(b.networks().runs())) if (info.plugs().stream().anyMatch(p -> p.device() == build.device(far).id() || p.device() == build.device(third).id()) && info.type().carriesData()) b.networks().cut(info.id(), level, null, false);
                                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(near, far).inflate(8)).forEach(net.minecraft.world.entity.Entity::discard);
                                after(5, () -> round(where, near, far, number + 1, next));
                            });
                        });
                    });
                });
            });
        });
    }

    // ------------------------------------------------------------------ saving, loading and joining
    private void saving(Runnable next) {
        DimensionDataStorage files = server.overworld().getDataStorage();
        Map<String, SavedData> cache = cache(files);
        Map<String, List<Long>> each = new TreeMap<>();
        Recording jfr = record ? recording() : null;
        for (int i = 0; i < 6 * LONGER; i++) {
            long began = System.nanoTime();
            for (var e : cache.entrySet()) {
                if (!(e.getValue() instanceof Saves.Data d)) continue;
                long from = System.nanoTime();
                d.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
                each.computeIfAbsent(e.getKey().startsWith("siliconics_volume") ? "the drives" : e.getKey(), k -> new ArrayList<>()).add(System.nanoTime() - from);
            }
            time("writing all saved data of the mod", System.nanoTime() - began);
        }
        if (jfr != null) dump(jfr, "saving");
        each.forEach((name, all) -> say("saving %-28s %d files, %.3f ms all at once, %s", name, all.size() / 6 / LONGER, all.stream().mapToLong(Long::longValue).sum() / 6e6 / LONGER, figures(all)));
        say("saving all %s", figures(times.get("writing all saved data of the mod")));
        for (int i = 0; i < 6; i++) {
            cache.values().forEach(d -> { if (d instanceof Saves.Data) d.setDirty(); });
            timed("files.save with all of it changed", () -> { files.save(); return 0; });
        }
        dev.siliconics.platform.Platform.GET.waitForSaves();
        say("saving all to files, on the server thread: %s", figures(times.get("files.save with all of it changed")));
        // The largest drive when one thing was put in, as the mod writes it every ten seconds.
        bigNet().insert(null, 0, b.key("minecraft:cobblestone"), 1, true);
        after(2, () -> {
            List<String> dirty = cache(files).entrySet().stream().filter(e -> e.getValue() != null && e.getValue().isDirty()).map(Map.Entry::getKey).toList();
            timed("files.save", () -> { files.save(); return 0; });
            say("saving after one item was put in: %s, files %s", figures(times.get("files.save")), dirty);
            blocks();
            next.run();
        });
    }
    /** What the blocks of the mod cost when their chunks are saved and sent, by kind. */
    private void blocks() {
        Map<String, long[]> kinds = new TreeMap<>();
        var seen = java.util.Collections.newSetFromMap(new IdentityHashMap<BlockEntity, Boolean>());
        long forced = level.getForcedChunks().stream().mapToLong(c -> {
            var chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            if (chunk != null) seen.addAll(chunk.getBlockEntities().values());
            return 1;
        }).sum();
        for (int pass = 0; pass < 3; pass++) for (BlockEntity be : seen) {
            String name = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString();
            if (!name.startsWith("siliconics")) continue;
            long[] n = kinds.computeIfAbsent(name, k -> new long[4]);
            long from = System.nanoTime();
            be.saveWithFullMetadata(level.registryAccess());
            long half = System.nanoTime();
            var tag = be.getUpdateTag(level.registryAccess());
            long done = System.nanoTime();
            if (pass < 2) continue;
            n[0]++;
            n[1] += half - from;
            n[2] += done - half;
            n[3] += tag.sizeInBytes();
        }
        kinds.entrySet().stream().sorted(Comparator.comparingLong(e -> -e.getValue()[1])).limit(8).forEach(e ->
                say("chunks: %-32s %5d blocks, %.3f ms to save all, %.3f ms to send all, %d bytes of data each", e.getKey(), e.getValue()[0], e.getValue()[1] / 1e6, e.getValue()[2] / 1e6, e.getValue()[3] / e.getValue()[0]));
        say("chunks: %d chunks", forced);
    }
    @SuppressWarnings("unchecked")
    static Map<String, SavedData> cache(DimensionDataStorage files) {
        try {
            Field f = DimensionDataStorage.class.getDeclaredField("cache");
            f.setAccessible(true);
            return (Map<String, SavedData>) f.get(files);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private void joining(Runnable next) {
        long began = System.nanoTime();
        Bench who = new Bench(h);
        say("joining took %.2f ms", (System.nanoTime() - began) / 1e6);
        wires.put("player who joins", new Wire(who.player));
        stand(who, bases.getLast().on(Builder.at(0).south(3)));
        after(200, () -> {
            wires.get("player who joins").say("joining at a base", 200);
            reload(next);
        });
    }
    /** The big network goes out of memory and comes back. */
    private void reload(Runnable next) {
        for (long c : level.getForcedChunks().toLongArray()) if (ChunkPos.getZ(c) < -13) level.setChunkForced(ChunkPos.getX(c), ChunkPos.getZ(c), false);
        for (Wire w : wires.values()) if (w.player.blockPosition().getZ() < -200) { w.player.setPos(Vec3.atBottomCenterOf(bases.getFirst().on(Builder.at(0).south(3)))); level.getChunkSource().move(w.player); }
        gone(next, 4_000);
    }
    private void gone(Runnable next, int left) {
        if (level.getChunkSource().getChunkNow(BIG.getX() >> 4, BIG.getZ() >> 4) != null) {
            b.check(left > 0, "the big network stays loaded");
            after(10, () -> gone(next, left - 10));
            return;
        }
        after(40, () -> {
            parts.forEach(p -> p.took.clear());
            ticks.clear();
            long began = System.nanoTime();
            load(BIG.getX() - 32, BIG.getZ() - 32, BIG.getX() + ROW * GAP + 32, BIG.getZ() + SWITCHES / ROW * GAP + 48);
            double took = (System.nanoTime() - began) / 1e6;
            after(100, () -> {
                say("loading the chunks of the big network took %.1f ms, then the networks %s, all ticks %s", took, figures(networks.took), figures(ticks));
                b.same(bigNet().index().types(), KINDS + 1, "kinds after the big network was loaded again");
                next.run();
            });
        });
    }

    /** How much each list and map that the mod keeps for good holds now. */
    private void sizes() {
        Map<String, Integer> all = new TreeMap<>();
        for (Field f : Networks.class.getDeclaredFields()) try {
            f.setAccessible(true);
            Object v = java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? f.get(null) : f.get(b.networks());
            if (v instanceof Map<?, ?> m) all.put(f.getName(), m.size());
            else if (v instanceof Collection<?> c) all.put(f.getName(), c.size());
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        say("kept by the networks: %s", all);
    }
}
