package dev.siliconics.test;

import dev.siliconics.computer.Computer;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.Keys;
import com.mojang.authlib.GameProfile;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.FailureMode;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.core.storage.StorageSettings;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.NasMenu;
import dev.siliconics.nas.Notices;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.TapeLibraryEntity;
import dev.siliconics.terminal.TerminalStatus;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.math.Vec3d;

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
            NasEntity be = (NasEntity) b.machine(block, pos, EnumFacing.NORTH);
            Nas nas = be.nas();
            for (int i = 0; i < drives.length; i++) nas.setInventorySlotContents(i, Bench.stack(drives[i], 1));
            powered.add(pos);
            b.energy(pos);
            return nas;
        }

        ResKey stone() { return b.key("minecraft:cobblestone"); }
        void store(Nas nas, ResKey key, long n) { b.same(b.network(nas).insert(null, 0, key, n, true), n, "items stored"); }
        long count(Nas nas, ResKey key) { return nas.network() == null ? 0 : nas.network().count(key); }
        Vault vault() { return b.networks().storage().vault(); }
        Drive drive(Nas nas, int bay) { return vault().drive(DriveItem.id(nas.getStackInSlot(bay))); }
        RaidArray array(Nas nas) {
            b.same(nas.arrays().size(), 1, "arrays in this NAS");
            return nas.arrays().getFirst();
        }
        /** As a player moves it: out of one bay first, then into the other. */
        void move(Nas from, int bay, Nas to, int into) {
            ItemStack held = from.decrStackSize(bay, 1);
            to.setInventorySlotContents(into, held);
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

    private static ResKey fluid(GameTestHelper h, dev.siliconics.mc.Fluid fluid) { return Keys.in(Levels.registryAccess(h.getLevel())).of(fluid, DataComponentPatch.EMPTY); }

    private static void endlessDrivesNeverRunOut(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "water_drive", "hdd");
        ResKey water = fluid(h, Fluids.WATER), lava = fluid(h, Fluids.LAVA);
        r.after(5, () -> {
            for (int i = 0; i < 3; i++) r.b.same(nas.network().extract(null, 0, water, 1_000_000_000L, true), 1_000_000_000L, "water taken out");
            r.b.same(r.count(nas, water), Drive.ENDLESS, "water left");
            r.b.same(r.count(nas, lava), 0, "lava on the network");
            nas.setInventorySlotContents(2, Bench.stack("lava_drive", 1));
            nas.setInventorySlotContents(3, Bench.stack("cobblestone_drive", 1));
            r.b.same(nas.usedKb(), 0, "room used");
            ResKey dirt = r.b.key("minecraft:dirt");
            r.store(nas, dirt, 100);
            r.b.same(r.drive(nas, 1).count(dirt), 100, "dirt on the hard drive");
            r.b.check(nas.light(0) == Nas.Light.HEALTHY, "the bay of the water drive is " + nas.light(0));
            r.b.check(nas.warnings().isEmpty(), "the NAS warns of " + nas.warnings().size() + " things");
            ItemStack held = nas.decrStackSize(0, 1);
            r.after(3, () -> {
                r.b.same(r.count(nas, water), 0, "water without the drive");
                for (ResKey key : List.of(lava, r.stone())) r.b.same(nas.network().extract(null, 0, key, 1_000_000, true), 1_000_000, key + " taken out");
                nas.setInventorySlotContents(0, held);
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
        ResKey water = fluid(h, Fluids.WATER);
        b.check(!pc.isItemValidForSlot(Computer.OS, Bench.stack("water_drive", 1)), "a water drive can be the OS drive");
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
                    DriveItem.Label label = Stacks.get(nas.decrStackSize(0, 1), dev.siliconics.computer.Hardware.DRIVE_LABEL.get());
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
        r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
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
        r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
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
                    Levels.destroyBlock(r.h.getLevel(), r.h.absolutePos(A), false);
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
                UUID spare = DriveItem.id(nas.getStackInSlot(2));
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
                nas.decrStackSize(0, 1);
                nas.setInventorySlotContents(0, Bench.stack("hdd", 1));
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
            RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, EnumFacing.NORTH);
            r.powered.add(BENCH);
            bench.setInventorySlotContents(RecoveryBenchEntity.INPUT, nas.decrStackSize(0, 1));
            r.b.check(Stacks.get(bench.getStackInSlot(RecoveryBenchEntity.INPUT), dev.siliconics.computer.Hardware.DRIVE_LABEL.get()).failed(), "the ejected drive does not say it failed");
            bench.setInventorySlotContents(1, Stacks.of(Items.IRON_INGOT, 16));
            bench.setInventorySlotContents(2, Stacks.of(Items.REDSTONE, 16));
            bench.setInventorySlotContents(3, Stacks.of(Items.COPPER_INGOT, 16));
            r.h.runAfterDelay(300, () -> {
                ItemStack out = bench.getStackInSlot(RecoveryBenchEntity.OUTPUT);
                r.b.check(!out.isEmpty(), "the bench made nothing");
                r.b.check(bench.getStackInSlot(RecoveryBenchEntity.INPUT).isEmpty(), "the drive is still on the input");
                r.b.check(bench.getStackInSlot(1).getCount() < 16 || bench.getStackInSlot(2).getCount() < 16 || bench.getStackInSlot(3).getCount() < 16, "no materials were used");
                repaired.accept(out);
            });
        });
    }

    private static void repairedDriveKeepsContents(GameTestHelper h) {
        Rig r = new Rig(h);
        benchRepair(r, FailureMode.RECOVERABLE, out -> {
            Nas fresh = r.nas(B, "nas_4");
            fresh.setInventorySlotContents(0, out.copy());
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
            fresh.setInventorySlotContents(0, out.copy());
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
                r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
                r.after(3, () -> {
                    source.target(target.id());
                    r.b.fine(source.snapshot());
                    UUID backup = source.backups().getFirst().id();
                    r.b.same(r.count(source, r.stone()), 100, "a snapshot changed the stored items");
                    r.b.same(source.restore(backup), 0, "items restored when nothing is lost");
                    r.b.same(r.b.network(source).extract(null, 0, r.stone(), 30, true), 30, "items taken out");
                    // Drives that are only carried off are not lost.
                    ItemStack first = source.decrStackSize(0, 1), second = source.decrStackSize(1, 1);
                    r.b.same(source.restore(backup), 0, "items restored while the drives are in a pocket");
                    source.setInventorySlotContents(0, first);
                    source.setInventorySlotContents(1, second);
                    r.drive(source, 0).fail();
                    r.b.fine(source.removeArray(r.array(source).id(), true));
                    source.decrStackSize(0, 1);
                    source.decrStackSize(1, 1);
                    source.setInventorySlotContents(0, Bench.stack("hdd", 1));
                    r.after(3, () -> {
                        r.b.same(source.restore(backup), 80, "items restored after the array was lost");
                        r.b.same(r.count(source, r.stone()), 70, "stone after the restore");
                        r.b.same(r.count(source, dirt), 10, "dirt after the restore");
                        r.b.same(source.restore(backup), 0, "items restored a second time");
                        source.setInventorySlotContents(1, second);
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
            r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
            r.after(3, () -> {
                source.target(target.id());
                r.b.check(source.snapshot() != null, "a snapshot went to a target with no drives");
                target.setInventorySlotContents(0, Bench.stack("hdd", 1));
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
        TapeLibraryEntity library = (TapeLibraryEntity) r.b.machine("tape_library", B, EnumFacing.NORTH);
        r.powered.add(B);
        r.after(5, () -> {
            r.store(source, r.stone(), 200);
            r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
            r.after(3, () -> {
                source.target(library.device().id());
                r.b.check(source.snapshot() != null, "a snapshot went to a library without tapes");
                library.setInventorySlotContents(0, Bench.stack("backup_tape", 1));
                r.after(3, () -> {
                    r.b.fine(source.snapshot());
                    r.b.same(source.backups().size(), 0, "a tape was written at once");
                    r.h.runAfterDelay(150, () -> {
                        r.b.same(source.backups().size(), 1, "backups on the tape");
                        // The tape carries its backups when it leaves the library.
                        ItemStack tape = library.decrStackSize(0, 1);
                        r.b.same(source.backups().size(), 0, "backups without the tape");
                        library.setInventorySlotContents(3, tape);
                        r.b.same(source.backups().size(), 1, "backups with the tape back");
                        UUID backup = source.backups().getFirst().id();
                        r.drive(source, 0).fail();
                        vaultDestroy(r, source);
                        source.setInventorySlotContents(0, Bench.stack("hdd", 1));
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
        UUID id = DriveItem.id(nas.getStackInSlot(0));
        nas.decrStackSize(0, 1);
        r.vault().destroyDrive(id);
    }

    private static void burntDriveIsRestorable(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas source = r.nas(A, "nas_4", "hdd"), target = r.nas(B, "nas_4", "hdd_16");
        r.after(5, () -> {
            r.store(source, r.stone(), 100);
            r.b.fine(r.b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
            r.after(3, () -> {
                source.target(target.id());
                r.b.fine(source.snapshot());
                UUID backup = source.backups().getFirst().id();
                ItemStack drive = source.decrStackSize(0, 1);
                var at = Positions.atCenterOf(h.absolutePos(new BlockPos(20, 2, 10)));
                EntityItem dropped = new EntityItem(h.getLevel(), at.x, at.y, at.z, drive);
                h.getLevel().spawnEntity(dropped);
                dropped.attackEntityFrom(DamageSource.LAVA, 1_000);
                source.setInventorySlotContents(0, Bench.stack("hdd", 1));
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

    private static void breakingNasKeepsDrives(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        r.after(5, () -> {
            r.b.fine(nas.makeArray(RaidLevel.RAID1, 0, 1));
            r.after(3, () -> {
                r.store(nas, r.stone(), 100);
                Levels.destroyBlock(h.getLevel(), h.absolutePos(A), true);
                r.powered.remove(A);
                r.after(3, () -> {
                    List<EntityItem> drives = Levels.getEntitiesOfClass(h.getLevel(), EntityItem.class, new AxisAlignedBB(h.absolutePos(A)).grow(3), e -> DriveItem.id(e.getItem()) != null);
                    r.b.same(drives.size(), 2, "drives dropped");
                    Nas fresh = r.nas(B, "nas_4");
                    for (int i = 0; i < drives.size(); i++) { fresh.setInventorySlotContents(i, drives.get(i).getItem().copy()); drives.get(i).setDead(); }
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
        EntityPlayerMP stranger = new Bench(h).player;
        r.after(5, () -> {
            NasMenu theirs = new NasMenu(1, stranger.inventory, nas);
            act(theirs, stranger, NasMenu.MAKE, buf -> { buf.writeVarInt(RaidLevel.RAID1.ordinal()); buf.writeVarInt(0b11); });
            r.b.same(nas.arrays().size(), 0, "arrays made by a stranger");
            r.b.check(!theirs.inventorySlots.getFirst().canTakeStack(stranger), "a stranger can eject a drive");
            act(theirs, stranger, NasMenu.SPARE, buf -> buf.writeVarInt(0));
            act(theirs, stranger, NasMenu.SCHEDULE, buf -> buf.writeVarInt(Nas.Schedule.HOURLY.ordinal()));
            r.b.check(nas.schedule() == Nas.Schedule.OFF, "a stranger set the schedule");

            NasMenu mine = new NasMenu(2, r.b.player.inventory, nas);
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

    private static void act(NasMenu menu, EntityPlayerMP player, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), Entities.registryAccess(player));
        extra.accept(buf);
        menu.action(player, action, buf);
    }

    /** A player that keeps what it is told. */
    private static final class Listener extends EntityPlayerMP {
        final List<String> heard = new ArrayList<>();

        Listener(GameTestHelper h, UUID id) { super(h.getLevel().getMinecraftServer(), h.getLevel(), new GameProfile(id, "listener"), new PlayerInteractionManager(h.getLevel())); }

        @Override public void sendMessage(ITextComponent message) { if (message instanceof TextComponentTranslation t && t.getKey().startsWith("siliconics.")) heard.add(t.getKey()); }

        static Listener join(GameTestHelper h) { return join(h, UUID.randomUUID()); }

        static Listener join(GameTestHelper h, UUID id) {
            Listener p = new Listener(h, id);
            Joining.join(p);
            return p;
        }
    }

    private static void ownerHearsOfFailureOnce(GameTestHelper h) {
        Rig r = new Rig(h);
        Nas nas = r.nas(A, "nas_4", "hdd", "hdd");
        Listener owner = Listener.join(h);
        ((NasEntity) nas.host).owner(owner.getUniqueID());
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
                    Notices notices = Notices.of(h.getLevel().getMinecraftServer());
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
        RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, EnumFacing.NORTH);
        r.powered.add(BENCH);
        bench.setInventorySlotContents(RecoveryBenchEntity.INPUT, Bench.stack("broken_cpu", 1));
        bench.setInventorySlotContents(1, Stacks.of(Items.IRON_INGOT, 16));
        bench.setInventorySlotContents(2, Stacks.of(Items.GOLD_INGOT, 16));
        bench.setInventorySlotContents(3, Stacks.of(Items.REDSTONE, 16));
        r.h.runAfterDelay(300, () -> {
            String made = BuiltInRegistries.ITEM.getKey(bench.getStackInSlot(RecoveryBenchEntity.OUTPUT).getItem()).getPath();
            r.b.check(made.startsWith("cpu_"), "a broken CPU became " + made);
            h.succeed();
        });
    }

    private static void benchRunsFromPowerCable(GameTestHelper h) {
        Rig r = new Rig(h);
        r.b.computer(A);
        r.powered.add(A);
        RecoveryBenchEntity bench = (RecoveryBenchEntity) r.b.machine("recovery_bench", BENCH, EnumFacing.NORTH);
        r.b.fine(r.b.cable(dev.siliconics.core.CableType.POWER, -1, A, EnumFacing.EAST, BENCH, EnumFacing.WEST));
        bench.setInventorySlotContents(RecoveryBenchEntity.INPUT, Bench.stack("broken_ram", 1));
        bench.setInventorySlotContents(1, Stacks.of(Items.GOLD_INGOT, 4));
        bench.setInventorySlotContents(2, Stacks.of(Items.REDSTONE, 4));
        r.h.succeedWhen(() -> r.b.check(!bench.getStackInSlot(RecoveryBenchEntity.OUTPUT).isEmpty(), "the bench made nothing from a power cable"));
    }
}
