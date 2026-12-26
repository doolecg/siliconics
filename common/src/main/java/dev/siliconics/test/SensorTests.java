package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sensor.Survey;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.sensor.QuantumSensor;
import dev.siliconics.sensor.QuantumSensor.Status;
import dev.siliconics.sensor.Sensing;
import dev.siliconics.sensor.SensorMenu;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The quantum sensor and its map. The land round the platform belongs to other tests too, so these look at single squares and never at totals. */
final class SensorTests {
    private SensorTests() {}

    static void register() {
        SharedGameTests.add("sensorFindsOre", 600, SensorTests::sensorFindsOre);
        SharedGameTests.add("sensorFindsOpenSpace", 600, SensorTests::sensorFindsOpenSpace);
        SharedGameTests.alone("sensorHidesOpenSpace", 600, SensorTests::sensorHidesOpenSpace);
        SharedGameTests.add("scanHoldsQubits", 1_600, SensorTests::scanHoldsQubits);
        SharedGameTests.add("scanWaitsForQubits", 800, SensorTests::scanWaitsForQubits);
        SharedGameTests.alone("scanLoadsNothing", 4_000, SensorTests::scanLoadsNothing);
        SharedGameTests.add("scanSurvivesASave", 1_000, SensorTests::scanSurvivesASave);
        SharedGameTests.alone("sensorSwitchedOff", 200, SensorTests::sensorSwitchedOff);
        SharedGameTests.add("sensorMenuChecksRights", 300, SensorTests::sensorMenuChecksRights);
        SharedGameTests.add("sensorMenuHoldsRange", 300, SensorTests::sensorMenuHoldsRange);
        SharedGameTests.add("sensorMapArrives", 600, SensorTests::sensorMapArrives);
    }

    private static final BlockPos SENSOR = PocketTests.LOADER, ORE = new BlockPos(20, 2, 12), ROOM = new BlockPos(20, 2, 16);
    private static final String IRON = "c:ores/iron";

    /** A running quantum computer with a sensor on its network that is full of energy and stays so. */
    private static Cryostat served(Bench b) {
        Cryostat c = PocketTests.computer(b);
        b.computer(PocketTests.HOST);
        b.fine(b.cable(PocketTests.HOST, Direction.SOUTH, PocketTests.PORT, Direction.WEST));
        b.machine("wall_socket", PocketTests.WALL, Direction.EAST);
        b.fine(b.cable(PocketTests.FAR, Direction.EAST, PocketTests.WALL, Direction.WEST));
        b.machine("quantum_sensor", SENSOR, Direction.WEST);
        b.fine(b.cable(PocketTests.WALL, Direction.EAST, SENSOR, Direction.WEST));
        b.h.onEachTick(() -> b.energy(SENSOR));
        return c;
    }
    private static QuantumSensor sensor(Bench b) { return b.entity(SENSOR, QuantumSensor.class); }
    private static void status(Bench b, Status wanted) { b.check(sensor(b).status() == wanted, "the sensor says " + sensor(b).status() + " and not " + wanted); }
    private static void scan(Bench b, int range) {
        sensor(b).range(range);
        b.check(sensor(b).scan(), "it does not scan");
    }

    /** The lowest place of a whole square of the map that has this one in it. */
    private static BlockPos corner(Bench b, BlockPos near) {
        BlockPos p = b.h.absolutePos(near);
        return new BlockPos(Math.floorDiv(p.getX(), Survey.CELL) * Survey.CELL, p.getY(), Math.floorDiv(p.getZ(), Survey.CELL) * Survey.CELL);
    }
    private static Survey.Spot spot(Bench b, String kind, BlockPos at) {
        Survey s = sensor(b).survey();
        int range = s.range();
        BlockPos middle = b.h.absolutePos(SENSOR);
        return s.at(kind, column(at.getX(), middle.getX(), range), column(at.getZ(), middle.getZ(), range));
    }
    private static int column(int at, int sensor, int range) { return (at - SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(sensor) - range)) / Survey.CELL; }

    /** Four iron ores in one square, one of them in deepslate and above the others. Returns that one. */
    private static BlockPos ores(Bench b) {
        BlockPos low = corner(b, ORE), top = low.offset(3, 2, 1);
        ServerLevel level = b.h.getLevel();
        for (BlockPos at : new BlockPos[] {low, low.offset(1, 0, 2), low.offset(2, 1, 0)}) level.setBlock(at, Blocks.IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(top, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        return top;
    }
    private static void sawOres(Bench b, BlockPos top) {
        Survey.Spot spot = spot(b, IRON, top);
        b.check(new Survey.Spot(4, top.getX(), top.getY(), top.getZ()).equals(spot), "the square of the ores has " + spot);
    }

    private static void sensorFindsOre(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        BlockPos top = ores(b);
        h.runAfterDelay(PocketTests.START, () -> scan(b, 1));
        h.succeedWhen(() -> {
            status(b, Status.DONE);
            sawOres(b, top);
        });
    }

    /** A closed room of 3 × 2 × 3 under enough stone, all of it in one square. Returns its lowest corner. */
    private static BlockPos room(Bench b) {
        BlockPos inside = corner(b, ROOM).above();
        for (BlockPos at : BlockPos.betweenClosed(inside.offset(-1, -1, -1), inside.offset(3, 8, 3))) b.h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        for (BlockPos at : BlockPos.betweenClosed(inside, inside.offset(2, 1, 2))) b.h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return inside;
    }

    private static void sensorFindsOpenSpace(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        BlockPos inside = room(b);
        h.runAfterDelay(PocketTests.START, () -> scan(b, 1));
        h.succeedWhen(() -> {
            status(b, Status.DONE);
            Survey.Spot spot = spot(b, Survey.OPEN, inside);
            b.check(spot != null, "it did not find the room");
            // There is air under the platform as well.
            b.check(spot.count() >= 18, "it counted only " + spot.count() + " air in the room");
            b.same(spot.y(), inside.getY() + 1, "height of its highest air");
        });
    }

    private static void sensorHidesOpenSpace(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        room(b);
        boolean before = Sensing.OPEN_SPACE.get();
        // Off only while it scans, so that nothing else sees it, however this test ends.
        h.runAfterDelay(PocketTests.START, () -> {
            Sensing.OPEN_SPACE.bind(() -> false);
            scan(b, 1);
        });
        h.runAfterDelay(PocketTests.START + 200, () -> {
            Sensing.OPEN_SPACE.bind(() -> before);
            status(b, Status.DONE);
            b.check(!sensor(b).survey().kinds().contains(Survey.OPEN), "it shows open space");
            h.succeed();
        });
    }

    private static void scanHoldsQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        PocketTests.supplied(b);
        long[] done = {0};
        h.onEachTick(() -> { if (done[0] == 0 && sensor(b).status() == Status.DONE) done[0] = h.getTick(); });
        h.runAfterDelay(PocketTests.START, () -> {
            scan(b, 4);
            h.runAfterDelay(20, () -> {
                status(b, Status.WORKING);
                b.same(c.qubits(), 192, "free qubits while it scans");
            });
        });
        h.succeedWhen(() -> {
            b.check(done[0] > 0 && h.getTick() >= done[0] + 45, "not done yet: " + sensor(b).status());
            b.same(c.qubits(), 256, "free qubits after the scan");
        });
    }

    private static void scanWaitsForQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = served(b);
        boolean[] free = {false};
        long[] before = {0};
        h.onEachTick(() -> { if (!free[0]) LendingTests.lend(c, "a", 250); });
        h.runAfterDelay(PocketTests.START, () -> {
            scan(b, 1);
            h.runAfterDelay(20, () -> {
                status(b, Status.NO_QUBITS);
                b.same(sensor(b).survey().count(Survey.Read.WAITING), 9, "chunks it has not read");
                b.same(sensor(b).energy().stored(), sensor(b).energy().capacity(), "its energy");
                free[0] = true;
            });
        });
        h.succeedWhen(() -> {
            b.check(free[0], "still waiting");
            status(b, Status.DONE);
        });
    }

    private static void scanLoadsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        PocketTests.supplied(b);
        var chunks = h.getLevel().getChunkSource();
        BlockPos at = h.absolutePos(SENSOR);
        List<int[]> missing = new ArrayList<>();
        // A player loads land as well.
        h.runAfterDelay(1, () -> h.getLevel().getServer().getPlayerList().remove(b.player));
        h.runAfterDelay(PocketTests.START + 100, () -> {
            // Tests that ran before this one still let go of land of their own, so only the land that is scanned counts.
            for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
                int[] c = {(at.getX() >> 4) + x, (at.getZ() >> 4) + z};
                if (chunks.getChunkNow(c[0], c[1]) == null) missing.add(c);
            }
            scan(b, 8);
        });
        h.succeedWhen(() -> {
            b.check(!missing.isEmpty(), "not started, or all of the land was loaded before");
            status(b, Status.DONE);
            b.check(missing.stream().allMatch(c -> chunks.getChunkNow(c[0], c[1]) == null), "the scan loaded land");
            b.check(sensor(b).survey().count(Survey.Read.MISSING) > 0, "all of the land was loaded");
        });
    }

    private static void scanSurvivesASave(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        BlockPos top = ores(b), at = h.absolutePos(SENSOR);
        ServerLevel level = h.getLevel();
        boolean[] loaded = {false};
        h.runAfterDelay(PocketTests.START, () -> scan(b, 1));
        h.runAfterDelay(PocketTests.START + 6, () -> {
            status(b, Status.WORKING);
            int done = sensor(b).survey().count(Survey.Read.DONE);
            b.check(done > 0, "it has read nothing yet");
            var saved = sensor(b).saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(at);
            level.setBlockEntity(BlockEntity.loadStatic(at, level.getBlockState(at), saved, level.registryAccess()));
            b.check(sensor(b).scanning(), "it forgot the scan");
            b.same(sensor(b).survey().count(Survey.Read.DONE), done, "chunks done after loading");
            loaded[0] = true;
        });
        h.succeedWhen(() -> {
            b.check(loaded[0], "not loaded yet");
            status(b, Status.DONE);
            // Exactly as many as without the save: none forgotten and none counted twice.
            sawOres(b, top);
        });
    }

    private static void sensorSwitchedOff(GameTestHelper h) {
        Bench b = new Bench(h);
        b.machine("quantum_sensor", SENSOR, Direction.WEST);
        int before = Sensing.MOST_CHUNKS.get();
        Sensing.MOST_CHUNKS.bind(() -> 0);
        try {
            b.check(!sensor(b).scan(), "it scans although it is switched off");
            status(b, Status.SWITCHED_OFF);
        } finally {
            Sensing.MOST_CHUNKS.bind(() -> before);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the screen
    private static SensorMenu open(Bench b, Bench who) {
        who.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(b.h.absolutePos(SENSOR.above())));
        who.player.containerMenu = sensor(b).createMenu(1, who.player.getInventory(), who.player);
        return (SensorMenu) who.player.containerMenu;
    }
    private static void press(Bench who, int action) { Bench.press(who.player, action, buf -> {}); }
    private static void range(Bench who, int range) { Bench.press(who.player, SensorMenu.RANGE, buf -> buf.writeVarInt(range)); }
    private static void show(Bench who, String kind) { Bench.press(who.player, SensorMenu.SHOW, buf -> buf.writeUtf(kind)); }

    private static void sensorMenuChecksRights(GameTestHelper h) {
        Bench b = new Bench(h), guest = new Bench(h);
        served(b);
        ores(b);
        h.runAfterDelay(PocketTests.START, () -> {
            sensor(b).devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID()).withPlayer(guest.player.getUUID(), EnumSet.of(Right.VIEW))));
            SensorMenu menu = open(b, guest);
            press(guest, SensorMenu.SCAN);
            range(guest, 3);
            b.check(!sensor(b).scanning(), "a guest started a scan");
            b.same(sensor(b).range(), 1, "range after a guest changed it");
            scan(b, 1);
            press(guest, SensorMenu.STOP);
            b.check(sensor(b).scanning(), "a guest stopped the scan");
            h.runAfterDelay(120, () -> {
                status(b, Status.DONE);
                show(guest, IRON);
                b.check(menu.shown().equals(IRON), "a guest may look, and sees " + menu.shown());
                h.succeed();
            });
        });
    }

    private static void sensorMenuHoldsRange(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        h.runAfterDelay(PocketTests.START, () -> {
            open(b, b);
            range(b, 99);
            b.same(sensor(b).range(), 8, "range after 99");
            range(b, -1);
            b.same(sensor(b).range(), 1, "range after -1");
            press(b, SensorMenu.SCAN);
            b.check(sensor(b).scanning(), "the owner could not scan");
            range(b, 5);
            b.same(sensor(b).range(), 1, "range during a scan");
            press(b, SensorMenu.STOP);
            b.check(!sensor(b).scanning(), "the owner could not stop it");
            h.succeed();
        });
    }

    private static void sensorMapArrives(GameTestHelper h) {
        Bench b = new Bench(h);
        served(b);
        BlockPos top = ores(b);
        h.runAfterDelay(PocketTests.START, () -> scan(b, 1));
        h.runAfterDelay(PocketTests.START + 120, () -> {
            status(b, Status.DONE);
            SensorMenu server = open(b, b);
            show(b, IRON);
            show(b, "siliconics:nothing");
            b.check(server.shown().equals(IRON), "it shows " + server.shown());
            SensorMenu client = new SensorMenu(1, b.player.getInventory(), Packets.unpack(h.getLevel().registryAccess(), Packets.pack(h.getLevel().registryAccess(), buf -> buf.writeBlockPos(h.absolutePos(SENSOR)))));
            client.readMap(Packets.unpack(h.getLevel().registryAccess(), Packets.pack(h.getLevel().registryAccess(), server::writeMap)));
            BlockPos middle = h.absolutePos(SENSOR);
            Survey.Spot got = client.squares[column(top.getZ(), middle.getZ(), 1) * client.side + column(top.getX(), middle.getX(), 1)];
            b.check(client.kind.equals(IRON) && client.side == 12, "the map is of " + client.kind + " and " + client.side + " wide");
            b.check(got != null && got.equals(spot(b, IRON, top)), "the square arrived as " + got);
            h.succeed();
        });
    }
}
