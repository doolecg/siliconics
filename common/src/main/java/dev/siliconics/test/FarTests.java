package dev.siliconics.test;

import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import dev.siliconics.far.DishBlock;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.far.Dishes;
import dev.siliconics.far.FarData;
import dev.siliconics.far.LinkBlock;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.LinkTool;
import dev.siliconics.far.Links;
import dev.siliconics.far.Relays;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class FarTests {
    private FarTests() {}

    static void register() {
        SharedGameTests.add("twoRelaysJoinBases", 200, FarTests::twoRelaysJoinBases);
        SharedGameTests.add("relaysChain", 200, FarTests::relaysChain);
        SharedGameTests.add("fifthRelayDoesNotLoad", 200, FarTests::fifthRelayDoesNotLoad);
        SharedGameTests.add("unpoweredRelayUnloads", 300, FarTests::unpoweredRelayUnloads);
        SharedGameTests.add("dishTakesWiresInItsCabinet", 40, FarTests::dishTakesWiresInItsCabinet);
        SharedGameTests.add("rainSlowsRelay", 200, FarTests::rainSlowsRelay);
        SharedGameTests.add("outOfRangeStaysApart", 300, FarTests::outOfRangeStaysApart);
        SharedGameTests.add("relayNeedsRights", 100, FarTests::relayNeedsRights);
        SharedGameTests.add("brokenDishSplitsCleanly", 200, FarTests::brokenDishSplitsCleanly);
        SharedGameTests.add("unloadedDishSplitsAndReturns", 200, FarTests::unloadedDishSplitsAndReturns);
        SharedGameTests.add("relaysAndLinksSurviveRestart", 100, FarTests::relaysAndLinksSurviveRestart);
        SharedGameTests.add("linkLimitsFollowConfig", 100, FarTests::linkLimitsFollowConfig);
        SharedGameTests.add("passesAcrossDimensions", 200, FarTests::passesAcrossDimensions);
        SharedGameTests.add("unloadedFarSideMovesNothing", 600, FarTests::unloadedFarSideMovesNothing);
        SharedGameTests.add("chainRefused", 100, FarTests::chainRefused);
        SharedGameTests.add("brokenTargetUnbinds", 200, FarTests::brokenTargetUnbinds);
        SharedGameTests.add("dishSearchesUntilPaired", 120, FarTests::dishSearchesUntilPaired);
        SharedGameTests.add("bannedBlockRefused", 100, FarTests::bannedBlockRefused);
        SharedGameTests.add("linkNeedsRights", 100, FarTests::linkNeedsRights);
        SharedGameTests.add("linkToolBindsByUse", 100, FarTests::linkToolBindsByUse);
        SharedGameTests.add("joinedNetworksShareStorage", 300, FarTests::joinedNetworksShareStorage);
        SharedGameTests.add("brokenPairSplitsCleanly", 300, FarTests::brokenPairSplitsCleanly);
        SharedGameTests.add("linkNeverCountsTwice", 300, FarTests::linkNeverCountsTwice);
    }

    // ------------------------------------------------------------------ helpers
    private static DishEntity dish(Bench b, BlockPos pos) { return (DishEntity) b.machine("dish", pos, Direction.NORTH); }

    /** A computer at {@code at} with a radio card, and a dish four blocks south of it. */
    private record Base(Computer computer, Dish dish, BlockPos at, BlockPos mast) {}

    private static Base base(Bench b, BlockPos at, String card, String... drives) {
        Computer c = b.computer(at, drives);
        c.setItem(Computer.PCIE, Bench.stack(card, 1));
        BlockPos mast = at.south(4);
        Dish d = dish(b, mast).dish();
        b.fine(b.cable(at, Direction.SOUTH, mast, Direction.NORTH));
        return new Base(c, d, at, mast);
    }

    private static void pair(Bench b, Dish from, Dish to) { b.fine(Dishes.pair(b.player, from, to.id())); }

    /** The mast is thinner than a plug's socket, so a wire from the side ends at the cabinet on the foot and never above it. */
    private static void dishTakesWiresInItsCabinet(GameTestHelper h) {
        Bench b = new Bench(h);
        Base base = base(b, new BlockPos(8, 1, 4), "radio_card_advanced");
        var plug = b.bundle(base.mast().north()).strands().getFirst().ways().stream().filter(dev.siliconics.core.cable.Way::plug).findFirst().orElseThrow();
        b.check(Math.abs(plug.stop() + 3.5) < .001, "the plug ends " + -plug.stop() + " sixteenths into the block of the dish, not at its cabinet");
        // What reaches out of the block of the cable still shows its own texture, and not the one stored beside it.
        var out = b.bundle(base.mast().north()).boxes().stream().filter(x -> x.z1() > 16).toList();
        b.check(!out.isEmpty(), "nothing reaches into the block of the dish");
        for (var box : out) for (var side : box.faces().keySet()) {
            var uv = box.uv(side);
            b.check(Math.min(Math.min(uv.u0(), uv.u1()), Math.min(uv.v0(), uv.v1())) >= 0 && Math.max(Math.max(uv.u0(), uv.u1()), Math.max(uv.v0(), uv.v1())) <= 16, "the " + side + " of " + box + " shows " + uv);
        }
        DishEntity dish = (DishEntity) h.getLevel().getBlockEntity(h.absolutePos(base.mast()));
        for (int place = 0; place < dev.siliconics.core.cable.Places.COUNT; place++) {
            double[] at = dev.siliconics.core.cable.Places.point(place);
            b.check(dish.takesPlug(Direction.NORTH, at) == at[1] <= 8, "place " + place + " at the side of a dish");
            b.check(dish.takesPlug(Direction.DOWN, at), "place " + place + " under a dish");
        }
        h.succeed();
    }

    private static boolean joined(Computer a, Computer c) { return a.network() != null && a.network() == c.network(); }
    private static boolean apart(Computer a, Computer c) { return a.network() != null && c.network() != null && a.network() != c.network(); }

    private static boolean loading(GameTestHelper h, Bench b, BlockPos at) {
        return Relays.loading(h.getLevel().getServer(), GlobalPos.of(h.getLevel().dimension(), b.h.absolutePos(at)));
    }

    private static LinkEntity link(Bench b, BlockPos pos) { return (LinkEntity) b.machine("entangled_link", pos, Direction.NORTH); }
    private static LinkBlock.State state(GameTestHelper h, BlockPos pos) { return h.getBlockState(pos).getValue(LinkBlock.STATE); }

    private static String bind(Bench b, LinkEntity link, ServerLevel level, BlockPos absolute) {
        return Links.bind(b.player, link, Links.targetOf(level, absolute));
    }
    private static String bind(Bench b, LinkEntity link, BlockPos relative) { return bind(b, link, b.h.getLevel(), b.h.absolutePos(relative)); }

    private static Platform.Neighbour face(GameTestHelper h, BlockPos link, Direction side) {
        return Platform.GET.neighbour(h.getLevel(), h.absolutePos(link), side);
    }

    private static long held(Container c, net.minecraft.world.item.Item item) {
        long n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    /** A place in another dimension that stays loaded, far from where any other test works. */
    private static BlockPos beyond(GameTestHelper h, ServerLevel level, int offset) {
        BlockPos here = h.absolutePos(BlockPos.ZERO);
        BlockPos there = new BlockPos(here.getX() + offset, 100, here.getZ());
        force(level, there, true);
        level.getChunkAt(there);
        return there;
    }
    private static void force(ServerLevel level, BlockPos pos, boolean on) {
        ChunkPos chunk = new ChunkPos(pos);
        level.setChunkForced(chunk.x, chunk.z, on);
    }

    // ------------------------------------------------------------------ radio
    private static void twoRelaysJoinBases(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic", "ssd"), c = base(b, new BlockPos(20, 1, 6), "radio_card_basic");
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.check(apart(a.computer, c.computer), "the bases are one network before pairing");
            b.network(a.computer).insert(null, 0, stone, 50, true);
            b.check(Dishes.choices(b.player, a.dish).stream().anyMatch(x -> x.id() == c.dish.id()), "the other dish is not listed");
            pair(b, a.dish, c.dish);
            b.check(Dishes.choices(b.player, a.dish).stream().noneMatch(x -> x.id() == c.dish.id()), "a paired dish is still listed");
            b.check(Dishes.pair(b.player, c.dish, a.dish.id()) != null, "a dish was paired twice");
        });
        h.runAfterDelay(30, () -> {
            b.check(joined(a.computer, c.computer), "the relays did not join the bases: " + a.dish.status());
            b.same(a.dish.mbps(), 1_000, "speed of the basic cards");
            b.same(b.network(c.computer).extract(c.computer, 0, stone, 10, true), 10, "items fetched over the radio");
            b.same(b.network(a.computer).count(stone), 40, "items left");
            b.check(loading(h, b, a.at) && loading(h, b, c.at), "a powered relay does not keep its chunk loaded");
            b.same(h.getBlockState(a.mast).getValue(DishBlock.TURN), 4, "the dish does not face east, towards its partner");
            b.same(h.getBlockState(c.mast.above()).getValue(DishBlock.TURN), 12, "the partner does not face west");
            h.succeed();
        });
    }

    /** A dish with power and a card is heard to search until another one answers. One without a card is silent. */
    private static void dishSearchesUntilPaired(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic"), c = base(b, new BlockPos(20, 1, 6), "radio_card_basic");
        DishEntity bare = dish(b, new BlockPos(12, 1, 20));
        h.runAfterDelay(40, () -> {
            b.check(Bench.hums((DishEntity) a.dish.host).equals(List.of(Sounds.RADIO_LOOP)), "a dish without a partner is not heard to search: " + a.dish.status());
            b.check(Bench.hums(bare).isEmpty(), "a dish without a computer is heard");
            pair(b, a.dish, c.dish);
        });
        h.runAfterDelay(80, () -> {
            b.check(Bench.hums((DishEntity) a.dish.host).equals(List.of(Sounds.ANTENNA_LOOP)), "a dish with a partner still searches: " + a.dish.status());
            h.succeed();
        });
    }

    private static void relaysChain(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(3, 1, 6), "radio_card_basic"), c = base(b, new BlockPos(27, 1, 6), "radio_card_advanced", "ssd");
        BlockPos middle = new BlockPos(15, 1, 6), west = new BlockPos(13, 1, 10), east = new BlockPos(17, 1, 10);
        Computer m = b.computer(middle);
        m.setItem(Computer.PCIE, Bench.stack("radio_card_basic", 1));
        m.setItem(Computer.PCIE + 1, Bench.stack("radio_card_basic", 1));
        m.setItem(Computer.PCIE + 2, Bench.stack("nic_10g", 1));
        Dish toA = dish(b, west).dish(), toC = dish(b, east).dish();
        b.fine(b.cable(middle, Direction.SOUTH, west, Direction.NORTH));
        b.fine(b.cable(middle, Direction.SOUTH, east, Direction.NORTH));
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(c.computer).insert(null, 0, stone, 50, true);
            pair(b, a.dish, toA);
            pair(b, toC, c.dish);
        });
        h.runAfterDelay(40, () -> {
            b.check(joined(a.computer, c.computer), "the chain did not join the ends: " + toA.status() + " " + toC.status());
            b.same(b.network(a.computer).extract(a.computer, 0, stone, 10, true), 10, "items fetched across two hops");
            b.same(b.network(a.computer).count(stone), 40, "items left");
            h.succeed();
        });
    }

    private static void fifthRelayDoesNotLoad(GameTestHelper h) {
        Bench b = new Bench(h);
        List<Base> bases = new ArrayList<>();
        for (int i = 0; i < 5; i++) bases.add(base(b, new BlockPos(3 + 6 * i, 1, 18), "radio_card_basic"));
        h.runAfterDelay(50, () -> {
            long loaded = bases.stream().filter(x -> loading(h, b, x.at)).count();
            b.same(loaded, 4, "relays of one player that keep a chunk loaded");
            b.same(bases.stream().filter(x -> x.dish.limited()).count(), 1, "dishes that report the limit");
            h.succeed();
        });
    }

    private static void unpoweredRelayUnloads(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic");
        BlockPos at = h.absolutePos(a.at);
        ChunkPos chunk = new ChunkPos(at);
        h.runAfterDelay(30, () -> {
            b.check(loading(h, b, a.at), "the relay is not loading its chunk");
            b.check(!Platform.GET.loadChunk(h.getLevel(), at, chunk, true), "no chunk ticket is held");
            b.drain(a.computer);
            h.succeedWhen(() -> {
                b.check(!loading(h, b, a.at), "a relay without power still loads its chunk");
                b.check(!Platform.GET.loadChunk(h.getLevel(), at, chunk, false), "the chunk ticket was left behind");
            });
        });
    }

    private static void rainSlowsRelay(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_advanced"), c = base(b, new BlockPos(20, 1, 6), "radio_card_advanced");
        h.runAfterDelay(5, () -> pair(b, a.dish, c.dish));
        h.runAfterDelay(30, () -> {
            b.same(a.dish.mbps(), 10_000, "speed in clear weather");
            h.getLevel().setRainLevel(1);
        });
        h.runAfterDelay(60, () -> {
            // The test world is one biome without rain or snow, so only the sky has changed.
            b.same(a.dish.mbps(), 10_000, "speed of dishes in a dry biome while it rains elsewhere");
            // The game reads a biome a few blocks off at random, so the plains reach well past the dish but not to the other one.
            BlockPos from = h.absolutePos(c.mast.offset(-6, -4, -6)), to = h.absolutePos(c.mast.offset(6, 6, 6));
            var server = h.getLevel().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "fillbiome " + from.getX() + " " + from.getY() + " " + from.getZ()
                    + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " minecraft:plains");
        });
        h.runAfterDelay(90, () -> {
            b.same(a.dish.mbps(), 5_000, "speed with rain at one dish");
            h.getLevel().setRainLevel(0);
        });
        h.runAfterDelay(120, () -> {
            b.same(a.dish.mbps(), 10_000, "speed after the rain");
            b.check(joined(a.computer, c.computer), "rain cut the link");
            h.succeed();
        });
    }

    private static void outOfRangeStaysApart(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic");
        BlockPos far = new BlockPos(2_504, 1, 6);
        for (int dz = 0; dz <= 4; dz += 4) force(h.getLevel(), h.absolutePos(far.south(dz)), true);
        Base c = base(b, far, "radio_card_advanced");
        h.runAfterDelay(10, () -> {
            b.check(Dishes.choices(b.player, a.dish).stream().noneMatch(x -> x.id() == c.dish.id()), "a dish out of range is listed");
            b.check(Dishes.pair(b.player, a.dish, c.dish.id()) != null, "dishes out of range were paired");
            a.computer.setItem(Computer.PCIE, Bench.stack("radio_card_advanced", 1));
            a.computer.switched(true);
            pair(b, a.dish, c.dish);
        });
        h.runAfterDelay(40, () -> {
            b.check(joined(a.computer, c.computer), "two advanced cards do not reach 2,500 blocks: " + a.dish.status());
            a.computer.setItem(Computer.PCIE, Bench.stack("radio_card_basic", 1));
            a.computer.switched(true);
        });
        h.runAfterDelay(80, () -> {
            b.check(apart(a.computer, c.computer), "a basic card reaches 2,500 blocks");
            b.check(a.dish.status() == Dish.Status.OUT_OF_RANGE, "the dish says " + a.dish.status());
            Relays.release(h.getLevel().getServer(), GlobalPos.of(h.getLevel().dimension(), h.absolutePos(far)));
            for (int dz = 0; dz <= 4; dz += 4) force(h.getLevel(), h.absolutePos(far.south(dz)), false);
            h.succeed();
        });
    }

    private static void relayNeedsRights(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic"), c = base(stranger, new BlockPos(20, 1, 6), "radio_card_basic");
        stranger.player.setGameMode(GameType.SURVIVAL);
        h.runAfterDelay(5, () -> {
            b.check(Dishes.choices(b.player, a.dish).stream().noneMatch(x -> x.id() == c.dish.id()) || b.player.isCreative(), "listed without the right");
            b.check(Dishes.pair(stranger.player, a.dish, c.dish.id()) != null, "paired from a dish of someone else");
            b.check(Dishes.pair(stranger.player, c.dish, a.dish.id()) != null, "paired to a dish of someone else");
            b.check(Dishes.unpair(stranger.player, a.dish) != null, "unpaired a dish of someone else");
            b.check(Dishes.pair(stranger.player, c.dish, 987_654L) != null, "paired with a dish that does not exist");
            h.succeed();
        });
    }

    private static void brokenDishSplitsCleanly(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic", "ssd"), c = base(b, new BlockPos(20, 1, 6), "radio_card_basic", "ssd");
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        h.runAfterDelay(5, () -> {
            b.network(a.computer).insert(null, 0, stone, 50, true);
            b.network(c.computer).insert(null, 0, dirt, 30, true);
            pair(b, a.dish, c.dish);
        });
        h.runAfterDelay(30, () -> {
            b.check(joined(a.computer, c.computer), "not joined");
            // The top half: the whole antenna has to go with it.
            h.setBlock(a.mast.above(), Blocks.AIR);
        });
        h.runAfterDelay(60, () -> {
            h.assertBlockPresent(Blocks.AIR, a.mast);
            b.check(apart(a.computer, c.computer), "still one network after the dish broke");
            b.same(b.network(a.computer).count(stone), 50, "stone at the first base");
            b.same(b.network(a.computer).count(dirt), 0, "dirt seen at the first base");
            b.same(b.network(c.computer).count(dirt), 30, "dirt at the second base");
            b.same(b.network(c.computer).count(stone), 0, "stone seen at the second base");
            b.check(Dishes.partner(h.getLevel().getServer(), c.dish.id()) == 0, "the partner is still paired");
            h.assertItemEntityCountIs(Bench.stack("dish", 1).getItem(), a.mast, 4, 1);
            h.succeed();
        });
    }

    private static void unloadedDishSplitsAndReturns(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic", "ssd"), c = base(b, new BlockPos(20, 1, 6), "radio_card_basic", "ssd");
        ResKey dirt = b.key("minecraft:dirt");
        h.runAfterDelay(5, () -> {
            b.network(c.computer).insert(null, 0, dirt, 30, true);
            pair(b, a.dish, c.dish);
        });
        h.runAfterDelay(30, () -> {
            b.same(b.network(a.computer).count(dirt), 30, "dirt seen from the first base");
            // What happens when the chunk of the far dish unloads.
            b.networks().detach(c.dish);
        });
        h.runAfterDelay(60, () -> {
            b.same(b.network(a.computer).count(dirt), 0, "dirt still seen with the far dish unloaded");
            b.check(a.dish.status() == Dish.Status.PARTNER_AWAY, "the dish says " + a.dish.status());
            b.networks().attach(c.dish);
        });
        h.runAfterDelay(90, () -> {
            b.check(joined(a.computer, c.computer), "the link did not come back");
            b.same(b.network(a.computer).count(dirt), 30, "dirt after loading again");
            h.succeed();
        });
    }

    private static void relaysAndLinksSurviveRestart(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, new BlockPos(4, 1, 6), "radio_card_basic"), c = base(b, new BlockPos(20, 1, 6), "radio_card_basic");
        BlockPos chest = new BlockPos(2, 1, 14), at = new BlockPos(6, 1, 14);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity link = link(b, at);
        h.runAfterDelay(5, () -> {
            pair(b, a.dish, c.dish);
            b.fine(bind(b, link, chest));
        });
        h.runAfterDelay(30, () -> {
            // What a restart does: write the saved data and read it back.
            var server = h.getLevel().getServer();
            var overworld = server.overworld();
            overworld.getDataStorage().save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(overworld.dimension(), server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
            var saved = FarData.of(new net.minecraft.world.level.storage.DimensionDataStorage(folder.toFile(), server.getFixerUpper(), h.getLevel().registryAccess()));
            b.same(saved.partner(a.dish.id()), c.dish.id(), "partner after a restart");
            var bound = saved.bound(link.at());
            b.check(bound != null && bound.pos().pos().equals(h.absolutePos(chest)), "the link forgot its target");
            b.check(saved.loads(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(a.at))), "the relay would not load again");
            h.succeed();
        });
    }

    private static void linkLimitsFollowConfig(GameTestHelper h) {
        Bench b = new Bench(h);
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos there = beyond(h, nether, 12_000), chest = new BlockPos(2, 1, 2);
        nether.setBlock(there, Blocks.CHEST.defaultBlockState(), 3);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity link = link(b, new BlockPos(10, 1, 4));
        h.runAfterDelay(2, () -> {
            // Set and put back within one tick, so that no other test sees it.
            setting("link.otherDimensions", false);
            setting("link.maxDistance", 4);
            String across = bind(b, link, nether, there), away = bind(b, link, chest);
            setting("link.otherDimensions", true);
            setting("link.maxDistance", 0);
            b.check(across != null, "bound across dimensions although the server forbids it");
            b.check(away != null, "bound further than the server allows");
            b.fine(bind(b, link, chest));
            force(nether, there, false);
            h.succeed();
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> void setting(String path, T value) {
        dev.siliconics.Config.all().stream().filter(o -> o.path.equals(path)).forEach(o -> ((dev.siliconics.Config.Option<T>) o).bind(() -> value));
    }

    // ------------------------------------------------------------------ entangled links
    private static void passesAcrossDimensions(GameTestHelper h) {
        Bench b = new Bench(h);
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos chest = beyond(h, nether, 4_000), cauldron = chest.east(2), tower = chest.east(4);
        nether.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        nether.setBlock(cauldron, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), 3);
        nether.setBlock(tower, ((net.minecraft.world.item.BlockItem) Bench.stack("tower_case", 1).getItem()).getBlock().defaultBlockState(), 3);
        Container far = (Container) nether.getBlockEntity(chest);
        far.clearContent();
        BlockPos items = new BlockPos(4, 1, 4), fluids = new BlockPos(8, 1, 4), energy = new BlockPos(12, 1, 4);
        b.fine(bind(b, link(b, items), nether, chest));
        b.fine(bind(b, link(b, fluids), nether, cauldron));
        b.fine(bind(b, link(b, energy), nether, tower));
        ResKey cobble = b.key("minecraft:cobblestone");
        h.runAfterDelay(25, () -> {
            b.same(face(h, items, Direction.UP).items().insert(cobble, 10, true), 10, "items into the far chest");
            b.same(held(far, Items.COBBLESTONE), 10, "items in the far chest");
            b.same(face(h, items, Direction.NORTH).items().extract(cobble, 4, true), 4, "items out of the far chest");
            b.same(held(far, Items.COBBLESTONE), 6, "items left in the far chest");
            b.same(state(h, items).ordinal(), LinkBlock.State.STANDING.ordinal(), "light of a working link");
            ResKey[] water = {null};
            face(h, fluids, Direction.UP).fluids().each((k, n) -> water[0] = k);
            b.check(water[0] != null, "no water is seen through the link");
            b.same(face(h, fluids, Direction.UP).fluids().extract(water[0], 1_000, true), 1_000, "a bucket out of the far cauldron");
            h.assertTrue(nether.getBlockState(cauldron).is(Blocks.CAULDRON), "the far cauldron was not emptied");
            b.same(face(h, energy, Direction.UP).energy().insert(100, true), 100, "FE into the far computer");
            force(nether, chest, false);
            h.succeed();
        });
    }

    private static void unloadedFarSideMovesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos chest = beyond(h, nether, 8_000);
        nether.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        ((Container) nether.getBlockEntity(chest)).setItem(0, new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, 10));
        BlockPos at = new BlockPos(4, 1, 4);
        LinkEntity link = link(b, at);
        b.fine(bind(b, link, nether, chest));
        ResKey cobble = b.key("minecraft:cobblestone");
        var seen = face(h, at, Direction.UP);
        boolean[] checked = {false};
        h.runAfterDelay(5, () -> {
            b.same(seen.items().count(cobble), 10, "items seen while loaded");
            force(nether, chest, false);
            h.succeedWhen(() -> {
                if (!checked[0]) {
                    h.assertTrue(!nether.isLoaded(chest), "the far chunk is still loaded");
                    b.check(seen.items() == null || seen.items().insert(cobble, 5, true) == 0, "items went into an unloaded chunk");
                    b.check(seen.items() == null || seen.items().extract(cobble, 5, true) == 0, "items came out of an unloaded chunk");
                    h.assertTrue(!nether.isLoaded(chest), "the link loaded the far chunk");
                    h.assertTrue(state(h, at) == LinkBlock.State.STAND_WAITING, "the light is not amber yet");
                    b.check(Links.bound(h.getLevel().getServer(), link.at()) != null, "an unloaded target was unbound");
                    checked[0] = true;
                    force(nether, chest, true);
                    nether.getChunkAt(chest);
                }
                h.assertTrue(state(h, at) == LinkBlock.State.STANDING, "the link did not come back");
                b.same(face(h, at, Direction.UP).items().count(cobble), 10, "items after loading again");
                force(nether, chest, false);
            });
        });
    }

    private static void chainRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(2, 1, 2);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity standing = link(b, new BlockPos(4, 1, 4)), other = link(b, new BlockPos(6, 1, 4));
        LinkEntity one = link(b, new BlockPos(8, 1, 4)), two = link(b, new BlockPos(10, 1, 4));
        h.runAfterDelay(2, () -> {
            b.fine(bind(b, standing, chest));
            b.check(bind(b, other, new BlockPos(4, 1, 4)) != null, "a link was bound to a link that stands in for a block");
            b.check(Links.bound(h.getLevel().getServer(), other.at()) == null, "the refused link is bound");
            b.check(bind(b, other, new BlockPos(6, 1, 4)) != null, "a link was bound to itself");
            b.fine(bind(b, one, new BlockPos(10, 1, 4)));
            b.check(bind(b, other, new BlockPos(8, 1, 4)) != null, "a third link was bound into a pair");
            b.check(Links.bound(h.getLevel().getServer(), two.at()).pos().equals(one.at()), "the pair was broken");
            Computer computer = b.computer(new BlockPos(4, 1, 10));
            LinkEntity cabled = wired(b, computer, new BlockPos(4, 1, 10), new BlockPos(4, 1, 14));
            b.check(bind(b, cabled, chest) != null, "a link with a cable on it was bound to a block");
            h.succeed();
        });
    }

    private static void brokenTargetUnbinds(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(2, 1, 2), at = new BlockPos(6, 1, 4);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity link = link(b, at);
        h.runAfterDelay(2, () -> {
            b.fine(bind(b, link, chest));
            var seen = face(h, at, Direction.UP);
            b.check(seen.items() != null, "the chest is not seen");
            h.setBlock(chest, Blocks.BARREL);
            b.check(seen.items() == null || seen.items().insert(b.key("minecraft:stone"), 1, true) == 0, "items went into the block that replaced the target");
            h.succeedWhen(() -> {
                b.check(Links.bound(h.getLevel().getServer(), link.at()) == null, "still bound to a block that is gone");
                h.assertTrue(state(h, at) == LinkBlock.State.IDLE, "the light is still on");
            });
        });
    }

    private static void bannedBlockRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos banned = new BlockPos(2, 1, 2);
        h.setBlock(banned, Blocks.COMMAND_BLOCK);
        LinkEntity link = link(b, new BlockPos(6, 1, 4));
        h.runAfterDelay(2, () -> {
            b.check(bind(b, link, banned) != null, "a banned block was bound");
            b.check(Links.bound(h.getLevel().getServer(), link.at()) == null, "the link is bound");
            h.succeed();
        });
    }

    private static void linkNeedsRights(GameTestHelper h) {
        Bench owner = new Bench(h), stranger = new Bench(h);
        stranger.player.setGameMode(GameType.SURVIVAL);
        BlockPos tower = new BlockPos(2, 1, 2), at = new BlockPos(6, 1, 4);
        owner.machine("tower_case", tower, Direction.NORTH);
        LinkEntity link = link(stranger, at);
        h.runAfterDelay(2, () -> {
            stranger.check(bind(stranger, link, tower) != null, "a machine of someone else was bound");
            stranger.check(bind(owner, link, tower) != null, "a link of someone else was bound");
            h.succeed();
        });
    }

    private static void linkToolBindsByUse(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(2, 1, 2), at = new BlockPos(6, 1, 4);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity link = link(b, at);
        var tool = Bench.stack("link_tool", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        h.runAfterDelay(2, () -> {
            for (BlockPos pos : new BlockPos[] {chest, at}) {
                BlockPos absolute = h.absolutePos(pos);
                ((LinkTool) tool.getItem()).onItemUseFirst(tool, new UseOnContext(b.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false)));
            }
            var bound = Links.bound(h.getLevel().getServer(), link.at());
            b.check(bound != null && bound.pos().pos().equals(h.absolutePos(chest)), "using the tool did not bind the link");
            h.succeed();
        });
    }

    /** Stands for a quantum processor: it adds qubits to the network of {@code computer} without a cable. */
    private static NetDevice qubits(Bench b, Computer computer, int count) {
        NetDevice qpu = new NetDevice(computer.host, 1) {
            @Override public String kind() { return "siliconics.device.computer"; }
            @Override public Compute compute() { return new Compute(0, 0, 1, count); }
        };
        b.networks().attach(qpu);
        b.networks().bridge(b.networks().newRunId(), computer, qpu, 100);
        return qpu;
    }

    /** A computer with a link cabled to it. */
    private static LinkEntity wired(Bench b, Computer c, BlockPos computer, BlockPos link) {
        LinkEntity e = link(b, link);
        b.fine(b.cable(computer, Direction.SOUTH, link, Direction.NORTH));
        return e;
    }

    private static double bridged(Bench b, LinkEntity a, LinkEntity c) {
        long x = a.device().id(), y = c.device().id();
        return b.networks().graph().snapshot().bridges().stream().filter(br -> br.a() == x && br.b() == y || br.a() == y && br.b() == x)
                .mapToDouble(br -> br.gb()).sum();
    }

    private static final BlockPos A = new BlockPos(4, 1, 6), B = new BlockPos(20, 1, 6);

    private static void joinedNetworksShareStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer a = b.computer(A, "ssd"), c = b.computer(B);
        LinkEntity near = wired(b, a, A, A.south(4)), far = wired(b, c, B, B.south(4));
        ResKey stone = b.key("minecraft:stone");
        NetDevice[] qpu = {null};
        h.runAfterDelay(5, () -> {
            b.network(a).insert(null, 0, stone, 50, true);
            b.fine(bind(b, far, A.south(4)));
        });
        h.runAfterDelay(35, () -> {
            b.check(apart(a, c), "joined without a quantum processor");
            h.assertTrue(state(h, A.south(4)) == LinkBlock.State.JOIN_WAITING, "the light is not amber without qubits");
            qpu[0] = qubits(b, a, 4);
        });
        h.runAfterDelay(100, () -> {
            b.check(joined(a, c), "the links did not join the networks");
            b.check(bridged(b, near, far) == 4, "4 qubits give " + bridged(b, near, far) + " Gb");
            h.assertTrue(state(h, B.south(4)) == LinkBlock.State.JOINED, "the light does not show a joined pair");
            b.same(b.network(c).extract(c, 0, stone, 10, true), 10, "items fetched through the links");
            b.same(b.network(a).count(stone), 40, "items left");
            b.networks().remove(qpu[0]);
        });
        h.runAfterDelay(160, () -> {
            b.check(apart(a, c), "still joined after the quantum processor went");
            h.succeed();
        });
    }

    private static void brokenPairSplitsCleanly(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer a = b.computer(A, "ssd"), c = b.computer(B, "ssd");
        LinkEntity near = wired(b, a, A, A.south(4)), far = wired(b, c, B, B.south(4));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        NetDevice[] qpu = {null};
        h.runAfterDelay(5, () -> {
            b.network(a).insert(null, 0, stone, 50, true);
            b.network(c).insert(null, 0, dirt, 30, true);
            qpu[0] = qubits(b, a, 2);
            b.fine(bind(b, far, A.south(4)));
        });
        h.runAfterDelay(60, () -> {
            b.check(joined(a, c), "not joined");
            h.setBlock(B.south(4), Blocks.AIR);
        });
        h.runAfterDelay(100, () -> {
            b.check(apart(a, c), "still one network after a link broke");
            b.same(b.network(a).count(stone), 50, "stone at the first base");
            b.same(b.network(a).count(dirt), 0, "dirt seen at the first base");
            b.same(b.network(c).count(dirt), 30, "dirt at the second base");
            b.same(b.network(c).count(stone), 0, "stone seen at the second base");
            b.check(Links.bound(h.getLevel().getServer(), near.at()) == null, "the other link is still bound");
            h.assertTrue(state(h, A.south(4)) == LinkBlock.State.IDLE, "the light is still on");
            b.networks().remove(qpu[0]);
            h.succeed();
        });
    }

    private static void linkNeverCountsTwice(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer a = b.computer(A, "ssd"), c = b.computer(B, "ssd");
        for (Computer each : new Computer[] {a, c}) each.setItem(Computer.PCIE, Bench.stack("nic_10g", 1));
        b.fine(b.cable(A, Direction.EAST, B, Direction.WEST));
        LinkEntity near = wired(b, a, A, A.south(4)), far = wired(b, c, B, B.south(4));
        LinkEntity near2 = wired(b, a, A, A.south(8)), far2 = wired(b, c, B, B.south(8));
        ResKey stone = b.key("minecraft:stone");
        NetDevice[] qpu = {null};
        h.runAfterDelay(5, () -> {
            b.network(a).insert(null, 0, stone, 50, true);
            b.network(a).insert(a, 0, stone, 14, true);
            qpu[0] = qubits(b, a, 2);
            b.fine(bind(b, far, A.south(4)));
            b.fine(bind(b, far2, A.south(8)));
        });
        h.runAfterDelay(80, () -> {
            b.check(bridged(b, near, far) > 0 && bridged(b, near2, far2) > 0, "the two pairs are not both joined");
            b.same(b.network(a).count(stone), 64, "items counted with three ways between the computers");
            b.same(b.network(c).extract(null, 0, stone, 1_000, true), 64, "items that can be taken");
            b.same(b.network(a).count(stone), 0, "items left over");
            b.networks().remove(qpu[0]);
            h.succeed();
        });
    }
}
