package dev.siliconics.test;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Keys;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.FailureMode;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.core.storage.StorageSettings;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.Notices;
import dev.siliconics.nas.NasMenu;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.TapeLibraryEntity;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import dev.siliconics.terminal.TerminalStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

final class NasTests {
    private NasTests() {}

    static void register() {
        SharedGameTests.add("ejectedArrayMovesToNewNas", 80, NasTests::ejectedArrayMovesToNewNas);
        SharedGameTests.add("halfAnArrayCannotDuplicate", 120, NasTests::halfAnArrayCannotDuplicate);
        SharedGameTests.add("repairedDriveKeepsContents", 400, NasTests::repairedDriveKeepsContents);
        SharedGameTests.add("permanentModeGivesPartialReturn", 400, NasTests::permanentModeGivesPartialReturn);
        SharedGameTests.add("failedDriveDegradesArray", 100, NasTests::failedDriveDegradesArray);
        SharedGameTests.add("awayOwnerIsToldOnJoinOnce", 200, NasTests::awayOwnerIsToldOnJoinOnce);
        SharedGameTests.add("hotSpareTakesOver", 800, NasTests::hotSpareTakesOver);
        SharedGameTests.add("replacementDriveRebuilds", 120, NasTests::replacementDriveRebuilds);
        SharedGameTests.add("snapshotRestoresOnlyMissing", 160, NasTests::snapshotRestoresOnlyMissing);
        SharedGameTests.add("snapshotTakesRoomOnTarget", 100, NasTests::snapshotTakesRoomOnTarget);
        SharedGameTests.add("tapeLibraryKeepsSnapshots", 400, NasTests::tapeLibraryKeepsSnapshots);
        SharedGameTests.add("labelTellsWhatTheArrayHolds", 80, NasTests::labelTellsWhatTheArrayHolds);
        SharedGameTests.add("higherPriorityFillsFirst", 80, NasTests::higherPriorityFillsFirst);
        SharedGameTests.add("burntDriveIsRestorable", 160, NasTests::burntDriveIsRestorable);
        SharedGameTests.add("burntArrayIsRestorable", 160, NasTests::burntArrayIsRestorable);
        SharedGameTests.add("driveInTheVoidIsRestorable", 160, NasTests::driveInTheVoidIsRestorable);
        SharedGameTests.add("forgottenDriveIsRestorable", 160, NasTests::forgottenDriveIsRestorable);
        SharedGameTests.add("copyForShowIsNoLoss", 160, NasTests::copyForShowIsNoLoss);
        SharedGameTests.add("backupsGoWithTheirDrives", 160, NasTests::backupsGoWithTheirDrives);
        SharedGameTests.add("nasWithoutPowerHidesItems", 100, NasTests::nasWithoutPowerHidesItems);
        SharedGameTests.add("breakingNasKeepsDrives", 80, NasTests::breakingNasKeepsDrives);
        SharedGameTests.add("arrayNeedsRight", 80, NasTests::arrayNeedsRight);
        SharedGameTests.add("ownerHearsOfFailureOnce", 120, NasTests::ownerHearsOfFailureOnce);
        SharedGameTests.add("endlessDrivesNeverRunOut", 100, NasTests::endlessDrivesNeverRunOut);
        SharedGameTests.add("waterDriveWorksInComputer", 200, NasTests::waterDriveWorksInComputer);
        SharedGameTests.add("brokenPartsAreRepaired", 400, NasTests::brokenPartsAreRepaired);
        SharedGameTests.add("benchRunsFromPowerCable", 400, NasTests::benchRunsFromPowerCable);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), BENCH = new BlockPos(12, 1, 10);

    /** A test world in which the machines listed in {@code powered} are kept full of energy. */
    private static final class Rig {
        final GameTestHelper h;
        final Bench b;
        final List<BlockPos> powered = new ArrayList<>();

        Rig(GameTestHelper h) {
            this.h = h;
            this.b = new Bench(h);
            h.onEachTick(() -> powered.forEach(b::energy));
        }

        Nas nas(BlockPos pos, String block, String... drives) {
            NasEntity be = (NasEntity) b.machine(block, pos, Direction.NORTH);
            Nas nas = be.nas();
            for (int i = 0; i < drives.length; i++) nas.setItem(i, Bench.stack(drives[i], 1));
            powered.add(pos);
            b.energy(pos);
            return nas;
        }

        ResKey stone() { return b.key("minecraft:cobblestone"); }
        void store(Nas nas, ResKey key, long n) { b.same(b.network(nas).insert(null, 0, key, n, true), n, "items stored"); }
        long count(Nas nas, ResKey key) { return nas.network() == null ? 0 : nas.network().count(key); }
        Vault vault() { return b.networks().storage().vault(); }
        Drive drive(Nas nas, int bay) { return vault().drive(DriveItem.id(nas.getItem(bay))); }
        RaidArray array(Nas nas) {
            b.same(nas.arrays().size(), 1, "arrays in this NAS");
            return nas.arrays().getFirst();
        }
        /** As a player moves it: out of one bay first, then into the other. */
        void move(Nas from, int bay, Nas to, int into) {
            ItemStack held = from.removeItem(bay, 1);
            to.setItem(into, held);
        }
        void after(int ticks, Runnable step) { h.runAfterDelay(ticks, step::run); }
    }

    private static void ejectedArrayMovesToNewNas(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas old = r.nas(A, "nas_4", "hdd", "hdd", "hdd"), fresh = r.nas(B, "nas_8");
        r.after(5, () -> {
            r.b.fine(old.makeArray(RaidLevel.RAID5, 0, 1, 2));
            UUID id = r.array(old).id();
            r.after(3, () -> {
                r.store(old, r.stone(), 100);
                r.move(old, 2, fresh, 0);
                r.move(old, 0, fresh, 5);
                r.move(old, 1, fresh, 3);
                r.after(5, () -> {
                    r.b.check(r.array(fresh).id().equals(id), "the drives made a different array");
                    r.b.check(r.array(fresh).state() == RaidArray.State.HEALTHY, "the moved array is " + r.array(fresh).state());
                    r.b.same(r.count(fresh, r.stone()), 100, "items in the new NAS");
                    r.b.same(r.count(old, r.stone()), 0, "items left in the old NAS");
                    h.succeed();
                });
            });
        });
    }

    private static void endlessDrivesNeverRunOut(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "water_drive", "hdd");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY), lava = Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, DataComponentPatch.EMPTY);
        r.after(5, () -> {
            for (int i = 0; i < 3; i++) r.b.same(nas.network().extract(null, 0, water, 1_000_000_000L, true), 1_000_000_000L, "water taken out");
            r.b.same(r.count(nas, water), Drive.ENDLESS, "water left");
            r.b.same(r.count(nas, lava), 0, "lava on the network");
            nas.setItem(2, Bench.stack("lava_drive", 1));
            nas.setItem(3, Bench.stack("cobblestone_drive", 1));
            r.b.same(nas.usedKb(), 0, "room used");
            ResKey dirt = r.b.key("minecraft:dirt");
            r.store(nas, dirt, 100);
            r.b.same(r.drive(nas, 1).count(dirt), 100, "dirt on the hard drive");
            r.b.check(nas.light(0) == Nas.Light.HEALTHY, "the bay of the water drive is " + nas.light(0));
            r.b.check(nas.warnings().isEmpty(), "the NAS warns of " + nas.warnings().size() + " things");
            ItemStack held = nas.removeItem(0, 1);
            r.after(3, () -> {
                r.b.same(r.count(nas, water), 0, "water without the drive");
                for (ResKey key : List.of(lava, r.stone())) r.b.same(nas.network().extract(null, 0, key, 1_000_000, true), 1_000_000, key + " taken out");
                nas.setItem(0, held);
                r.after(3, () -> {
                    r.b.same(r.count(nas, water), Drive.ENDLESS, "water with the drive back in");
                    h.succeed();
                });
            });
        });
    }

    private static void waterDriveWorksInComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer pc = b.computer(A, "water_drive");
        h.onEachTick(() -> b.energy(A));
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
        b.check(!pc.canPlaceItem(Computer.OS, Bench.stack("water_drive", 1)), "a water drive can be the OS drive");
        h.succeedWhen(() -> b.check(pc.network() != null && pc.network().extract(null, 0, water, 64_000, true) == 64_000, "no water from the drive in the computer"));
    }

    private static void labelTellsWhatTheArrayHolds(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID1, 0, 1));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                r.after(30, () -> {
                    DriveItem.Label label = nas.removeItem(0, 1).get(dev.siliconics.computer.Hardware.DRIVE_LABEL.get());
                    r.b.check(label.array().equals("raid1"), "the drive says it is in " + label.array());
                    r.b.same(label.types(), 1, "types on the label");
                    r.b.check(label.usedKb() > 0, "the label says it is empty");
                    r.b.same(label.most().getFirst().count(), 100, "cobblestone on the label");
                    h.succeed();
                });
            });
        });
    }

    private static void higherPriorityFillsFirst(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas one = r.nas(A, "nas_4", "ssd"), two = r.nas(B, "nas_4", "ssd");
        r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        r.after(5, () -> {
            two.priority(5);
            r.after(3, () -> {
                r.store(one, r.stone(), 10);
                r.b.same(r.drive(two, 0).count(r.stone()), 10, "items in the NAS with priority 5");
                two.priority(-5);
                r.after(3, () -> {
                    r.store(one, r.b.key("minecraft:dirt"), 10);
                    r.b.same(r.drive(one, 0).count(r.b.key("minecraft:dirt")), 10, "items in the NAS with priority 0");
                    h.succeed();
                });
            });
        });
    }

    private static void halfAnArrayCannotDuplicate(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas one = r.nas(A, "nas_4", "hdd", "hdd"), two = r.nas(B, "nas_4");
        r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        r.after(5, () -> {
            r.b.fine(one.makeArray(RaidLevel.RAID1, 0, 1));
            r.after(3, () -> {
                r.store(one, r.stone(), 100);
                r.move(one, 1, two, 0);
                r.after(5, () -> {
                    r.b.same(r.count(one, r.stone()), 100, "items with the two halves in one network");
                    r.b.same(one.arrays().size() + two.arrays().size(), 1, "NAS units that offer the array");
                    r.b.same(r.b.network(one).extract(null, 0, r.stone(), 1_000, false), 100, "items on offer");
                    // With the first half gone the second takes the array over.
                    r.h.getLevel().destroyBlock(r.h.absolutePos(A), false);
                    r.powered.remove(A);
                    r.after(30, () -> {
                        r.b.same(r.count(two, r.stone()), 100, "items in the half that is left");
                        r.b.same(r.b.network(two).extract(null, 0, r.stone(), 1_000, true), 100, "items taken from the half that is left");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void failedDriveDegradesArray(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID5, 0, 1, 2));
            r.after(2, () -> r.b.check(TerminalStatus.of(nas.network()).raid() == TerminalStatus.Raid.HEALTHY, "the terminal shows " + TerminalStatus.of(nas.network()).raid()));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                r.drive(nas, 0).fail();
                r.after(2, () -> {
                    r.b.check(r.array(nas).state() == RaidArray.State.DEGRADED, "one failure left the array " + r.array(nas).state());
                    r.b.check(TerminalStatus.of(nas.network()).raid() == TerminalStatus.Raid.DEGRADED, "the terminal shows " + TerminalStatus.of(nas.network()).raid() + " after a failure");
                    r.b.same(r.count(nas, r.stone()), 100, "items with one drive failed");
                    r.b.same(nas.survives(r.array(nas)), 0, "further failures it survives");
                    r.drive(nas, 1).fail();
                    r.after(2, () -> {
                        r.b.check(r.array(nas).state() == RaidArray.State.OFFLINE, "two failures left the array " + r.array(nas).state());
                        r.b.same(r.count(nas, r.stone()), 0, "items of an offline array");
                        r.drive(nas, 1).repair();
                        r.after(2, () -> {
                            r.b.same(r.count(nas, r.stone()), 100, "items after a repair");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    private static void hotSpareTakesOver(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID1, 0, 1));
            r.b.fine(nas.spare(2, true));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                UUID spare = DriveItem.id(nas.getItem(2));
                r.drive(nas, 0).fail();
                r.after(5, () -> {
                    r.b.check(spare.equals(r.array(nas).driveAt(0)), "the spare did not take the failed slot");
                    r.b.check(r.array(nas).state() == RaidArray.State.REBUILDING, "the array is " + r.array(nas).state());
                    r.b.check(nas.light(2) == Nas.Light.REBUILDING, "bay 3 shows " + nas.light(2));
                    r.b.check(nas.light(0) == Nas.Light.FAILED, "bay 1 shows " + nas.light(0));
                    r.b.same(r.count(nas, r.stone()), 100, "items while rebuilding");
                    r.h.succeedWhen(() -> {
                        r.b.check(r.array(nas).state() == RaidArray.State.HEALTHY, "not rebuilt yet");
                        r.b.same(r.count(nas, r.stone()), 100, "items after the rebuild");
                    });
                });
            });
        });
    }

    private static void replacementDriveRebuilds(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID1, 0, 1));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                r.drive(nas, 0).fail();
                nas.removeItem(0, 1);
                nas.setItem(0, Bench.stack("hdd", 1));
                r.after(3, () -> {
                    r.b.check(r.array(nas).state() == RaidArray.State.REBUILDING, "a new drive left the array " + r.array(nas).state());
                    r.b.same(r.count(nas, r.stone()), 100, "items while rebuilding");
                    h.succeed();
                });
            });
        });
    }

    /** A loose drive with 100 stone that fails and is taken out into a recovery bench with the materials. */
    private static void benchRepair(Rig r, FailureMode mode, Consumer<ItemStack> repaired) {
        Nas nas = r.nas(A, "nas_4", "hdd");
        r.after(5, () -> {
            r.store(nas, r.stone(), 100);
            Vault vault = r.vault();
            StorageSettings before = vault.settings();
            // Set and set back within one tick, because every test shares the world's drives.
            vault.settings(new StorageSettings(mode, before.salvageFraction(), before.wornBelow(), before.enduranceSpread(), before.rebuildStress()));
            r.drive(nas, 0).fail();
            vault.settings(before);
            RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, Direction.NORTH);
            r.powered.add(BENCH);
            bench.setItem(RecoveryBenchEntity.INPUT, nas.removeItem(0, 1));
            r.b.check(bench.getItem(RecoveryBenchEntity.INPUT).get(dev.siliconics.computer.Hardware.DRIVE_LABEL.get()).failed(), "the ejected drive does not say it failed");
            bench.setItem(1, new ItemStack(Items.IRON_INGOT, 16));
            bench.setItem(2, new ItemStack(Items.REDSTONE, 16));
            bench.setItem(3, new ItemStack(Items.COPPER_INGOT, 16));
            r.h.runAfterDelay(300, () -> {
                ItemStack out = bench.getItem(RecoveryBenchEntity.OUTPUT);
                r.b.check(!out.isEmpty(), "the bench made nothing");
                r.b.check(bench.getItem(RecoveryBenchEntity.INPUT).isEmpty(), "the drive is still on the input");
                r.b.check(bench.getItem(1).getCount() < 16 || bench.getItem(2).getCount() < 16 || bench.getItem(3).getCount() < 16, "no materials were used");
                repaired.accept(out);
            });
        });
    }

    private static void repairedDriveKeepsContents(GameTestHelper h) {
        Rig r = new Rig(h);
        benchRepair(r, FailureMode.RECOVERABLE, out -> {
            Nas fresh = r.nas(B, "nas_4");
            fresh.setItem(0, out.copy());
            r.after(5, () -> {
                r.b.same(r.count(fresh, r.stone()), 100, "items on the repaired drive");
                r.b.check(fresh.light(0) == Nas.Light.HEALTHY, "the repaired drive shows " + fresh.light(0));
                h.succeed();
            });
        });
    }

    private static void permanentModeGivesPartialReturn(GameTestHelper h) {
        Rig r = new Rig(h);
        benchRepair(r, FailureMode.PERMANENT, out -> {
            Nas fresh = r.nas(B, "nas_4");
            fresh.setItem(0, out.copy());
            r.after(5, () -> {
                r.b.same(r.count(fresh, r.stone()), 50, "items saved from a destroyed drive");
                h.succeed();
            });
        });
    }

    private static void snapshotRestoresOnlyMissing(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd", "hdd"), target = r.nas(B, "nas_4", "hdd");
        ResKey dirt = r.b.key("minecraft:dirt");
        r.after(5, () -> {
            r.b.fine(source.makeArray(RaidLevel.RAID0, 0, 1));
            r.after(3, () -> {
                r.store(source, r.stone(), 100);
                r.store(source, dirt, 10);
                r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
                r.after(3, () -> {
                    source.target(target.id());
                    r.b.fine(source.snapshot());
                    UUID backup = source.backups().getFirst().id();
                    r.b.same(r.count(source, r.stone()), 100, "a snapshot changed the stored items");
                    r.b.same(source.restore(backup), 0, "items restored when nothing is lost");
                    r.b.same(r.b.network(source).extract(null, 0, r.stone(), 30, true), 30, "items taken out");
                    // Drives that are only carried off are not lost.
                    ItemStack first = source.removeItem(0, 1), second = source.removeItem(1, 1);
                    r.b.same(source.restore(backup), 0, "items restored while the drives are in a pocket");
                    source.setItem(0, first);
                    source.setItem(1, second);
                    r.drive(source, 0).fail();
                    r.b.fine(source.removeArray(r.array(source).id(), true));
                    source.removeItem(0, 1);
                    source.removeItem(1, 1);
                    source.setItem(0, Bench.stack("hdd", 1));
                    r.after(3, () -> {
                        r.b.same(source.restore(backup), 80, "items restored after the array was lost");
                        r.b.same(r.count(source, r.stone()), 70, "stone after the restore");
                        r.b.same(r.count(source, dirt), 10, "dirt after the restore");
                        r.b.same(source.restore(backup), 0, "items restored a second time");
                        source.setItem(1, second);
                        r.after(3, () -> {
                            r.b.same(r.count(source, r.stone()), 70, "stone after an old drive came back");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    private static void snapshotTakesRoomOnTarget(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd"), target = r.nas(B, "nas_4");
        r.after(5, () -> {
            r.store(source, r.stone(), 3_000);
            r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            r.after(3, () -> {
                source.target(target.id());
                r.b.check(source.snapshot() != null, "a snapshot went to a target with no drives");
                target.setItem(0, Bench.stack("hdd", 1));
                r.after(3, () -> {
                    r.b.fine(source.snapshot());
                    // The source holds 3,000 of its 4,000 and the backup takes 3,000 of the target's 4,000.
                    r.b.same(r.b.network(source).insert(null, 0, r.stone(), 5_000, false), 1_000 + 1_000, "room left in the network");
                    r.b.same(source.backups().size(), 1, "backups kept");
                    r.b.fine(source.snapshot());
                    r.b.check(source.backups().size() == 1, "two backups of 3,000 fit on a 4,000 drive: " + source.backups().size());
                    h.succeed();
                });
            });
        });
    }

    private static void tapeLibraryKeepsSnapshots(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd");
        TapeLibraryEntity library = (TapeLibraryEntity) r.b.machine("tape_library", B, Direction.NORTH);
        r.powered.add(B);
        r.after(5, () -> {
            r.store(source, r.stone(), 200);
            r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            r.after(3, () -> {
                source.target(library.device().id());
                r.b.check(source.snapshot() != null, "a snapshot went to a library without tapes");
                library.setItem(0, Bench.stack("backup_tape", 1));
                r.after(3, () -> {
                    r.b.fine(source.snapshot());
                    r.b.same(source.backups().size(), 0, "a tape was written at once");
                    r.h.runAfterDelay(150, () -> {
                        r.b.same(source.backups().size(), 1, "backups on the tape");
                        // The tape carries its backups when it leaves the library.
                        ItemStack tape = library.removeItem(0, 1);
                        r.b.same(source.backups().size(), 0, "backups without the tape");
                        library.setItem(3, tape);
                        r.b.same(source.backups().size(), 1, "backups with the tape back");
                        UUID backup = source.backups().getFirst().id();
                        r.drive(source, 0).fail();
                        vaultDestroy(r, source);
                        source.setItem(0, Bench.stack("hdd", 1));
                        r.h.runAfterDelay(3, () -> {
                            r.b.same(source.restore(backup), 0, "a tape was read at once");
                            r.h.runAfterDelay(150, () -> {
                                r.b.same(r.count(source, r.stone()), 200, "items read back from the tape");
                                h.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    /** The drive in the first bay is gone for good, as when it burns. */
    private static void vaultDestroy(Rig r, Nas nas) {
        UUID id = DriveItem.id(nas.getItem(0));
        nas.removeItem(0, 1);
        r.vault().destroyDrive(id);
    }

    private static void burntDriveIsRestorable(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd"), target = r.nas(B, "nas_4", "hdd_16");
        r.after(5, () -> {
            r.store(source, r.stone(), 100);
            r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            r.after(3, () -> {
                source.target(target.id());
                r.b.fine(source.snapshot());
                UUID backup = source.backups().getFirst().id();
                ItemStack drive = source.removeItem(0, 1);
                var at = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(20, 2, 10)));
                ItemEntity dropped = new ItemEntity(h.getLevel(), at.x, at.y, at.z, drive);
                h.getLevel().addFreshEntity(dropped);
                dropped.hurtServer(h.getLevel(), h.getLevel().damageSources().lava(), 1_000);
                source.setItem(0, Bench.stack("hdd", 1));
                r.after(3, () -> {
                    r.b.same(source.restore(backup), 100, "items restored after the drive burnt");
                    h.succeed();
                });
            });
        });
    }

    private static void nasWithoutPowerHidesItems(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd");
        r.after(5, () -> {
            r.store(nas, r.stone(), 100);
            r.powered.remove(A);
            r.b.drain(nas);
            // It rides out a dip of a second first.
            r.after(30, () -> {
                r.b.check(!nas.on(), "a NAS without power is on");
                r.b.check(nas.network() == null, "a NAS without power is still in a network");
                r.b.same(r.drive(nas, 0).count(r.stone()), 100, "items still on the drive");
                r.powered.add(A);
                r.after(20, () -> {
                    r.b.same(r.count(nas, r.stone()), 100, "items once power is back");
                    h.succeed();
                });
            });
        });
    }

    /** @param into where the item goes, and how it is lost there */
    private static void lostDrive(GameTestHelper h, ItemPlace into) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd"), target = r.nas(B, "nas_4", "hdd_16");
        r.after(5, () -> {
            r.store(source, r.stone(), 100);
            r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            r.after(3, () -> {
                source.target(target.id());
                r.b.fine(source.snapshot());
                UUID backup = source.backups().getFirst().id();
                into.drop(source.removeItem(0, 1));
                source.setItem(0, Bench.stack("hdd", 1));
                r.after(20, () -> {
                    r.b.same(source.restore(backup), 100, "items restored after the drive was lost");
                    h.succeed();
                });
            });
        });
    }
    private interface ItemPlace { void drop(ItemStack drive); }
    private static ItemEntity dropped(GameTestHelper h, double y, ItemStack drive) {
        var at = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(20, 2, 10)));
        ItemEntity out = new ItemEntity(h.getLevel(), at.x, y, at.z, drive);
        h.getLevel().addFreshEntity(out);
        return out;
    }
    private static void driveInTheVoidIsRestorable(GameTestHelper h) { lostDrive(h, drive -> dropped(h, h.getLevel().getMinY() - 70, drive)); }
    private static void forgottenDriveIsRestorable(GameTestHelper h) { lostDrive(h, drive -> {
        ItemEntity item = dropped(h, h.absolutePos(A).getY() + 1, drive);
        // This leaves it one tick, like one that has lain there for five minutes.
        item.makeFakeItem();
        item.setNoPickUpDelay();
    }); }
    private static void copyForShowIsNoLoss(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd");
        r.after(5, () -> {
            r.store(nas, r.stone(), 100);
            ItemStack drive = nas.removeItem(0, 1);
            dropped(h, h.absolutePos(A).getY() + 1, drive.copy()).makeFakeItem();
            r.after(20, () -> {
                nas.setItem(0, drive);
                r.after(3, () -> {
                    r.b.same(r.count(nas, r.stone()), 100, "items on the drive after a copy for show went");
                    h.succeed();
                });
            });
        });
    }

    private static void burntArrayIsRestorable(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd", "hdd", "hdd"), target = r.nas(B, "nas_4", "hdd_16");
        r.after(5, () -> {
            r.b.fine(source.makeArray(RaidLevel.RAID5, 0, 1, 2));
            r.after(3, () -> {
                r.store(source, r.stone(), 100);
                r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
                r.after(3, () -> {
                    source.target(target.id());
                    r.b.fine(source.snapshot());
                    UUID backup = source.backups().getFirst().id();
                    for (int i = 0; i < 3; i++) dropped(h, h.absolutePos(A).getY() + 1, source.removeItem(i, 1)).hurtServer(h.getLevel(), h.getLevel().damageSources().lava(), 1_000);
                    source.setItem(0, Bench.stack("hdd", 1));
                    r.after(5, () -> {
                        r.b.same(source.restore(backup), 100, "items restored after the array burnt");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void backupsGoWithTheirDrives(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd"), first = r.nas(B, "nas_4", "hdd", "hdd"), second = r.nas(new BlockPos(12, 1, 17), "nas_4");
        r.after(5, () -> {
            r.store(source, r.stone(), 100);
            r.b.fine(r.b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            r.after(3, () -> {
                source.target(first.id());
                r.b.fine(source.snapshot());
                r.b.same(first.held().size(), 1, "backups the target says it holds");
                ItemStack one = first.removeItem(0, 1);
                r.b.same(source.backups().size(), 1, "backups with one drive left");
                ItemStack two = first.removeItem(1, 1);
                r.b.same(first.held().size() + source.backups().size(), 0, "backups without drives");
                second.setItem(3, two);
                r.b.same(second.held().size(), 1, "backups that came with the last drive");
                second.setItem(0, one);
                r.b.same(second.held().size(), 1, "backups with both drives");
                h.getLevel().destroyBlock(h.absolutePos(new BlockPos(12, 1, 17)), true);
                r.after(3, () -> {
                    for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(12, 1, 17))).inflate(3), e -> DriveItem.id(e.getItem()) != null)) { first.setItem(first.getItem(0).isEmpty() ? 0 : 1, e.getItem().copy()); e.discard(); }
                    r.b.same(source.backups().size(), 1, "backups after the other NAS was broken");
                    h.succeed();
                });
            });
        });
    }

    private static void breakingNasKeepsDrives(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID1, 0, 1));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                h.getLevel().destroyBlock(h.absolutePos(A), true);
                r.powered.remove(A);
                r.after(3, () -> {
                    List<ItemEntity> drives = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(A)).inflate(3), e -> DriveItem.id(e.getItem()) != null);
                    r.b.same(drives.size(), 2, "drives dropped");
                    Nas fresh = r.nas(B, "nas_4");
                    for (int i = 0; i < drives.size(); i++) { fresh.setItem(i, drives.get(i).getItem().copy()); drives.get(i).discard(); }
                    r.after(5, () -> {
                        r.b.same(r.count(fresh, r.stone()), 100, "items in the new NAS");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void arrayNeedsRight(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        ServerPlayer stranger = new Bench(h).player;
        r.after(5, () -> {
            NasMenu theirs = new NasMenu(1, stranger.getInventory(), nas);
            act(theirs, stranger, NasMenu.MAKE, buf -> { buf.writeVarInt(RaidLevel.RAID1.ordinal()); buf.writeVarInt(0b11); });
            r.b.same(nas.arrays().size(), 0, "arrays made by a stranger");
            r.b.check(!theirs.slots.getFirst().mayPickup(stranger), "a stranger can eject a drive");
            stranger.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(A)));
            r.b.check(!theirs.stillValid(stranger), "the screen stays open without the right to look");
            act(theirs, stranger, NasMenu.SPARE, buf -> buf.writeVarInt(0));
            act(theirs, stranger, NasMenu.SCHEDULE, buf -> buf.writeVarInt(Nas.Schedule.HOURLY.ordinal()));
            r.b.check(nas.schedule() == Nas.Schedule.OFF, "a stranger set the schedule");

            NasMenu mine = new NasMenu(2, r.b.player.getInventory(), nas);
            act(mine, r.b.player, NasMenu.MAKE, buf -> { buf.writeVarInt(99); buf.writeVarInt(0b11); });
            act(mine, r.b.player, NasMenu.MAKE, buf -> { buf.writeVarInt(RaidLevel.RAID5.ordinal()); buf.writeVarInt(0b11); });
            act(mine, r.b.player, NasMenu.MAKE, buf -> { buf.writeVarInt(RaidLevel.RAID1.ordinal()); buf.writeVarInt(-1); });
            act(mine, r.b.player, NasMenu.SPARE, buf -> buf.writeVarInt(400));
            act(mine, r.b.player, NasMenu.SCHEDULE, buf -> buf.writeVarInt(-3));
            act(mine, r.b.player, NasMenu.TARGET, buf -> buf.writeVarLong(123_456));
            r.b.same(nas.arrays().size(), 0, "arrays made by forged actions");
            r.b.same(nas.target(), 0, "a forged target");
            act(mine, r.b.player, NasMenu.MAKE, buf -> { buf.writeVarInt(RaidLevel.RAID1.ordinal()); buf.writeVarInt(0b11); });
            r.b.same(nas.arrays().size(), 1, "arrays made by the owner");
            UUID array = nas.arrays().getFirst().id();
            act(theirs, stranger, NasMenu.REMOVE, buf -> { buf.writeLong(array.getMostSignificantBits()); buf.writeLong(array.getLeastSignificantBits()); buf.writeBoolean(true); });
            r.b.same(nas.arrays().size(), 1, "arrays left after a stranger tried to remove one");
            h.succeed();
        });
    }

    private static void act(NasMenu menu, ServerPlayer player, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        extra.accept(buf);
        menu.action(player, action, buf);
    }

    /** A player that keeps what it is told. */
    private static final class Listener extends ServerPlayer {
        final List<String> heard = new ArrayList<>();

        Listener(GameTestHelper h, CommonListenerCookie cookie) { super(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation()); }

        @Override public void sendSystemMessage(Component message) {
            // The game test server also tells every player how the other tests went.
            if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().startsWith("siliconics.")) heard.add(t.getKey());
        }

        static Listener join(GameTestHelper h) { return join(h, UUID.randomUUID()); }

        static Listener join(GameTestHelper h, UUID id) {
            var cookie = CommonListenerCookie.createInitial(new GameProfile(id, "listener"), false);
            Listener p = new Listener(h, cookie);
            net.minecraft.network.Connection connection = new net.minecraft.network.Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            SharedGameTests.mockConnection.accept(connection);
            h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
            return p;
        }
    }

    private static void ownerHearsOfFailureOnce(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        Listener owner = Listener.join(h);
        ((NasEntity) nas.host).owner(owner.getUUID());
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID0, 0, 1));
            r.after(25, () -> {
                int before = owner.heard.size();
                r.drive(nas, 0).fail();
                r.after(60, () -> {
                    // The failed drive and the array it took offline, one message each.
                    r.b.same(owner.heard.size() - before, 2, "messages about one failure: " + owner.heard);
                    h.succeed();
                });
            });
        });
    }

    private static void awayOwnerIsToldOnJoinOnce(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        UUID owner = UUID.randomUUID();
        ((NasEntity) nas.host).owner(owner);
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID0, 0, 1));
            r.after(25, () -> {
                r.drive(nas, 0).fail();
                r.after(60, () -> {
                    Notices notices = Notices.of(h.getLevel().getServer());
                    r.b.same(notices.waiting(owner).size(), 2, "notices kept for the absent owner: " + notices.waiting(owner));
                    Listener back = Listener.join(h, owner);
                    long told = back.heard.stream().filter(k -> k.startsWith("siliconics.notice.")).count();
                    r.b.same(told, 2, "notices on joining: " + back.heard);
                    r.b.check(notices.waiting(owner).isEmpty(), "the notices would be said again");
                    h.succeed();
                });
            });
        });
    }

    private static void brokenPartsAreRepaired(GameTestHelper h) {
        Rig r = new Rig(h);
        RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, Direction.NORTH);
        r.powered.add(BENCH);
        bench.setItem(RecoveryBenchEntity.INPUT, Bench.stack("broken_cpu", 1));
        bench.setItem(1, new ItemStack(Items.IRON_INGOT, 16));
        bench.setItem(2, new ItemStack(Items.GOLD_INGOT, 16));
        bench.setItem(3, new ItemStack(Items.REDSTONE, 16));
        r.h.runAfterDelay(300, () -> {
            String made = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(bench.getItem(RecoveryBenchEntity.OUTPUT).getItem()).getPath();
            r.b.check(made.startsWith("cpu_"), "a broken CPU became " + made);
            h.succeed();
        });
    }

    private static void benchRunsFromPowerCable(GameTestHelper h) {
        Rig r = new Rig(h);
        r.b.computer(A);
        r.powered.add(A);
        RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, Direction.NORTH);
        r.b.fine(r.b.cable(dev.siliconics.core.CableType.POWER, -1, A, Direction.EAST, BENCH, Direction.WEST));
        bench.setItem(RecoveryBenchEntity.INPUT, Bench.stack("broken_ram", 1));
        bench.setItem(1, new ItemStack(Items.GOLD_INGOT, 4));
        bench.setItem(2, new ItemStack(Items.REDSTONE, 4));
        r.h.succeedWhen(() -> r.b.check(!bench.getItem(RecoveryBenchEntity.OUTPUT).isEmpty(), "the bench made nothing from a power cable"));
    }
}
