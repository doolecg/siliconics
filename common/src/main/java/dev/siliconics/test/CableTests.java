package dev.siliconics.test;

import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CableItem;
import dev.siliconics.cable.Cables;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.Strand;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;

final class CableTests {
    private CableTests() {}

    static void register() {
        SharedGameTests.add("pipeModsDigRoundOurBlocks", 20, CableTests::pipeModsDigRoundOurBlocks);
        SharedGameTests.add("nineCablesOneBlock", 40, CableTests::nineCablesOneBlock);
        SharedGameTests.add("breakOneLeavesEight", 40, CableTests::breakOneLeavesEight);
        SharedGameTests.add("reloadKeepsCables", 40, CableTests::reloadKeepsCables);
        SharedGameTests.add("layUsesExactCable", 40, CableTests::layUsesExactCable);
        SharedGameTests.add("followsExistingBundle", 40, CableTests::followsExistingBundle);
        SharedGameTests.add("powerRunsMachineToMachine", 40, CableTests::powerRunsMachineToMachine);
        SharedGameTests.add("powerJoinsPower", 60, CableTests::powerJoinsPower);
        SharedGameTests.add("dataJoinsData", 60, CableTests::dataJoinsData);
        SharedGameTests.add("unlikeCablesStayApart", 40, CableTests::unlikeCablesStayApart);
        SharedGameTests.add("jointGoesWithItsCables", 60, CableTests::jointGoesWithItsCables);
        SharedGameTests.add("jointSurvivesReload", 60, CableTests::jointSurvivesReload);
        SharedGameTests.add("plugsGoIntoSockets", 40, CableTests::plugsGoIntoSockets);
        SharedGameTests.add("creativeUsesNone", 40, CableTests::creativeUsesNone);
        SharedGameTests.add("crimperReturnsCable", 40, CableTests::crimperReturnsCable);
        SharedGameTests.add("dyeColoursTheWholeRun", 40, CableTests::dyeColoursTheWholeRun);
        SharedGameTests.add("cableIsDrawnHoweverItLoads", 200, CableTests::cableIsDrawnHoweverItLoads);
    }

    /** Chunks are drawn on other threads. One that still saw the block without its cables must not leave it invisible. */
    private static void cableIsDrawnHoweverItLoads(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos from = new BlockPos(5, 2, 5), to = new BlockPos(9, 2, 5);
        b.computer(from);
        b.computer(to);
        b.fine(b.cable(CableType.CAT5E, -1, from, Direction.EAST, to, Direction.WEST));
        CableEntity laid = b.bundle(from.east());
        var registries = h.getLevel().registryAccess();
        var full = laid.getUpdateTag(registries);
        // A block entity of its own, as a client has one, so that the laid cable stays as it is.
        CableEntity seen = new CableEntity(laid.getBlockPos(), laid.getBlockState());
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger drawn = new AtomicInteger();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread drawer = Thread.ofPlatform().daemon().start(() -> {
            try { while (!stop.get()) { seen.boxes(); drawn.incrementAndGet(); } } catch (Throwable t) { thrown.set(t); }
        });
        int lost = 0;
        for (int i = 0; i < 3_000 && thrown.get() == null; i++) {
            seen.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, new CompoundTag()));
            seen.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, full));
            // The drawing that was under way has to end first, because what it leaves behind is the question.
            for (int until = drawn.get() + 2; drawn.get() < until && thrown.get() == null; ) Thread.onSpinWait();
            if (seen.boxes().isEmpty()) lost++;
        }
        stop.set(true);
        b.check(thrown.get() == null, "drawing failed: " + thrown.get());
        b.same(lost, 0, "times the cable stayed invisible");
        h.succeed();
    }

    /** Nine pairs of computers whose cables all run straight through one gap in a wall. */
    private static BlockPos nine(Bench b) {
        BlockPos gap = new BlockPos(15, 2, 15);
        for (int x = 2; x < 30; x++) for (int y = 1; y < 12; y++) if (x != gap.getX() || y != gap.getY()) b.h.setBlock(new BlockPos(x, y, 15), net.minecraft.world.level.block.Blocks.STONE);
        // The middle place goes first, from the far ends, so that no other cable passes the block it turns in.
        Direction[] sides = {Direction.WEST, Direction.WEST, Direction.EAST, Direction.WEST, Direction.EAST, Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP};
        for (int z = 5; z <= 25; z++) if (z != 12 && z != 18) b.h.setBlock(new BlockPos(15, 1, z), net.minecraft.world.level.block.Blocks.STONE);
        for (int i = 0; i < 9; i++) {
            Direction side = sides[i];
            BlockPos from = new BlockPos(15, 2, 5 + i).relative(side), to = new BlockPos(15, 2, 25 - i).relative(side);
            b.computer(from);
            b.computer(to);
            b.fine(b.cable(CableType.CAT5E, i, from, side.getOpposite(), to, side.getOpposite()));
        }
        return gap;
    }

    private static void nineCablesOneBlock(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = b.bundle(nine(b));
        b.check(c != null, "no cable in the gap");
        Set<Integer> places = new HashSet<>();
        for (Strand s : c.strands()) places.add(s.place());
        b.same(places.size(), 9, "places in use");
        b.computer(new BlockPos(3, 1, 5));
        b.computer(new BlockPos(3, 1, 25));
        b.cable(new BlockPos(3, 1, 5), Direction.SOUTH, new BlockPos(3, 1, 25), Direction.NORTH);
        b.same(c.strands().size(), 9, "cables in the gap");
        h.succeed();
    }

    private static void plugsGoIntoSockets(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos from = new BlockPos(3, 1, 5), to = new BlockPos(3, 1, 9);
        b.computer(from);
        b.computer(to);
        b.fine(b.cable(CableType.CAT5E, 0, from, Direction.SOUTH, to, Direction.NORTH));
        for (int z = 6; z < 9; z++) {
            // The floor of a socket is the one dark face it has.
            var floors = b.bundle(new BlockPos(3, 1, z)).boxes().stream().filter(x -> x.faces().values().stream().anyMatch(f -> f.texture().equals("block/part/dark"))).toList();
            b.same(floors.size(), z == 7 ? 0 : 1, "sockets at " + z);
            if (floors.isEmpty()) continue;
            var back = floors.getFirst();
            b.same(back.faces().size(), 6, "sides of the back of a socket, which must be closed all round");
            b.check(Math.abs(back.x1() - back.x0() - 3) < .001 && Math.abs(back.y1() - back.y0() - 3) < .001, "the socket of a thin cable is " + (back.x1() - back.x0()) + " wide");
        }
        // The thickest cable gets a socket of its own size.
        BlockPos bank = new BlockPos(8, 1, 5), other = new BlockPos(8, 1, 9);
        b.machine("battery_bank", bank, Direction.NORTH);
        b.machine("battery_bank", other, Direction.NORTH);
        b.fine(b.cable(CableType.HEAVY, -1, bank, Direction.SOUTH, other, Direction.NORTH));
        var wide = b.bundle(new BlockPos(8, 1, 6)).boxes().stream().filter(x -> x.faces().values().stream().anyMatch(f -> f.texture().equals("block/part/dark"))).findFirst().orElseThrow();
        b.check(Math.abs(wide.x1() - wide.x0() - 6) < .001, "the socket of a heavy cable is " + (wide.x1() - wide.x0()) + " wide");
        h.succeed();
    }

    private static void breakOneLeavesEight(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = b.bundle(nine(b));
        Strand first = c.strands().getFirst();
        CableBlock.breakPiece(h.getLevel(), c, new CableEntity.Target(first, null, 0, c.shape()), b.player, false);
        b.same(c.strands().size(), 8, "cables left");
        b.check(c.strand(first.run()) == null, "the wrong cable went");
        b.same(b.networks().runs().stream().filter(r -> r.cells().contains(c.cell())).count(), 8, "runs left");
        h.succeed();
    }

    private static void reloadKeepsCables(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = b.bundle(nine(b));
        var before = Set.copyOf(c.strands());
        var registries = h.getLevel().registryAccess();
        var saved = c.saveWithFullMetadata(registries);
        CableEntity again = (CableEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(c.getBlockPos(), c.getBlockState(), saved, registries);
        b.check(before.equals(Set.copyOf(again.strands())), "the cables came back different");
        h.succeed();
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private static void layUsesExactCable(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        b.computer(B);
        b.player.setGameMode(GameType.SURVIVAL);
        b.check("siliconics.lay.too_short".equals(b.cable(A, Direction.SOUTH, B, Direction.NORTH)), "laid without cable");
        b.player.getInventory().add(CableItem.stack(CableType.CAT5E, -1, 10));
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.same(b.player.getInventory().countItem(Cables.item(CableType.CAT5E)), 4, "cable left after a run of 6 blocks");
        h.succeed();
    }

    private static void creativeUsesNone(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.same(b.player.getInventory().countItem(Cables.item(CableType.CAT5E)), 0, "cable in hand");
        h.succeed();
    }

    private static void followsExistingBundle(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos c = new BlockPos(7, 1, 10), d = new BlockPos(7, 1, 17);
        for (BlockPos p : new BlockPos[] {A, B, c, d}) b.computer(p);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(c, Direction.SOUTH, d, Direction.NORTH));
        long shared = 0;
        for (int z = 11; z < 17; z++) { CableEntity e = b.bundle(new BlockPos(5, 1, z)); if (e != null && e.strands().size() == 2) shared++; }
        b.check(shared >= 2, "the second cable did not join the first, they share " + shared + " blocks");
        h.succeed();
    }

    /** Machines side by side with a power cable from each to the next, so the middle ones hold two plugs on one side. */
    private static void powerRunsMachineToMachine(GameTestHelper h) {
        Bench b = new Bench(h);
        for (int x = 4; x < 8; x++) b.machine("generator", new BlockPos(x, 1, 10), Direction.NORTH);
        Computer last = b.computer(new BlockPos(8, 1, 10));
        b.energy(new BlockPos(4, 1, 10));
        for (int x = 4; x < 8; x++) b.fine(b.cable(CableType.POWER, 0, new BlockPos(x, 1, 10), Direction.SOUTH, new BlockPos(x + 1, 1, 10), Direction.SOUTH));
        b.same(b.bundle(new BlockPos(6, 1, 11)).strands().size(), 2, "cables behind the middle machine");
        b.check(b.networks().graph().runsOf(last.id()).size() == 1, "the last machine is not joined");
        h.succeed();
    }

    /** Lays a cable from the south side of a block to the cable that passes another block. */
    private static String join(Bench b, CableType type, int colour, BlockPos from, BlockPos at) {
        CableEntity c = b.bundle(at);
        LayState.Point end = new LayState.Point(b.h.absolutePos(at), Optional.empty(), 0, Optional.of(c.strands().getFirst().run()));
        return Laying.lay(b.player, type, colour, new LayState(b.h.getLevel().dimension(), List.of(b.point(from, Direction.SOUTH), end)));
    }
    private static final BlockPos J1 = new BlockPos(4, 1, 10), J2 = new BlockPos(12, 1, 10), J3 = new BlockPos(8, 1, 4), J4 = new BlockPos(10, 1, 4), MEET = new BlockPos(8, 1, 11);

    private static void powerJoinsPower(GameTestHelper h) {
        Bench b = new Bench(h);
        ((net.minecraft.world.Container) b.machine("generator", J1, Direction.NORTH)).setItem(0, Bench.stack("minecraft:coal", 8));
        b.machine("switch_8", J2, Direction.NORTH);
        DeviceHost third = (DeviceHost) b.machine("switch_8", J3, Direction.NORTH);
        b.fine(b.cable(CableType.POWER, -1, J1, Direction.SOUTH, J2, Direction.SOUTH));
        b.fine(join(b, CableType.POWER, -1, J3, MEET));
        NetDevice[] d = new NetDevice[1];
        third.devices(x -> d[0] = x);
        h.runAfterDelay(20, () -> {
            b.check(d[0].on(), "no power comes through the joint");
            b.same(b.bundle(MEET).strands().stream().filter(s -> s.joint() != 0).count(), 3, "cables at the joint");
            h.succeed();
        });
    }

    private static void dataJoinsData(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(J1), two = b.computer(J2), three = b.computer(J3), four = b.computer(J4);
        b.fine(b.cable(CableType.CAT6A, 5, J1, Direction.SOUTH, J2, Direction.SOUTH));
        b.fine(join(b, CableType.CAT6A, 5, J3, MEET));
        // A second one at the same joint makes no new joint.
        b.fine(join(b, CableType.CAT6A, 5, J4, MEET));
        var graph = b.networks().graph();
        b.same(b.bundle(MEET).strands().stream().filter(s -> s.joint() != 0).map(Strand::joint).distinct().count(), 1, "joints");
        h.runAfterDelay(20, () -> {
            for (Computer c : List.of(two, three, four)) {
                b.check(graph.networkId(c.id()) == graph.networkId(one.id()), "a computer is not on the network");
                b.check(graph.path(one.id(), c.id()).isPresent(), "there is no way to a computer");
            }
            h.succeed();
        });
    }

    private static void unlikeCablesStayApart(GameTestHelper h) {
        Bench b = new Bench(h);
        for (BlockPos p : List.of(J1, J2, J3)) b.computer(p);
        b.fine(b.cable(CableType.CAT6A, 5, J1, Direction.SOUTH, J2, Direction.SOUTH));
        b.check("siliconics.lay.join_unlike".equals(join(b, CableType.CAT6A, 4, J3, MEET)), "another colour was joined");
        b.check("siliconics.lay.join_unlike".equals(join(b, CableType.CAT5E, 5, J3, MEET)), "another kind was joined");
        b.same(b.networks().graph().runsOf(b.entity(J1, dev.siliconics.computer.TowerCase.class).computer().id()).size(), 1, "cables of the first computer");
        b.check(b.bundle(MEET).strands().getFirst().joint() == 0, "a joint was left behind");
        h.succeed();
    }

    /** What was laid is what comes back, whichever way it comes apart. */
    private static void jointGoesWithItsCables(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(J1);
        for (BlockPos p : List.of(J2, J3)) b.computer(p);
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.getInventory().add(CableItem.stack(CableType.CAT5E, -1, 64));
        b.fine(b.cable(CableType.CAT5E, -1, J1, Direction.SOUTH, J2, Direction.SOUTH));
        b.fine(join(b, CableType.CAT5E, -1, J3, MEET));
        int left = b.player.getInventory().countItem(Cables.item(CableType.CAT5E));
        int run = b.networks().graph().runsOf(one.id()).iterator().next().id();
        b.networks().cut(run, h.getLevel(), h.absolutePos(MEET), true);
        b.same(b.bundle(MEET).strands().size(), 2, "cables left at the joint");
        b.networks().cut(b.bundle(MEET).strands().getFirst().run(), h.getLevel(), h.absolutePos(MEET), true);
        b.check(b.bundle(MEET) == null, "the last cable still hangs from its joint");
        h.runAfterDelay(2, () -> {
            int[] n = {b.player.getInventory().countItem(Cables.item(CableType.CAT5E))};
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, h.getBounds().inflate(2), e -> e.getItem().is(Cables.item(CableType.CAT5E))).forEach(e -> n[0] += e.getItem().getCount());
            b.same(n[0], 64, "cables, of which " + left + " were left over");
            h.succeed();
        });
    }

    private static void jointSurvivesReload(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(J1), three;
        b.computer(J2);
        three = b.computer(J3);
        b.fine(b.cable(CableType.CAT5E, -1, J1, Direction.SOUTH, J2, Direction.SOUTH));
        b.fine(join(b, CableType.CAT5E, -1, J3, MEET));
        long joint = b.bundle(MEET).strands().getFirst().joint();
        BlockPos pos = h.absolutePos(MEET);
        var level = h.getLevel();
        var saved = b.bundle(MEET).saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        b.check(b.networks().graph().path(one.id(), three.id()).isEmpty(), "a joint that is not loaded passes traffic");
        level.setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
        h.runAfterDelay(10, () -> {
            b.same(b.bundle(MEET).strands().getFirst().joint(), joint, "the joint");
            b.check(b.networks().graph().path(one.id(), three.id()).isPresent(), "the joint came back without its cables");
            h.succeed();
        });
    }

    private static void crimperReturnsCable(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer a = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        CableEntity c = b.bundle(new BlockPos(5, 1, 13));
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Cables.CRIMPER.get()));
        CableBlock.breakPiece(h.getLevel(), c, new CableEntity.Target(c.strands().getFirst(), null, 0, c.shape()), b.player, true);
        b.check(b.networks().graph().runsOf(a.id()).isEmpty(), "the run is still there");
        b.check(b.bundle(new BlockPos(5, 1, 13)) == null, "an empty cable block was left");
        h.runAfterDelay(2, () -> {
            int[] n = {b.player.getInventory().countItem(Cables.item(CableType.CAT5E))};
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, h.getBounds().inflate(2), e -> e.getItem().is(Cables.item(CableType.CAT5E))).forEach(e -> n[0] += e.getItem().getCount());
            b.same(n[0], 6, "cable returned");
            h.succeed();
        });
    }

    private static void dyeColoursTheWholeRun(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        int run = b.bundle(new BlockPos(5, 1, 13)).strands().getFirst().run();
        b.networks().recolour(run, 14);
        for (int z = 11; z < 17; z++) b.same(b.bundle(new BlockPos(5, 1, z)).strand(run).colour(), 14, "colour");
        h.succeed();
    }

    /** Every block of ours that a player places is in the tag Pipe Connector reads. Blocks of ruins may go. */
    private static void pipeModsDigRoundOurBlocks(GameTestHelper h) {
        var tag = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("pipe_connector", "unbreakable_blocks"));
        List<String> ruins = List.of("ruined_rack", "ruined_casing", "cracked_screen");
        List<String> missing = BuiltInRegistries.BLOCK.entrySet().stream()
                .filter(e -> e.getKey().identifier().getNamespace().equals("siliconics") && !ruins.contains(e.getKey().identifier().getPath()))
                .filter(e -> (e.getValue().asItem() != Items.AIR || e.getKey().identifier().getPath().equals("cable")) && !e.getValue().defaultBlockState().is(tag))
                .map(e -> e.getKey().identifier().getPath()).sorted().toList();
        h.assertTrue(missing.isEmpty(), "Pipe Connector may dig through " + missing);
        h.succeed();
    }
}
