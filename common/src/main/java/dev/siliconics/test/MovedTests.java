package dev.siliconics.test;

import dev.siliconics.Siliconics;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.Dishes;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.Links;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blocks lifted with their data and set down elsewhere, the way Create and Create Aeronautics move them: the block entity is
 * saved and taken out first, so that nothing drops, and then the block goes.
 */
final class MovedTests {
    private MovedTests() {}

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), BY = new BlockPos(6, 3, 2);

    static void register() {
        SharedGameTests.add("movedNetworkStaysJoined", 100, MovedTests::movedNetworkStaysJoined);
        SharedGameTests.add("turnedNetworkStaysJoined", 100, MovedTests::turnedNetworkStaysJoined);
        SharedGameTests.add("carriedLinksStayBound", 200, MovedTests::carriedLinksStayBound);
        SharedGameTests.add("carriedDishStaysPaired", 200, MovedTests::carriedDishStaysPaired);
        SharedGameTests.add("machineMovedAloneLosesItsCable", 100, MovedTests::machineMovedAloneLosesItsCable);
        SharedGameTests.add("copiedNetworkStartsAfresh", 100, MovedTests::copiedNetworkStartsAfresh);
        SharedGameTests.add("nasShowsItsDrives", 100, MovedTests::nasShowsItsDrives);
        SharedGameTests.add("sableTakesDataFirst", 20, MovedTests::sableTakesDataFirst);
    }

    private static void sableTakesDataFirst(GameTestHelper h) {
        Bench b = new Bench(h);
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("sable", "silent_assembly_removal"));
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Siliconics.ID) || !(block instanceof EntityBlock)) continue;
            b.check(block.defaultBlockState().is(tag), block + " is not in the tag for Sable");
        }
        h.succeed();
    }

    private record Piece(BlockPos at, BlockState state, CompoundTag data) {}

    private static List<Piece> read(Bench b, BlockPos from, BlockPos to) {
        ServerLevel level = b.h.getLevel();
        List<Piece> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(b.h.absolutePos(from), b.h.absolutePos(to))) {
            BlockEntity be = level.getBlockEntity(p);
            if (be != null) out.add(new Piece(p.immutable(), level.getBlockState(p), be.saveWithFullMetadata(level.registryAccess())));
        }
        return out;
    }
    private static void lift(Bench b, List<Piece> all) {
        ServerLevel level = b.h.getLevel();
        for (Piece p : all) {
            level.removeBlockEntity(p.at);
            level.setBlock(p.at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
    }
    private static void put(Bench b, List<Piece> all) {
        ServerLevel level = b.h.getLevel();
        for (Piece p : all) {
            BlockPos to = p.at.offset(BY);
            level.setBlock(to, p.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            BlockEntity be = BlockEntity.loadStatic(to, p.state, p.data, level.registryAccess());
            level.setBlockEntity(be);
        }
    }
    /** Where a block goes when everything is turned a quarter clockwise about {@link #A} and then moved by {@code by}. */
    private static BlockPos turned(BlockPos p, BlockPos by) {
        BlockPos d = p.subtract(A);
        return A.offset(-d.getZ(), d.getY(), d.getX()).offset(by);
    }
    private static void putTurned(Bench b, List<Piece> all, BlockPos by) {
        ServerLevel level = b.h.getLevel();
        BlockPos zero = b.h.absolutePos(BlockPos.ZERO);
        for (Piece p : all) {
            BlockPos to = turned(p.at.subtract(zero), by).offset(zero);
            BlockState state = p.state.rotate(Rotation.CLOCKWISE_90);
            level.setBlock(to, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlockEntity(BlockEntity.loadStatic(to, state, p.data, level.registryAccess()));
        }
    }

    private static void turnedNetworkStaysJoined(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(8, 1, 13), by = new BlockPos(12, 2, 3);
        Computer first = b.computer(A);
        // One computer has a single port, so the second cable comes from a switch beside it.
        var hub = (dev.siliconics.gear.Switch) ((dev.siliconics.network.DeviceHost) b.machine("switch_8", A.east(3), Direction.NORTH)).deviceAt(Direction.SOUTH, 0.2);
        b.energy(A.east(3));
        long one = first.id(), two = b.computer(B).id(), middle = hub.id();
        h.setBlock(chest, Blocks.CHEST);
        b.fine(b.cable(A, Direction.EAST, A.east(3), Direction.WEST));
        b.fine(b.cable(B, Direction.NORTH, A.east(3), Direction.SOUTH));
        b.fine(b.cable(chest, Direction.NORTH, A.east(3), Direction.SOUTH));
        PortPlate plate = (PortPlate) b.bundle(chest.north()).part(Direction.SOUTH);
        b.check(plate != null, "no plate at the chest");
        var card = Bench.stack("item_card", 1);
        CardItem.set(card, CardSettings.DEFAULT.withSide(Optional.of(Direction.NORTH)));
        b.check(plate.fit(card), "the card does not fit");
        long port = plate.device().id();
        int cables = b.networks().graph().runsOf(middle).size();
        h.runAfterDelay(5, () -> {
            List<Piece> all = read(b, A.offset(-2, 0, -2), B.offset(6, 2, 1));
            lift(b, all);
            h.runAfterDelay(10, () -> {
                putTurned(b, all, by);
                h.runAfterDelay(5, () -> {
                    b.same(computer(b, turned(A, by)).id(), one, "id of the first computer");
                    b.same(computer(b, turned(B, by)).id(), two, "id of the second computer");
                    b.same(b.networks().graph().runsOf(middle).size(), cables, "cables at the switch");
                    b.check(b.networks().graph().networkOf(one).containsAll(List.of(two, middle, port)), "they are no longer joined");
                    for (var joined : b.networks().graph().runsOf(middle)) {
                        var info = b.networks().run(joined.id());
                        for (var cell : info.cells()) b.check(h.getLevel().getBlockEntity(dev.siliconics.network.RunInfo.pos(cell)) instanceof dev.siliconics.cable.CableEntity e && e.strand(info.id()) != null, "no cable at " + cell);
                    }
                    var there = b.bundle(turned(chest.north(), by));
                    b.check(there != null && there.part(Direction.SOUTH) == null && there.part(Direction.WEST) instanceof PortPlate, "the plate was not turned");
                    PortPlate now = (PortPlate) there.part(Direction.WEST);
                    b.same(now.device().id(), port, "id of the plate");
                    b.check(CardItem.settings(now.card(0)).side().equals(Optional.of(Direction.EAST)), "the card names the side " + CardItem.settings(now.card(0)).side());
                    b.same(dropped(b), 0, "cable dropped");
                    h.succeed();
                });
            });
        });
    }

    private static void carriedLinksStayBound(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(2, 1, 20), still = new BlockPos(10, 1, 20), pair = new BlockPos(14, 1, 20);
        h.setBlock(chest, Blocks.CHEST);
        LinkEntity one = (LinkEntity) b.machine("entangled_link", A, Direction.NORTH), two = (LinkEntity) b.machine("entangled_link", pair, Direction.NORTH),
                other = (LinkEntity) b.machine("entangled_link", still, Direction.NORTH);
        var server = h.getLevel().getServer();
        h.runAfterDelay(2, () -> {
            b.fine(Links.bind(b.player, one, Links.targetOf(h.getLevel(), h.absolutePos(chest))));
            b.fine(Links.bind(b.player, two, Links.targetOf(h.getLevel(), h.absolutePos(still))));
        });
        h.runAfterDelay(5, () -> {
            List<Piece> all = new ArrayList<>(read(b, A, A));
            all.addAll(read(b, pair, pair));
            lift(b, all);
            // Long enough for the once a second check to find the old places empty.
            h.runAfterDelay(50, () -> {
                put(b, all);
                h.runAfterDelay(30, () -> {
                    var first = Links.bound(server, b.entity(A.offset(BY), LinkEntity.class).at());
                    b.check(first != null && first.pos().pos().equals(h.absolutePos(chest)), "the link that stood in for a chest is bound to " + first);
                    var moved = b.entity(pair.offset(BY), LinkEntity.class);
                    var second = Links.bound(server, moved.at());
                    b.check(second != null && second.pos().equals(other.at()), "the carried half of a pair is bound to " + second);
                    var back = Links.bound(server, other.at());
                    b.check(back != null && back.pos().equals(moved.at()), "the half that stayed is bound to " + back);
                    h.succeed();
                });
            });
        });
    }

    private static void carriedDishStaysPaired(GameTestHelper h) {
        Bench b = new Bench(h);
        DishEntity one = (DishEntity) b.machine("dish", A, Direction.NORTH), two = (DishEntity) b.machine("dish", new BlockPos(20, 1, 20), Direction.NORTH);
        long id = one.dish().id(), other = two.dish().id();
        h.runAfterDelay(2, () -> b.fine(Dishes.pair(b.player, one.dish(), other)));
        h.runAfterDelay(5, () -> {
            List<Piece> all = read(b, A, A);
            h.getLevel().setBlock(h.absolutePos(A.above()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            lift(b, all);
            h.runAfterDelay(50, () -> {
                put(b, all);
                h.runAfterDelay(30, () -> {
                    b.same(b.entity(A.offset(BY), DishEntity.class).dish().id(), id, "id of the carried dish");
                    b.same(Dishes.partner(h.getLevel().getServer(), id), other, "partner of the carried dish");
                    b.same(Dishes.partner(h.getLevel().getServer(), other), id, "partner of the one that stayed");
                    h.succeed();
                });
            });
        });
    }

    private static Computer computer(Bench b, BlockPos at) { return b.entity(at, TowerCase.class).computer(); }
    private static int dropped(Bench b) {
        return b.h.getLevel().getEntitiesOfClass(ItemEntity.class, b.h.getBounds().inflate(2), e -> e.getItem().is(Cables.item(CableType.CAT5E))).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void movedNetworkStaysJoined(GameTestHelper h) {
        Bench b = new Bench(h);
        long one = b.computer(A).id(), two = b.computer(B).id();
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        int run = b.networks().graph().runsOf(one).iterator().next().id();
        // Some time passes between lifting and setting down, as it does on a ship.
        h.runAfterDelay(5, () -> {
            List<Piece> all = read(b, A.offset(-2, 0, -1), B.offset(2, 2, 1));
            lift(b, all);
            h.runAfterDelay(10, () -> {
                put(b, all);
                h.runAfterDelay(5, () -> {
                    Computer c = computer(b, A.offset(BY)), d = computer(b, B.offset(BY));
                    b.same(c.id(), one, "id of the first computer");
                    b.same(d.id(), two, "id of the second computer");
                    b.check(b.networks().graph().networkOf(one).contains(two), "the two are no longer joined");
                    var info = b.networks().run(run);
                    b.check(info != null, "the cable is gone");
                    for (var cell : info.cells()) b.check(h.getLevel().getBlockEntity(dev.siliconics.network.RunInfo.pos(cell)) instanceof dev.siliconics.cable.CableEntity e && e.strand(run) != null, "no cable at " + cell);
                    b.same(dropped(b), 0, "cable dropped");
                    h.succeed();
                });
            });
        });
    }

    private static void machineMovedAloneLosesItsCable(GameTestHelper h) {
        Bench b = new Bench(h);
        long one = b.computer(A).id(), two = b.computer(B).id();
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            List<Piece> all = read(b, A, A);
            lift(b, all);
            put(b, all);
            h.runAfterDelay(5, () -> {
                b.same(computer(b, A.offset(BY)).id(), one, "id of the moved computer");
                b.check(!b.networks().graph().networkOf(one).contains(two), "still joined without a cable");
                b.check(b.bundle(A.south()) == null, "a cable that leads nowhere was left");
                b.same(dropped(b), 6, "cable dropped");
                h.succeed();
            });
        });
    }

    private static void copiedNetworkStartsAfresh(GameTestHelper h) {
        Bench b = new Bench(h);
        long one = b.computer(A).id(), two = b.computer(B).id();
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            put(b, read(b, A.offset(-2, 0, -1), B.offset(2, 2, 1)));
            h.runAfterDelay(5, () -> {
                b.same(computer(b, A).id(), one, "id of the original");
                long copy = computer(b, A.offset(BY)).id();
                b.check(copy != one && copy != two && copy != 0, "the copy took the id of the original");
                b.check(b.networks().graph().networkOf(one).contains(two), "the original was cut");
                b.same(dropped(b), 0, "cable dropped");
                h.succeed();
            });
        });
    }

    private static void nasShowsItsDrives(GameTestHelper h) {
        Bench b = new Bench(h);
        NasEntity block = (NasEntity) b.machine("nas_4", A, Direction.NORTH);
        int empty = block.boxes().size();
        block.nas().setItem(1, Bench.stack("hdd", 1));
        b.check(block.nas().lights().equals(List.of(Nas.Light.EMPTY, Nas.Light.HEALTHY, Nas.Light.EMPTY, Nas.Light.EMPTY)), "lamps " + block.nas().lights());
        b.same(block.boxes().size() - empty, 2, "boxes added for a drive: its tray and its lamp");
        block.nas().removeItem(1, 1);
        b.same(block.boxes().size(), empty, "boxes once the drive is out");
        h.succeed();
    }
}
