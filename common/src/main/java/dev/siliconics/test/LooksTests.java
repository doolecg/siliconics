package dev.siliconics.test;

import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Side;
import dev.siliconics.making.Generator;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackLook;
import dev.siliconics.rack.UnitType;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What players see of a block is what it is on the server. These tests find the blocks, the parts of cables and the units of a
 * rack by themselves, so that a new one is covered as well. Each is put down, brought to work, stopped and loaded again.
 */
final class LooksTests {
    private LooksTests() {}

    /** Tests the blocks are shared out among, so that there is room for all and they run side by side. */
    private static final int GROUPS = 6;
    private static final int ROW = 3, STEP = 10;

    static void register() {
        for (int i = 0; i < GROUPS; i++) {
            int group = i;
            SharedGameTests.add("everyBlockIsSeenAsItIs" + (i + 1), 600, h -> everyBlockIsSeenAsItIs(h, group));
        }
        SharedGameTests.add("everyPartIsSeenAsItIs", 600, LooksTests::everyPartIsSeenAsItIs);
        SharedGameTests.add("everyUnitIsSeenAsItIs", 600, LooksTests::everyUnitIsSeenAsItIs);
        SharedGameTests.add("loadingIsSilent", 200, LooksTests::loadingIsSilent);
        SharedGameTests.add("failedDriveShowsOnItsRack", 200, LooksTests::failedDriveShowsOnItsRack);
    }

    // ------------------------------------------------------------------ somebody who looks on
    /** A player whose game is followed from the packets it gets, and what stands on the platform. */
    static final class Onlooker {
        final Bench b;
        final GameTestHelper h;
        final ServerLevel level;
        private final AABB area;
        /** The player's own game, and those of players who came later. */
        final List<ClientCopy> games = new ArrayList<>();
        private boolean feeding = true;

        Onlooker(Bench b) {
            this.b = b;
            h = b.h;
            level = h.getLevel();
            BlockPos a = h.absolutePos(BlockPos.ZERO), z = h.absolutePos(new BlockPos(31, 11, 31));
            area = AABB.encapsulatingFullBlocks(a, z);
            games.add(new ClientCopy(level, area));
            b.player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(16, 2, 16))));
            b.channel.outboundMessages().clear();
            level.getChunkSource().move(b.player);
            h.onEachTick(this::read);
        }
        private void read() {
            // The next chunks are only sent once the game has said that it has the last ones.
            b.player.connection.chunkSender.onChunkBatchReceivedByClient(64);
            for (Object p; (p = b.channel.readOutbound()) != null; ) for (ClientCopy game : games) game.take(p);
        }
        /** Somebody else comes here now and sees from then on what changes. */
        void arrives() {
            read();
            games.add(ClientCopy.arriving(level, area));
        }

        /** Every way in which a player sees something else than is there. */
        List<String> wrong() {
            read();
            List<String> out = new ArrayList<>();
            RegistryAccess registries = level.registryAccess();
            ClientCopy fresh = ClientCopy.arriving(level, area);
            for (int i = 0; i < games.size(); i++) {
                ClientCopy game = games.get(i);
                String who = i == 0 ? "" : " to a player who came later";
                fresh.each(pos -> {
                    BlockState is = level.getBlockState(pos), seen = game.getBlockState(pos);
                    String name = BuiltInRegistries.BLOCK.getKey(is.getBlock()).getPath() + " at " + h.relativePos(pos).toShortString() + who;
                    if (is != seen) { out.add(name + " is " + is + " and looks like " + seen); return; }
                    if (!(level.getBlockEntity(pos) instanceof BlockEntity there) || !ours(is.getBlock()) || !plain(there)) return;
                    BlockEntity old = game.getBlockEntity(pos), now = fresh.getBlockEntity(pos);
                    if (old == null || now == null) { out.add(name + " has no block entity"); return; }
                    CompoundTag truth = there.getUpdateTag(registries), has = old.getUpdateTag(registries), anew = now.getUpdateTag(registries);
                    if (!truth.equals(has)) out.add(name + " is " + truth + " and looks like " + has);
                    if (!truth.equals(anew)) out.add(name + " is " + truth + " and is read as " + anew);
                    if (old instanceof BoxSource o && !o.boxes().equals(((BoxSource) now).boxes())) out.add(name + " is drawn differently after a change than after coming here");
                    if (old instanceof Audible && !loops(old).equals(loops(now))) out.add(name + " sounds like " + loops(old) + " and not like " + loops(now));
                });
            }
            return out;
        }
        /** Checks what players see. Something that changes right now has a moment to arrive. */
        void same(String when, Runnable then) { same(when, 20, then); }
        private void same(String when, int left, Runnable then) {
            List<String> wrong = wrong();
            if (wrong.isEmpty()) then.run();
            else if (left == 0) h.fail(when + ": " + String.join("; ", wrong));
            else h.runAfterDelay(1, () -> same(when, left - 1, then));
        }

        /** Keeps everything on the platform full of energy, or takes it all away. */
        void feeds() { if (feeding) hosts(be -> { if (be instanceof Faces.Energy e && e.energyAt(null) instanceof EnergyPort port) port.insert(Long.MAX_VALUE / 4, true); }); }
        void cut() {
            feeding = false;
            hosts(this::drain);
        }
        void feed() { feeding = true; }
        private void drain(BlockEntity be) {
            if (be instanceof Faces.Energy e && e.energyAt(null) instanceof EnergyPort port) port.extract(Long.MAX_VALUE / 4, true);
            if (be instanceof DeviceHost host) host.devices(b::drain);
        }
        void hosts(Consumer<BlockEntity> seen) { games.getFirst().each(pos -> { if (level.getBlockEntity(pos) instanceof BlockEntity be && ours(be.getBlockState().getBlock())) seen.accept(be); }); }

        /** As the chunks here would unload and load again. */
        void reload() {
            hosts(be -> {
                CompoundTag saved = be.saveWithFullMetadata(level.registryAccess());
                level.removeBlockEntity(be.getBlockPos());
                level.setBlockEntity(BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), saved, level.registryAccess()));
            });
            games.clear();
            arrives();
        }

        /** Lamps and hums that go on although there is neither power nor anything to work on. */
        List<String> awake() {
            List<String> out = new ArrayList<>();
            ClientCopy game = games.getLast();
            hosts(be -> {
                BlockEntity seen = game.getBlockEntity(be.getBlockPos());
                String name = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
                // Fuel that has been lit burns to its end.
                if (be instanceof Generator g && g.flame() > 0) return;
                if (be.getBlockState().hasProperty(MachineBlock.LIT) && be.getBlockState().getValue(MachineBlock.LIT)) out.add(name + " is lit");
                if (seen instanceof Audible && !loops(seen).isEmpty()) out.add(name + " sounds like " + loops(seen));
                if (seen instanceof CableEntity c) for (CablePart p : c.parts()) {
                    boolean off = be instanceof CableEntity real && real.part(p.side) != null && !real.part(p.side).device().on();
                    if (off && p.boxes().stream().anyMatch(LooksTests::glows)) out.add(p.kind.id() + " is lit");
                }
                if (seen instanceof RackEntity r && be instanceof RackEntity real) for (RackEntity.Fitted f : real.fitted()) for (RackLook look : r.looks()) {
                    if (look.at() == f.at() && !f.device().on() && look.light() != 0) out.add("unit " + look.type() + " is lit");
                }
            });
            return out;
        }
        void asleep(String when) {
            List<String> awake = awake();
            b.check(awake.isEmpty(), when + ": " + String.join("; ", awake));
        }
    }

    private static boolean ours(Block block) { return BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Siliconics.ID); }
    /** Whether the game itself sends what changes. A part built on a machine of another mod sends it with packets of that mod, which are not read here. */
    private static boolean plain(BlockEntity be) {
        Class<?> c = be.getClass();
        while (c.getName().startsWith("dev.siliconics.")) c = c.getSuperclass();
        return c == BlockEntity.class;
    }
    private static boolean glows(ModelBox box) {
        for (Side side : Side.ALL) if (box.face(side) instanceof ModelBox.Face f && f.glow()) return true;
        return false;
    }
    private static Map<String, Double> loops(BlockEntity be) {
        Map<String, Double> out = new TreeMap<>();
        ((Audible) be).hum((cue, load) -> out.put(cue.name(), load));
        return out;
    }

    /** All that happens to what stands on the platform, with a look at it after each step. */
    private static void lives(Onlooker o, Runnable work, Runnable stop) {
        GameTestHelper h = o.h;
        h.onEachTick(o::feeds);
        h.runAfterDelay(40, () -> o.same("put down", () -> {
            work.run();
            h.runAfterDelay(60, () -> o.same("at work", () -> {
                o.arrives();
                o.cut();
                stop.run();
                // Twice, as a source may have given something on just before it was emptied.
                h.runAfterDelay(30, () -> {
                    o.cut();
                    h.runAfterDelay(50, () -> o.same("stopped", () -> {
                        o.asleep("stopped");
                        o.feed();
                        h.runAfterDelay(60, () -> o.same("started again", () -> {
                            // The power goes while nobody is near.
                            o.cut();
                            o.reload();
                            o.cut();
                            h.runAfterDelay(60, () -> o.same("loaded again without power", () -> {
                                o.asleep("loaded again without power");
                                o.feed();
                                h.runAfterDelay(60, () -> o.same("with power again", h::succeed));
                            }));
                        }));
                    }));
                });
            }));
        }));
    }

    // ------------------------------------------------------------------ blocks
    /** Every block of the mod that has a block entity when it is put down. */
    private static List<Block> blocks() {
        List<Block> out = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            // A cable block is nothing without what is in it. Its parts have a test of their own.
            if (!ours(block) || block instanceof CableBlock || !(block instanceof EntityBlock e)) continue;
            if (e.newBlockEntity(BlockPos.ZERO, block.defaultBlockState()) != null) out.add(block);
        }
        return out;
    }
    private static BlockPos station(int i) { return new BlockPos(2 + i % ROW * STEP, 1, 2 + i / ROW * STEP); }

    private static void everyBlockIsSeenAsItIs(GameTestHelper h, int group) {
        Bench b = new Bench(h);
        Onlooker o = new Onlooker(b);
        List<Block> all = blocks(), mine = new ArrayList<>();
        for (int i = group; i < all.size(); i += GROUPS) mine.add(all.get(i));
        b.check(!mine.isEmpty() && mine.size() <= ROW * ROW, all.size() + " blocks do not fit into " + GROUPS + " tests");
        for (int i = 0; i < mine.size(); i++) {
            BlockPos at = station(i), computer = at.east(4), source = at.south(4);
            BlockState state = mine.get(i).defaultBlockState();
            h.setBlock(at, state);
            BlockPos pos = h.absolutePos(at);
            mine.get(i).setPlacedBy(o.level, pos, state, b.player, ItemStack.EMPTY);
            b.networks().attach(o.level.getBlockEntity(pos));
            b.computer(computer, "ssd");
            b.machine("tower_case", source, Direction.NORTH);
        }
        h.runAfterDelay(5, () -> {
            // Blocks without a socket for one of these refuse it on every side, and do without.
            for (int i = 0; i < mine.size(); i++) {
                join(b, CableType.CAT5E, station(i), Direction.EAST);
                join(b, CableType.POWER, station(i), Direction.SOUTH);
            }
        });
        h.runAfterDelay(95, () -> {
            List<String> awake = o.awake();
            Siliconics.LOG.info("Of {} these are at work: {}", mine.stream().map(x -> BuiltInRegistries.BLOCK.getKey(x).getPath()).toList(), awake);
            b.check(!awake.isEmpty(), "nothing came on, so nothing was tested");
        });
        lives(o, () -> { for (int i = 0; i < mine.size(); i++) fill(o, station(i)); }, () -> { for (int i = 0; i < mine.size(); i++) empty(o, station(i)); });
    }
    /** A cable to the case that stands on this side, from the first side of the block that takes it. */
    private static void join(Bench b, CableType type, BlockPos at, Direction beside) {
        if (b.cable(type, -1, at.relative(beside, 4), beside.getOpposite(), at, beside) == null) return;
        for (Direction side : Direction.values()) if (side != Direction.DOWN && b.cable(type, -1, at.relative(beside, 4), beside.getOpposite(), at, side) == null) return;
    }
    /** The slots of a block: its own, or those of the devices in it. */
    private static Collection<Container> slots(BlockEntity be) {
        Map<Object, Container> out = new LinkedHashMap<>();
        if (be instanceof Container c) out.put(be, c);
        if (be instanceof DeviceHost host) host.devices(d -> { if (d instanceof Container c) out.put(d, c); });
        return out.values();
    }
    /** Puts the first thing into every slot that it takes. */
    private static void fill(Onlooker o, BlockPos at) {
        for (Container c : slots(o.level.getBlockEntity(o.h.absolutePos(at)))) for (int slot = 0; slot < c.getContainerSize(); slot++) {
            if (!c.getItem(slot).isEmpty()) continue;
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack one = new ItemStack(item);
                if (one.isEmpty() || !c.canPlaceItem(slot, one)) continue;
                c.setItem(slot, one.copyWithCount(Math.min(8, Math.min(c.getMaxStackSize(one), one.getMaxStackSize()))));
                break;
            }
        }
    }
    private static void empty(Onlooker o, BlockPos at) {
        for (Container c : slots(o.level.getBlockEntity(o.h.absolutePos(at)))) for (int slot = 0; slot < c.getContainerSize(); slot++) c.removeItem(slot, 64);
    }

    // ------------------------------------------------------------------ parts of cables
    private static void everyPartIsSeenAsItIs(GameTestHelper h) {
        Bench b = new Bench(h);
        Onlooker o = new Onlooker(b);
        List<PartKind> all = List.copyOf(PartKind.all());
        b.check(all.size() <= 14, all.size() + " kinds of parts do not fit");
        for (int i = 0; i < all.size(); i++) {
            BlockPos at = part(i);
            b.computer(at.north(3), "ssd");
            b.computer(at.south(3));
            b.fine(b.cable(at.north(3), Direction.SOUTH, at.south(3), Direction.NORTH));
        }
        h.runAfterDelay(5, () -> {
            for (int i = 0; i < all.size(); i++) {
                int run = b.bundle(part(i)).strands().getFirst().run();
                // What takes no place on a cable here says so, and is left out.
                Laying.place(b.player, h.absolutePos(part(i)), Direction.UP, all.get(i), new ItemStack(all.get(i).item().get()), run);
            }
        });
        TreeSet<String> seen = new TreeSet<>();
        lives(o, () -> {
            o.hosts(be -> { if (be instanceof CableEntity c) for (CablePart p : c.parts()) seen.add(p.kind.id()); });
            b.check(seen.size() > all.size() / 2, "only " + seen + " of " + all.size() + " parts are there");
        }, () -> {});
    }
    private static BlockPos part(int i) { return new BlockPos(2 + i % 7 * 4, 1, 5 + i / 7 * 12); }

    // ------------------------------------------------------------------ racks
    private static void everyUnitIsSeenAsItIs(GameTestHelper h) {
        Bench b = new Bench(h);
        Onlooker o = new Onlooker(b);
        // A strip first, then as many units as there is room for.
        List<RackEntity> racks = new ArrayList<>();
        RackEntity rack = null;
        int room = 0;
        for (UnitType type : UnitType.values()) {
            if (type == UnitType.POWER_STRIP) continue;
            if (rack == null || room + type.height > RackEntity.UNITS) {
                racks.add(rack = (RackEntity) b.machine("server_rack", new BlockPos(4 + racks.size() * 4, 1, 10), Direction.NORTH));
                b.fine(rack.fit(b.player, new ItemStack(UnitType.POWER_STRIP.item()), 0));
                room = UnitType.POWER_STRIP.height;
            }
            b.fine(rack.fit(b.player, new ItemStack(type.item()), room));
            room += type.height;
        }
        lives(o, () -> { for (RackEntity r : racks) fill(o, h.relativePos(r.getBlockPos())); }, () -> {});
    }

    /** What ran when its chunk was saved runs on when it loads, so nobody hears it go off and on. */
    private static void loadingIsSilent(GameTestHelper h) {
        Bench b = new Bench(h);
        Onlooker o = new Onlooker(b);
        h.onEachTick(o::feeds);
        b.computer(station(0), "hdd");
        ((dev.siliconics.nas.NasEntity) b.machine("nas_4", station(1), Direction.NORTH)).nas().setItem(0, Bench.stack("hdd", 1));
        b.machine("tape_library", station(2), Direction.NORTH);
        b.machine("switch_8", station(3), Direction.NORTH);
        b.machine("tower_case", station(3).south(4), Direction.NORTH);
        join(b, CableType.POWER, station(3), Direction.SOUTH);
        h.runAfterDelay(60, () -> {
            for (int i = 0; i < 4; i++) b.check(h.getBlockState(station(i)).getValue(MachineBlock.LIT), h.getBlockState(station(i)) + " does not run");
            TreeSet<String> heard = new TreeSet<>();
            Consumer<Sounds.Played> ear = p -> { if (o.area.contains(Vec3.atCenterOf(p.pos()))) heard.add(p.cue().name() + " from " + BuiltInRegistries.BLOCK.getKey(o.level.getBlockState(p.pos()).getBlock()).getPath()); };
            Sounds.HEARD.add(ear);
            o.reload();
            h.runAfterDelay(40, () -> {
                Sounds.HEARD.remove(ear);
                for (int i = 0; i < 4; i++) b.check(h.getBlockState(station(i)).getValue(MachineBlock.LIT), h.getBlockState(station(i)) + " does not run on");
                b.check(heard.isEmpty(), "heard " + heard);
                h.succeed();
            });
        });
    }

    /** The lamp of a server in a rack turns to a fault when a drive breaks, and not only when something else changes as well. */
    private static void failedDriveShowsOnItsRack(GameTestHelper h) {
        Bench b = new Bench(h);
        Onlooker o = new Onlooker(b);
        h.onEachTick(o::feeds);
        BlockPos at = new BlockPos(10, 1, 10);
        RackEntity rack = (RackEntity) b.machine("server_rack", at, Direction.NORTH);
        b.fine(rack.fit(b.player, new ItemStack(UnitType.POWER_STRIP.item()), 0));
        b.fine(rack.fit(b.player, new ItemStack(UnitType.SERVER.item()), 1));
        var server = (Computer) rack.fitted().getLast().device();
        var like = b.computer(new BlockPos(20, 1, 10), "ssd");
        for (int i = 0; i < like.getContainerSize(); i++) if (!like.getItem(i).isEmpty() && !like.getItem(i).is(Bench.stack("hdd", 1).getItem())) server.setItem(i, new ItemStack(like.getItem(i).getItem()));
        h.runAfterDelay(60, () -> {
            b.check(server.on(), "the server does not run: " + server.fault());
            o.same("running", () -> {
                var vault = b.networks().storage().vault();
                for (int i = 0; i < server.getContainerSize(); i++) {
                    var id = DriveItem.id(server.getItem(i));
                    if (id != null && vault.drive(id) != null) vault.drive(id).fail();
                }
                h.runAfterDelay(30, () -> {
                    b.check(server.fault() != null, "no drive has failed");
                    o.same("with a broken drive", h::succeed);
                });
            });
        });
    }
}
