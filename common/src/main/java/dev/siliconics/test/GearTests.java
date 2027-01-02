package dev.siliconics.test;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.security.Access;
import dev.siliconics.gear.CableTester;
import dev.siliconics.gear.Gear;
import dev.siliconics.gear.MapMenu;
import dev.siliconics.gear.MapView;
import dev.siliconics.gear.Router;
import dev.siliconics.gear.Switch;
import dev.siliconics.gear.SwitchEntity;
import dev.siliconics.gear.SwitchMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.RunInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class GearTests {
    private GearTests() {}

    static void register() {
        SharedGameTests.add("switchMovesSlowly", 80, GearTests::switchMovesSlowly);
        SharedGameTests.add("addingPcSpeedsUp", 80, GearTests::addingPcSpeedsUp);
        SharedGameTests.add("switchPowersDeviceOverCopper", 120, GearTests::switchPowersDeviceOverCopper);
        SharedGameTests.add("injectorPowersSwitchOverCopper", 80, GearTests::injectorPowersSwitchOverCopper);
        SharedGameTests.add("injectorAddsToARunThatIsFull", 80, GearTests::injectorAddsToARunThatIsFull);
        SharedGameTests.add("storesFillLast", 100, GearTests::storesFillLast);
        SharedGameTests.add("fibreNeedsTransceiver", 80, GearTests::fibreNeedsTransceiver);
        SharedGameTests.add("repeaterRestartsLength", 100, GearTests::repeaterRestartsLength);
        SharedGameTests.add("conduitSurvivesExplosion", 80, GearTests::conduitSurvivesExplosion);
        SharedGameTests.add("wallSocketJoinsBothSides", 100, GearTests::wallSocketJoinsBothSides);
        SharedGameTests.add("wallSocketSeatsItsPlug", 40, GearTests::wallSocketSeatsItsPlug);
        SharedGameTests.add("portVlanSplitsNetwork", 80, GearTests::portVlanSplitsNetwork);
        SharedGameTests.add("routerJoinsTwoVlans", 80, GearTests::routerJoinsTwoVlans);
        SharedGameTests.add("slowPortLimitsFastCable", 80, GearTests::slowPortLimitsFastCable);
        SharedGameTests.add("mapShowsSlowestLink", 80, GearTests::mapShowsSlowestLink);
        SharedGameTests.add("mapHidesWithoutRight", 80, GearTests::mapHidesWithoutRight);
        SharedGameTests.add("breakingSwitchCutsRuns", 80, GearTests::breakingSwitchCutsRuns);
        SharedGameTests.add("strangerCannotSetPorts", 80, GearTests::strangerCannotSetPorts);
        SharedGameTests.add("quickMoveRespectsPickup", 80, GearTests::quickMoveRespectsPickup);
        SharedGameTests.add("cableTesterNamesSlowestHop", 80, GearTests::cableTesterNamesSlowestHop);
        SharedGameTests.add("powerDipsChangeNothing", 160, GearTests::powerDipsChangeNothing);
        SharedGameTests.add("everyOtherTickIsEnoughPower", 160, GearTests::everyOtherTickIsEnoughPower);
    }

    private static final BlockPos SW = new BlockPos(8, 1, 8), SW2 = new BlockPos(16, 1, 8),
            A = new BlockPos(8, 1, 14), B = new BlockPos(16, 1, 14);

    /** A tower case with no parts: it computes nothing and gives its energy to whatever a power cable reaches. */
    private static void generator(Bench b, BlockPos at) {
        b.machine("tower_case", at, Direction.NORTH);
        b.energy(at);
    }
    private static void beside(Bench b, BlockPos at) { b.player.setPos(Vec3.atCenterOf(b.h.absolutePos(at.above()))); }
    private static void power(Bench b, BlockPos from, BlockPos to) { b.fine(b.cable(CableType.POWER, -1, from, Direction.UP, to, Direction.UP)); }
    private static Switch gear(Bench b, String block, BlockPos at) {
        return ((SwitchEntity) b.machine(block, at, Direction.NORTH)).unit();
    }
    /** A case has one power port, so each switch gets a generator of its own. */
    private static BlockPos supply(BlockPos at) { return at.getZ() < 12 ? at.north(4) : at.south(4); }
    private static Switch powered(Bench b, String block, BlockPos at) {
        Switch s = gear(b, block, at);
        generator(b, supply(at));
        power(b, supply(at), at);
        return s;
    }
    private static Computer diskless(Bench b, BlockPos at, boolean energy, String nic) {
        Computer c = ((dev.siliconics.computer.TowerCase) b.machine("tower_case", at, Direction.NORTH)).computer();
        c.setItem(Computer.BOARD, Bench.stack("motherboard_server", 1));
        c.setItem(Computer.CPU, Bench.stack("cpu_dual", 1));
        c.setItem(Computer.COOLER, Bench.stack("cooler", 1));
        c.setItem(Computer.PSU, Bench.stack("psu", 1));
        c.setItem(Computer.RAM, Bench.stack("ram_4", 1));
        if (nic != null) c.setItem(Computer.PCIE, Bench.stack(nic, 1));
        if (energy) b.energy(at);
        return c;
    }
    private static void join(Bench b, CableType type, BlockPos from, Direction fromSide, BlockPos to, Direction toSide) {
        b.fine(b.cable(type, -1, from, fromSide, to, toSide));
    }
    private static boolean reaches(Bench b, NetDevice from, NetDevice to) {
        return b.networks().graph().path(from.id(), to.id()).isPresent();
    }
    private static double speed(Bench b, NetDevice from, NetDevice to) {
        return b.networks().graph().path(from.id(), to.id()).map(p -> p.gb()).orElse(0.0);
    }

    /** Runs plugged into the blocks at these places. Other tests share the world, so the total means nothing. */
    private static int runsAt(Bench b, List<BlockPos> places) {
        var there = places.stream().map(p -> b.h.absolutePos(p)).toList();
        return (int) b.networks().runs().stream().filter(r -> r.plugs().stream().anyMatch(p -> {
            var entry = b.networks().entry(p.device());
            return entry != null && there.contains(entry.pos().pos());
        })).count();
    }

    /** The platform has no floor at its lowest level, and a cable drops to one. With a floor it runs level and straight. */
    private static void floor(Bench b) {
        for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) b.h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    /** Supplies that give every other tick keep their devices on in one lasting network. Without any they go off. */
    private static void powerDipsChangeNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_8", SW);
        Computer c = diskless(b, A, false, null);
        generator(b, supply(A));
        power(b, supply(A), A);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
        boolean[] cut = {false};
        Network[] built = {null};
        // By the clock of the level, which the networks follow later in the same tick. The plan of the grid, made every ten
        // ticks, then finds the supply full.
        h.onEachTick(() -> {
            if (built[0] != null && !cut[0]) b.check(s.on() && c.on() && s.network() == built[0], "a dip in the power changed the network");
            for (BlockPos at : List.of(supply(SW), supply(A))) {
                if (!cut[0] && h.getLevel().getGameTime() % 2 == 0) b.energy(at);
                else b.drain(b.entity(at, dev.siliconics.computer.TowerCase.class).computer());
            }
        });
        h.runAfterDelay(20, () -> {
            b.check(s.on() && c.on(), "a device with a poor supply is not on");
            var n = b.network(s);
            b.check(n == b.network(c), "the two are not in one network");
            built[0] = n;
            h.runAfterDelay(60, () -> {
                // Two changes in one tick: the network is built again, with both.
                built[0] = null;
                s.rename("one");
                c.rename("two");
                h.runAfterDelay(2, () -> {
                    var next = b.network(s);
                    b.check(next != n && next == b.network(c) && next.devices().size() == 2, "two changes in a tick left the network wrong");
                    cut[0] = true;
                    h.runAfterDelay(40, () -> {
                        b.check(!s.on() && !c.on(), "a device without power is still on");
                        h.succeed();
                    });
                });
            });
        });
    }

    /** Some of these give on even ticks and some on odd ones. The grid may not look at any of them only when it is empty. */
    private static void everyOtherTickIsEnoughPower(GameTestHelper h) {
        Bench b = new Bench(h);
        List<BlockPos> places = new java.util.ArrayList<>();
        List<Switch> switches = new java.util.ArrayList<>();
        for (int x = 4; x < 28; x += 6) for (int z : new int[] {8, 14}) {
            places.add(new BlockPos(x, 1, z));
            switches.add(powered(b, "switch_8", places.get(places.size() - 1)));
        }
        h.onEachTick(() -> {
            for (int i = 0; i < places.size(); i++) {
                BlockPos at = supply(places.get(i));
                if (h.getLevel().getGameTime() % 2 == i / 2 % 2) b.energy(at);
                else b.drain(b.entity(at, dev.siliconics.computer.TowerCase.class).computer());
                if (h.getTick() > 40) b.check(switches.get(i).on(), "switch " + i + " went off");
            }
        });
        h.runAfterDelay(140, h::succeed);
    }

    private static void switchMovesSlowly(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_8", SW), other = powered(b, "switch_8", SW2);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, SW2, Direction.SOUTH);
        h.runAfterDelay(10, () -> {
            b.check(s.on() && other.on(), "a powered switch is not on");
            var n = b.network(s);
            b.check(n == b.network(other), "the switches are not in one network");
            b.check(!n.hasComputer(), "a network of switches has a computer");
            b.check(Math.abs(n.speed() - 0.1) < 1e-9, "speed without a computer is " + n.speed());
            b.same(n.allow(s, dev.siliconics.core.net.NetGraph.ANY, other, dev.siliconics.core.net.NetGraph.ANY, 0, 1_000), 16, "items a 1 Gb link carries in a tick");
            h.succeed();
        });
    }

    private static void addingPcSpeedsUp(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_8", SW);
        h.runAfterDelay(10, () -> {
            b.check(b.network(s).speed() < 0.2, "a lone switch is at full speed");
            b.computer(A);
            join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
            h.runAfterDelay(5, () -> {
                b.check(b.network(s).hasComputer(), "the computer did not join");
                b.check(b.network(s).speed() == 1, "speed with a computer is " + b.network(s).speed());
                h.succeed();
            });
        });
    }

    private static void switchPowersDeviceOverCopper(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_8", SW);
        Computer fed = diskless(b, A, false, null);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
        h.runAfterDelay(10, () -> {
            b.check(fed.on(), "the switch did not power the computer over copper");
            b.check(reaches(b, fed, s), "no traffic to the computer");
            b.drain(b.entity(supply(SW), dev.siliconics.computer.TowerCase.class).computer());
            h.runAfterDelay(30, () -> {
                b.check(!s.on(), "the switch runs without power");
                b.check(!fed.on(), "the computer runs from a dead switch");
                b.check(s.network() == null, "an unpowered switch still passes traffic");
                h.succeed();
            });
        });
    }

    private static void injectorPowersSwitchOverCopper(GameTestHelper h) {
        Bench b = new Bench(h);
        powered(b, "switch_8", SW);
        Switch unfed = gear(b, "switch_8", SW2);
        join(b, CableType.CAT5E, SW, Direction.EAST, SW2, Direction.WEST);
        h.runAfterDelay(10, () -> {
            b.check(!unfed.on(), "a switch was powered by another switch over copper");
            b.machine("power_injector", A, Direction.NORTH);
            b.energy(A);
            join(b, CableType.CAT5E, A, Direction.EAST, SW2, Direction.SOUTH);
            h.runAfterDelay(10, () -> {
                b.check(unfed.on(), "the injector did not power the switch");
                h.succeed();
            });
        });
    }

    private static void injectorAddsToARunThatIsFull(GameTestHelper h) {
        Bench b = new Bench(h);
        powered(b, "switch_8", SW);
        // One run serves three computers on its way, which want more than the 60 W that copper carries.
        BlockPos[] at = {new BlockPos(12, 1, 8), new BlockPos(16, 1, 8), new BlockPos(24, 1, 8)};
        BlockPos injector = new BlockPos(20, 1, 8);
        List<Computer> fed = new ArrayList<>();
        for (BlockPos p : at) fed.add(diskless(b, p, false, null));
        b.machine("power_injector", injector, Direction.NORTH);
        List<LayState.Point> points = List.of(b.point(SW, Direction.EAST), b.point(at[0], Direction.NORTH), b.point(at[1], Direction.NORTH),
                b.point(injector, Direction.NORTH), b.point(at[2], Direction.NORTH));
        b.fine(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(h.getLevel().dimension(), points)));
        h.runAfterDelay(15, () -> {
            double before = fed.stream().mapToDouble(Computer::watts).sum();
            b.check(before <= 60.001, "one copper run carried " + before + " W");
            b.check(before < fed.stream().mapToDouble(Computer::wants).sum() - 0.5, "the run was never full, so the test proves nothing");
            b.energy(injector);
            h.runAfterDelay(15, () -> {
                double after = fed.stream().mapToDouble(Computer::watts).sum();
                b.check(after > before + 0.5, "the injector added nothing: " + after + " W");
                h.succeed();
            });
        });
    }

    private static void storesFillLast(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos from = new BlockPos(6, 1, 10), small = new BlockPos(12, 1, 10), big = new BlockPos(6, 1, 16);
        // An empty case that is given as much each tick as one generator makes.
        b.machine("tower_case", from, Direction.NORTH);
        h.onEachTick(() -> b.energy(from, 40));
        Switch hub = gear(b, "switch_8", small);
        b.machine("replicator", big, Direction.NORTH);
        b.fine(Laying.lay(b.player, CableType.POWER, -1, new LayState(h.getLevel().dimension(),
                List.of(b.point(from, Direction.SOUTH), b.point(small, Direction.SOUTH), b.point(big, Direction.NORTH)))));
        h.runAfterDelay(40, () -> {
            b.check(hub.power() > 0.999, "a replicator that fills its store leaves the switch " + hub.power() + " of its power");
            var feed = ((dev.siliconics.network.DeviceHost) b.entity(big, net.minecraft.world.level.block.entity.BlockEntity.class)).deviceAt(Direction.NORTH, 0.5);
            b.check(feed.power() > 0, "the replicator gets nothing of what is left");
            h.succeed();
        });
    }

    private static void fibreNeedsTransceiver(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch one = powered(b, "switch_24", SW), two = powered(b, "switch_24", SW2);
        beside(b, SW);
        b.check("siliconics.lay.no_fibre_port:siliconics.device.switch_24".equals(b.cable(CableType.FIBRE, -1, SW, Direction.SOUTH, SW2, Direction.SOUTH)), "fibre plugged into an empty slot");
        one.setItem(0, Bench.stack("sfp_transceiver", 1));
        b.check("siliconics.lay.no_fibre_port:siliconics.device.switch_24".equals(b.cable(CableType.FIBRE, -1, SW, Direction.SOUTH, SW2, Direction.SOUTH)), "fibre needs a transceiver at both ends");
        two.setItem(0, Bench.stack("sfp_transceiver", 1));
        b.check(new SwitchMenu(1, b.player.getInventory(), one).getSlot(0).mayPickup(b.player), "a free transceiver cannot be taken out");
        join(b, CableType.FIBRE, SW, Direction.SOUTH, SW2, Direction.SOUTH);
        b.check(!one.takesCopper(24), "a copper cable may use a fibre slot");
        h.runAfterDelay(10, () -> {
            b.check(speed(b, one, two) == 100, "fibre between transceivers runs at " + speed(b, one, two));
            SwitchMenu menu = new SwitchMenu(1, b.player.getInventory(), one);
            b.check(!menu.getSlot(0).mayPickup(b.player), "a transceiver came out from under its cable");
            one.setItem(0, Bench.stack("qsfp_transceiver", 1));
        });
        h.runAfterDelay(20, () -> {
            b.check(speed(b, one, two) == 100, "a link with one fast end runs at " + speed(b, one, two));
            two.setItem(0, Bench.stack("qsfp_transceiver", 1));
        });
        h.runAfterDelay(30, () -> {
            b.check(speed(b, one, two) == 800, "fibre between fast transceivers runs at " + speed(b, one, two));
            h.succeed();
        });
    }

    /** A route that winds across the platform from a port at (2,1,2) to the block at the end. */
    private static String wind(Bench b, BlockPos from, BlockPos to) {
        List<LayState.Point> points = new ArrayList<>();
        points.add(b.point(from, Direction.EAST));
        for (int[] p : new int[][] {{28, 2}, {28, 8}, {3, 8}, {3, 14}, {28, 14}}) points.add(through(b, new BlockPos(p[0], 1, p[1])));
        points.add(b.point(to, Direction.NORTH));
        return Laying.lay(b.player, CableType.CAT5E, -1, new LayState(b.h.getLevel().dimension(), points));
    }
    private static LayState.Point through(Bench b, BlockPos at) { return new LayState.Point(b.h.absolutePos(at), Optional.empty(), 0.5); }

    private static void repeaterRestartsLength(GameTestHelper h) {
        Bench b = new Bench(h);
        floor(b);
        BlockPos start = new BlockPos(2, 1, 2), middle = new BlockPos(28, 1, 16), end = new BlockPos(10, 1, 28);
        Computer one = b.computer(start), two = b.computer(end);
        List<LayState.Point> rest = List.of(b.point(middle, Direction.WEST), through(b, new BlockPos(3, 1, 22)), through(b, new BlockPos(3, 1, 27)), b.point(end, Direction.NORTH));

        b.machine("wall_socket", middle, Direction.NORTH);
        b.fine(wind(b, start, middle));
        var south = new ArrayList<>(rest);
        south.set(0, b.point(middle, Direction.SOUTH));
        b.check("siliconics.lay.too_long".equals(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(h.getLevel().dimension(), south))),
                "a wall socket restarted the length limit");
        h.setBlock(middle, Blocks.AIR);

        b.machine("repeater", middle, Direction.NORTH);
        b.fine(wind(b, start, middle));
        b.fine(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(h.getLevel().dimension(), rest)));
        h.runAfterDelay(10, () -> {
            b.check(reaches(b, one, two), "the two ends are not joined");
            int cells = b.networks().runs().stream().filter(r -> r.plugs().stream().anyMatch(p -> p.device() == one.id() || p.device() == two.id()))
                    .mapToInt(r -> r.cells().size()).sum();
            b.check(cells > CableType.CAT5E.maxLength, "the route is only " + cells + " blocks, so the test proves nothing");
            h.succeed();
        });
    }

    private static void conduitSurvivesExplosion(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos left = new BlockPos(3, 1, 8), right = new BlockPos(27, 1, 8), bareLeft = new BlockPos(3, 1, 22), bareRight = new BlockPos(27, 1, 22);
        floor(b);
        for (BlockPos p : new BlockPos[] {left, right, bareLeft, bareRight}) b.computer(p);
        join(b, CableType.CAT5E, left, Direction.EAST, right, Direction.WEST);
        join(b, CableType.CAT5E, bareLeft, Direction.EAST, bareRight, Direction.WEST);
        for (int x = 4; x < 27; x++) {
            CableEntity c = b.bundle(new BlockPos(x, 1, 8));
            b.check(c != null, "the cable does not run straight at " + x);
            c.conduit(true);
        }
        h.runAfterDelay(5, () -> {
            int runs = runsAt(b, List.of(left, right, bareLeft, bareRight));
            for (int z : new int[] {8, 22}) {
                Vec3 at = Vec3.atCenterOf(h.absolutePos(new BlockPos(15, 2, z)));
                h.getLevel().explode(null, at.x, at.y, at.z, 4, Level.ExplosionInteraction.TNT);
            }
            h.runAfterDelay(5, () -> {
                b.check(b.bundle(new BlockPos(15, 1, 8)) != null && b.bundle(new BlockPos(15, 1, 8)).strands().size() == 1, "the conduit did not save the cable");
                b.check(b.bundle(new BlockPos(15, 1, 22)) == null, "the explosion did not reach the bare cable, so the test proves nothing");
                b.same(runsAt(b, List.of(left, right, bareLeft, bareRight)), runs - 1, "runs left");
                h.succeed();
            });
        });
    }

    /** A wall socket has a well of its own, so the plug goes into the block and gets no socket laid over it. */
    private static void wallSocketSeatsItsPlug(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos wall = new BlockPos(10, 1, 16);
        b.machine("wall_socket", wall, Direction.NORTH);
        b.computer(new BlockPos(10, 1, 10));
        join(b, CableType.CAT5E, new BlockPos(10, 1, 10), Direction.SOUTH, wall, Direction.NORTH);
        CableEntity last = b.bundle(wall.north());
        var plug = last.strands().get(0).ways().stream().filter(dev.siliconics.core.cable.Way::plug).findFirst().orElseThrow();
        b.check(Math.abs(plug.stop() + 2.1) < .001, "the plug ends " + -plug.stop() + " sixteenths inside the wall socket");
        b.check(last.boxes().stream().noneMatch(x -> x.faces().values().stream().anyMatch(f -> f.texture().equals("block/part/dark"))), "a socket was laid over the one of the block");
        // At the computer, which has none of its own, the plug still gets one.
        b.check(b.bundle(new BlockPos(10, 1, 11)).boxes().stream().anyMatch(x -> x.faces().values().stream().anyMatch(f -> f.texture().equals("block/part/dark"))), "the plug at the computer has no socket");
        h.succeed();
    }

    private static void wallSocketJoinsBothSides(GameTestHelper h) {
        Bench b = new Bench(h);
        for (int x = 2; x < 30; x++) for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 16), Blocks.STONE);
        BlockPos wall = new BlockPos(10, 1, 16), powerWall = new BlockPos(20, 1, 16);
        b.machine("wall_socket", wall, Direction.NORTH);
        b.machine("wall_socket", powerWall, Direction.NORTH);
        Computer near = b.computer(new BlockPos(10, 1, 10)), far = b.computer(new BlockPos(10, 1, 22));
        join(b, CableType.CAT5E, new BlockPos(10, 1, 10), Direction.SOUTH, wall, Direction.NORTH);
        b.check(b.cable(CableType.POWER, -1, new BlockPos(10, 1, 22), Direction.UP, wall, Direction.SOUTH) != null, "a second kind of cable went through one socket");
        join(b, CableType.CAT5E, wall, Direction.SOUTH, new BlockPos(10, 1, 22), Direction.NORTH);

        generator(b, new BlockPos(20, 1, 10));
        Switch lit = gear(b, "switch_8", new BlockPos(20, 1, 22));
        join(b, CableType.POWER, new BlockPos(20, 1, 10), Direction.SOUTH, powerWall, Direction.NORTH);
        join(b, CableType.POWER, powerWall, Direction.SOUTH, new BlockPos(20, 1, 22), Direction.NORTH);
        h.runAfterDelay(10, () -> {
            b.check(reaches(b, near, far), "the socket does not join the two sides");
            b.check(lit.on(), "power did not come through the wall");
            b.check(h.getBlockState(wall).is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, dev.siliconics.Siliconics.id("clean_wall"))),
                    "a wall socket breaks a clean room wall");
            h.succeed();
        });
    }

    private static void portVlanSplitsNetwork(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_24", SW);
        Computer one = b.computer(A), two = b.computer(B);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT5E, SW, Direction.EAST, B, Direction.NORTH);
        h.runAfterDelay(10, () -> {
            b.check(reaches(b, one, two), "no way through the switch");
            SwitchMenu menu = new SwitchMenu(1, b.player.getInventory(), s);
            b.check(menu.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(0).writeVarInt(1)), "the owner may not set a VLAN");
            menu.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(1).writeVarInt(2));
            menu.perform(b.player, SwitchMenu.LABEL, buf -> { buf.writeVarInt(0); buf.writeUtf("Storage"); });
            b.check(!reaches(b, one, two), "VLAN 1 reaches VLAN 2 through a switch");
            b.check(s.label(0).equals("Storage"), "the label was lost");
            menu.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(1).writeVarInt(1));
            b.check(reaches(b, one, two), "two ports on VLAN 1 do not meet");
            h.succeed();
        });
    }

    private static void routerJoinsTwoVlans(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "router", SW);
        Computer one = b.computer(A), two = b.computer(B);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT5E, SW, Direction.EAST, B, Direction.NORTH);
        h.runAfterDelay(10, () -> {
            b.check(s instanceof Router, "the router is not a router");
            Router r = (Router) s;
            r.vlan(0, 1);
            r.vlan(1, 2);
            b.check(reaches(b, one, two), "the router does not join its VLANs");
            SwitchMenu menu = new SwitchMenu(1, b.player.getInventory(), r);
            menu.perform(b.player, SwitchMenu.JOIN, buf -> buf.writeVarInt(1));
            b.check(r.joins().equals(java.util.Set.of(1)), "joins " + r.joins());
            b.check(!reaches(b, one, two), "the router passes a VLAN it was not told to join");
            menu.perform(b.player, SwitchMenu.JOIN, buf -> buf.writeVarInt(2));
            b.check(reaches(b, one, two), "the router does not join VLANs 1 and 2");
            r.setItem(r.moduleSlot(), Bench.stack("firewall_module", 1));
            r.setItem(r.moduleSlot() + 1, Bench.stack("firewall_module", 1));
            b.same(r.firewallTier(), 2, "firewall tier");
            b.check(Router.address(1036).equals("10.0.4.12"), "address of device 1036 is " + Router.address(1036));
            h.succeed();
        });
    }

    private static void slowPortLimitsFastCable(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_24", SW), big = powered(b, "switch_24", SW2), small = powered(b, "switch_8", new BlockPos(24, 1, 8));
        Computer builtIn = b.computer(A), card = diskless(b, B, true, "nic_10g");
        join(b, CableType.CAT6A, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT6A, SW2, Direction.SOUTH, B, Direction.NORTH);
        join(b, CableType.CAT6A, SW, Direction.EAST, SW2, Direction.WEST);
        join(b, CableType.CAT6A, SW2, Direction.EAST, new BlockPos(24, 1, 8), Direction.WEST);
        h.runAfterDelay(10, () -> {
            b.check(speed(b, s, big) == 10, "two 10 Gb switches on Cat6a run at " + speed(b, s, big));
            b.check(speed(b, big, small) == 1, "a 1 Gb port runs at " + speed(b, big, small));
            b.check(speed(b, builtIn, s) == 1, "the built-in port runs at " + speed(b, builtIn, s));
            // The first cable of the computer with the card is in its built-in port.
            b.check(speed(b, card, big) == 1, "the built-in port runs at " + speed(b, card, big));
            join(b, CableType.CAT6A, SW2, Direction.UP, B, Direction.UP);
            h.runAfterDelay(5, () -> {
                b.check(speed(b, card, big) == 11, "a bonded 1 Gb and 10 Gb port run at " + speed(b, card, big));
                h.succeed();
            });
        });
    }

    private static void mapShowsSlowestLink(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch one = powered(b, "switch_24", SW), two = powered(b, "switch_24", SW2);
        Switch three = powered(b, "switch_24", A), four = powered(b, "switch_24", B);
        join(b, CableType.CAT6A, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT6A, SW2, Direction.SOUTH, B, Direction.NORTH);
        join(b, CableType.CAT5E, SW, Direction.EAST, SW2, Direction.WEST);
        h.runAfterDelay(10, () -> {
            MapView view = MapView.of(b.networks(), one.id());
            b.same(view.nodes().size(), 4, "devices on the map");
            List<MapView.Link> slow = view.links().stream().filter(MapView.Link::slow).toList();
            b.same(slow.size(), 1, "slow links");
            MapView.Link middle = slow.get(0);
            b.check(java.util.Set.of(middle.a(), middle.b()).equals(java.util.Set.of(one.id(), two.id())), "the wrong link is marked");
            b.check(middle.gb() == 1 && middle.hint().equals("cat6a"), "the hint is " + middle.hint() + " at " + middle.gb());
            b.check(MapView.of(b.networks(), one.id()).changesFrom(view).isEmpty(), "an unchanged network sends changes");
            one.rename("Attic");
            MapView.Changes changed = MapView.of(b.networks(), one.id()).changesFrom(view);
            b.same(changed.nodes().size(), 1, "devices sent again after one was renamed");
            b.same(changed.links().size(), 0, "links sent again after one device was renamed");
            h.succeed();
        });
    }

    private static void mapHidesWithoutRight(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        Switch s = powered(b, "switch_8", SW);
        h.runAfterDelay(10, () -> {
            b.check(!MapMenu.open(stranger.player, s), "a stranger opened the map");
            b.check(!(stranger.player.containerMenu instanceof MapMenu), "a stranger got the map screen");
            // Opening for the owner sends a message, which the game refuses to a test player, so the menu is made directly.
            MapMenu menu = new MapMenu(1, b.player.getInventory(), s);
            b.check(menu.stillValid(b.player), "the map closed at once");
            b.networks().setAccess(s.id(), Access.ownedBy(UUID.randomUUID()));
            b.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            b.check(!menu.stillValid(b.player), "the map stayed open after the right was taken away");
            h.succeed();
        });
    }

    private static void breakingSwitchCutsRuns(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_24", SW);
        s.setItem(0, Bench.stack("sfp_transceiver", 1));
        Computer one = b.computer(A), two = b.computer(B);
        join(b, CableType.CAT5E, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT5E, SW, Direction.EAST, B, Direction.NORTH);
        h.runAfterDelay(10, () -> {
            b.check(reaches(b, one, two), "no way through the switch");
            b.networks().detach(s);
            b.check(!reaches(b, one, two), "traffic passes a switch that is not loaded");
            b.networks().attach(s);
            b.check(reaches(b, one, two), "the switch did not come back");
            h.getLevel().destroyBlock(h.absolutePos(SW), true);
            h.runAfterDelay(5, () -> {
                b.check(!reaches(b, one, two), "traffic passes a broken switch");
                b.same(runsAt(b, List.of(A, B)), 0, "runs left");
                var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(SW)).inflate(3)).stream().map(e -> e.getItem()).toList();
                b.check(drops.stream().anyMatch(i -> i.getItem() == Gear.TRANSCEIVER.get()), "the transceiver was lost");
                b.check(drops.stream().anyMatch(i -> i.getItem() == Gear.SWITCH_8.block().get().asItem() || i.getItem() == Gear.SWITCH_24.block().get().asItem()), "the switch was lost");
                h.succeed();
            });
        });
    }

    private static void strangerCannotSetPorts(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        stranger.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Switch s = powered(b, "switch_24", SW), small = powered(b, "switch_8", SW2);
        h.runAfterDelay(10, () -> {
            beside(stranger, SW);
            beside(b, SW);
            SwitchMenu menu = new SwitchMenu(1, stranger.player.getInventory(), s);
            b.check(!menu.perform(stranger.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(0).writeVarInt(3)), "a stranger set a VLAN");
            menu.perform(stranger.player, SwitchMenu.LABEL, buf -> { buf.writeVarInt(0); buf.writeUtf("Mine"); });
            b.check(s.vlan(0) == 0 && s.label(0).isEmpty(), "the port changed");
            b.check(!menu.getSlot(0).mayPlace(Bench.stack("sfp_transceiver", 1)), "a stranger fitted a transceiver");
            SwitchMenu own = new SwitchMenu(2, b.player.getInventory(), s);
            b.check(own.getSlot(0).mayPlace(Bench.stack("sfp_transceiver", 1)), "the owner may not fit a transceiver");
            b.check(!own.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(999).writeVarInt(3)), "a port that does not exist was set");
            b.check(!own.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(0).writeVarInt(17)), "VLAN 17 was accepted");
            SwitchMenu plain = new SwitchMenu(3, b.player.getInventory(), small);
            b.check(!plain.perform(b.player, SwitchMenu.VLAN, buf -> buf.writeVarInt(0).writeVarInt(3)), "an 8-port switch took a VLAN");
            h.succeed();
        });
    }

    private static void quickMoveRespectsPickup(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        stranger.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Switch s = powered(b, "switch_24", SW);
        s.setItem(0, Bench.stack("sfp_transceiver", 1));
        h.runAfterDelay(10, () -> {
            beside(stranger, SW);
            SwitchMenu menu = new SwitchMenu(1, stranger.player.getInventory(), s);
            menu.quickMoveStack(stranger.player, 0);
            b.check(!s.getItem(0).isEmpty(), "a stranger shift-clicked a transceiver out");
            b.check(stranger.player.getInventory().countItem(Gear.TRANSCEIVER.get()) == 0, "the stranger received the transceiver");
            h.succeed();
        });
    }

    private static void cableTesterNamesSlowestHop(GameTestHelper h) {
        Bench b = new Bench(h);
        Switch s = powered(b, "switch_24", SW);
        Computer server = diskless(b, A, true, "nic_10g"), end = diskless(b, B, true, "nic_10g");
        join(b, CableType.CAT6A, SW, Direction.SOUTH, A, Direction.NORTH);
        join(b, CableType.CAT5E, SW, Direction.EAST, B, Direction.NORTH);
        h.runAfterDelay(10, () -> {
            RunInfo toServer = b.networks().runs().stream().filter(r -> r.plugs().stream().anyMatch(p -> p.device() == server.id())).findFirst().orElseThrow();
            CableTester.Reading reading = CableTester.read(b.networks(), toServer.id()).orElseThrow();
            b.check(reading.gb() == 1, "the built-in port gives " + reading.gb() + " Gb");
            RunInfo slow = b.networks().runs().stream().filter(r -> r.plugs().stream().anyMatch(p -> p.device() == end.id())).findFirst().orElseThrow();
            CableTester.Reading other = CableTester.read(b.networks(), slow.id()).orElseThrow();
            b.check(other.slowest().gb() == 1, "the slowest hop is " + other.slowest().gb() + " Gb");
            h.succeed();
        });
    }
}
