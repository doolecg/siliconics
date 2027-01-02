package dev.siliconics.test;

import dev.siliconics.Text;
import dev.siliconics.whole.Glow;
import dev.siliconics.computer.Computer;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.CableType;
import dev.siliconics.core.clean.Reason;
import dev.siliconics.core.clean.RoomCheck;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.network.Network;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.CleanRooms;
import dev.siliconics.quantum.Condenser;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.MatterMenu;
import dev.siliconics.quantum.Qpus;
import dev.siliconics.quantum.Replicator;
import dev.siliconics.quantum.ScanChips;
import dev.siliconics.quantum.Scanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import dev.siliconics.making.Lithography;
import dev.siliconics.quantum.Quantum;
import java.util.function.BiPredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class QuantumTests {
    private QuantumTests() {}

    static void register() {
        SharedGameTests.add("findsMissingWall", 300, QuantumTests::findsMissingWall);
        SharedGameTests.add("namesDirtyBlock", 200, QuantumTests::namesDirtyBlock);
        SharedGameTests.add("roomAtTheBottomIsChecked", 100, QuantumTests::roomAtTheBottomIsChecked);
        SharedGameTests.add("everySizeForms", 200, QuantumTests::everySizeForms);
        SharedGameTests.add("suitKeepsItClean", 300, QuantumTests::suitKeepsItClean);
        SharedGameTests.add("doorLowersCleanliness", 300, QuantumTests::doorLowersCleanliness);
        SharedGameTests.add("quantumLampsClimbWithTheCold", 400, QuantumTests::lampsClimbWithTheCold);
        SharedGameTests.add("faultLampsGoOutWithTheQpu", 200, QuantumTests::faultLampsGoOutWithTheQpu);
        SharedGameTests.add("climbedLampsStayAfterALoad", 200, QuantumTests::climbedLampsStayAfterALoad);
        SharedGameTests.add("batteryPreventsLoss", 800, QuantumTests::batteryPreventsLoss);
        SharedGameTests.add("faultTakesQubitsOnce", 500, QuantumTests::faultTakesQubitsOnce);
        SharedGameTests.add("warmDriveKeepsItems", 300, QuantumTests::warmDriveKeepsItems);
        SharedGameTests.add("qpuPlansAtOnce", 200, QuantumTests::qpuPlansAtOnce);
        SharedGameTests.add("cryostatNeedsShell", 100, QuantumTests::cryostatNeedsShell);
        SharedGameTests.add("brokenCryostatDropsOnce", 100, QuantumTests::brokenCryostatDropsOnce);
        SharedGameTests.add("hopperCannotRobCryostat", 100, QuantumTests::hopperCannotRobCryostat);
        SharedGameTests.add("bannedItemRefused", 100, QuantumTests::bannedItemRefused);
        SharedGameTests.add("filledShulkerRefused", 100, QuantumTests::filledShulkerRefused);
        SharedGameTests.add("condenserCountsMixedItems", 400, QuantumTests::condenserCountsMixedItems);
        SharedGameTests.add("condenserWaitsWhenFull", 200, QuantumTests::condenserWaitsWhenFull);
        SharedGameTests.add("scannerUsesSixtyFour", 300, QuantumTests::scannerUsesSixtyFour);
        SharedGameTests.add("matterLoopLosesValue", 500, QuantumTests::matterLoopLosesValue);
        SharedGameTests.add("replicatorNeedsCleanRoomAndPower", 500, QuantumTests::replicatorNeedsCleanRoomAndPower);
        SharedGameTests.add("packCostUsed", 1200, QuantumTests::packCostUsed);
        SharedGameTests.add("packedItemsCostMore", 100, QuantumTests::packedItemsCostMore);
        SharedGameTests.add("petabytesAreCounted", 100, QuantumTests::petabytesAreCounted);
        SharedGameTests.add("lithographyMendsQpu", 200, QuantumTests::lithographyMendsQpu);
        SharedGameTests.add("strangerCannotEject", 100, QuantumTests::strangerCannotEject);
    }

    // ------------------------------------------------------------------ rooms
    private static final BlockPos CORNER = new BlockPos(2, 1, 2);

    private static Block block(String name) { return ((net.minecraft.world.item.BlockItem) Bench.stack(name, 1).getItem()).getBlock(); }

    /** Walls, floor and a ceiling of filters around the corner, with the controller in the middle of the ceiling. */
    private static BlockPos build(Bench b, BlockPos corner, int w, int height, int d) {
        for (int x = 0; x < w; x++) for (int y = 0; y < height; y++) for (int z = 0; z < d; z++) {
            boolean shell = x == 0 || y == 0 || z == 0 || x == w - 1 || y == height - 1 || z == d - 1;
            boolean ceiling = y == height - 1 && x > 0 && x < w - 1 && z > 0 && z < d - 1;
            var state = !shell ? Blocks.AIR.defaultBlockState() : block(ceiling ? "clean_filter" : "clean_wall").defaultBlockState();
            b.h.setBlock(corner.offset(x, y, z), state);
        }
        return corner.offset(w / 2, height - 1, d / 2);
    }

    private static CleanController controller(Bench b, BlockPos at) {
        CleanController c = (CleanController) b.machine("clean_controller", at, Direction.NORTH);
        b.energy(at);
        return c;
    }

    /** A 7 x 7 x 7 room that is already clean. */
    private static CleanController room(Bench b) {
        BlockPos at = build(b, CORNER, 7, 7, 7);
        CleanController c = controller(b, at);
        c.cleanliness(100);
        return c;
    }
    private static final BlockPos CONTROLLER = new BlockPos(5, 7, 5), INSIDE = new BlockPos(3, 2, 3), BESIDE = new BlockPos(6, 2, 3), TOWER = new BlockPos(3, 2, 7),
            CORE = new BlockPos(4, 3, 4), PORT = new BlockPos(3, 2, 5);

    private static void findsMissingWall(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = build(b, CORNER, 5, 5, 5);
        CleanController c = controller(b, at);
        BlockPos wall = CORNER.offset(0, 2, 2);
        h.runAfterDelay(30, () -> {
            b.check(c.check() instanceof RoomCheck.Formed f && f.width() == 5 && f.height() == 5 && f.depth() == 5, "a whole room reads as " + c.check());
            h.setBlock(wall, Blocks.AIR);
            h.runAfterDelay(150, () -> {
                BlockPos want = h.absolutePos(wall);
                b.check(c.check() instanceof RoomCheck.Fault f && f.reason() == Reason.MISSING_SHELL
                        && f.at().x() == want.getX() && f.at().y() == want.getY() && f.at().z() == want.getZ(), "a missing wall reads as " + c.check());
                h.succeed();
            });
        });
    }

    private static void namesDirtyBlock(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = build(b, CORNER, 5, 5, 5);
        CleanController c = controller(b, at);
        BlockPos dirty = CORNER.offset(2, 1, 2);
        h.setBlock(dirty, Blocks.FURNACE);
        h.runAfterDelay(150, () -> {
            BlockPos want = h.absolutePos(dirty);
            b.check(c.check() instanceof RoomCheck.Fault f && f.reason() == Reason.DIRTY_BLOCK
                    && f.at().x() == want.getX() && f.at().y() == want.getY() && f.at().z() == want.getZ(), "a furnace inside reads as " + c.check());
            b.check(c.cleanliness() == 0, "a dirty room got cleaner");
            h.succeed();
        });
    }

    /** Part of what a controller reads lies below the world here, as in a flat one. */
    private static void roomAtTheBottomIsChecked(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = h.absolutePos(CORNER).atY(h.getLevel().getMinBuildHeight() + 8);
        h.getLevel().setBlock(at, block("clean_controller").defaultBlockState(), 3);
        CleanController c = (CleanController) h.getLevel().getBlockEntity(at);
        h.runAfterDelay(40, () -> {
            h.getLevel().removeBlock(at, false);
            b.check(c.check() instanceof RoomCheck.Fault, "a controller without a room says " + c.check());
            h.succeed();
        });
    }

    private static void everySizeForms(GameTestHelper h) {
        Bench b = new Bench(h);
        int[][] sizes = {{5, 5, 5}, {7, 9, 11}, {13, 7, 5}, {9, 15, 13}, {15, 15, 15}};
        for (int[] s : sizes) {
            BlockPos at = build(b, CORNER, s[0], s[1], s[2]);
            h.setBlock(at, block("clean_controller"));
            RoomCheck found = CleanRooms.check(h.getLevel(), h.absolutePos(at));
            b.check(found instanceof RoomCheck.Formed f && f.width() == s[0] && f.height() == s[1] && f.depth() == s[2],
                    s[0] + " x " + s[1] + " x " + s[2] + " reads as " + found);
            for (BlockPos p : BlockPos.betweenClosed(CORNER, CORNER.offset(s[0] - 1, s[1] - 1, s[2] - 1))) h.setBlock(p.immutable(), Blocks.AIR);
        }
        // The largest one also forms through the controller itself, which reads it over several ticks.
        BlockPos at = build(b, CORNER, 15, 15, 15);
        CleanController c = controller(b, at);
        h.runAfterDelay(60, () -> {
            b.check(c.check() instanceof RoomCheck.Formed f && f.width() == 15, "the controller reads " + c.check());
            h.succeed();
        });
    }

    private static void wear(Bench b, boolean on) {
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) b.player.setItemSlot(slots[i], on ? Bench.stack("clean_suit_" + pieces[i], 1) : ItemStack.EMPTY);
    }

    private static void stand(Bench b, BlockPos at) { b.player.setPos(Vec3.atBottomCenterOf(b.h.absolutePos(at))); }

    private static void suitKeepsItClean(GameTestHelper h) {
        Bench b = new Bench(h);
        CleanController c = room(b);
        c.cleanliness(95);
        stand(b, INSIDE);
        wear(b, true);
        h.runAfterDelay(100, () -> {
            b.check(c.cleanliness() >= 97, "a suited player: " + c.cleanliness());
            wear(b, false);
            b.player.setItemSlot(EquipmentSlot.HEAD, Bench.stack("clean_suit_helmet", 1));
            int before = c.cleanliness();
            h.runAfterDelay(100, () -> {
                b.check(c.cleanliness() <= before - 4, "a helmet alone is not a suit: " + before + " then " + c.cleanliness());
                h.succeed();
            });
        });
    }

    private static void doorLowersCleanliness(GameTestHelper h) {
        Bench b = new Bench(h);
        CleanController c = room(b);
        BlockPos door = CORNER.offset(0, 1, 3);
        var lower = block("clean_door").defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        h.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        h.setBlock(door, lower);
        h.runAfterDelay(30, () -> {
            b.check(c.check() instanceof RoomCheck.Formed, "a closed door reads as " + c.check());
            BlockPos abs = h.absolutePos(door);
            ((DoorBlock) block("clean_door")).setOpen(b.player, h.getLevel(), h.getLevel().getBlockState(abs), abs, true);
            h.runAfterDelay(100, () -> {
                b.check(c.cleanliness() <= 80, "with the door open: " + c.cleanliness());
                b.check(!CleanRooms.cleanAt(h.getLevel(), h.absolutePos(INSIDE)), "still counts as clean");
                int open = c.cleanliness();
                ((DoorBlock) block("clean_door")).setOpen(b.player, h.getLevel(), h.getLevel().getBlockState(abs), abs, false);
                h.runAfterDelay(100, () -> {
                    b.check(c.cleanliness() > open, "closing the door did not help");
                    h.succeed();
                });
            });
        });
    }

    // ------------------------------------------------------------------ cryostat
    private static Cryostat cryostat(Bench b, BlockPos at, String... drives) {
        Cryostat c = (Cryostat) b.machine("cryostat", at, Direction.NORTH);
        c.setItem(Cryostat.QPU, Bench.stack("qpu", 1));
        for (int i = 0; i < drives.length; i++) c.setItem(Cryostat.DRIVES + i, Bench.stack(drives[i], 1));
        b.energy(at);
        c.temperature(0);
        return c;
    }

    /** A whole quantum computer with water in it. Its capacitor is empty, so it is cold but has not started. */
    private static Cryostat computer(Bench b, String... drives) {
        for (int y = -1; y <= 3; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos at = CORE.offset(x, y, z);
            if (!at.equals(PORT) && (x != 0 || z != 0 || y == -1 || y == 3)) b.h.setBlock(at, block("quantum_casing"));
        }
        b.machine("quantum_port", PORT, Direction.NORTH);
        b.machine("capacitor", CORE.above(2), Direction.NORTH);
        Cryostat c = cryostat(b, CORE, drives);
        for (int i = 0; i < 4; i++) c.pour(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        return c;
    }

    private static int qubits(Bench b, Cryostat c) { return Qpus.qubits(b.h.getLevel().registryAccess(), c.getItem(Cryostat.QPU)); }

    /** Joins the QPU to a computer as a pair of bound links would, so that it counts as working. */
    private static int bind(Bench b, Cryostat c, Computer other) {
        int id = b.networks().newRunId();
        b.networks().bridge(id, c.link(), other, 1);
        return id;
    }

    /** While it cools down its lamps climb from the floor up, and they go out when the cooling stops. */
    private static void lampsClimbWithTheCold(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Cryostat c = computer(b);
        boolean[] power = {true};
        h.onEachTick(() -> { b.energy(CONTROLLER); if (power[0]) b.energy(CORE); });
        c.temperature(150);
        java.util.function.IntPredicate lit = y -> h.getBlockState(CORE.offset(1, y, 1)).getValue(MachineBlock.LIT);
        h.runAfterDelay(70, () -> {
            b.check(!c.cold() && c.rising() > 0.3 && c.rising() < 0.9, "at " + c.temperature() + " K it has come " + c.rising() + " of the way");
            b.check(lit.test(-1) && lit.test(0) && !lit.test(3), "the lamps do not climb from the floor");
            c.temperature(0);
            h.runAfterDelay(80, () -> {
                b.check(c.rising() == 0 && lit.test(-1) && lit.test(3), "it is cold and not all lamps are on");
                c.temperature(150);
                h.runAfterDelay(70, () -> {
                    power[0] = false;
                    c.clearContent();
                    h.runAfterDelay(60, () -> {
                        b.check(c.rising() == 0 && !lit.test(-1) && !lit.test(3), "lamps stay on without anything to cool");
                        h.succeed();
                    });
                });
            });
        });
    }

    /** Without a clean room it never gets cold. Its lamps say so, and stop saying so when there is nothing left to cool. */
    private static void faultLampsGoOutWithTheQpu(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = computer(b);
        c.temperature(Double.MAX_VALUE);
        h.onEachTick(() -> b.energy(CORE));
        java.util.function.BooleanSupplier warns = () -> h.getBlockState(CORE).getValue(Glow.WARN) || h.getBlockState(CORE.offset(1, 0, 1)).getValue(Glow.WARN);
        h.runAfterDelay(90, () -> {
            b.check(c.formed() && warns.getAsBoolean() && c.powered(), "nothing warns of the missing room");
            c.clearContent();
            h.runAfterDelay(60, () -> {
                b.check(!warns.getAsBoolean(), "its lamps warn although it is empty");
                b.check(!c.powered(), "it still counts as powered");
                h.succeed();
            });
        });
    }

    /** The lamps that came on while it cools down are still on after its chunk was loaded again. */
    private static void climbedLampsStayAfterALoad(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Cryostat c = computer(b);
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(CORE); });
        c.temperature(150);
        java.util.function.IntPredicate lit = y -> h.getBlockState(CORE.offset(1, y, 1)).getValue(MachineBlock.LIT);
        h.runAfterDelay(70, () -> {
            b.check(!c.cold() && lit.test(-1) && lit.test(0) && !lit.test(3), "the lamps do not climb from the floor");
            BlockPos at = h.absolutePos(CORE);
            var level = h.getLevel();
            var saved = c.saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(at);
            level.setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity.loadStatic(at, level.getBlockState(at), saved, level.registryAccess()));
            h.runAfterDelay(10, () -> {
                b.check(((Cryostat) level.getBlockEntity(at)).formed(), "it has not come together again");
                b.check(lit.test(-1) && lit.test(0) && !lit.test(3), "the lamps it had reached went out");
                h.succeed();
            });
        });
    }

    private static void batteryPreventsLoss(GameTestHelper h) {
        Bench b = new Bench(h);
        CleanController room = room(b);
        Computer other = b.computer(BESIDE);
        EnergyStore mains = (EnergyStore) b.machine("battery_bank", TOWER, Direction.NORTH);
        Cryostat c = computer(b);
        EnergyStore capacitor = b.entity(CORE.above(2), EnergyStore.class);
        b.fine(b.cable(CableType.HEAVY, -1, TOWER, Direction.NORTH, PORT, Direction.SOUTH));
        // Mains is the bank on the other end of the cable, the battery feeds the cryostat directly. The capacitor would hide a gap.
        boolean[] battery = {false};
        h.onEachTick(() -> {
            b.energy(CONTROLLER);
            capacitor.energy().extract(Long.MAX_VALUE / 4, true);
            if (battery[0]) b.energy(CORE, 1_000);
            else mains.energy().insert(Long.MAX_VALUE / 4, true);
        });
        h.runAfterDelay(50, () -> {
            bind(b, c, other);
            // Longer than the 200 ticks the cryostat could run on what it holds itself.
            h.runAfterDelay(250, () -> {
                b.check(c.qubits() == 128, "it does not work on mains: " + c.qubits() + " in a room at " + room.cleanliness());
                battery[0] = true;
                mains.energy().extract(Long.MAX_VALUE / 4, true);
                h.runAfterDelay(300, () -> {
                    b.same(qubits(b, c), 128, "qubits with a battery behind it");
                    b.check(c.qubits() == 128, "the battery does not keep it working");
                    b.check(c.cold(), "it warmed up");
                    h.succeed();
                });
            });
        });
    }

    private static void faultTakesQubitsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        CleanController room = room(b);
        Computer other = b.computer(TOWER);
        Cryostat c = computer(b);
        BlockPos wall = CORNER.offset(0, 2, 2);
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(CORE); });
        h.runAfterDelay(50, () -> {
            // Idle: nothing is running, so a fault costs nothing.
            room.cleanliness(0);
            h.runAfterDelay(20, () -> {
                b.same(qubits(b, c), 128, "qubits after an idle fault");
                room.cleanliness(100);
                c.temperature(0);
                h.runAfterDelay(20, () -> {
                    bind(b, c, other);
                    h.runAfterDelay(20, () -> {
                        b.check(c.qubits() == 128, "it does not work: " + c.qubits());
                        h.setBlock(wall, Blocks.AIR);
                        room.cleanliness(50);
                        h.runAfterDelay(100, () -> {
                            b.same(qubits(b, c), 115, "qubits after one long fault");
                            b.same(c.qubits(), 0, "qubits offered during a fault");
                            h.setBlock(wall, block("clean_wall"));
                            room.cleanliness(100);
                            c.temperature(0);
                            h.runAfterDelay(20, () -> {
                                b.same(c.qubits(), 115, "qubits offered once it works again");
                                room.cleanliness(50);
                                h.runAfterDelay(20, () -> {
                                    b.same(qubits(b, c), 103, "qubits after a second fault");
                                    ItemStack qpu = c.getItem(Cryostat.QPU);
                                    b.check(Qpus.repair(qpu), "a damaged QPU was not repaired");
                                    b.same(qubits(b, c), 128, "qubits after repair");
                                    b.check(!Qpus.repair(qpu), "a whole QPU was repaired again");
                                    h.succeed();
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    private static void petabytesAreCounted(GameTestHelper h) {
        Bench b = new Bench(h);
        b.check(Text.size(16e12).equals("16 PB") && Text.size(256e9).equals("256 TB"), "sizes are written " + Text.size(16e12) + " and " + Text.size(256e9));
        room(b);
        Computer pc = b.computer(TOWER);
        computer(b, "quantum_drive_16p");
        b.fine(b.cable(TOWER, Direction.NORTH, PORT, Direction.SOUTH));
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(CORE); });
        h.runAfterDelay(20, () -> {
            var stone = b.key("minecraft:cobblestone");
            Network n = b.network(pc);
            // Far beyond what an int holds. One item takes a megabyte, and the drive has room for 16,000 million of them.
            b.same(n.insert(null, 0, stone, 15_000_000_000L, true), 15_000_000_000L, "cobblestone stored");
            b.same(n.count(stone), 15_000_000_000L, "cobblestone counted");
            b.same(n.insert(null, 0, stone, 15_000_000_000L, true), 1_000_000_000L, "cobblestone that filled it up");
            b.same(n.extract(null, 0, stone, 20_000_000_000L, true), 16_000_000_000L, "cobblestone taken out again");
            h.succeed();
        });
    }

    private static void warmDriveKeepsItems(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Computer pc = b.computer(TOWER);
        Cryostat c = computer(b, "quantum_drive");
        b.fine(b.cable(TOWER, Direction.NORTH, PORT, Direction.SOUTH));
        boolean[] power = {true};
        h.onEachTick(() -> { b.energy(CONTROLLER); if (power[0]) b.energy(CORE); });
        h.runAfterDelay(20, () -> {
            var stone = b.key("minecraft:stone");
            Network n = b.network(pc);
            b.same(n.insert(null, 0, stone, 1_000, true), 1_000, "items onto the cold drive");
            power[0] = false;
            b.check(c.cold(), "not cold");
            c.temperature(200);
            h.runAfterDelay(10, () -> {
                b.same(b.network(pc).count(stone), 0, "items shown by a warm drive");
                b.same(b.network(pc).insert(null, 0, stone, 5, true), 0, "items taken by a warm drive");
                power[0] = true;
                c.temperature(0);
                h.runAfterDelay(20, () -> {
                    b.same(b.network(pc).count(stone), 1_000, "items once cold again");
                    h.succeed();
                });
            });
        });
    }

    private static void qpuPlansAtOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Computer pc = b.computer(TOWER);
        computer(b);
        b.fine(b.cable(TOWER, Direction.NORTH, PORT, Direction.SOUTH));
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(CORE); });
        h.runAfterDelay(30, () -> {
            Network n = b.network(pc);
            b.same(n.qubits(), 128, "qubits on the network");
            b.check(b.networks().craft().plan(n, b.key("minecraft:stone"), 1).isDone(), "planning took longer than the tick");
            h.succeed();
        });
    }

    /** Clicks a side of a block with a block in hand, as a player does. */
    private static void place(Bench b, String item, BlockPos on, Direction side) {
        BlockPos at = b.h.absolutePos(on);
        ItemStack stack = Bench.stack(item, 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        b.player.gameMode.useItemOn(b.player, b.h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false));
    }

    private static void cryostatNeedsShell(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Cryostat c = cryostat(b, INSIDE, "quantum_drive");
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(INSIDE); });
        h.runAfterDelay(60, () -> {
            b.check(!c.formed() && c.fault() != null, "it counts as whole");
            b.same(c.qubits(), 0, "qubits without a shell");
            b.check(!c.powered() && c.temperature() > 0, "it cools without a shell");
            // Built by hand: nothing it is made of may take the click for itself.
            BlockPos floor = INSIDE.below();
            h.setBlock(floor, block("quantum_casing"));
            place(b, "capacitor", INSIDE.above(), Direction.UP);
            b.check(h.getBlockState(INSIDE.above(2)).is(block("capacitor")), "no capacitor can be placed on the cryostat");
            h.setBlock(BESIDE, block("quantum_casing"));
            place(b, "quantum_casing", BESIDE, Direction.UP);
            b.check(h.getBlockState(BESIDE.above()).is(block("quantum_casing")), "no casing can be placed on casing");
            h.succeed();
        });
    }

    private static long dropped(Bench b, Item item) {
        AABB area = new AABB(Vec3.atCenterOf(b.h.absolutePos(BlockPos.ZERO)), Vec3.atCenterOf(b.h.absolutePos(new BlockPos(31, 15, 31))));
        long n = 0;
        for (ItemEntity e : b.h.getLevel().getEntitiesOfClass(ItemEntity.class, area)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    private static void brokenCryostatDropsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        cryostat(b, INSIDE, "quantum_drive");
        h.runAfterDelay(5, () -> {
            b.check(h.getBlockState(INSIDE.above()).is(block("cryostat")), "it is not two blocks tall");
            h.getLevel().destroyBlock(h.absolutePos(INSIDE.above()), true);
            h.runAfterDelay(5, () -> {
                b.check(h.getBlockState(INSIDE).isAir() && h.getBlockState(INSIDE.above()).isAir(), "half of it stayed");
                b.same(dropped(b, Bench.stack("cryostat", 1).getItem()), 1, "cryostats dropped");
                b.same(dropped(b, Bench.stack("qpu", 1).getItem()), 1, "QPUs dropped");
                b.same(dropped(b, Bench.stack("quantum_drive", 1).getItem()), 1, "drives dropped");
                h.succeed();
            });
        });
    }

    private static void hopperCannotRobCryostat(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = cryostat(b, INSIDE, "quantum_drive");
        h.setBlock(INSIDE.below(), Blocks.HOPPER);
        h.runAfterDelay(40, () -> {
            b.check(c.getItem(Cryostat.QPU).is(Bench.stack("qpu", 1).getItem()), "a hopper took the QPU");
            b.check(!c.getItem(Cryostat.DRIVES).isEmpty(), "a hopper took a drive");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ matter
    private static final BlockPos A = new BlockPos(5, 1, 5), B = new BlockPos(8, 1, 5);

    private static <T> T matter(Bench b, String name, BlockPos at, Class<T> type) {
        T t = type.cast(b.machine(name, at, Direction.NORTH));
        b.energy(at);
        return t;
    }

    private static ItemStack named(Item item) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        return s;
    }

    private static void bannedItemRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Condenser condenser = matter(b, "matter_condenser", A, Condenser.class);
        Scanner scanner = matter(b, "scanner", B, Scanner.class);
        b.check(condenser.canPlaceItem(Condenser.INPUT, new ItemStack(Items.COBBLESTONE)), "cobblestone refused");
        for (ItemStack banned : new ItemStack[] {new ItemStack(Items.DRAGON_EGG), named(Items.STICK), Bench.stack("matter_pellet", 1),
                Bench.stack("reactor_cell", 1), Bench.stack("spent_reactor_cell", 1), Bench.stack("reactor_core", 1), Bench.stack("replicator", 1), Bench.stack("quantum_drive_16p", 1),
                Bench.stack("lava_drive", 1), Bench.stack("cobblestone_drive", 1)}) {
            b.check(!condenser.canPlaceItem(Condenser.INPUT, banned), "the condenser takes " + banned);
            b.check(!scanner.canPlaceItem(Scanner.INPUT, banned), "the scanner takes " + banned);
        }
        h.succeed();
    }

    private static void filledShulkerRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Condenser condenser = matter(b, "matter_condenser", A, Condenser.class);
        Scanner scanner = matter(b, "scanner", B, Scanner.class);
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND, 64))));
        for (ItemStack held : new ItemStack[] {box, new ItemStack(Items.SHULKER_BOX), new ItemStack(Items.BUNDLE)}) {
            b.check(!condenser.canPlaceItem(Condenser.INPUT, held), "the condenser takes " + held);
            b.check(!scanner.canPlaceItem(Scanner.INPUT, held), "the scanner takes " + held);
        }
        h.succeed();
    }

    private static void condenserCountsMixedItems(GameTestHelper h) {
        Bench b = new Bench(h);
        Condenser c = matter(b, "matter_condenser", A, Condenser.class);
        h.onEachTick(() -> b.energy(A));
        c.setItem(Condenser.INPUT, new ItemStack(Items.COBBLESTONE, 64));
        ItemStack[] rest = {new ItemStack(Items.DIRT, 64), new ItemStack(Items.SAND, 64), new ItemStack(Items.GRAVEL, 63), new ItemStack(Items.STICK, 1)};
        int[] next = {0};
        h.onEachTick(() -> { if (c.getItem(Condenser.INPUT).isEmpty() && next[0] < 3) c.setItem(Condenser.INPUT, rest[next[0]++]); });
        h.runAfterDelay(200, () -> {
            b.same(c.crushed(), 255, "items counted");
            b.check(c.getItem(Condenser.OUTPUT).isEmpty(), "a pellet from 255 items");
            c.setItem(Condenser.INPUT, rest[3]);
            h.runAfterDelay(10, () -> {
                b.same(c.getItem(Condenser.OUTPUT).getCount(), 1, "pellets from 256 mixed items");
                b.same(c.crushed(), 0, "items left over");
                h.succeed();
            });
        });
    }

    private static void condenserWaitsWhenFull(GameTestHelper h) {
        Bench b = new Bench(h);
        Condenser c = matter(b, "matter_condenser", A, Condenser.class);
        c.setItem(Condenser.OUTPUT, Bench.stack("matter_pellet", 64));
        for (int i = 0; i < 4; i++) {
            h.runAfterDelay(1 + i * 30, () -> c.setItem(Condenser.INPUT, new ItemStack(Items.COBBLESTONE, 64)));
        }
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(150, () -> {
            b.same(c.crushed(), 255, "items counted while the output is full");
            b.same(c.getItem(Condenser.INPUT).getCount(), 1, "items still waiting");
            b.same(c.getItem(Condenser.OUTPUT).getCount(), 64, "pellets");
            h.succeed();
        });
    }

    private static void scannerUsesSixtyFour(GameTestHelper h) {
        Bench b = new Bench(h);
        Scanner s = matter(b, "scanner", A, Scanner.class);
        h.onEachTick(() -> b.energy(A));
        s.setItem(Scanner.BLANK, Bench.stack("scan_chip", 1));
        s.setItem(Scanner.INPUT, new ItemStack(Items.IRON_INGOT, 63));
        h.runAfterDelay(100, () -> {
            b.check(s.getItem(Scanner.OUTPUT).isEmpty(), "a scan from 63 items");
            b.same(s.held().getCount(), 63, "items taken in so far");
            s.setItem(Scanner.INPUT, new ItemStack(Items.IRON_INGOT, 2));
            h.runAfterDelay(100, () -> {
                b.check(ScanChips.scanned(s.getItem(Scanner.OUTPUT)) == Items.IRON_INGOT, "no written chip: " + s.getItem(Scanner.OUTPUT));
                b.check(s.getItem(Scanner.BLANK).isEmpty(), "the blank chip stayed");
                b.same(s.getItem(Scanner.INPUT).getCount() + s.held().getCount(), 1, "iron left");
                h.getLevel().destroyBlock(h.absolutePos(A), true);
                h.runAfterDelay(2, () -> {
                    b.same(dropped(b, Items.IRON_INGOT), 1, "iron dropped by the broken scanner");
                    h.succeed();
                });
            });
        });
    }

    private static void matterLoopLosesValue(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Condenser condenser = matter(b, "matter_condenser", INSIDE, Condenser.class);
        Replicator replicator = matter(b, "replicator", BESIDE, Replicator.class);
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(INSIDE); b.energy(BESIDE); });
        replicator.setItem(Replicator.CHIP, ScanChips.written(Items.COBBLESTONE));
        h.runAfterDelay(1, () -> condenser.setItem(Condenser.INPUT, new ItemStack(Items.COBBLESTONE, 64)));
        for (int i = 1; i < 4; i++) h.runAfterDelay(1 + i * 30, () -> condenser.setItem(Condenser.INPUT, new ItemStack(Items.COBBLESTONE, 64)));
        h.runAfterDelay(150, () -> {
            b.same(condenser.getItem(Condenser.OUTPUT).getCount(), 1, "pellets from 256 cobblestone");
            replicator.setItem(Replicator.PELLETS, condenser.removeItem(Condenser.OUTPUT, 1));
            h.runAfterDelay(100, () -> {
                b.check(replicator.getItem(Replicator.OUTPUT).isEmpty(), "one pellet made a cobblestone, which would feed itself");
                b.check(replicator.cost().pellets() * 256 > 256, "a copy costs no more than a pellet");
                replicator.setItem(Replicator.PELLETS, Bench.stack("matter_pellet", 3));
                h.runAfterDelay(100, () -> {
                    b.same(replicator.getItem(Replicator.OUTPUT).getCount(), 1, "copies from four pellets");
                    b.same(replicator.heldPellets() + replicator.getItem(Replicator.PELLETS).getCount(), 0, "pellets left");
                    h.succeed();
                });
            });
        });
    }

    private static void replicatorNeedsCleanRoomAndPower(GameTestHelper h) {
        Bench b = new Bench(h);
        CleanController room = room(b);
        Replicator r = (Replicator) b.machine("replicator", INSIDE, Direction.NORTH);
        r.setItem(Replicator.CHIP, ScanChips.written(Items.COBBLESTONE));
        r.setItem(Replicator.PELLETS, Bench.stack("matter_pellet", 4));
        h.onEachTick(() -> b.energy(CONTROLLER));
        h.runAfterDelay(80, () -> {
            b.check(r.getItem(Replicator.OUTPUT).isEmpty(), "made without power");
            room.cleanliness(0);
            b.energy(INSIDE);
            h.runAfterDelay(80, () -> {
                b.check(r.getItem(Replicator.OUTPUT).isEmpty(), "made outside a clean room");
                b.same(r.heldPellets() + r.getItem(Replicator.PELLETS).getCount(), 4, "pellets while it waits");
                room.cleanliness(100);
                h.runAfterDelay(80, () -> {
                    b.same(r.getItem(Replicator.OUTPUT).getCount(), 1, "copies in a clean room with power");
                    h.succeed();
                });
            });
        });
    }

    private static void packCostUsed(GameTestHelper h) {
        Bench b = new Bench(h);
        room(b);
        Replicator r = matter(b, "replicator", INSIDE, Replicator.class);
        h.onEachTick(() -> { b.energy(CONTROLLER); b.energy(INSIDE); });
        r.setItem(Replicator.CHIP, ScanChips.written(Items.NETHER_STAR));
        b.same(r.cost().pellets(), 128, "pellets the data file asks for a nether star");
        b.same(r.cost().fe(), 32_000_000, "FE the data file asks for a nether star");
        r.setItem(Replicator.PELLETS, Bench.stack("matter_pellet", 64));
        h.runAfterDelay(10, () -> r.setItem(Replicator.PELLETS, Bench.stack("matter_pellet", 64)));
        h.runAfterDelay(300, () -> b.check(r.getItem(Replicator.OUTPUT).isEmpty(), "a nether star for less than the data file asks"));
        h.runAfterDelay(800, () -> {
            b.same(r.getItem(Replicator.OUTPUT).getCount(), 1, "nether stars");
            b.same(r.heldPellets() + r.getItem(Replicator.PELLETS).getCount(), 0, "pellets left");
            h.succeed();
        });
    }

    private static void packedItemsCostMore(GameTestHelper h) {
        Replicator r = matter(new Bench(h), "replicator", A, Replicator.class);
        costs(h, r, Items.DIAMOND, 4, 1_000_000);
        costs(h, r, Items.DIAMOND_BLOCK, 36, 9_000_000);
        costs(h, r, Items.NETHERITE_INGOT, 16, 4_000_000);
        costs(h, r, Items.NETHERITE_BLOCK, 144, 36_000_000);
        costs(h, r, Items.BEACON, 160, 40_000_000);
        h.succeed();
    }
    private static void costs(GameTestHelper h, Replicator r, Item item, long pellets, long fe) {
        r.setItem(Replicator.CHIP, ScanChips.written(item));
        Bench b = new Bench(h);
        b.same(r.cost().pellets(), pellets, "pellets for " + item);
        b.same(r.cost().fe(), fe, "FE for " + item);
    }

    private static void strangerCannotEject(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        Scanner s = matter(b, "scanner", A, Scanner.class);
        s.setItem(Scanner.INPUT, new ItemStack(Items.IRON_INGOT, 10));
        h.runAfterDelay(20, () -> {
            var menu = (MatterMenu) s.createMenu(1, stranger.player.getInventory(), stranger.player);
            menu.act(stranger.player, MatterMenu.EJECT);
            b.same(s.held().getCount(), 10, "items left after a stranger pressed eject");
            b.check(!menu.slots.get(Scanner.INPUT).mayPlace(new ItemStack(Items.IRON_INGOT)), "a stranger may put things in");
            var own = (MatterMenu) s.createMenu(2, b.player.getInventory(), b.player);
            own.act(b.player, MatterMenu.EJECT);
            b.same(s.held().getCount(), 0, "items left after the owner pressed eject");
            b.same(dropped(b, Items.IRON_INGOT) + b.player.getInventory().countItem(Items.IRON_INGOT), 10, "iron back with the player");
            h.succeed();
        });
    }

    private static void lithographyMendsQpu(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(5, 1, 10);
        Lithography m = (Lithography) b.machine("lithography", at, Direction.NORTH);
        ItemStack worn = new ItemStack(Quantum.QPU.get());
        worn.set(Quantum.QPU_STATE.get(), new Qpus.State(3, false));
        int rated = Qpus.qubits(h.getLevel().registryAccess(), new ItemStack(Quantum.QPU.get()));
        h.assertTrue(Qpus.qubits(h.getLevel().registryAccess(), worn) == rated - 3, "the test QPU is not worn");
        h.assertTrue(m.canPlaceItem(Lithography.WAFER, worn), "a worn QPU is refused");
        h.assertFalse(m.canPlaceItem(Lithography.WAFER, Bench.stack("chip_basic", 1)), "any item is taken");
        m.setItem(Lithography.WAFER, worn);
        m.setItem(Lithography.EXTRA, Bench.stack("chip_elite", 2));
        m.setItem(Lithography.MASK, Bench.stack("mask_quantum", 1));
        BlockPos here = m.getBlockPos();
        BiPredicate<ServerLevel, BlockPos> before = Lithography.CLEAN;
        int fe = Quantum.REPAIR_FE.get(), ticks = Quantum.REPAIR_TICKS.get();
        Lithography.Work work = Lithography.JOBS.stream().map(j -> j.match(h.getLevel(), worn, m.getItem(Lithography.EXTRA), m.getItem(Lithography.MASK))).filter(java.util.Objects::nonNull).findFirst().orElse(null);
        h.assertTrue(work != null && work.clean() && work.energy() == fe && work.ticks() == ticks, "there is no repair job");
        h.assertTrue(Qpus.qubits(h.getLevel().registryAccess(), work.result()) == rated, "the repair gives back " + work.result());
        h.assertTrue(Qpus.qubits(h.getLevel().registryAccess(), worn) == rated - 3, "looking at the job changed the QPU");
        b.energy(at, 10_000);
        h.runAfterDelay(20, () -> {
            h.assertTrue(m.getItem(Lithography.EXTRA).getCount() == 2 && !before.test(h.getLevel(), here), "the repair ran outside a clean room");
            h.succeed();
        });
    }
}
